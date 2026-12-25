package com.nata.scraper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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
        /** Header respons (nama huruf kecil -> nilai pertama). */
        public final Map<String, String> headers;

        Response(int status, String body, String finalUrl, String contentType) {
            this(status, body, finalUrl, contentType, null);
        }

        Response(int status, String body, String finalUrl, String contentType,
                 Map<String, String> headers) {
            this.status = status;
            this.body = body;
            this.finalUrl = finalUrl;
            this.contentType = contentType == null ? "" : contentType;
            this.headers = headers == null
                    ? new LinkedHashMap<String, String>() : headers;
        }

        public String header(String name) {
            String value = headers.get(name.toLowerCase(java.util.Locale.US));
            return value == null ? "" : value;
        }

        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    /** GET halaman HTML dengan header browser lengkap. */
    public Response get(String url) throws IOException {
        return get(url, UA_DESKTOP, null);
    }

    public Response get(String url, String userAgent, String referer) throws IOException {
        return request(url, userAgent, referer, true);
    }

    /**
     * GET endpoint API/JSON (oEmbed, sindikasi, api-v2, playlist HLS).
     * Header-nya sengaja beda dari request halaman: Accept JSON dan
     * Sec-Fetch ala fetch(), bukan navigasi dokumen, supaya respons
     * API platform lain tidak berubah gara-gara header halaman.
     */
    public Response getApi(String url) throws IOException {
        return getApi(url, UA_DESKTOP, null);
    }

    public Response getApi(String url, String userAgent, String referer)
            throws IOException {
        return request(url, userAgent, referer, false);
    }

    /** GET API dengan header tambahan (tanda tangan layanan, dll). */
    public Response getApi(String url, String userAgent, String referer,
                           Map<String, String> extraHeaders)
            throws IOException {
        String current = url;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = open(current, userAgent, referer, false);
            conn.setInstanceFollowRedirects(false);
            if (extraHeaders != null) {
                for (Map.Entry<String, String> e : extraHeaders.entrySet()) {
                    conn.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            int status = conn.getResponseCode();
            storeCookies(conn);
            if (status == 301 || status == 302 || status == 303
                    || status == 307 || status == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new IOException(
                            "Redirect tanpa Location (HTTP " + status + ")");
                }
                current = new URL(new URL(current), location).toString();
                continue;
            }
            String body = readText(conn, status);
            String type = conn.getContentType();
            Map<String, String> headers = responseHeaders(conn);
            conn.disconnect();
            return new Response(status, body, current, type, headers);
        }
        throw new IOException("Terlalu banyak redirect");
    }

    private Response request(String url, String userAgent, String referer,
                             boolean page) throws IOException {
        String current = url;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = open(current, userAgent, referer, page);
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
            Map<String, String> headers = responseHeaders(conn);
            conn.disconnect();
            return new Response(status, body, current, type, headers);
        }
        throw new IOException("Terlalu banyak redirect");
    }

    /** Status HEAD (fallback GET range kecil). -1 kalau gagal jaringan. */
    public int headStatus(String url, String referer) {
        try {
            HttpURLConnection conn = open(url, UA_DESKTOP, referer, false);
            conn.setRequestMethod("HEAD");
            conn.setInstanceFollowRedirects(true);
            int status = conn.getResponseCode();
            conn.disconnect();
            if (status == 403 || status == 405) {
                HttpURLConnection get = open(url, UA_DESKTOP, referer, false);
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

    /**
     * Ukuran file dari header saja (GET Range 0-0, body tidak dibaca).
     * -1 kalau server tidak memberi tahu. Untuk label foto carousel:
     * FastDL/InDown tidak mencantumkan ukuran di responsnya, tapi CDN
     * mereka menjawab 206 + Content-Range berisi total (terbukti VM
     * 18 Des 2026 untuk post carousel 6 foto).
     */
    public long probeSize(String url, String referer) {
        String current = url;
        try {
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                HttpURLConnection conn = open(current, UA_MOBILE, referer, false);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Range", "bytes=0-0");
                conn.setInstanceFollowRedirects(false);
                int status = conn.getResponseCode();
                if (status == 301 || status == 302 || status == 303
                        || status == 307 || status == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (location == null || location.isEmpty()) return -1;
                    current = new URL(new URL(current), location).toString();
                    continue;
                }
                long size = -1;
                String range = conn.getHeaderField("Content-Range");
                if (range != null) {
                    int slash = range.lastIndexOf('/');
                    if (slash >= 0) {
                        try {
                            size = Long.parseLong(
                                    range.substring(slash + 1).trim());
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                if (size <= 0 && status == 200) {
                    size = conn.getContentLengthLong();
                }
                conn.disconnect();
                return size > 0 ? size : -1;
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    /** Cookie jar sebagai header Cookie (untuk dibawa ke unduhan media). */
    public String cookieHeader() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : cookies.entrySet()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    /** Isi cookie jar dari header Cookie sesi analisis. */
    public void setCookies(String header) {
        if (header == null) return;
        for (String pair : header.split(";")) {
            int eq = pair.indexOf('=');
            if (eq > 0) cookies.put(pair.substring(0, eq).trim(),
                    pair.substring(eq + 1).trim());
        }
    }

    /** POST JSON (API Cobalt publik), respons teks. */
    public Response postJson(String url, String json) throws IOException {
        HttpURLConnection conn = open(url, UA_DESKTOP, null, false);
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        // Cobalt menolak Accept gabungan ("application/json, text/plain,
        // */*") dengan error.api.header.accept (terbukti di HP + VM
        // 18 Des 2026); dia hanya menerima persis application/json.
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("Content-Type", "application/json");
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(body.length);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(body);
        }
        int status = conn.getResponseCode();
        storeCookies(conn);
        String text = readText(conn, status);
        String type = conn.getContentType();
        conn.disconnect();
        return new Response(status, text, url, type);
    }

    /**
     * POST form urlencoded ala AJAX situs (FastDL/InDown): UA mobile,
     * X-Requested-With, Origin + Referer halaman form-nya. Cookie jar
     * sesi yang sama ikut terbawa.
     */
    public Response postForm(String url, String formBody, String referer,
                             String origin) throws IOException {
        HttpURLConnection conn = open(url, UA_MOBILE, referer, false);
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
        conn.setRequestProperty("Content-Type",
                "application/x-www-form-urlencoded; charset=UTF-8");
        conn.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        if (origin != null && !origin.isEmpty()) {
            conn.setRequestProperty("Origin", origin);
        }
        byte[] body = formBody.getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(body.length);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(body);
        }
        int status = conn.getResponseCode();
        storeCookies(conn);
        String text = readText(conn, status);
        String type = conn.getContentType();
        conn.disconnect();
        return new Response(status, text, url, type);
    }

    private static Map<String, String> responseHeaders(
            HttpURLConnection conn) {
        Map<String, String> headers = new LinkedHashMap<>();
        try {
            for (Map.Entry<String, List<String>> e
                    : conn.getHeaderFields().entrySet()) {
                if (e.getKey() == null || e.getValue() == null
                        || e.getValue().isEmpty()) continue;
                headers.put(e.getKey().toLowerCase(java.util.Locale.US),
                        e.getValue().get(0));
            }
        } catch (Exception ignored) {
        }
        return headers;
    }

    /**
     * POST generik untuk endpoint layanan pihak ketiga (form/JSON/
     * multipart): UA, Referer, Origin, dan header tambahan bisa
     * diatur; cookie jar sesi ikut; redirect 301/302/303 diikuti
     * sebagai GET, 307/308 diulang sebagai POST.
     */
    public Response post(String url, byte[] body, String contentType,
                         String userAgent, String referer, String origin,
                         Map<String, String> extraHeaders, boolean ajax)
            throws IOException {
        String current = url;
        byte[] currentBody = body;
        String currentType = contentType;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = open(current,
                    userAgent == null ? UA_DESKTOP : userAgent,
                    referer, false);
            conn.setInstanceFollowRedirects(false);
            if (currentBody == null) {
                conn.setRequestMethod("GET");
            } else {
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                if (currentType != null) {
                    conn.setRequestProperty("Content-Type", currentType);
                }
                if (ajax) {
                    conn.setRequestProperty("X-Requested-With",
                            "XMLHttpRequest");
                }
                if (origin != null && !origin.isEmpty()) {
                    conn.setRequestProperty("Origin", origin);
                }
                if (extraHeaders != null) {
                    for (Map.Entry<String, String> e
                            : extraHeaders.entrySet()) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
                conn.setFixedLengthStreamingMode(currentBody.length);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(currentBody);
                }
            }
            int status = conn.getResponseCode();
            storeCookies(conn);
            if (status == 301 || status == 302 || status == 303
                    || status == 307 || status == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new IOException(
                            "Redirect tanpa Location (HTTP " + status + ")");
                }
                current = new URL(new URL(current), location).toString();
                if (status != 307 && status != 308) {
                    currentBody = null;
                    currentType = null;
                }
                continue;
            }
            String text = readText(conn, status);
            String type = conn.getContentType();
            Map<String, String> headers = responseHeaders(conn);
            conn.disconnect();
            return new Response(status, text, current, type, headers);
        }
        throw new IOException("Terlalu banyak redirect");
    }

    /** POST form dengan UA/Referer/Origin/header bebas. */
    public Response postForm(String url, String formBody, String userAgent,
                             String referer, String origin,
                             Map<String, String> extraHeaders)
            throws IOException {
        return post(url, formBody.getBytes(StandardCharsets.UTF_8),
                "application/x-www-form-urlencoded; charset=UTF-8",
                userAgent, referer, origin, extraHeaders, true);
    }

    /** POST JSON dengan UA/Referer/Origin/header bebas. */
    public Response postJson(String url, String json, String userAgent,
                             String referer, String origin,
                             Map<String, String> extraHeaders)
            throws IOException {
        return post(url, json.getBytes(StandardCharsets.UTF_8),
                "application/json", userAgent, referer, origin,
                extraHeaders, false);
    }

    /** POST multipart/form-data dari field teks sederhana. */
    public Response postMultipart(String url, Map<String, String> fields,
                                  String userAgent, String referer,
                                  String origin,
                                  Map<String, String> extraHeaders)
            throws IOException {
        String boundary = "----NataScrape"
                + Long.toHexString(System.nanoTime());
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : fields.entrySet()) {
            sb.append("--").append(boundary).append("\r\n");
            sb.append("Content-Disposition: form-data; name=\"")
                    .append(e.getKey()).append("\"\r\n\r\n");
            sb.append(e.getValue()).append("\r\n");
        }
        sb.append("--").append(boundary).append("--\r\n");
        return post(url, sb.toString().getBytes(StandardCharsets.UTF_8),
                "multipart/form-data; boundary=" + boundary,
                userAgent, referer, origin, extraHeaders, true);
    }

    /** Buka koneksi GET untuk streaming download; pemanggil yang menutup. */
    public HttpURLConnection openStream(String url, String referer) throws IOException {
        return openStream(url, referer, null, null, null);
    }

    /**
     * Seperti openStream, tapi UA + cookie sesi analisis ikut dibawa dan
     * status HTTP tiap hop dicatat ke log (tanpa URL bertanda tangan).
     * CDN TikTok memberi 403 untuk unduhan playAddr tanpa cookie sesi
     * analisis (terbukti dari VM 18 Des 2026: tanpa cookie 403 di semua
     * UA, dengan cookie analisis 206).
     */
    public HttpURLConnection openStream(String url, String referer,
                                        String userAgent, String cookie,
                                        List<String> log) throws IOException {
        if (cookie != null && !cookie.isEmpty()) setCookies(cookie);
        String ua = userAgent == null || userAgent.isEmpty()
                ? UA_DESKTOP : userAgent;
        String current = url;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = open(current, ua, referer, false);
            conn.setInstanceFollowRedirects(false);
            int status = conn.getResponseCode();
            storeCookies(conn);
            if (log != null) {
                log.add("Unduhan hop " + (hop + 1) + ": HTTP " + status
                        + " dari " + redact(current));
            }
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

    /**
     * Buka koneksi POST untuk streaming download (Spotify via
     * Spotisaver): body + header tanda tangan dari opsi, cookie sesi
     * analisis ikut. Redirect 307/308 diulang sebagai POST,
     * 301/302/303 diikuti sebagai GET.
     */
    public HttpURLConnection openPostStream(
            String url, byte[] body, String contentType, String referer,
            String userAgent, String cookie,
            Map<String, String> extraHeaders, List<String> log)
            throws IOException {
        if (cookie != null && !cookie.isEmpty()) setCookies(cookie);
        String ua = userAgent == null || userAgent.isEmpty()
                ? UA_DESKTOP : userAgent;
        String current = url;
        byte[] currentBody = body;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = open(current, ua, referer, false);
            conn.setInstanceFollowRedirects(false);
            conn.setReadTimeout(120000);
            if (currentBody == null) {
                conn.setRequestMethod("GET");
            } else {
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                if (contentType != null && !contentType.isEmpty()) {
                    conn.setRequestProperty("Content-Type", contentType);
                }
                if (extraHeaders != null) {
                    for (Map.Entry<String, String> e
                            : extraHeaders.entrySet()) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
                conn.setFixedLengthStreamingMode(currentBody.length);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(currentBody);
                }
            }
            int status = conn.getResponseCode();
            storeCookies(conn);
            if (log != null) {
                log.add("Unduhan POST hop " + (hop + 1) + ": HTTP "
                        + status + " dari " + redact(current));
            }
            if (status == 301 || status == 302 || status == 303
                    || status == 307 || status == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new IOException(
                            "Redirect tanpa Location (HTTP " + status + ")");
                }
                current = new URL(new URL(current), location).toString();
                if (status != 307 && status != 308) currentBody = null;
                continue;
            }
            if (status < 200 || status >= 300) {
                String text = readText(conn, status);
                conn.disconnect();
                throw new IOException("HTTP " + status
                        + " saat mengunduh file"
                        + (text.isEmpty() ? "" : ": "
                                + text.replaceAll("https?://\\S+", "<url>")
                                        .substring(0, Math.min(160,
                                                text.length()))));
            }
            return conn;
        }
        throw new IOException("Terlalu banyak redirect");
    }

    public byte[] getBytes(String url, String referer) throws IOException {
        return getBytesInfo(url, referer).bytes;
    }

    /** Hasil getBytes + status/content-type untuk diagnostik. */
    public static final class BytesResult {
        public final byte[] bytes;
        public final int status;
        public final String contentType;

        BytesResult(byte[] bytes, int status, String contentType) {
            this.bytes = bytes;
            this.status = status;
            this.contentType = contentType == null ? "" : contentType;
        }
    }

    /**
     * Seperti getBytes, tapi status HTTP + content-type ikut
     * dikembalikan supaya kegagalan thumbnail bisa dicatat
     * teredaksi (host/status/tipe saja, tanpa query/token).
     * Status non-2xx tetap melempar IOException berpesan
     * "HTTP <status> ...".
     */
    public BytesResult getBytesInfo(String url, String referer)
            throws IOException {
        return getBytesInfo(url, referer, 64L * 1024 * 1024, false);
    }

    /**
     * Varian berbatas untuk thumbnail (v1.8.5): content-type dan
     * content-length dicek SEBELUM body dibaca, jadi respons
     * bukan gambar atau kegedean ditolak tanpa menghabiskan
     * kuota/memori membaca body-nya. Batas juga ditegakkan saat
     * streaming untuk server tanpa content-length.
     */
    public BytesResult getBytesInfo(String url, String referer,
                                    long maxBytes,
                                    boolean requireImage)
            throws IOException {
        HttpURLConnection conn = openStream(url, referer);
        try {
            int status = conn.getResponseCode();
            String type = conn.getContentType();
            long length = conn.getContentLengthLong();
            String typeLower = type == null ? ""
                    : type.toLowerCase(java.util.Locale.US);
            if (requireImage && !typeLower.startsWith("image/")) {
                throw new IOException("HTTP " + status + ", tipe "
                        + (type == null ? "(kosong)" : type)
                        + ", bukan gambar, body tidak dibaca");
            }
            if (length > maxBytes) {
                throw new IOException("HTTP " + status + ", tipe "
                        + (type == null ? "(kosong)" : type)
                        + ", ukuran " + length + " byte melebihi "
                        + "batas " + maxBytes + ", body tidak dibaca");
            }
            try (InputStream in = wrap(conn)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    if (out.size() > maxBytes) {
                        throw new IOException("Respons melebihi batas "
                                + maxBytes + " byte");
                    }
                }
                return new BytesResult(out.toByteArray(), status, type);
            }
        } finally {
            conn.disconnect();
        }
    }

    private HttpURLConnection open(String url, String userAgent, String referer,
                                   boolean page) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(40000);
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7");
        conn.setRequestProperty("Accept-Encoding", "gzip");
        boolean mobile = UA_MOBILE.equals(userAgent);
        conn.setRequestProperty("Sec-CH-UA",
                "\"Chromium\";v=\"131\", \"Google Chrome\";v=\"131\", "
                        + "\"Not_A Brand\";v=\"24\"");
        conn.setRequestProperty("Sec-CH-UA-Mobile", mobile ? "?1" : "?0");
        conn.setRequestProperty("Sec-CH-UA-Platform",
                mobile ? "\"Android\"" : "\"Windows\"");
        if (page) {
            // Header navigasi browser sungguhan. TikTok di sebagian HP
            // memberi halaman challenge kecil (sekitar 1,4 KB) ke request
            // berheader minim; header lengkap membuat request halaman
            // terlihat seperti Chrome membuka link-nya langsung.
            conn.setRequestProperty("Accept",
                    "text/html,application/xhtml+xml,application/xml;q=0.9,"
                            + "image/avif,image/webp,image/apng,*/*;q=0.8");
            conn.setRequestProperty("Upgrade-Insecure-Requests", "1");
            conn.setRequestProperty("Sec-Fetch-Dest", "document");
            conn.setRequestProperty("Sec-Fetch-Mode", "navigate");
            conn.setRequestProperty("Sec-Fetch-Site", fetchSite(url, referer));
            conn.setRequestProperty("Sec-Fetch-User", "?1");
        } else {
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            conn.setRequestProperty("Sec-Fetch-Dest", "empty");
            conn.setRequestProperty("Sec-Fetch-Mode", "cors");
            conn.setRequestProperty("Sec-Fetch-Site", fetchSite(url, referer));
        }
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

    /** Nilai Sec-Fetch-Site: none (tanpa referer), same-origin, cross-site. */
    private static String fetchSite(String url, String referer) {
        if (referer == null || referer.isEmpty()) return "none";
        try {
            String host = new URL(url).getHost();
            String refHost = new URL(referer).getHost();
            return host.equalsIgnoreCase(refHost) ? "same-origin" : "cross-site";
        } catch (Exception e) {
            return "cross-site";
        }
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
