package com.nata.scraper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jalur tambahan v1.4.0, terinspirasi daftar metode library
 * coflyn/scrapr (MIT, https://github.com/coflyn/scrapr) atas
 * permintaan Nata. Implementasi Java di sini orisinal: yang diambil
 * hanya pengetahuan endpoint publiknya, bukan kode Node-nya.
 * Hanya metode yang terbukti dari VM riset 18 Des 2026 yang
 * dipasang; metode yang butuh login/captcha/headless browser
 * sengaja dilewati. Layanan pihak ketiga tetap di belakang saklar
 * yang sama dan hasilnya dilabeli nama layanannya.
 */
public final class Scrapr {

    private Scrapr() {
    }

    // ------------------------------------------------------------ helper

    static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    static String extOf(String url, String fallback) {
        return Scrapers.extOf(url, fallback);
    }

    static Models.Kind kindForExt(String ext, Models.Kind fallback) {
        String e = ext == null ? "" : ext.toLowerCase(Locale.US);
        if (e.matches("mp4|m4v|mov|webm|mkv|ts")) return Models.Kind.VIDEO;
        if (e.matches("mp3|m4a|aac|ogg|opus|flac|wav")) {
            return Models.Kind.AUDIO;
        }
        if (e.matches("jpg|jpeg|png|webp|gif")) return Models.Kind.IMAGE;
        return fallback;
    }

    static void add(Models.ScrapeResult result, Set<String> seen,
                    String url, String label, Models.Kind kind, String ext,
                    boolean hls, String referer) {
        if (url == null || url.trim().isEmpty()) return;
        String clean = url.trim();
        if (!clean.startsWith("http")) return;
        if (!seen.add(clean)) return;
        result.options.add(new Models.MediaOption(label, clean, kind, ext,
                hls, referer));
    }

    static Map<String, String> headers(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    static String form(Map<String, String> fields) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : fields.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=')
                    .append(URLEncoder.encode(
                            e.getValue() == null ? "" : e.getValue(),
                            "UTF-8"));
        }
        return sb.toString();
    }

    static String snippet(String text) {
        if (text == null) return "";
        String clean = text.replaceAll("<[^>]+>", " ")
                .replaceAll("https?://\\S+", "<url>")
                .replaceAll("\\s+", " ").trim();
        return clean.length() > 160
                ? clean.substring(0, 160) + "..." : clean;
    }

    static String sizeLabel(long bytes) {
        return ThirdParty.sizeLabel(bytes);
    }

    /** Judul file dari nama file asli: buang ekstensi + pemisah. */
    static String titleFromFilename(String filename) {
        if (filename == null) return "";
        String name = filename.trim();
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        return name.replace('_', ' ').replaceAll("\\s+", " ").trim();
    }

    // ------------------------------------------------------------ Bandcamp

    /**
     * Bandcamp langsung: halaman track/album memuat JSON data-tralbum
     * dengan stream mp3-128 tiap track. Tanpa pihak ketiga.
     */
    public static Models.ScrapeResult bandcamp(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("Bandcamp", url);
        try {
            String clean = url.split("\\?")[0];
            Http.Response page = new Http().get(clean);
            result.addLog("Bandcamp halaman HTTP " + page.status
                    + " (" + page.body.length() + " char)");
            Matcher m = Pattern.compile(
                    "data-tralbum=\"([^\"]+)\"", Pattern.DOTALL)
                    .matcher(page.body);
            if (!m.find()) {
                throw new IllegalStateException(
                        "metadata tralbum tidak ditemukan di halaman");
            }
            String raw = Scrapers.unescapeHtml(m.group(1))
                    .replace("&quot;", "\"");
            JSONObject data = new JSONObject(raw);
            JSONObject current = data.optJSONObject("current");
            Map<String, String> og = Scrapers.ogTags(page.body);
            String artist = firstNonEmpty(data.optString("artist"),
                    og.get("og:site_name"));
            result.author = artist;
            try {
                String host = new java.net.URL(clean).getHost();
                if (host.endsWith(".bandcamp.com")) {
                    result.username = host.substring(
                            0, host.length() - ".bandcamp.com".length());
                }
            } catch (Exception ignored) {
            }
            result.title = firstNonEmpty(
                    current == null ? "" : current.optString("title"),
                    og.get("og:title"));
            String cover = firstNonEmpty(og.get("og:image"));
            if (cover.contains("_16.")) cover = cover.replace("_16.", "_10.");
            result.thumbnail = cover;
            JSONArray tracks = data.optJSONArray("trackinfo");
            Set<String> seen = new HashSet<>();
            int added = 0;
            if (tracks != null) {
                for (int i = 0; i < tracks.length(); i++) {
                    JSONObject track = tracks.optJSONObject(i);
                    if (track == null) continue;
                    JSONObject file = track.optJSONObject("file");
                    String stream = file == null ? ""
                            : file.optString("mp3-128");
                    if (stream.isEmpty() && file != null
                            && file.length() > 0) {
                        stream = file.optString(file.keys().next());
                    }
                    if (stream.isEmpty()) continue;
                    String trackTitle = firstNonEmpty(
                            track.optString("title"), result.title);
                    long duration = Math.round(track.optDouble("duration", 0));
                    if (duration > 0 && result.durationSec < 0
                            && tracks.length() == 1) {
                        result.durationSec = duration;
                    }
                    add(result, seen, stream,
                            "Audio MP3 128kbps"
                                    + (tracks.length() > 1
                                            ? " • " + (i + 1) + ". "
                                                    + trackTitle
                                            : " (stream Bandcamp)"),
                            Models.Kind.AUDIO, "mp3", false, clean);
                    added++;
                }
            }
            if (added == 0) {
                throw new IllegalStateException(
                        "tidak ada stream mp3 di metadata Bandcamp");
            }
            if (!cover.isEmpty()) {
                Models.MediaOption coverOption = new Models.MediaOption(
                        "Thumbnail cover (dari Bandcamp)", cover,
                        Models.Kind.IMAGE, extOf(cover, "jpg"), false, clean);
                coverOption.thumbnailUrl = cover;
                result.options.add(coverOption);
            }
            result.note = "Jalur langsung Bandcamp (stream mp3-128; "
                    + "kualitas unduhan resmi berbayar tidak tersedia).";
            result.addLog("Bandcamp: " + added + " track stream ditemukan");
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Bandcamp", url,
                    "Bandcamp gagal: " + e.getMessage(), result.log);
        }
    }

    // ------------------------------------------------------------ Bilibili

    /**
     * Bilibili langsung: API view (metadata + cid) lalu playurl
     * (durl MP4). Referer bilibili.com wajib untuk CDN-nya.
     */
    public static Models.ScrapeResult bilibili(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("Bilibili", url);
        try {
            Matcher bv = Pattern.compile("(BV[0-9A-Za-z]+)").matcher(url);
            Matcher av = Pattern.compile(
                    "(?:video/av|[?&]aid=)(\\d+)").matcher(url);
            String bvid = bv.find() ? bv.group(1) : "";
            String aid = av.find() ? av.group(1) : "";
            Http http = new Http();
            if (bvid.isEmpty() && aid.isEmpty()) {
                // Link pendek b23.tv: ikuti redirect ke URL BV.
                Http.Response resolved = http.get(url);
                result.addLog("Bilibili resolve link pendek HTTP "
                        + resolved.status);
                Matcher bv2 = Pattern.compile("(BV[0-9A-Za-z]+)")
                        .matcher(resolved.finalUrl);
                if (bv2.find()) bvid = bv2.group(1);
            }
            if (bvid.isEmpty() && aid.isEmpty()) {
                throw new IllegalStateException(
                        "link Bilibili harus berisi ID BV/AV");
            }
            String viewUrl = "https://api.bilibili.com/x/web-interface/view?"
                    + (!bvid.isEmpty() ? "bvid=" + bvid : "aid=" + aid);
            // UA browser biasa kena halaman WAF HTML dari API ini;
            // UA aplikasi Bilibili memberi JSON (terbukti VM).
            Http.Response view = http.getApi(viewUrl, "Bilibili/1.0",
                    "https://www.bilibili.com/");
            result.addLog("Bilibili view HTTP " + view.status);
            JSONObject viewJson = new JSONObject(view.body);
            JSONObject data = viewJson.optJSONObject("data");
            if (viewJson.optInt("code", -1) != 0 || data == null) {
                throw new IllegalStateException("API view: "
                        + firstNonEmpty(viewJson.optString("message"),
                                "code " + viewJson.optInt("code", -1)));
            }
            result.title = data.optString("title");
            result.thumbnail = data.optString("pic");
            result.durationSec = data.optLong("duration", -1);
            JSONObject owner = data.optJSONObject("owner");
            if (owner != null) {
                result.author = owner.optString("name");
                result.username = owner.optString("name");
            }
            long cid = data.optLong("cid", 0);
            if (cid == 0) {
                JSONArray pages = data.optJSONArray("pages");
                if (pages != null && pages.length() > 0) {
                    cid = pages.optJSONObject(0).optLong("cid", 0);
                }
            }
            String effectiveBv = firstNonEmpty(data.optString("bvid"), bvid);
            if (cid == 0 || effectiveBv.isEmpty()) {
                throw new IllegalStateException("cid video tidak ditemukan");
            }
            Set<String> seen = new HashSet<>();
            // qn: 80=1080p, 64=720p, 32=480p (tanpa login biasanya
            // mentok 720p; yang tidak tersedia dilewati jujur).
            int[][] qualities = {{80, 1080}, {64, 720}, {32, 480},
                    {16, 360}};
            java.util.Set<Integer> seenQuality = new HashSet<>();
            for (int[] q : qualities) {
                String playUrl = "https://api.bilibili.com/x/player/playurl"
                        + "?bvid=" + effectiveBv + "&cid=" + cid
                        + "&qn=" + q[0] + "&fnval=0";
                Http.Response play = http.getApi(playUrl, "Bilibili/1.0",
                        "https://www.bilibili.com/");
                JSONObject playJson = new JSONObject(play.body);
                JSONObject playData = playJson.optJSONObject("data");
                JSONArray durl = playData == null ? null
                        : playData.optJSONArray("durl");
                int gotQuality = playData == null ? 0
                        : playData.optInt("quality", 0);
                result.addLog("Bilibili playurl qn=" + q[0] + " HTTP "
                        + play.status + ", quality=" + gotQuality
                        + ", segmen=" + (durl == null ? 0 : durl.length()));
                if (durl == null || durl.length() == 0) continue;
                // Tanpa login qn=80 sering turun ke quality 64 dengan
                // URL sama; labeli dari quality nyata, jangan dobel.
                if (gotQuality > 0 && !seenQuality.add(gotQuality)) {
                    continue;
                }
                int labelP = gotQuality == 80 ? 1080
                        : gotQuality == 64 ? 720
                        : gotQuality == 32 ? 480
                        : gotQuality == 16 ? 360 : q[1];
                // Satu segmen = file utuh. Banyak segmen hanya diambil
                // untuk kualitas pertama yang berhasil, dilabeli per
                // bagian supaya tidak dikira file utuh.
                for (int i = 0; i < durl.length(); i++) {
                    JSONObject seg = durl.optJSONObject(i);
                    if (seg == null) continue;
                    long size = seg.optLong("size", 0);
                    String label = "Video MP4 • " + labelP + "p"
                            + (durl.length() > 1
                                    ? " bagian " + (i + 1) + "/"
                                            + durl.length()
                                    : "")
                            + (size > 0 ? " • " + sizeLabel(size) : "")
                            + " (dari Bilibili)";
                    int before = result.options.size();
                    add(result, seen, seg.optString("url"), label,
                            Models.Kind.VIDEO, "mp4", false,
                            "https://www.bilibili.com/");
                    if (result.options.size() > before && size > 0) {
                        result.options.get(result.options.size() - 1)
                                .sizeBytes = size;
                    }
                }
                if (durl.length() > 1) break;
            }
            if (result.options.isEmpty()) {
                throw new IllegalStateException(
                        "API playurl tidak memberi stream");
            }
            result.note = "Jalur langsung Bilibili (API publik; tanpa "
                    + "login kualitas biasanya mentok 720p).";
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Bilibili", url,
                    "Bilibili gagal: " + e.getMessage(), result.log);
        }
    }

    // ------------------------------------------------------------ Pixiv

    /**
     * Pixiv: metadata dari ajax resmi, file asli dari i.pximg.net
     * (butuh Referer pixiv.net) dan opsi proxy i.pixiv.re bila
     * saklar pihak ketiga nyala. Ugoira: MP4 via ugoira.com
     * (pihak ketiga) atau GIF proxy.
     */
    public static Models.ScrapeResult pixiv(String url,
                                            boolean thirdPartyEnabled)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("Pixiv", url);
        try {
            Matcher idm = Pattern.compile(
                    "(?:artworks/|illust_id=)(\\d+)").matcher(url);
            if (!idm.find()) {
                throw new IllegalStateException(
                        "link Pixiv harus berisi ID karya");
            }
            String illustId = idm.group(1);
            Http http = new Http();
            JSONObject body = null;
            Http.Response ajax = http.getApi(
                    "https://www.pixiv.net/ajax/illust/" + illustId
                            + "?lang=en",
                    Http.UA_DESKTOP, "https://www.pixiv.net/");
            result.addLog("Pixiv ajax HTTP " + ajax.status);
            try {
                JSONObject json = new JSONObject(ajax.body);
                if (!json.optBoolean("error")) body = json.optJSONObject("body");
            } catch (Exception ignored) {
            }
            Set<String> seen = new HashSet<>();
            if (body == null) {
                // oEmbed resmi sebagai cadangan metadata.
                Http.Response oe = http.getApi(
                        "https://embed.pixiv.net/oembed.php?url="
                                + URLEncoder.encode(
                                        "https://www.pixiv.net/artworks/"
                                                + illustId, "UTF-8"));
                result.addLog("Pixiv oEmbed HTTP " + oe.status);
                JSONObject json = new JSONObject(oe.body);
                result.title = json.optString("title");
                result.author = json.optString("author_name");
                result.username = result.author;
                result.thumbnail = json.optString("thumbnail_url");
                if (thirdPartyEnabled) {
                    add(result, seen, "https://pixiv.re/" + illustId + ".jpg",
                            "Foto asli (via proxy pixiv.re)",
                            Models.Kind.IMAGE, "jpg", false,
                            "https://www.pixiv.net/");
                }
                if (result.options.isEmpty()) {
                    throw new IllegalStateException(
                            "metadata Pixiv tidak terbaca (mungkin "
                                    + "butuh login/R-18)");
                }
                result.note = "Metadata Pixiv oEmbed; file via proxy "
                        + "pixiv.re (pihak ketiga).";
                return result;
            }
            result.title = firstNonEmpty(body.optString("title"),
                    body.optString("illustTitle"));
            result.author = body.optString("userName");
            result.username = firstNonEmpty(body.optString("userAccount"),
                    result.author);
            JSONObject urls = body.optJSONObject("urls");
            String original = urls == null ? "" : urls.optString("original");
            String regular = urls == null ? "" : urls.optString("regular");
            result.thumbnail = firstNonEmpty(
                    regular.replace("i.pximg.net", "i.pixiv.re"),
                    original.replace("i.pximg.net", "i.pixiv.re"));
            boolean ugoira = body.optInt("illustType", -1) == 2
                    || "ugoira".equals(body.optString("type"));
            if (ugoira) {
                if (thirdPartyEnabled) {
                    add(result, seen,
                            "https://ugoira.com/api/mp4/" + illustId,
                            "Video MP4 animasi (via ugoira.com)",
                            Models.Kind.VIDEO, "mp4", false,
                            "https://www.pixiv.net/");
                    add(result, seen,
                            "https://pixiv.re/" + illustId + ".gif",
                            "GIF animasi (via proxy pixiv.re)",
                            Models.Kind.IMAGE, "gif", false,
                            "https://www.pixiv.net/");
                }
                if (result.options.isEmpty()) {
                    throw new IllegalStateException(
                            "ugoira butuh layanan pihak ketiga; nyalakan "
                                    + "saklar cadangan untuk mengunduhnya");
                }
                result.note = "Ugoira Pixiv via layanan pihak ketiga.";
                return result;
            }
            int pageCount = Math.max(1, body.optInt("pageCount", 1));
            for (int i = 0; i < pageCount; i++) {
                String pageOriginal = original.replace("_p0", "_p" + i);
                if (!pageOriginal.isEmpty()) {
                    Models.MediaOption option = new Models.MediaOption(
                            "Foto asli" + (pageCount > 1
                                    ? " " + (i + 1) : "")
                                    + " (dari Pixiv)",
                            pageOriginal, Models.Kind.IMAGE,
                            extOf(pageOriginal, "jpg"), false,
                            "https://www.pixiv.net/");
                    option.thumbnailUrl = result.thumbnail;
                    if (seen.add(pageOriginal)) result.options.add(option);
                }
                long directSize = pageOriginal.isEmpty() ? -1
                        : new Http().probeSize(pageOriginal,
                                "https://www.pixiv.net/");
                if (directSize > 0 && !result.options.isEmpty()) {
                    result.options.get(result.options.size() - 1).sizeBytes =
                            directSize;
                }
                result.addLog("Pixiv foto " + (i + 1)
                        + " langsung ukuran terdeteksi "
                        + (directSize > 0 ? sizeLabel(directSize)
                                : "tidak diketahui/gagal"));
                if (thirdPartyEnabled && !pageOriginal.isEmpty()
                        && directSize <= 0) {
                    String proxy = pageOriginal.replace(
                            "i.pximg.net", "i.pixiv.re");
                    Models.MediaOption option = new Models.MediaOption(
                            "Foto asli" + (pageCount > 1
                                    ? " " + (i + 1) : "")
                                    + " (via proxy pixiv.re)",
                            proxy, Models.Kind.IMAGE,
                            extOf(proxy, "jpg"), false,
                            "https://www.pixiv.net/");
                    option.thumbnailUrl = result.thumbnail;
                    if (seen.add(proxy)) result.options.add(option);
                }
            }
            if (result.options.isEmpty()) {
                throw new IllegalStateException(
                        "URL foto asli tidak ada di metadata Pixiv");
            }
            result.note = "Jalur langsung Pixiv (ajax resmi)"
                    + (thirdPartyEnabled
                            ? " + opsi proxy pixiv.re." : ".");
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Pixiv", url,
                    "Pixiv gagal: " + e.getMessage(), result.log);
        }
    }

    // ------------------------------------------------------------ TeraBox

    /**
     * TeraBox via sechno.com (pihak ketiga, POST JSON {url}).
     * Hanya dipanggil bila saklar pihak ketiga nyala.
     */
    public static Models.ScrapeResult terabox(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("TeraBox", url);
        try {
            JSONObject payload = new JSONObject();
            payload.put("url", url);
            Http.Response resp = new Http().postJson(
                    "https://sechno.com/api/terabox", payload.toString(),
                    Http.UA_DESKTOP,
                    "https://sechno.com/tools/terabox-downloader",
                    "https://sechno.com",
                    headers("Accept", "application/json"));
            result.addLog("Sechno TeraBox HTTP " + resp.status);
            JSONObject json = new JSONObject(resp.body);
            if (!json.optBoolean("success")) {
                throw new IllegalStateException(firstNonEmpty(
                        json.optString("error"), "sechno menolak link"));
            }
            result.title = firstNonEmpty(json.optString("title"),
                    "TeraBox");
            JSONArray files = json.optJSONArray("files");
            Set<String> seen = new HashSet<>();
            if (files != null) {
                result.addLog("Sechno: " + files.length()
                        + " file di share");
                for (int i = 0; i < files.length() && i < 60; i++) {
                    JSONObject f = files.optJSONObject(i);
                    if (f == null || f.optBoolean("isDir")) continue;
                    String filename = f.optString("filename");
                    String ext = extOf(filename, "bin");
                    long size = f.optLong("size", 0);
                    String sizeText = firstNonEmpty(
                            f.optString("sizeFormatted"),
                            size > 0 ? sizeLabel(size) : "");
                    if (result.thumbnail.isEmpty()) {
                        result.thumbnail = f.optString("thumbUrl");
                    }
                    int before = result.options.size();
                    add(result, seen, f.optString("downloadUrl"),
                            "File " + firstNonEmpty(filename, "TeraBox")
                                    + (sizeText.isEmpty()
                                            ? "" : " • " + sizeText)
                                    + " (via Sechno)",
                            kindForExt(ext, Models.Kind.FILE), ext, false,
                            "https://www.terabox.com/");
                    if (result.options.size() > before && size > 0) {
                        result.options.get(result.options.size() - 1)
                                .sizeBytes = size;
                    }
                    add(result, seen, f.optString("streamUrl"),
                            "Stream video HLS • "
                                    + firstNonEmpty(filename, "TeraBox")
                                    + " (via Sechno)",
                            Models.Kind.VIDEO, "ts", true,
                            "https://www.terabox.com/");
                }
            }
            if (result.options.isEmpty()) {
                throw new IllegalStateException(
                        "tidak ada file di share TeraBox itu");
            }
            result.note = "Hasil via server pihak ketiga (Sechno) — "
                    + "link dikirim ke server mereka."
                    + (files != null && files.length() > 60
                            ? " Menampilkan 60 file pertama dari "
                                    + files.length() + "." : "");
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("TeraBox", url,
                    "TeraBox gagal: " + e.getMessage(), result.log);
        }
    }

    // ------------------------------------------------------------ resolver file host

    private static String attrOf(String html, String pattern) {
        Matcher m = Pattern.compile(pattern,
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        return m.find() ? Scrapers.unescapeHtml(m.group(1)).trim() : "";
    }

    private static void addFile(Models.ScrapeResult result,
                                Set<String> seen, String url,
                                String filename, String label,
                                String referer, long size) {
        String ext = extOf(filename, extOf(url, "bin"));
        int before = result.options.size();
        add(result, seen, url, label, kindForExt(ext, Models.Kind.FILE),
                ext, false, referer);
        if (result.options.size() > before && size > 0) {
            result.options.get(result.options.size() - 1).sizeBytes = size;
        }
    }

    public static Models.ScrapeResult mediafire(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("MediaFire", url);
        try {
            Http.Response page = new Http().get(url);
            result.addLog("MediaFire halaman HTTP " + page.status);
            String direct = attrOf(page.body,
                    "id=[\"']downloadButton[\"'][^>]*href=[\"']([^\"']+)[\"']");
            if (direct.isEmpty()) {
                direct = attrOf(page.body,
                        "href=[\"'](https?://download\\d*\\.mediafire\\.com/[^\"']+)[\"']");
            }
            if (direct.isEmpty()) {
                direct = attrOf(page.body,
                        "aria-label=[\"']Download file[^\"']*[\"'][^>]*href=[\"']([^\"']+)[\"']");
            }
            if (!direct.startsWith("http")) {
                throw new IllegalStateException(
                        "tombol unduh MediaFire tidak ditemukan (file "
                                + "mungkin sudah dihapus)");
            }
            String filename = attrOf(page.body,
                    "class=[\"'][^\"']*filename[^\"']*[\"'][^>]*>([^<]+)<");
            if (filename.isEmpty()) {
                filename = Scrapers.ogTags(page.body).get("og:title");
            }
            filename = firstNonEmpty(filename, "MediaFire File");
            result.title = titleFromFilename(filename);
            result.note = "Resolver langsung MediaFire.";
            addFile(result, new HashSet<String>(), direct, filename,
                    "File " + filename + " (dari MediaFire)",
                    "https://www.mediafire.com/", -1);
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("MediaFire", url,
                    "MediaFire gagal: " + e.getMessage(), result.log);
        }
    }

    public static Models.ScrapeResult sfile(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("Sfile", url);
        try {
            Http http = new Http();
            Http.Response page = http.get(url);
            result.addLog("Sfile halaman HTTP " + page.status);
            Map<String, String> og = Scrapers.ogTags(page.body);
            String title = firstNonEmpty(og.get("og:title"), "Sfile")
                    .replaceAll("\\s*-\\s*Sfile\\.(co|mobi)$", "").trim();
            String gate = attrOf(page.body,
                    "data-dw-url=[\"']([^\"']+)[\"']");
            if (gate.isEmpty()) {
                throw new IllegalStateException(
                        "tautan gerbang unduh Sfile tidak ditemukan");
            }
            String gateUrl = gate.startsWith("http") ? gate
                    : new java.net.URL(new java.net.URL(url), gate).toString();
            Http.Response gatePage = http.get(gateUrl, Http.UA_DESKTOP, url);
            result.addLog("Sfile gerbang HTTP " + gatePage.status);
            String direct = attrOf(gatePage.body,
                    "(https?:\\\\?/\\\\?/download\\d*\\.sfile\\.(?:co|mobi)\\\\?/downloadfile\\\\?/[^\\s\"']+)")
                    .replace("\\", "");
            if (direct.isEmpty()) {
                direct = attrOf(gatePage.body,
                        "data-direct-download=[\"']([^\"']+)[\"']");
            }
            if (!direct.startsWith("http")) {
                throw new IllegalStateException(
                        "URL file akhir Sfile tidak ditemukan (sesi "
                                + "mungkin kedaluwarsa)");
            }
            result.title = titleFromFilename(title);
            result.note = "Resolver langsung Sfile.";
            addFile(result, new HashSet<String>(), direct, title,
                    "File " + title + " (dari Sfile)", gateUrl, -1);
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Sfile", url,
                    "Sfile gagal: " + e.getMessage(), result.log);
        }
    }

    public static Models.ScrapeResult pixeldrain(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result =
                new Models.ScrapeResult("Pixeldrain", url);
        try {
            Matcher idm = Pattern.compile(
                    "pixeldrain\\.com/(?:u|d|l|api/file|api/filesystem)/"
                            + "([A-Za-z0-9_-]+)").matcher(url);
            if (!idm.find()) {
                throw new IllegalStateException("ID Pixeldrain tidak valid");
            }
            String id = idm.group(1);
            Http http = new Http();
            Set<String> seen = new HashSet<>();
            if (url.contains("/l/") || url.contains("/list/")) {
                Http.Response resp = http.getApi(
                        "https://pixeldrain.com/api/list/" + id);
                result.addLog("Pixeldrain list HTTP " + resp.status);
                JSONObject json = new JSONObject(resp.body);
                if (!json.optBoolean("success")) {
                    throw new IllegalStateException("album Pixeldrain "
                            + "tidak ditemukan");
                }
                result.title = firstNonEmpty(json.optString("title"),
                        "Pixeldrain Album");
                JSONArray files = json.optJSONArray("files");
                if (files != null) {
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject f = files.optJSONObject(i);
                        if (f == null) continue;
                        String name = f.optString("name");
                        addFile(result, seen,
                                "https://pixeldrain.com/api/file/"
                                        + f.optString("id") + "?download",
                                name,
                                "File " + (i + 1) + " • " + name
                                        + " (dari Pixeldrain)",
                                "https://pixeldrain.com/",
                                f.optLong("size", -1));
                    }
                }
            } else if (url.contains("/d/") || url.contains("/filesystem/")) {
                Http.Response resp = http.getApi(
                        "https://pixeldrain.com/api/filesystem/" + id
                                + "?stat");
                result.addLog("Pixeldrain filesystem HTTP " + resp.status);
                JSONObject json = new JSONObject(resp.body);
                JSONArray path = json.optJSONArray("path");
                JSONObject file = path == null ? null
                        : path.optJSONObject(json.optInt("base_index", 0));
                if (file == null) {
                    throw new IllegalStateException(
                            "file Pixeldrain tidak ditemukan");
                }
                String name = file.optString("name");
                result.title = titleFromFilename(name);
                String direct = "https://pixeldrain.com/api/filesystem"
                        + firstNonEmpty(file.optString("path"), "/" + id)
                        + "?attach";
                addFile(result, seen, direct, name,
                        "File " + name + " (dari Pixeldrain)",
                        "https://pixeldrain.com/",
                        file.optLong("file_size", -1));
            } else {
                Http.Response resp = http.getApi(
                        "https://pixeldrain.com/api/file/" + id + "/info");
                result.addLog("Pixeldrain info HTTP " + resp.status);
                JSONObject json = new JSONObject(resp.body);
                if (!json.optBoolean("success")) {
                    throw new IllegalStateException(
                            "file Pixeldrain tidak ditemukan");
                }
                String name = json.optString("name");
                result.title = titleFromFilename(name);
                result.thumbnail = "https://pixeldrain.com/api/file/"
                        + id + "/thumbnail";
                addFile(result, seen,
                        "https://pixeldrain.com/api/file/" + id
                                + "?download",
                        name, "File " + name + " (dari Pixeldrain)",
                        "https://pixeldrain.com/",
                        json.optLong("size", -1));
            }
            if (result.options.isEmpty()) {
                throw new IllegalStateException("tidak ada file Pixeldrain");
            }
            result.note = "Resolver langsung Pixeldrain (API publik).";
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Pixeldrain", url,
                    "Pixeldrain gagal: " + e.getMessage(), result.log);
        }
    }

    public static Models.ScrapeResult catbox(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("Catbox", url);
        try {
            Set<String> seen = new HashSet<>();
            if (Pattern.compile("catbox\\.moe/c/[A-Za-z0-9]+")
                    .matcher(url).find()) {
                Http.Response page = new Http().get(url);
                result.addLog("Catbox album HTTP " + page.status);
                result.title = firstNonEmpty(
                        attrOf(page.body, "<title>([^<]+)</title>"),
                        "Catbox Collection");
                Matcher links = Pattern.compile(
                        "href=[\"'](https?://(?:files|litter)\\.catbox\\.moe/[^\"']+)[\"']",
                        Pattern.CASE_INSENSITIVE).matcher(page.body);
                int n = 0;
                while (links.find()) {
                    String href = Scrapers.unescapeHtml(links.group(1));
                    String name = href.substring(href.lastIndexOf('/') + 1);
                    n++;
                    addFile(result, seen, href, name,
                            "File " + n + " • " + name + " (dari Catbox)",
                            "https://catbox.moe/", -1);
                }
                if (result.options.isEmpty()) {
                    throw new IllegalStateException(
                            "tidak ada file di album Catbox");
                }
            } else {
                String name = url.split("\\?")[0];
                name = name.substring(name.lastIndexOf('/') + 1);
                result.title = titleFromFilename(name);
                long size = new Http().probeSize(url, "https://catbox.moe/");
                result.addLog("Catbox file langsung, ukuran terdeteksi "
                        + (size > 0 ? sizeLabel(size) : "tidak diketahui"));
                addFile(result, seen, url, name,
                        "File " + name + " (dari Catbox)",
                        "https://catbox.moe/", size);
            }
            result.note = "Resolver langsung Catbox.";
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Catbox", url,
                    "Catbox gagal: " + e.getMessage(), result.log);
        }
    }

    public static Models.ScrapeResult gdrive(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result =
                new Models.ScrapeResult("Google Drive", url);
        try {
            Matcher idm = Pattern.compile(
                    "(?:drive\\.google\\.com/(?:file/d/|open\\?id=|uc\\?id=)"
                            + "|docs\\.google\\.com/[a-z]+/d/)"
                            + "([A-Za-z0-9_-]+)").matcher(url);
            if (!idm.find()) {
                throw new IllegalStateException(
                        "ID file Google Drive tidak ditemukan di link");
            }
            String id = idm.group(1);
            String title = "Google Drive File";
            try {
                Http.Response page = new Http().get(
                        "https://drive.google.com/file/d/" + id + "/view");
                result.addLog("Google Drive halaman HTTP " + page.status);
                title = firstNonEmpty(
                        Scrapers.ogTags(page.body).get("og:title"), title);
            } catch (Exception e) {
                result.addLog("Google Drive metadata gagal: "
                        + e.getMessage());
            }
            result.title = titleFromFilename(title);
            Set<String> seen = new HashSet<>();
            addFile(result, seen,
                    "https://drive.usercontent.google.com/download?id="
                            + id + "&export=download&authuser=0&confirm=t",
                    title, "File " + title + " (dari Google Drive)",
                    "https://drive.google.com/", -1);
            // File native Docs/Sheets/Slides tidak bisa diunduh lewat
            // URL binary di atas (404 pada contoh riset); sediakan
            // export resmi sebagai opsi cadangan antrean.
            String[][] exports = {
                    {"spreadsheets", "xlsx", "Excel (XLSX)"},
                    {"document", "docx", "Word (DOCX)"},
                    {"presentation", "pptx", "PowerPoint (PPTX)"},
                    {"spreadsheets", "pdf", "PDF dari Sheets"},
                    {"document", "pdf", "PDF dari Docs"},
                    {"presentation", "pdf", "PDF dari Slides"},
            };
            for (String[] export : exports) {
                int before = result.options.size();
                String filename = result.title + "." + export[1];
                addFile(result, seen,
                        "https://docs.google.com/" + export[0] + "/d/"
                                + id + "/export?format=" + export[1],
                        filename,
                        "Export " + export[2] + " (file native Google)",
                        "https://drive.google.com/", -1);
                if (result.options.size() > before) {
                    result.options.get(result.options.size() - 1)
                            .queueSkip = true;
                }
            }
            result.note = "Resolver langsung Google Drive (file harus "
                    + "dibagikan publik; file besar bisa kena halaman "
                    + "konfirmasi pemindaian virus dari Google).";
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Google Drive", url,
                    "Google Drive gagal: " + e.getMessage(), result.log);
        }
    }


    // ------------------------------------------------------------ Threads

    /**
     * Threads via Threadster (pihak ketiga): GET beranda untuk cookie
     * sesi, POST form url ke /download, anchor unduhan ber-token JWT
     * (payload-nya berisi URL CDN asli untuk menentukan jenis media).
     * Terbukti VM 18 Des 2026. Hanya bila saklar pihak ketiga nyala.
     */
    public static Models.ScrapeResult threads(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("Threads", url);
        try {
            String clean = url.split("\\?")[0]
                    .replace("threads.com", "threads.net");
            Matcher userM = Pattern.compile(
                    "threads\\.(?:net|com)/@([A-Za-z0-9_.-]+)").matcher(url);
            if (userM.find()) {
                result.username = userM.group(1);
                result.author = "@" + result.username;
            }
            Http http = new Http();
            Http.Response home = http.get("https://threadster.app/",
                    Http.UA_DESKTOP, null);
            result.addLog("Threadster beranda HTTP " + home.status);
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("url", clean);
            Http.Response resp = null;
            Exception lastError = null;
            for (int attempt = 0; attempt < 2 && resp == null; attempt++) {
                try {
                    resp = http.postForm("https://threadster.app/download",
                            form(fields), Http.UA_DESKTOP,
                            "https://threadster.app/",
                            "https://threadster.app",
                            headers("Accept", "text/html,*/*"));
                } catch (Exception e) {
                    lastError = e;
                    result.addLog("Threadster percobaan " + (attempt + 1)
                            + " putus: " + e.getMessage());
                }
            }
            if (resp == null) throw lastError;
            result.addLog("Threadster download HTTP " + resp.status
                    + " (" + resp.body.length() + " char)");
            String caption = attrOf(resp.body,
                    "download__item__caption__text[^>]*>(.*?)</")
                    .replaceAll("<[^>]+>", " ")
                    .replaceAll("\\s+", " ").trim();
            if (caption.toLowerCase(Locale.US).contains("download")
                    || caption.toLowerCase(Locale.US)
                            .contains("valid threads")) {
                caption = "";
            }
            result.title = firstNonEmpty(caption,
                    result.username.isEmpty() ? "Threads"
                            : "@" + result.username + " - Threads");
            Set<String> seen = new HashSet<>();
            Matcher links = Pattern.compile(
                    "href=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
                    .matcher(resp.body);
            int videoNo = 0, imageNo = 0;
            while (links.find()) {
                String href = Scrapers.unescapeHtml(links.group(1));
                if (!href.contains("token=")
                        && !href.contains("acxcdn.com")) continue;
                String finalUrl = href.startsWith("http") ? href
                        : "https://threadster.app" + href;
                String payloadUrl = jwtPayloadUrl(finalUrl);
                String probe = (payloadUrl + " " + href)
                        .toLowerCase(Locale.US);
                boolean image = href.contains("/image")
                        || probe.matches(".*\\.(jpg|jpeg|png|webp).*");
                if (image && result.thumbnail.isEmpty()
                        && !payloadUrl.isEmpty()) {
                    result.thumbnail = payloadUrl;
                }
                if (image) {
                    imageNo++;
                    Models.MediaOption option = new Models.MediaOption(
                            "Foto " + imageNo + " (via Threadster)",
                            finalUrl, Models.Kind.IMAGE, "jpg", false,
                            "https://threadster.app/");
                    if (!payloadUrl.isEmpty()) {
                        option.thumbnailUrl = payloadUrl;
                    }
                    if (seen.add(finalUrl)) result.options.add(option);
                } else {
                    videoNo++;
                    add(result, seen, finalUrl,
                            "Video MP4" + (videoNo > 1
                                    ? " " + videoNo : "")
                                    + " (via Threadster)",
                            Models.Kind.VIDEO, "mp4", false,
                            "https://threadster.app/");
                }
            }
            if (result.options.isEmpty()) {
                throw new IllegalStateException(
                        "Threadster tidak memberi tautan media (post "
                                + "mungkin privat/teks saja/sudah dihapus)");
            }
            result.note = "Hasil via server pihak ketiga (Threadster) — "
                    + "link dikirim ke server mereka. Segera unduh, "
                    + "token tautannya kedaluwarsa.";
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Threads", url,
                    "Threads gagal: " + e.getMessage(), result.log);
        }
    }

    /** URL CDN asli dari payload JWT tautan Threadster, bila ada. */
    private static String jwtPayloadUrl(String downloadUrl) {
        try {
            Matcher m = Pattern.compile("[?&]token=([^&]+)")
                    .matcher(downloadUrl);
            if (!m.find()) return "";
            String[] parts = m.group(1).split("\\.");
            if (parts.length < 2) return "";
            byte[] decoded = java.util.Base64.getUrlDecoder()
                    .decode(parts[1]);
            JSONObject payload = new JSONObject(
                    new String(decoded, "UTF-8"));
            return payload.optString("url");
        } catch (Exception e) {
            return "";
        }
    }

    // ------------------------------------------------------------ Spotify

    /**
     * Spotify via Spotisaver (pihak ketiga): halaman publiknya
     * menerbitkan konfigurasi tanda tangan sesi; metadata diambil
     * dari get_playlist bertanda tangan, dan unduhan tiap track
     * adalah POST JSON bertanda tangan (bukan URL) — body/header
     * disiapkan di opsi dan dikirim DownloadManager saat unduhan
     * dimulai. Terbukti VM 18 Des 2026 untuk track contoh.
     * Metode Spotify lain dari scrapr (spotidown/spotmate/
     * soundloaders) memakai bypass reCAPTCHA/Turnstile, tidak dipakai.
     */
    public static Models.ScrapeResult spotify(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("Spotify", url);
        try {
            Matcher m = Pattern.compile(
                    "spotify\\.com/(track|album|playlist|artist|show|episode)"
                            + "/([A-Za-z0-9]+)").matcher(url);
            if (!m.find()) {
                throw new IllegalStateException(
                        "link Spotify harus berisi track/album/playlist");
            }
            String type = m.group(1);
            String id = m.group(2);
            String base = "https://spotisaver.net";
            Http http = new Http();
            Http.Response page = http.get(base + "/en1", Http.UA_DESKTOP,
                    null);
            result.addLog("Spotisaver halaman HTTP " + page.status);
            String cfg = attrOf(page.body,
                    "playlistRequestSignature\\s*=\\s*(\\{.*?\\});");
            if (cfg.isEmpty()) {
                throw new IllegalStateException(
                        "konfigurasi tanda tangan Spotisaver tidak ditemukan");
            }
            String endpoint = cfgField(cfg, "endpoint");
            String requestToken = cfgField(cfg, "requestToken");
            Map<String, String> wire = new LinkedHashMap<>();
            for (String key : new String[]{"token_param", "action_param",
                    "ctx_param", "sig_header", "exp_header"}) {
                wire.put(key, cfgField(cfg, key));
            }
            String actionPlaylist = cfgField(cfg, "get_playlist");
            String actionDownload = cfgField(cfg, "download_track");
            String userIp = attrOf(page.body,
                    "user_ip\\s*=\\s*[\"']([^\"']*)[\"']");
            if (endpoint.isEmpty() || requestToken.isEmpty()
                    || actionPlaylist.isEmpty()) {
                throw new IllegalStateException(
                        "konfigurasi Spotisaver tidak lengkap");
            }
            JSONObject ctx = new JSONObject();
            ctx.put("id", id);
            ctx.put("type", type);
            ctx.put("lang", "en");
            JSONObject sig = spotisaverSign(http, base, endpoint,
                    requestToken, wire, actionPlaylist, ctx, result);
            Map<String, String> sigHeaders = headers(
                    "Accept", "application/json",
                    wire.get("sig_header"), sig.optString("token"),
                    wire.get("exp_header"), sig.optString("exp"));
            Http.Response playlist = http.getApi(
                    base + "/api/get_playlist.php?id=" + id + "&type="
                            + type + "&lang=en",
                    Http.UA_DESKTOP, base + "/en1", sigHeaders);
            result.addLog("Spotisaver get_playlist HTTP " + playlist.status);
            JSONObject data = new JSONObject(playlist.body);
            JSONArray tracks = data.optJSONArray("tracks");
            if (tracks == null || tracks.length() == 0) {
                throw new IllegalStateException(firstNonEmpty(
                        data.optString("error"),
                        "tidak ada track dari Spotisaver"));
            }
            JSONObject info = data.optJSONObject("playlist_info");
            JSONObject first = tracks.optJSONObject(0);
            String artist = spotifyArtists(first);
            result.author = firstNonEmpty(artist,
                    info == null ? "" : info.optString("owner"));
            result.username = result.author;
            result.title = tracks.length() > 1
                    ? firstNonEmpty(info == null ? ""
                                    : info.optString("name"),
                            first.optString("name"))
                    : first.optString("name");
            JSONObject image = first.optJSONObject("image");
            if (image != null) result.thumbnail = image.optString("url");
            if (tracks.length() == 1) {
                result.durationSec = Math.round(
                        first.optLong("duration_ms", 0) / 1000.0);
            }
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < tracks.length(); i++) {
                JSONObject track = tracks.optJSONObject(i);
                if (track == null) continue;
                String trackArtist = spotifyArtists(track);
                String label = "Audio MP3 (via Spotisaver)"
                        + (tracks.length() > 1
                                ? " • " + (i + 1) + ". "
                                        + firstNonEmpty(trackArtist + " - ",
                                                "")
                                        + track.optString("name")
                                : "");
                Models.MediaOption option = new Models.MediaOption(
                        label, base + "/api/download_track.php",
                        Models.Kind.AUDIO, "mp3", false, base + "/en1",
                        Http.UA_DESKTOP, http.cookieHeader());
                // Tanda tangan unduhan disiapkan sekarang; kedaluwarsa
                // mengikuti sesi Spotisaver, jadi segera unduh.
                JSONObject dlCtx = new JSONObject();
                dlCtx.put("lang", "en");
                dlCtx.put("id", track.optString("id").trim());
                dlCtx.put("name", track.optString("name").trim());
                dlCtx.put("duration_ms",
                        String.valueOf(track.optLong("duration_ms", 0)));
                JSONObject dlSig = spotisaverSign(http, base, endpoint,
                        requestToken, wire, actionDownload, dlCtx, result);
                JSONObject body = new JSONObject();
                body.put("track", track);
                body.put("download_dir", "downloads");
                body.put("filename_tag", "SPOTISAVER");
                body.put("user_ip", userIp);
                body.put("is_premium", false);
                body.put("lang", "en");
                option.postBody = body.toString();
                option.postContentType = "application/json";
                option.postHeaders.put(wire.get("sig_header"),
                        dlSig.optString("token"));
                option.postHeaders.put(wire.get("exp_header"),
                        dlSig.optString("exp"));
                JSONObject trackImage = track.optJSONObject("image");
                if (trackImage != null) {
                    option.thumbnailUrl = trackImage.optString("url");
                }
                if (seen.add(track.optString("id") + "#" + i)) {
                    result.options.add(option);
                }
            }
            if (!result.thumbnail.isEmpty()) {
                Models.MediaOption cover = new Models.MediaOption(
                        "Thumbnail cover (dari Spotify)", result.thumbnail,
                        Models.Kind.IMAGE, extOf(result.thumbnail, "jpg"),
                        false, "https://open.spotify.com/");
                cover.thumbnailUrl = result.thumbnail;
                result.options.add(cover);
            }
            result.note = "Hasil via server pihak ketiga (Spotisaver) — "
                    + "link dikirim ke server mereka. Segera unduh, "
                    + "tanda tangan sesinya kedaluwarsa. Kualitas MP3 "
                    + "mengikuti server mereka.";
            result.addLog("Spotisaver: " + tracks.length()
                    + " track siap diunduh via POST bertanda tangan");
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Spotify", url,
                    "Spotify gagal: " + e.getMessage(), result.log);
        }
    }

    private static String cfgField(String cfg, String name) {
        Matcher m = Pattern.compile(
                "[\"']?" + Pattern.quote(name)
                        + "[\"']?\\s*:\\s*[\"']([^\"']*)[\"']")
                .matcher(cfg);
        return m.find() ? m.group(1) : "";
    }

    private static JSONObject spotisaverSign(
            Http http, String base, String endpoint, String requestToken,
            Map<String, String> wire, String action, JSONObject ctx,
            Models.ScrapeResult result) throws Exception {
        String b64 = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(ctx.toString().getBytes("UTF-8"));
        Map<String, String> params = new LinkedHashMap<>();
        params.put(wire.get("token_param"), requestToken);
        params.put(wire.get("action_param"), action);
        params.put(wire.get("ctx_param"), b64);
        String signUrl = base + endpoint + "?" + form(params);
        Exception lastError = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                Http.Response resp = http.getApi(signUrl, Http.UA_DESKTOP,
                        base + "/en1",
                        headers("Accept", "application/json"));
                JSONObject json = new JSONObject(resp.body);
                if (json.optBoolean("success")
                        && !json.optString("token").isEmpty()) {
                    return json;
                }
                throw new IllegalStateException(
                        "tanda tangan Spotisaver ditolak (HTTP "
                                + resp.status + ")");
            } catch (java.io.IOException e) {
                lastError = e;
                result.addLog("Spotisaver tanda tangan percobaan "
                        + (attempt + 1) + " putus: " + e.getMessage());
            }
        }
        throw lastError;
    }

    private static String spotifyArtists(JSONObject track) {
        if (track == null) return "";
        JSONArray artists = track.optJSONArray("artists");
        if (artists == null) return track.optString("artist");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < artists.length(); i++) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(artists.optString(i));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ Bandcamp 320

    /**
     * Bandcamp via BandcampDownloader (pihak ketiga, MP3 320kbps):
     * form publik situsnya (field hidden namanya berotasi, diparse
     * generik) -> /action -> form per track -> /action/track.
     * Flow revisi terbukti VM 18 Des 2026 (flow upstream scrapr
     * /get/token sudah 404). Hanya bila saklar pihak ketiga nyala;
     * jalur langsung 128kbps tetap cadangan.
     */
    public static Models.ScrapeResult bandcampDownloader(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result =
                new Models.ScrapeResult("Bandcamp", url);
        try {
            String base = "https://bandcampdownloader.app";
            Http http = new Http();
            Http.Response home = http.get(base + "/", Http.UA_DESKTOP, null);
            result.addLog("BandcampDownloader beranda HTTP " + home.status);
            Map<String, String> fields = hiddenInputs(home.body,
                    "submitbcurl");
            fields.put("url", url.split("\\?")[0]);
            Http.Response action = http.postMultipart(base + "/action",
                    fields, Http.UA_DESKTOP, base + "/", base,
                    headers("Accept", "application/json",
                            "X-Requested-With", "XMLHttpRequest"));
            result.addLog("BandcampDownloader action HTTP " + action.status);
            JSONObject actionJson = new JSONObject(action.body);
            String html = firstNonEmpty(actionJson.optString("html"),
                    actionJson.optString("data"));
            if (html.isEmpty()) {
                throw new IllegalStateException(firstNonEmpty(
                        actionJson.optString("message"),
                        "BandcampDownloader tidak memberi daftar track"));
            }
            List<Map<String, String>> forms = formsWithInputs(html,
                    "submitapurl");
            if (forms.isEmpty()) {
                throw new IllegalStateException(
                        "form track BandcampDownloader tidak ditemukan");
            }
            Set<String> seen = new HashSet<>();
            int resolved = 0;
            for (int i = 0; i < forms.size(); i++) {
                Map<String, String> trackFields = forms.get(i);
                JSONObject meta = decodeBase64Json(
                        trackFields.get("data"));
                String name = meta == null ? ""
                        : meta.optString("name");
                String artist = meta == null ? ""
                        : meta.optString("artist");
                if (i == 0) {
                    result.title = firstNonEmpty(
                            meta == null ? "" : meta.optString("album"),
                            name);
                    result.author = artist;
                    result.username = artist;
                    result.thumbnail = meta == null ? ""
                            : meta.optString("cover");
                }
                Map<String, String> resolveFields =
                        new LinkedHashMap<>(trackFields);
                resolveFields.put("type", "320");
                Http.Response trackResp = http.postMultipart(
                        base + "/action/track", resolveFields,
                        Http.UA_DESKTOP, base + "/", base,
                        headers("Accept", "application/json",
                                "X-Requested-With", "XMLHttpRequest"));
                JSONObject trackJson = new JSONObject(trackResp.body);
                String trackHtml = firstNonEmpty(
                        trackJson.optString("data"),
                        trackJson.optString("html"));
                Matcher links = Pattern.compile(
                        "<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>",
                        Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                        .matcher(trackHtml);
                while (links.find()) {
                    String href = Scrapers.unescapeHtml(links.group(1));
                    String text = links.group(2)
                            .replaceAll("<[^>]+>", " ")
                            .replaceAll("\\s+", " ").trim();
                    if (!href.contains("/dl")) continue;
                    boolean cover = text.toLowerCase(Locale.US)
                            .contains("cover");
                    if (cover) {
                        if (i == 0) {
                            add(result, seen, href,
                                    "Thumbnail cover (via "
                                            + "BandcampDownloader)",
                                    Models.Kind.IMAGE, "jpg", false,
                                    base + "/");
                        }
                        continue;
                    }
                    String label = "Audio MP3 320kbps (via "
                            + "BandcampDownloader)"
                            + (forms.size() > 1
                                    ? " • " + (i + 1) + ". "
                                            + firstNonEmpty(name,
                                                    result.title)
                                    : "");
                    int before = result.options.size();
                    add(result, seen, href, label, Models.Kind.AUDIO,
                            "mp3", false, base + "/");
                    if (result.options.size() > before) resolved++;
                }
                result.addLog("BandcampDownloader track " + (i + 1)
                        + " HTTP " + trackResp.status);
            }
            if (resolved == 0) {
                throw new IllegalStateException(
                        "tidak ada tautan MP3 320 dari BandcampDownloader");
            }
            result.note = "Hasil via server pihak ketiga "
                    + "(BandcampDownloader, MP3 320kbps) — link dikirim "
                    + "ke server mereka.";
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Bandcamp", url,
                    "BandcampDownloader gagal: " + e.getMessage(),
                    result.log);
        }
    }


    // ------------------------------------------------------------ Douyin / RedNote

    private static final String UA_IPHONE =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 16_5 like Mac OS X) "
                    + "AppleWebKit/605.1.15 (KHTML, like Gecko) "
                    + "Version/16.5 Mobile/15E148 Safari/604.1";

    /** Ambil objek JSON seimbang setelah marker, menghormati string. */
    private static JSONObject jsonAfterMarker(String html, String marker) {
        int at = html.indexOf(marker);
        if (at < 0) return null;
        int start = html.indexOf('{', at + marker.length());
        if (start < 0) return null;
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < html.length(); i++) {
            char c = html.charAt(i);
            if (escaped) { escaped = false; continue; }
            if (c == '\\') { escaped = true; continue; }
            if (inString) {
                if (c == '"') inString = false;
                continue;
            }
            if (c == '"') inString = true;
            else if (c == '{') depth++;
            else if (c == '}') {
                depth--;
                if (depth == 0) {
                    String raw = html.substring(start, i + 1)
                            .replace(":undefined", ":null");
                    try { return new JSONObject(raw); }
                    catch (Exception ignored) { return null; }
                }
            }
        }
        return null;
    }

    private static JSONObject findDouyinItem(Object node) {
        if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            JSONArray items = obj.optJSONArray("item_list");
            if (items != null && items.length() > 0
                    && items.optJSONObject(0) != null) {
                return items.optJSONObject(0);
            }
            JSONArray names = obj.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    JSONObject found = findDouyinItem(
                            obj.opt(names.optString(i)));
                    if (found != null) return found;
                }
            }
        } else if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject found = findDouyinItem(arr.opt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static JSONObject findRedNote(Object node) {
        if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            if ((obj.has("imageList") || obj.has("video"))
                    && (obj.has("title") || obj.has("desc"))) {
                return obj;
            }
            JSONArray names = obj.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    JSONObject found = findRedNote(
                            obj.opt(names.optString(i)));
                    if (found != null) return found;
                }
            }
        } else if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject found = findRedNote(arr.opt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static String firstUrlList(JSONObject holder, String key) {
        if (holder == null) return "";
        JSONObject box = holder.optJSONObject(key);
        if (box == null) return "";
        JSONArray list = box.optJSONArray("url_list");
        if (list == null || list.length() == 0) return "";
        return list.optString(0).replaceFirst("^http:", "https:");
    }

    private static String absoluteHttps(String url) {
        if (url == null) return "";
        String clean = Scrapers.unescapeHtml(url.trim());
        if (clean.startsWith("//")) clean = "https:" + clean;
        if (clean.startsWith("http://")) {
            clean = "https://" + clean.substring(7);
        }
        return clean;
    }

    /**
     * Douyin langsung: link pendek/kanonis dibuka dengan UA mobile,
     * data SSR window._ROUTER_DATA dibaca. Jalur WAF solver upstream
     * sengaja tidak dipasang; bila halaman kena challenge, gagal jujur.
     */
    public static Models.ScrapeResult douyin(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("Douyin", url);
        try {
            Http.Response page = new Http().get(url, UA_IPHONE,
                    "https://www.douyin.com/");
            result.addLog("Douyin halaman HTTP " + page.status
                    + " (" + page.body.length() + " char)");
            if (page.body.contains("_wafchallengeid")) {
                throw new IllegalStateException(
                        "Douyin memberi WAF challenge; jalur bypass "
                                + "tidak dipasang");
            }
            JSONObject state = jsonAfterMarker(page.body,
                    "window._ROUTER_DATA =");
            if (state == null) {
                state = jsonAfterMarker(page.body,
                        "window._SSR_DATA =");
            }
            JSONObject item = findDouyinItem(state);
            if (item == null) {
                throw new IllegalStateException(
                        "data video Douyin tidak ditemukan (link mungkin "
                                + "privat/kedaluwarsa)");
            }
            JSONObject author = item.optJSONObject("author");
            if (author != null) {
                result.author = author.optString("nickname");
                result.username = firstNonEmpty(
                        author.optString("unique_id"),
                        author.optString("short_id"));
            }
            result.title = firstNonEmpty(item.optString("desc"),
                    result.author.isEmpty() ? "Douyin"
                            : result.author + " - Douyin");
            JSONObject video = item.optJSONObject("video");
            if (video != null) {
                result.thumbnail = firstUrlList(video, "cover");
                long duration = video.optLong("duration", -1);
                if (duration > 1000) duration = duration / 1000;
                if (duration > 0) result.durationSec = duration;
            }
            Set<String> seen = new HashSet<>();
            JSONArray images = item.optJSONArray("images");
            if (images != null && images.length() > 0) {
                for (int i = 0; i < images.length(); i++) {
                    JSONObject image = images.optJSONObject(i);
                    if (image == null) continue;
                    String imageUrl = firstUrlList(image, "url_list");
                    if (imageUrl.isEmpty()) {
                        JSONArray list = image.optJSONArray("url_list");
                        if (list != null && list.length() > 0) {
                            imageUrl = absoluteHttps(list.optString(0));
                        }
                    }
                    if (imageUrl.isEmpty()) {
                        JSONArray list = image.optJSONArray(
                                "download_url_list");
                        if (list != null && list.length() > 0) {
                            imageUrl = absoluteHttps(list.optString(0));
                        }
                    }
                    add(result, seen, imageUrl, "Foto " + (i + 1),
                            Models.Kind.IMAGE,
                            extOf(imageUrl, "jpg"), false,
                            "https://www.douyin.com/");
                }
            }
            if (result.options.isEmpty() && video != null) {
                String play = firstUrlList(video, "play_addr");
                if (play.isEmpty()) {
                    play = firstUrlList(video, "download_addr");
                }
                String noWatermark = play.replace("playwm", "play");
                Matcher videoId = Pattern.compile(
                        "[?&]video_id=([^&]+)").matcher(play);
                if (videoId.find()) {
                    noWatermark = "https://aweme.snssdk.com/aweme/v1/play/"
                            + "?video_id=" + videoId.group(1);
                }
                int width = video.optInt("width", 0);
                int height = video.optInt("height", 0);
                String quality = width > 0 && height > 0
                        ? " " + width + "x" + height : "";
                add(result, seen, noWatermark,
                        "Video MP4" + quality + " (jalur play Douyin)",
                        Models.Kind.VIDEO, "mp4", false,
                        "https://www.douyin.com/");
                if (!play.equals(noWatermark)) {
                    Models.MediaOption standard = new Models.MediaOption(
                            "Video MP4" + quality + " (standar Douyin)",
                            play, Models.Kind.VIDEO, "mp4", false,
                            "https://www.douyin.com/");
                    standard.queueSkip = true;
                    if (seen.add(play)) result.options.add(standard);
                }
            }
            JSONObject music = item.optJSONObject("music");
            if (music != null) {
                String musicUrl = firstUrlList(music, "play_url");
                if (musicUrl.isEmpty()) {
                    JSONObject playUrl = music.optJSONObject("play_url");
                    if (playUrl != null) {
                        musicUrl = absoluteHttps(playUrl.optString("uri"));
                    }
                }
                add(result, seen, musicUrl, "Audio asli (Douyin)",
                        Models.Kind.AUDIO, extOf(musicUrl, "mp3"), false,
                        "https://www.douyin.com/");
            }
            if (result.options.isEmpty()) {
                throw new IllegalStateException(
                        "tidak ada media Douyin yang bisa diunduh");
            }
            result.note = "Jalur langsung Douyin (SSR publik), tanpa "
                    + "server pihak ketiga.";
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("Douyin", url,
                    "Douyin gagal: " + e.getMessage(), result.log);
        }
    }

    /**
     * RedNote/Xiaohongshu langsung: state awal halaman berisi note,
     * daftar foto, dan og:video. Tanpa login/pihak ketiga.
     */
    public static Models.ScrapeResult rednote(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("RedNote", url);
        try {
            List<String> targets = new ArrayList<>();
            targets.add(url);
            Matcher idMatcher = Pattern.compile(
                    "/([a-f0-9]{24})(?:[/?#]|$)",
                    Pattern.CASE_INSENSITIVE).matcher(url);
            if (idMatcher.find()) {
                String id = idMatcher.group(1);
                targets.add("https://www.rednote.com/discovery/item/" + id);
                targets.add("https://www.xiaohongshu.com/discovery/item/"
                        + id);
                targets.add("https://www.rednote.com/explore/" + id);
            }
            Exception lastError = null;
            for (String target : targets) {
                try {
                    Http.Response page = new Http().get(target, UA_IPHONE,
                            "https://www.rednote.com/");
                    result.addLog("RedNote halaman HTTP " + page.status
                            + " (" + page.body.length() + " char)");
                    JSONObject state = jsonAfterMarker(page.body,
                            "window.__INITIAL_STATE__ =");
                    JSONObject note = findRedNote(state);
                    Map<String, String> og = Scrapers.ogTags(page.body);
                    String ogTitle = firstNonEmpty(og.get("og:title"));
                    String ogImage = absoluteHttps(og.get("og:image"));
                    String ogVideo = absoluteHttps(firstNonEmpty(
                            og.get("og:video"), og.get("og:video:url")));
                    if (note != null) {
                        result.title = firstNonEmpty(
                                note.optString("title"),
                                note.optString("desc"), ogTitle, "RedNote");
                        JSONObject user = note.optJSONObject("user");
                        if (user != null) {
                            result.author = firstNonEmpty(
                                    user.optString("nickName"),
                                    user.optString("nickname"));
                            result.username = result.author;
                        }
                        JSONObject video = note.optJSONObject("video");
                        if (video != null) {
                            JSONObject capa = video.optJSONObject("capa");
                            if (capa != null) {
                                result.durationSec = capa.optLong(
                                        "duration", -1);
                            }
                        }
                    } else {
                        result.title = firstNonEmpty(ogTitle, "RedNote");
                    }
                    if (result.title.contains("你的生活兴趣社区")
                            || result.title.contains("页面不见了")) {
                        throw new IllegalStateException(
                                "halaman RedNote tidak ditemukan");
                    }
                    result.thumbnail = ogImage;
                    Set<String> seen = new HashSet<>();
                    add(result, seen, ogVideo, "Video MP4 (RedNote)",
                            Models.Kind.VIDEO, "mp4", false,
                            "https://www.rednote.com/");
                    if (note != null) {
                        JSONArray images = note.optJSONArray("imageList");
                        if (images != null) {
                            for (int i = 0; i < images.length(); i++) {
                                JSONObject image = images.optJSONObject(i);
                                if (image == null) continue;
                                String imageUrl = absoluteHttps(firstNonEmpty(
                                        image.optString("urlOriginal"),
                                        image.optString("urlDefault"),
                                        image.optString("url")));
                                if (result.thumbnail.isEmpty()) {
                                    result.thumbnail = imageUrl;
                                }
                                add(result, seen, imageUrl,
                                        "Foto " + (i + 1) + " (RedNote)",
                                        Models.Kind.IMAGE,
                                        extOf(imageUrl, "jpg"), false,
                                        "https://www.rednote.com/");
                            }
                        }
                    }
                    if (result.options.isEmpty() && !ogImage.isEmpty()) {
                        add(result, seen, ogImage, "Foto (RedNote)",
                                Models.Kind.IMAGE, extOf(ogImage, "jpg"),
                                false, "https://www.rednote.com/");
                    }
                    if (!result.options.isEmpty()) {
                        result.note = "Jalur langsung RedNote, tanpa "
                                + "server pihak ketiga.";
                        return result;
                    }
                    throw new IllegalStateException(
                            "media RedNote tidak ditemukan di halaman");
                } catch (Exception e) {
                    lastError = e;
                    result.addLog("RedNote target gagal: "
                            + e.getMessage());
                }
            }
            throw lastError == null
                    ? new IllegalStateException("RedNote gagal")
                    : lastError;
        } catch (Exception e) {
            throw new Models.ScrapeException("RedNote", url,
                    "RedNote gagal: " + e.getMessage(), result.log);
        }
    }

    // ------------------------------------------------------------ ekor rantai pihak ketiga

    private static String stripTags(String html) {
        return Scrapers.unescapeHtml(html == null ? "" : html)
                .replaceAll("<[^>]+>", " ")
                .replaceAll("\\s+", " ").trim();
    }

    /** TikTok via SSSTik, ekor rantai setelah Cobalt. */
    public static Models.ScrapeResult tiktokSsstik(
            String url, Models.ScrapeResult result) throws Exception {
        Http http = new Http();
        Http.Response home = http.get("https://ssstik.io/",
                Http.UA_DESKTOP, "https://ssstik.io/id");
        result.addLog("SSSTik beranda HTTP " + home.status);
        Matcher token = Pattern.compile("s_tt\\s*=\\s*'([^']+)'")
                .matcher(home.body);
        if (!token.find()) {
            throw new IllegalStateException("token sesi SSSTik tidak ada");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("id", url);
        fields.put("locale", "id");
        fields.put("tt", token.group(1));
        Http.Response resp = http.postForm("https://ssstik.io/abc?url=dl",
                form(fields), Http.UA_DESKTOP, "https://ssstik.io/id",
                "https://ssstik.io", headers(
                        "HX-Request", "true",
                        "HX-Trigger", "submit",
                        "HX-Target", "target",
                        "Accept", "text/html,*/*"));
        result.addLog("SSSTik hasil HTTP " + resp.status
                + " (" + resp.body.length() + " char)");
        String title = stripTags(attrOf(resp.body,
                "<p[^>]+class=[\"'][^\"']*maintext[^\"']*[\"'][^>]*>(.*?)</p>"));
        String author = stripTags(attrOf(resp.body,
                "<h2[^>]*>(.*?)</h2>"));
        if (!title.isEmpty()) result.title = title;
        if (!author.isEmpty()) {
            result.author = author;
            result.username = author.replaceFirst("^@", "");
        }
        String avatar = attrOf(resp.body,
                "<img[^>]+class=[\"'][^\"']*result_author[^\"']*[\"']"
                        + "[^>]+src=[\"']([^\"']+)[\"']");
        if (!avatar.isEmpty()) result.thumbnail = absoluteHttps(avatar);
        Set<String> seen = new HashSet<>();
        Matcher anchors = Pattern.compile(
                "<a\\b([^>]*)>(.*?)</a>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                .matcher(resp.body);
        int photoNo = 0;
        while (anchors.find()) {
            String attrs = anchors.group(1);
            String href = absoluteHttps(attrOf(attrs,
                    "href=[\"']([^\"']+)[\"']"));
            if (!href.startsWith("http") || href.contains("snaptik")) {
                continue;
            }
            String cls = attrOf(attrs, "class=[\"']([^\"']*)[\"']")
                    .toLowerCase(Locale.US);
            String text = stripTags(anchors.group(2))
                    .toLowerCase(Locale.US);
            if (cls.contains("without_watermark")
                    || text.contains("tanpa tanda air")
                    || text.contains("without watermark")) {
                add(result, seen, href,
                        "Video MP4 (via SSSTik, klaim tanpa tanda air)",
                        Models.Kind.VIDEO, "mp4", false,
                        "https://ssstik.io/");
            } else if (cls.contains("music") || text.contains("mp3")) {
                add(result, seen, href, "Audio MP3 (via SSSTik)",
                        Models.Kind.AUDIO, "mp3", false,
                        "https://ssstik.io/");
            } else if (cls.contains("slide")
                    || cls.contains("download_slide")) {
                photoNo++;
                add(result, seen, href,
                        "Foto " + photoNo + " (via SSSTik)",
                        Models.Kind.IMAGE, extOf(href, "jpg"), false,
                        "https://ssstik.io/");
            }
        }
        if (result.options.isEmpty()) {
            throw new IllegalStateException(
                    "SSSTik tidak memberi tautan media");
        }
        result.note = "Hasil via server pihak ketiga (SSSTik) — link "
                + "dikirim ke server mereka.";
        return result;
    }

    /** X via Tweeload, ekor rantai setelah Cobalt. */
    public static Models.ScrapeResult xTweeload(
            String url, Models.ScrapeResult result) throws Exception {
        String clean = url.replaceAll(
                "https://(?:fixupx|fxtwitter|vxtwitter|nitter|twitter)\\.com",
                "https://x.com");
        Matcher userMatcher = Pattern.compile(
                "x\\.com/([A-Za-z0-9_]+)/status/").matcher(clean);
        if (userMatcher.find()) {
            result.username = userMatcher.group(1);
            result.author = "@" + result.username;
        }
        Http http = new Http();
        Http.Response home = http.get("https://tweeload.com/en",
                Http.UA_DESKTOP, "https://tweeload.com/");
        result.addLog("Tweeload beranda HTTP " + home.status);
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("url", clean);
        Http.Response resp = http.postForm(
                "https://tweeload.com/en/download", form(fields),
                Http.UA_DESKTOP, "https://tweeload.com/",
                "https://tweeload.com",
                headers("Accept", "text/html,*/*"));
        result.addLog("Tweeload hasil HTTP " + resp.status
                + " (" + resp.body.length() + " char)");
        String name = stripTags(attrOf(resp.body,
                "download__item__info__user__name[^>]*>(.*?)</"));
        String handle = stripTags(attrOf(resp.body,
                "download__item__info__user__handle[^>]*>(.*?)</"));
        if (!name.isEmpty()) result.author = name;
        if (!handle.isEmpty()) {
            result.username = handle.replaceFirst("^@", "");
            if (result.author.isEmpty()) result.author = handle;
        }
        if (result.title.isEmpty()) {
            result.title = firstNonEmpty(name,
                    result.username.isEmpty() ? "X/Twitter"
                            : "@" + result.username + " - X");
        }
        Set<String> seen = new HashSet<>();
        Matcher anchors = Pattern.compile(
                "<a\\b([^>]*)>(.*?)</a>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                .matcher(resp.body);
        int mediaNo = 0;
        while (anchors.find()) {
            String attrs = anchors.group(1);
            String href = absoluteHttps(attrOf(attrs,
                    "href=[\"']([^\"']+)[\"']"));
            String cls = attrOf(attrs, "class=[\"']([^\"']*)[\"']");
            if (!href.contains("downloads.acxcdn.com")
                    && !cls.contains("download__item")) {
                continue;
            }
            if (!href.startsWith("http")) continue;
            mediaNo++;
            boolean image = href.contains("/image")
                    || href.toLowerCase(Locale.US)
                            .matches(".*\\.(jpg|jpeg|png|webp)(\\?.*)?");
            String payloadUrl = jwtPayloadUrl(href);
            if (image && result.thumbnail.isEmpty()
                    && !payloadUrl.isEmpty()) {
                result.thumbnail = payloadUrl;
            }
            add(result, seen, href,
                    (image ? "Foto " : "Video MP4 ")
                            + (mediaNo > 1 ? mediaNo + " " : "")
                            + "(via Tweeload)",
                    image ? Models.Kind.IMAGE : Models.Kind.VIDEO,
                    image ? "jpg" : "mp4", false,
                    "https://tweeload.com/");
        }
        if (result.options.isEmpty()) {
            throw new IllegalStateException(
                    "Tweeload tidak memberi tautan media");
        }
        result.note = "Hasil via server pihak ketiga (Tweeload) — link "
                + "dikirim ke server mereka. Segera unduh, token "
                + "tautannya kedaluwarsa.";
        return result;
    }


    /** X via TwitterVideoDownloader, ekor rantai video langsung. */
    public static Models.ScrapeResult xTvd(
            String url, Models.ScrapeResult result) throws Exception {
        Http http = new Http();
        Http.Response home = http.get(
                "https://twittervideodownloader.com/", Http.UA_DESKTOP,
                "https://twittervideodownloader.com/");
        result.addLog("TVD beranda HTTP " + home.status);
        String csrf = attrOf(home.body,
                "name=[\"']csrfmiddlewaretoken[\"'][^>]*value=[\"']([^\"']*)[\"']");
        if (csrf.isEmpty()) {
            csrf = attrOf(home.body,
                    "value=[\"']([^\"']*)[\"'][^>]*name=[\"']csrfmiddlewaretoken[\"']");
        }
        String gql = attrOf(home.body,
                "name=[\"']gql[\"'][^>]*value=[\"']([^\"']*)[\"']");
        if (csrf.isEmpty()) {
            throw new IllegalStateException("token CSRF TVD tidak ada");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("tweet", url.replace("https://x.com",
                "https://twitter.com"));
        fields.put("csrfmiddlewaretoken", csrf);
        fields.put("gql", gql);
        Http.Response resp = http.postForm(
                "https://twittervideodownloader.com/download",
                form(fields), Http.UA_DESKTOP,
                "https://twittervideodownloader.com/",
                "https://twittervideodownloader.com",
                headers("Accept", "text/html,*/*"));
        result.addLog("TVD hasil HTTP " + resp.status
                + " (" + resp.body.length() + " char)");
        Set<String> seen = new HashSet<>();
        Matcher links = Pattern.compile(
                "href=[\"'](https?://[^\"']*video\\.twimg\\.com[^\"']*)[\"']",
                Pattern.CASE_INSENSITIVE).matcher(resp.body);
        int no = 0;
        while (links.find()) {
            String media = absoluteHttps(links.group(1));
            Matcher dims = Pattern.compile("/(\\d+x\\d+)/").matcher(media);
            String quality = dims.find() ? " " + dims.group(1) : "";
            no++;
            add(result, seen, media,
                    "Video MP4" + quality + " (via TVD)",
                    Models.Kind.VIDEO, "mp4", false,
                    "https://twittervideodownloader.com/");
        }
        if (result.options.isEmpty()) {
            throw new IllegalStateException(
                    "TVD tidak memberi video (tweet mungkin foto/teks)");
        }
        result.note = "Hasil via server pihak ketiga (TVD) — link "
                + "dikirim ke server mereka.";
        return result;
    }

    /** X via SaveTWT, ekor terakhir rantai X. */
    public static Models.ScrapeResult xSavetwt(
            String url, Models.ScrapeResult result) throws Exception {
        Http http = new Http();
        Http.Response home = http.get("https://savetwt.com/",
                Http.UA_DESKTOP, "https://savetwt.com/");
        result.addLog("SaveTWT beranda HTTP " + home.status);
        String csrf = attrOf(home.body,
                "name=[\"']_token[\"'][^>]*value=[\"']([^\"']*)[\"']");
        if (csrf.isEmpty()) {
            csrf = attrOf(home.body,
                    "name=[\"']csrf-token[\"'][^>]*content=[\"']([^\"']*)[\"']");
        }
        if (csrf.isEmpty()) {
            throw new IllegalStateException("token CSRF SaveTWT tidak ada");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("_token", csrf);
        fields.put("return_locale", "en");
        fields.put("url", url);
        Http.Response resp = http.postForm("https://savetwt.com/download",
                form(fields), Http.UA_DESKTOP, "https://savetwt.com/",
                "https://savetwt.com",
                headers("Accept", "application/json"));
        result.addLog("SaveTWT hasil HTTP " + resp.status);
        String redirect = "";
        try {
            redirect = new JSONObject(resp.body).optString("redirect");
        } catch (Exception ignored) {
        }
        if (redirect.isEmpty()) {
            throw new IllegalStateException(
                    "SaveTWT tidak memberi halaman hasil");
        }
        String resultUrl = redirect.startsWith("http") ? redirect
                : "https://savetwt.com" + redirect;
        Http.Response page = http.get(resultUrl, Http.UA_DESKTOP,
                "https://savetwt.com/");
        result.addLog("SaveTWT halaman hasil HTTP " + page.status
                + " (" + page.body.length() + " char)");
        Set<String> seen = new HashSet<>();
        Matcher anchors = Pattern.compile(
                "<a\\b([^>]*)>(.*?)</a>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                .matcher(page.body);
        while (anchors.find()) {
            String href = absoluteHttps(attrOf(anchors.group(1),
                    "href=[\"']([^\"']+)[\"']"));
            String cls = attrOf(anchors.group(1),
                    "class=[\"']([^\"']*)[\"']");
            if (!href.startsWith("http")
                    || (!href.contains("dl.savetwt.com")
                            && !cls.contains("result__download"))) {
                continue;
            }
            String text = stripTags(anchors.group(2));
            add(result, seen, href,
                    "Video MP4"
                            + (text.isEmpty() ? "" : " " + text)
                            + " (via SaveTWT)",
                    Models.Kind.VIDEO, "mp4", false,
                    "https://savetwt.com/");
        }
        if (result.options.isEmpty()) {
            throw new IllegalStateException(
                    "SaveTWT tidak memberi tautan video");
        }
        result.note = "Hasil via server pihak ketiga (SaveTWT) — link "
                + "dikirim ke server mereka.";
        return result;
    }

    private static String decodePacked(String data) {
        Matcher m = Pattern.compile(
                "eval\\(function\\(h,u,n,t,e,r\\)\\{.*?\\}\\((?:\"(.*?)\")"
                        + ",(\\d+),\"(.*?)\",(\\d+),(\\d+),(\\d+)\\)\\)",
                Pattern.DOTALL).matcher(data);
        if (!m.find()) return "";
        String packed = m.group(1);
        String alphabet = m.group(3);
        int offset = Integer.parseInt(m.group(4));
        int radix = Integer.parseInt(m.group(5));
        if (radix <= 0 || radix >= alphabet.length()) return "";
        String delimiter = String.valueOf(alphabet.charAt(radix));
        StringBuilder decoded = new StringBuilder();
        for (String part : packed.split(Pattern.quote(delimiter), -1)) {
            if (part.isEmpty()) continue;
            long value = 0;
            for (int i = 0; i < part.length(); i++) {
                int digit = alphabet.indexOf(part.charAt(i));
                if (digit < 0) return "";
                value = value * radix + digit;
            }
            decoded.append((char) (value - offset));
        }
        return decoded.toString();
    }

    private static String snapsaveFinalUrl(String raw) {
        if (raw == null) return "";
        String clean = Scrapers.unescapeHtml(raw.trim())
                .replaceAll("^[\"'\\\\]+|[\"'\\\\]+$", "");
        if (clean.contains("get_progressApi")) {
            Matcher token = Pattern.compile("token=([^&'\"]+)")
                    .matcher(clean);
            if (token.find()) clean = token.group(1);
        }
        if (clean.contains(".") && !clean.startsWith("http")) {
            JSONObject payload = decodeBase64Json(
                    clean.split("\\.").length > 1
                            ? clean.split("\\.")[1] : "");
            if (payload != null) {
                String media = firstNonEmpty(
                        payload.optString("video_url"),
                        payload.optString("url"));
                if (!media.isEmpty()) return absoluteHttps(media);
            }
        }
        if (clean.startsWith("/")) return "https://snapsave.app" + clean;
        return absoluteHttps(clean);
    }

    /** Facebook via SnapSave, ekor rantai setelah Cobalt. */
    public static Models.ScrapeResult facebookSnapsave(
            String url, Models.ScrapeResult result) throws Exception {
        Http http = new Http();
        Http.Response home = http.get("https://snapsave.app/id",
                Http.UA_DESKTOP, "https://snapsave.app/id");
        result.addLog("SnapSave beranda HTTP " + home.status);
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("url", url);
        Http.Response resp = http.postForm(
                "https://snapsave.app/action.php?lang=id", form(fields),
                Http.UA_DESKTOP, "https://snapsave.app/id",
                "https://snapsave.app",
                headers("Accept", "text/html,*/*"));
        result.addLog("SnapSave action HTTP " + resp.status
                + " (" + resp.body.length() + " char)");
        String decoded = decodePacked(resp.body);
        if (decoded.isEmpty()) decoded = resp.body;
        if (result.title.isEmpty()) result.title = "Facebook Video";
        Set<String> seen = new HashSet<>();
        Matcher rows = Pattern.compile("<tr\\b[^>]*>(.*?)</tr>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                .matcher(decoded);
        while (rows.find()) {
            String row = rows.group(1);
            List<String> cells = new ArrayList<>();
            Matcher cellMatcher = Pattern.compile(
                    "<td\\b[^>]*>(.*?)</td>",
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(row);
            while (cellMatcher.find()) {
                cells.add(stripTags(cellMatcher.group(1)));
            }
            String raw = attrOf(row,
                    "<a\\b[^>]+href=[\"']([^\"']+)[\"']");
            if (raw.isEmpty()) {
                raw = attrOf(row,
                        "<button\\b[^>]+onclick=[\"']([^\"']+)[\"']");
            }
            String media = snapsaveFinalUrl(raw);
            if (!media.startsWith("http")) continue;
            String quality = cells.isEmpty() ? "Video" : cells.get(0);
            String render = cells.size() > 1
                    ? cells.get(1).toLowerCase(Locale.US) : "";
            String audioNote = render.equals("tidak")
                    || render.equals("no") ? "" : " (cek audio)";
            add(result, seen, media,
                    "Video MP4 " + quality + audioNote + " (via SnapSave)",
                    Models.Kind.VIDEO, "mp4", false,
                    "https://snapsave.app/");
        }
        if (result.options.isEmpty()) {
            throw new IllegalStateException(
                    "SnapSave tidak memberi tautan video");
        }
        result.note = "Hasil via server pihak ketiga (SnapSave) — link "
                + "dikirim ke server mereka.";
        return result;
    }

    /** Reddit via RapidSave, cadangan bila jalur langsung gagal. */
    public static Models.ScrapeResult redditRapidsave(
            String url, Models.ScrapeResult result) throws Exception {
        String target = url;
        if (target.contains("/s/")) {
            Http.Response resolved = new Http().get(target, UA_IPHONE,
                    "https://www.reddit.com/");
            if (!resolved.finalUrl.isEmpty()) target = resolved.finalUrl;
            result.addLog("RapidSave target ter-resolve HTTP "
                    + resolved.status);
        }
        String infoUrl = "https://rapidsave.com/info?url="
                + URLEncoder.encode(target, "UTF-8");
        Http.Response page = new Http().get(infoUrl, Http.UA_DESKTOP,
                "https://rapidsave.com/");
        result.addLog("RapidSave info HTTP " + page.status
                + " (" + page.body.length() + " char)");
        String media = attrOf(page.body,
                "class=[\"'][^\"']*downloadbutton[^\"']*[\"'][^>]*"
                        + "href=[\"']([^\"']+)[\"']");
        if (media.isEmpty()) {
            media = attrOf(page.body,
                    "href=[\"']([^\"']*sd\\.rapidsave\\.com/download\\.php"
                            + "[^\"']*)[\"']");
        }
        media = absoluteHttps(media);
        if (!media.startsWith("http")) {
            throw new IllegalStateException(page.body.contains(
                    "Reddit is limiting")
                    ? "Reddit membatasi akses RapidSave"
                    : "RapidSave tidak memberi tautan video");
        }
        String title = stripTags(attrOf(page.body,
                "class=[\"'][^\"']*text-center[^\"']*[\"'][^>]*>(.*?)</p>"));
        if (title.isEmpty()) {
            Matcher slug = Pattern.compile(
                    "/comments/[^/]+/([^/?#]+)").matcher(target);
            if (slug.find()) {
                title = slug.group(1).replace('_', ' ');
            }
        }
        if (!title.isEmpty()) result.title = title;
        Matcher userMatcher = Pattern.compile(
                "/r/([A-Za-z0-9_]+)/").matcher(target);
        if (userMatcher.find()) {
            result.username = userMatcher.group(1);
            result.author = "r/" + result.username;
        }
        String thumb = attrOf(page.body,
                "<img[^>]+src=[\"']([^\"']*thumbs\\.rapidsave\\.com"
                        + "[^\"']*)[\"']");
        if (!thumb.isEmpty()) result.thumbnail = absoluteHttps(thumb);
        Set<String> seen = new HashSet<>();
        add(result, seen, media,
                "Video MP4 gabungan audio (via RapidSave)",
                Models.Kind.VIDEO, "mp4", false,
                "https://rapidsave.com/");
        Matcher audio = Pattern.compile("[?&]audio_url=([^&]+)")
                .matcher(media);
        if (audio.find()) {
            String audioUrl = absoluteHttps(java.net.URLDecoder.decode(
                    audio.group(1), "UTF-8"));
            add(result, seen, audioUrl, "Audio asli (via RapidSave)",
                    Models.Kind.AUDIO, extOf(audioUrl, "m4a"), false,
                    "https://rapidsave.com/");
        }
        result.note = "Hasil via server pihak ketiga (RapidSave) — link "
                + "dikirim ke server mereka.";
        return result;
    }

    /**
     * YouTube audio saja via YTMP3.gg/Convert1s (pihak ketiga).
     * NataDL tetap jalur utama YouTube untuk video/kualitas penuh.
     */
    public static Models.ScrapeResult youtubeAudio(String url)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult(
                "YouTube (audio saja)", url);
        try {
            Matcher idMatcher = Pattern.compile(
                    "(?:youtube\\.com/(?:[^/]+/.+/|(?:v|e(?:mbed)?|shorts|live)/"
                            + "|.*[?&]v=)|youtu\\.be/)([^\"&?/\\s]{11})",
                    Pattern.CASE_INSENSITIVE).matcher(url);
            if (!idMatcher.find()) {
                throw new IllegalStateException(
                        "ID video YouTube tidak ditemukan");
            }
            String videoId = idMatcher.group(1);
            result.thumbnail = "https://i.ytimg.com/vi/" + videoId
                    + "/hqdefault.jpg";
            Map<String, String> serviceHeaders = headers(
                    "Accept", "application/json, text/plain, */*");
            try {
                Http.Response oe = new Http().getApi(
                        "https://www.youtube.com/oembed?url="
                                + URLEncoder.encode(
                                        "https://www.youtube.com/watch?v="
                                                + videoId, "UTF-8")
                                + "&format=json");
                if (oe.ok()) {
                    JSONObject json = new JSONObject(oe.body);
                    result.title = json.optString("title");
                    result.author = json.optString("author_name");
                    result.username = result.author;
                    result.thumbnail = firstNonEmpty(
                            json.optString("thumbnail_url"),
                            result.thumbnail);
                }
            } catch (Exception ignored) {
            }
            if (result.title.isEmpty()) result.title = "YouTube Audio";
            JSONObject output = new JSONObject();
            output.put("type", "audio");
            output.put("format", "mp3");
            output.put("quality", "");
            JSONObject audio = new JSONObject();
            audio.put("bitrate", "128k");
            JSONObject body = new JSONObject();
            body.put("url", "https://www.youtube.com/watch?v=" + videoId);
            body.put("os", "macos");
            body.put("output", output);
            body.put("audio", audio);
            Http http = new Http();
            Http.Response convert = http.postJson(
                    "https://hub.convert1s.com/api/download",
                    body.toString(), Http.UA_DESKTOP,
                    "https://media.ytmp3.gg/", "https://media.ytmp3.gg",
                    serviceHeaders);
            result.addLog("YTMP3.gg/Convert1s HTTP " + convert.status);
            JSONObject convertJson = new JSONObject(convert.body);
            String statusUrl = convertJson.optString("statusUrl");
            if (statusUrl.isEmpty()) {
                throw new IllegalStateException(
                        "Convert1s tidak memberi status konversi");
            }
            String downloadUrl = "";
            for (int attempt = 0; attempt < 20; attempt++) {
                if (attempt > 0) Thread.sleep(1200);
                Http.Response poll = http.getApi(statusUrl,
                        Http.UA_DESKTOP, "https://media.ytmp3.gg/",
                        serviceHeaders);
                JSONObject pollJson = new JSONObject(poll.body);
                String status = pollJson.optString("status");
                result.addLog("Convert1s poll " + (attempt + 1)
                        + ": " + status);
                if (result.title.equals("YouTube Audio")) {
                    result.title = firstNonEmpty(
                            pollJson.optString("title"), result.title);
                }
                if (result.durationSec < 0) {
                    result.durationSec = pollJson.optLong("duration", -1);
                }
                if ("completed".equals(status)) {
                    downloadUrl = pollJson.optString("downloadUrl");
                    break;
                }
                if ("error".equals(status) || "failed".equals(status)) {
                    break;
                }
            }
            if (downloadUrl.isEmpty()) {
                throw new IllegalStateException(
                        "konversi audio YouTube belum selesai/gagal");
            }
            add(result, new HashSet<String>(), downloadUrl,
                    "Audio MP3 128kbps (via YTMP3.gg/Convert1s; "
                            + "NataDL tetap utama untuk YouTube)",
                    Models.Kind.AUDIO, "mp3", false,
                    "https://media.ytmp3.gg/");
            result.note = "Audio saja via server pihak ketiga "
                    + "(YTMP3.gg/Convert1s) — link dikirim ke server "
                    + "mereka. Untuk video YouTube pakai NataDL.";
            return result;
        } catch (Exception e) {
            throw new Models.ScrapeException("YouTube (audio saja)", url,
                    "YouTube audio gagal: " + e.getMessage()
                            + ". Pakai NataDL untuk link YouTube ya.",
                    result.log);
        }
    }

    /** Input hidden dari form bernama tertentu (nama field berotasi). */
    private static Map<String, String> hiddenInputs(String html,
                                                    String formName) {
        Map<String, String> fields = new LinkedHashMap<>();
        Matcher form = Pattern.compile(
                "<form[^>]+name=[\"']" + formName + "[\"'][^>]*>(.*?)</form>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        String scope = form.find() ? form.group(1) : html;
        Matcher inputs = Pattern.compile(
                "<input[^>]+>", Pattern.CASE_INSENSITIVE).matcher(scope);
        while (inputs.find()) {
            String tag = inputs.group();
            String name = attrOf(tag, "name=[\"']([^\"']+)[\"']");
            String type = attrOf(tag, "type=[\"']([^\"']+)[\"']");
            if (name.isEmpty() || "url".equals(name)) continue;
            if (!type.isEmpty() && !"hidden".equalsIgnoreCase(type)) {
                continue;
            }
            fields.put(name, attrOf(tag, "value=[\"']([^\"']*)[\"']"));
        }
        return fields;
    }

    /** Semua form bernama tertentu beserta input-inputnya. */
    private static List<Map<String, String>> formsWithInputs(
            String html, String formName) {
        List<Map<String, String>> forms = new ArrayList<>();
        Matcher form = Pattern.compile(
                "<form[^>]+name=[\"']" + formName + "[\"'][^>]*>(.*?)</form>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        while (form.find()) {
            Map<String, String> fields = new LinkedHashMap<>();
            Matcher inputs = Pattern.compile(
                    "<input[^>]+>", Pattern.CASE_INSENSITIVE)
                    .matcher(form.group(1));
            while (inputs.find()) {
                String tag = inputs.group();
                String name = attrOf(tag, "name=[\"']([^\"']+)[\"']");
                if (!name.isEmpty()) {
                    fields.put(name,
                            attrOf(tag, "value=[\"']([^\"']*)[\"']"));
                }
            }
            if (!fields.isEmpty()) forms.add(fields);
        }
        return forms;
    }

    private static JSONObject decodeBase64Json(String encoded) {
        if (encoded == null || encoded.isEmpty()) return null;
        try {
            byte[] decoded = java.util.Base64.getDecoder()
                    .decode(encoded);
            return new JSONObject(new String(decoded, "UTF-8"));
        } catch (Exception e) {
            try {
                byte[] decoded = java.util.Base64.getUrlDecoder()
                        .decode(encoded);
                return new JSONObject(new String(decoded, "UTF-8"));
            } catch (Exception ignored) {
                return null;
            }
        }
    }
}
