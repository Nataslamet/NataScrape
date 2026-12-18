package com.nata.scraper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * HTTP client tipis di atas HttpURLConnection: User-Agent realistis,
 * redirect diikuti manual (supaya cookie ikut), cookie jar sederhana,
 * gzip, dan batas ukuran baca. Tanpa dependensi eksternal.
 */
public final class Http {

    public static final String UA_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    public static final String UA_MOBILE =
            "Mozilla/5.0 (Linux; Android 14; SM-A566B) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

    private static final int MAX_TEXT_BYTES = 10 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 8;

    private final Map<String, String> cookies = new LinkedHashMap<>();

    /** Respons teks + status + URL akhir setelah redirect. */
    public static final class Response {
        public final int status;
        public final String body;
        public final String finalUrl;
        public final String contentType;

        Response(int status, String body, String finalUrl, String contentType) {
            this.status = status;
            this.body = body;
            this.finalUrl = finalUrl;
            this.contentType = contentType == null ? "" : contentType;
        }

        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    public Response get(String url) throws IOException {
        return get(url, UA_DESKTOP, null);
    }

    public Response get(String url, String userAgent, String referer) throws IOException {
        String current = url;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = open(current, userAgent, referer);
            conn.setInstanceFollowRedirects(false);
            int status = conn.getResponseCode();
            storeCookies(conn);
            if (status == 301 || status == 302 || status == 303
                    || status == 307 || status == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new IOException("Redirect tanpa Location (HTTP " + status + ")");
                }
                current = new URL(new URL(current), location).toString();
                continue;
            }
            String body = readText(conn, status);
            String type = conn.getContentType();
            conn.disconnect();
            return new Response(status, body, current, type);
        }
        throw new IOException("Terlalu banyak redirect");
    }

    /** Status HEAD (fallback GET range kecil). -1 kalau gagal jaringan. */
    public int headStatus(String url, String referer) {
        try {
            HttpURLConnection conn = open(url, UA_DESKTOP, referer);
            conn.setRequestMethod("HEAD");
            conn.setInstanceFollowRedirects(true);
            int status = conn.getResponseCode();
            conn.disconnect();
            if (status == 403 || status == 405) {
                HttpURLConnection get = open(url, UA_DESKTOP, referer);
                get.setRequestProperty("Range", "bytes=0-1023");
                get.setInstanceFollowRedirects(true);
                status = get.getResponseCode();
                get.disconnect();
            }
            return status;
        } catch (Exception e) {
            return -1;
        }
    }

    /** Buka koneksi GET untuk streaming download; pemanggil yang menutup. */
    public HttpURLConnection openStream(String url, String referer) throws IOException {
        String current = url;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = open(current, UA_DESKTOP, referer);
            conn.setInstanceFollowRedirects(false);
            int status = conn.getResponseCode();
            storeCookies(conn);
            if (status == 301 || status == 302 || status == 303
                    || status == 307 || status == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new IOException("Redirect tanpa Location (HTTP " + status + ")");
                }
                current = new URL(new URL(current), location).toString();
                continue;
            }
            if (status < 200 || status >= 300) {
                conn.disconnect();
                throw new IOException("HTTP " + status + " saat mengunduh file");
            }
            return conn;
        }
        throw new IOException("Terlalu banyak redirect");
    }

    public byte[] getBytes(String url, String referer) throws IOException {
        HttpURLConnection conn = openStream(url, referer);
        try (InputStream in = wrap(conn)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > 64 * 1024 * 1024) {
                    throw new IOException("Respons terlalu besar");
                }
            }
            return out.toByteArray();
        } finally {
            conn.disconnect();
        }
    }

    private HttpURLConnection open(String url, String userAgent, String referer)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(40000);
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9,id;q=0.8");
        conn.setRequestProperty("Accept-Encoding", "gzip");
        if (referer != null && !referer.isEmpty()) {
            conn.setRequestProperty("Referer", referer);
        }
        if (!cookies.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> e : cookies.entrySet()) {
                if (sb.length() > 0) sb.append("; ");
                sb.append(e.getKey()).append('=').append(e.getValue());
            }
            conn.setRequestProperty("Cookie", sb.toString());
        }
        return conn;
    }

    private void storeCookies(HttpURLConnection conn) {
        try {
            Map<String, List<String>> headers = conn.getHeaderFields();
            for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                if (e.getKey() == null || !"Set-Cookie".equalsIgnoreCase(e.getKey())) continue;
                for (String header : e.getValue()) {
                    String pair = header.split(";", 2)[0];
                    int eq = pair.indexOf('=');
                    if (eq > 0) {
                        cookies.put(pair.substring(0, eq).trim(),
                                pair.substring(eq + 1).trim());
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private String readText(HttpURLConnection conn, int status) throws IOException {
        InputStream raw = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (raw == null) return "";
        try (InputStream in = wrapStream(conn, raw)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > MAX_TEXT_BYTES) break;
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public static InputStream wrap(HttpURLConnection conn) throws IOException {
        return wrapStream(conn, conn.getInputStream());
    }

    private static InputStream wrapStream(HttpURLConnection conn, InputStream raw)
            throws IOException {
        String encoding = conn.getContentEncoding();
        if (encoding != null && encoding.toLowerCase().contains("gzip")) {
            return new GZIPInputStream(raw);
        }
        return raw;
    }

    /** Sensor URL untuk log: host + awal path, query dibuang. */
    public static String redact(String url) {
        if (url == null) return "";
        try {
            URL u = new URL(url);
            String path = u.getPath();
            if (path.length() > 70) path = path.substring(0, 70) + "...";
            return u.getProtocol() + "://" + u.getHost() + path
                    + (u.getQuery() != null ? "?<disensor>" : "");
        } catch (Exception e) {
            return "(url tidak valid)";
        }
    }
}
