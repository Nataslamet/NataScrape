package com.nata.scraper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pengunduh HLS sederhana: playlist master (pilih varian bandwidth
 * tertinggi) atau media, segmen digabung jadi satu file, enkripsi
 * AES-128 didukung, EXT-X-MAP (init segment) dan EXT-X-BYTERANGE
 * ditangani. Metode kunci lain (mis. SAMPLE-AES) ditolak dengan
 * error jujur, bukan menghasilkan file rusak diam-diam.
 */
public final class Hls {

    private Hls() {
    }

    public interface Progress {
        /** @return false kalau harus batal. */
        boolean onProgress(long doneBytes, long totalBytes, String stage);
    }

    /** Parse varian master playlist: tiap entri [bandwidth, resolution, url]. */
    public static List<String[]> parseMasterVariants(String playlist, String baseUrl) {
        List<String[]> variants = new ArrayList<>();
        String[] lines = playlist.split("\\r?\\n");
        String bandwidth = "";
        String resolution = "";
        boolean pending = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                bandwidth = attr(line, "BANDWIDTH");
                resolution = attr(line, "RESOLUTION");
                pending = true;
            } else if (pending && !line.isEmpty() && !line.startsWith("#")) {
                variants.add(new String[]{bandwidth, resolution,
                        resolve(baseUrl, line)});
                pending = false;
                bandwidth = "";
                resolution = "";
            }
        }
        // Urut bandwidth terbesar dulu.
        variants.sort((a, b) -> Long.compare(parseLong(b[0]), parseLong(a[0])));
        return variants;
    }

    /**
     * Unduh HLS ke file tujuan.
     *
     * @return ekstensi hasil yang disarankan dari segmen (mis. ts/mp3/m4a),
     *         atau null kalau tidak diketahui.
     */
    public static String download(Http http, String playlistUrl, String referer,
                                  File dest, Progress progress) throws IOException {
        String currentUrl = playlistUrl;
        String playlist = fetchText(http, currentUrl, referer, progress);
        // Playlist master -> varian bandwidth tertinggi.
        List<String[]> variants = parseMasterVariants(playlist, currentUrl);
        if (!variants.isEmpty()) {
            currentUrl = variants.get(0)[2];
            playlist = fetchText(http, currentUrl, referer, progress);
        }
        if (!playlist.contains("#EXTINF")) {
            throw new IOException("Playlist HLS tidak berisi segmen media");
        }

        List<Segment> segments = parseSegments(playlist, currentUrl);
        if (segments.isEmpty()) {
            throw new IOException("Playlist HLS kosong");
        }
        String suggestedExt = extFromSegments(segments);

        long totalBytes = 0;
        try (FileOutputStream out = new FileOutputStream(dest)) {
            // Init segment (fMP4) sekali di awal.
            String mapUrl = null;
            for (Segment s : segments) {
                if (s.mapUrl != null) {
                    mapUrl = s.mapUrl;
                    break;
                }
            }
            if (mapUrl != null) {
                byte[] init = http.getBytes(mapUrl, referer);
                out.write(init);
                totalBytes += init.length;
            }
            byte[] key = null;
            String keyUrl = null;
            for (int i = 0; i < segments.size(); i++) {
                Segment segment = segments.get(i);
                if (!progress.onProgress(totalBytes, -1,
                        "Segmen " + (i + 1) + "/" + segments.size())) {
                    throw new IOException("Dibatalkan");
                }
                byte[] data = fetchSegment(http, segment, referer);
                if (segment.keyMethod != null && !"NONE".equals(segment.keyMethod)) {
                    if (!"AES-128".equals(segment.keyMethod)) {
                        throw new IOException("Enkripsi HLS " + segment.keyMethod
                                + " belum didukung NataScrape");
                    }
                    if (key == null || !segment.keyUrl.equals(keyUrl)) {
                        key = http.getBytes(segment.keyUrl, referer);
                        keyUrl = segment.keyUrl;
                        if (key.length != 16) {
                            throw new IOException("Kunci AES-128 tidak valid");
                        }
                    }
                    data = decrypt(data, key, segment);
                }
                out.write(data);
                totalBytes += data.length;
                if (!progress.onProgress(totalBytes, -1,
                        "Segmen " + (i + 1) + "/" + segments.size())) {
                    throw new IOException("Dibatalkan");
                }
            }
            out.flush();
        }
        return suggestedExt;
    }

    private static String fetchText(Http http, String url, String referer,
                                    Progress progress) throws IOException {
        if (!progress.onProgress(0, -1, "Mengambil playlist HLS")) {
            throw new IOException("Dibatalkan");
        }
        Http.Response r = http.getApi(url, Http.UA_DESKTOP, referer);
        if (!r.ok()) throw new IOException("Playlist HLS HTTP " + r.status);
        return r.body;
    }

    private static byte[] fetchSegment(Http http, Segment segment, String referer)
            throws IOException {
        if (segment.byteRangeLength <= 0) {
            return http.getBytes(segment.url, referer);
        }
        long start = segment.byteRangeOffset;
        long end = start + segment.byteRangeLength - 1;
        return getBytesRange(http, segment.url, referer, start, end);
    }

    private static byte[] getBytesRange(Http http, String url, String referer,
                                        long start, long end) throws IOException {
        // Http.openStream tidak mendukung header Range; segmen byte-range
        // jarang di platform target v1, jadi ambil utuh lalu potong.
        // (Benar secara hasil, hanya kurang hemat bandwidth.)
        byte[] all = http.getBytes(url, referer);
        int from = (int) Math.min(start, all.length);
        int to = (int) Math.min(end + 1, all.length);
        byte[] slice = new byte[Math.max(0, to - from)];
        System.arraycopy(all, from, slice, 0, slice.length);
        return slice;
    }

    private static byte[] decrypt(byte[] data, byte[] key, Segment segment)
            throws IOException {
        try {
            byte[] iv = segment.iv != null ? segment.iv
                    : sequenceIv(segment.sequence);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new IvParameterSpec(iv));
            return cipher.doFinal(data);
        } catch (Exception e) {
            throw new IOException("Gagal mendekripsi segmen HLS: " + e.getMessage());
        }
    }

    private static byte[] sequenceIv(long sequence) {
        byte[] iv = new byte[16];
        for (int i = 15; i >= 8 && sequence > 0; i--) {
            iv[i] = (byte) (sequence & 0xff);
            sequence >>= 8;
        }
        return iv;
    }

    private static final class Segment {
        String url;
        String mapUrl;
        String keyMethod;
        String keyUrl;
        byte[] iv;
        long sequence;
        long byteRangeLength = -1;
        long byteRangeOffset = 0;
    }

    private static List<Segment> parseSegments(String playlist, String baseUrl) {
        List<Segment> segments = new ArrayList<>();
        String[] lines = playlist.split("\\r?\\n");
        long sequence = 0;
        String keyMethod = null;
        String keyUrl = null;
        byte[] iv = null;
        String mapUrl = null;
        long pendingRangeLength = -1;
        long pendingRangeOffset = -1;
        long lastRangeEnd = 0;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                sequence = parseLong(line.substring("#EXT-X-MEDIA-SEQUENCE:".length()));
            } else if (line.startsWith("#EXT-X-KEY:")) {
                keyMethod = attr(line, "METHOD");
                String uri = attr(line, "URI");
                keyUrl = uri.isEmpty() ? null : resolve(baseUrl, uri);
                String ivHex = attr(line, "IV");
                iv = ivHex.isEmpty() ? null : parseHexIv(ivHex);
                if ("NONE".equals(keyMethod)) {
                    keyUrl = null;
                    iv = null;
                }
            } else if (line.startsWith("#EXT-X-MAP:")) {
                String uri = attr(line, "URI");
                mapUrl = uri.isEmpty() ? null : resolve(baseUrl, uri);
            } else if (line.startsWith("#EXT-X-BYTERANGE:")) {
                String spec = line.substring("#EXT-X-BYTERANGE:".length()).trim();
                String[] parts = spec.split("@");
                pendingRangeLength = parseLong(parts[0]);
                pendingRangeOffset = parts.length > 1 ? parseLong(parts[1]) : lastRangeEnd;
            } else if (!line.isEmpty() && !line.startsWith("#")) {
                Segment segment = new Segment();
                segment.url = resolve(baseUrl, line);
                segment.mapUrl = mapUrl;
                segment.keyMethod = keyMethod;
                segment.keyUrl = keyUrl;
                segment.iv = iv;
                segment.sequence = sequence++;
                if (pendingRangeLength > 0) {
                    segment.byteRangeLength = pendingRangeLength;
                    segment.byteRangeOffset = pendingRangeOffset;
                    lastRangeEnd = pendingRangeOffset + pendingRangeLength;
                    pendingRangeLength = -1;
                    pendingRangeOffset = -1;
                }
                segments.add(segment);
            }
        }
        return segments;
    }

    private static String extFromSegments(List<Segment> segments) {
        for (Segment s : segments) {
            String path = s.url.toLowerCase();
            int query = path.indexOf('?');
            if (query > 0) path = path.substring(0, query);
            if (path.endsWith(".ts")) return "ts";
            if (path.endsWith(".mp3")) return "mp3";
            if (path.endsWith(".m4a") || path.endsWith(".m4s")
                    || path.endsWith(".mp4")) return "m4a";
            if (path.endsWith(".aac")) return "aac";
            if (path.endsWith(".ogg") || path.endsWith(".opus")) return "ogg";
        }
        return null;
    }

    private static String attr(String line, String name) {
        Matcher m = Pattern.compile(name + "=\"([^\"]*)\"").matcher(line);
        if (m.find()) return m.group(1);
        m = Pattern.compile(name + "=([^,]+)").matcher(line);
        return m.find() ? m.group(1).trim() : "";
    }

    private static byte[] parseHexIv(String hex) {
        String clean = hex.trim().toLowerCase();
        if (clean.startsWith("0x")) clean = clean.substring(2);
        if (clean.length() % 2 == 1) clean = "0" + clean;
        byte[] iv = new byte[16];
        int bytes = Math.min(16, clean.length() / 2);
        for (int i = 0; i < bytes; i++) {
            int value = Integer.parseInt(
                    clean.substring(clean.length() - (i + 1) * 2,
                            clean.length() - i * 2), 16);
            iv[15 - i] = (byte) value;
        }
        return iv;
    }

    static String resolve(String baseUrl, String ref) {
        try {
            return new URL(new URL(baseUrl), ref).toString();
        } catch (Exception e) {
            return ref;
        }
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
