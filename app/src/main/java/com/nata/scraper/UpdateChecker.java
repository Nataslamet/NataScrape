package com.nata.scraper;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Cek update dari rilis GitHub Nataslamet/NataScrape.
 *
 * v1.6.1: perbaikan cek yang terasa stuck di HP (laporan Nata
 * 19 Des 2026, toast "Mengecek update..." tidak lanjut). Sebabnya
 * jalur lama memakai Http.getApi dengan timeout 20 dtk connect +
 * 40 dtk read per hop (bisa 9 hop), lalu cadangan redirect
 * 15+15 dtk, jadi di jaringan lambat hasilnya bisa semenit lebih
 * dan toast-nya keburu hilang tanpa kabar. Sekarang UpdateChecker
 * punya koneksi sendiri yang pendek: API maks ~7 dtk, cadangan
 * redirect maks ~7 dtk, total dibatasi deadline 15 dtk, dan
 * callback SELALU dipanggil tepat sekali dengan hasil akhir
 * (terbaru / ada versi baru / gagal + sebab singkat).
 */
public final class UpdateChecker {

    public interface Callback {
        /** newer=true bila ada versi lebih baru dari yang terpasang. */
        void onResult(boolean newer, String latestVersion,
                      String downloadUrl, String message);
    }

    private static final String PREFS = "natascrape-settings";
    private static final String KEY_LAST_CHECK = "last_update_check";
    private static final long AUTO_INTERVAL_MS = 24L * 60 * 60 * 1000;
    private static final String API_URL =
            "https://api.github.com/repos/Nataslamet/NataScrape/releases/latest";
    private static final String LATEST_URL =
            "https://github.com/Nataslamet/NataScrape/releases/latest";
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 5000;
    private static final long TOTAL_DEADLINE_MS = 15000;
    private static final int MAX_BODY_BYTES = 512 * 1024;
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private UpdateChecker() {
    }

    /** True bila cek otomatis sudah waktunya (sekali sehari). */
    public static boolean autoCheckDue(Context context) {
        long last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_CHECK, 0);
        return System.currentTimeMillis() - last >= AUTO_INTERVAL_MS;
    }

    public static void check(final Context context, final boolean manual,
                             final Callback callback) {
        if (!RUNNING.compareAndSet(false, true)) {
            // Sudah ada cek berjalan; jangan tumpuk thread/koneksi.
            post(callback, false, "", "",
                    "Cek update sedang berjalan, tunggu sebentar ya.");
            return;
        }
        final String current = currentVersion(context);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String latest = "";
                String downloadUrl = "";
                String error = "";
                long deadline = System.currentTimeMillis()
                        + TOTAL_DEADLINE_MS;
                try {
                    try {
                        String[] api = latestFromApi(deadline);
                        latest = api[0];
                        downloadUrl = api[1];
                    } catch (Exception e) {
                        error = shortError(e);
                    }
                    if (latest.isEmpty()
                            && System.currentTimeMillis() < deadline) {
                        try {
                            latest = latestTagFromRedirect(deadline);
                            if (!latest.isEmpty()) {
                                downloadUrl = apkUrl(latest);
                                error = "";
                            }
                        } catch (Exception e) {
                            if (error.isEmpty()) error = shortError(e);
                        }
                    }
                } catch (Throwable t) {
                    if (error.isEmpty()) error = shortError(t);
                } finally {
                    RUNNING.set(false);
                }
                // Catat waktu cek apa pun hasilnya, supaya cek
                // otomatis tidak mengulang tiap aplikasi dibuka
                // saat jaringan sedang jelek. Cek manual tetap bisa.
                try {
                    SharedPreferences prefs = context.getSharedPreferences(
                            PREFS, Context.MODE_PRIVATE);
                    prefs.edit().putLong(KEY_LAST_CHECK,
                            System.currentTimeMillis()).apply();
                } catch (Exception ignored) {
                }
                boolean newer = !latest.isEmpty()
                        && compareVersions(latest, current) > 0;
                String message;
                if (latest.isEmpty()) {
                    message = "Gagal cek update"
                            + (error.isEmpty() ? "." : " (" + error + ").")
                            + " Cek koneksi lalu pencet Coba lagi.";
                } else if (newer) {
                    message = "Ada versi baru: NataScrape v" + latest
                            + " (terpasang v" + current + ").";
                } else {
                    message = "Sudah versi terbaru (v" + current + ").";
                }
                post(callback, newer, latest,
                        newer ? downloadUrl : "", message);
            }
        }).start();
    }

    private static void post(final Callback callback, final boolean newer,
                             final String latest, final String url,
                             final String message) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                callback.onResult(newer, latest, url, message);
            }
        });
    }

    /** Sisa waktu sampai deadline, dibatasi timeout per koneksi. */
    private static int budget(long deadline, int capMs) {
        long left = deadline - System.currentTimeMillis();
        if (left <= 0) return 1;
        return (int) Math.min(capMs, Math.max(1000, left));
    }

    /** @return {versi, url APK} dari API GitHub. */
    private static String[] latestFromApi(long deadline) throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(API_URL).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(budget(deadline, CONNECT_TIMEOUT_MS));
        conn.setReadTimeout(budget(deadline, READ_TIMEOUT_MS));
        conn.setRequestProperty("User-Agent", "NataScrape-Android");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        try {
            int status = conn.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("API GitHub HTTP " + status
                        + (status == 403 ? ", kena batas rate limit" : ""));
            }
            String body = readBounded(conn.getInputStream());
            JSONObject json = new JSONObject(body);
            String latest = stripV(json.optString("tag_name"));
            String downloadUrl = "";
            JSONArray assets = json.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) continue;
                    if (asset.optString("name").toLowerCase()
                            .endsWith(".apk")) {
                        downloadUrl = asset.optString(
                                "browser_download_url");
                        break;
                    }
                }
            }
            if (downloadUrl.isEmpty() && !latest.isEmpty()) {
                downloadUrl = apkUrl(latest);
            }
            return new String[]{latest, downloadUrl};
        } finally {
            conn.disconnect();
        }
    }

    private static String latestTagFromRedirect(long deadline)
            throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(LATEST_URL).openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(budget(deadline, CONNECT_TIMEOUT_MS));
        conn.setReadTimeout(budget(deadline, READ_TIMEOUT_MS));
        conn.setRequestProperty("User-Agent", "NataScrape-Android");
        try {
            int status = conn.getResponseCode();
            String location = conn.getHeaderField("Location");
            if (location == null || location.isEmpty()) {
                throw new IllegalStateException(
                        "redirect GitHub HTTP " + status + " tanpa tujuan");
            }
            int marker = location.lastIndexOf("/tag/");
            if (marker < 0) {
                throw new IllegalStateException(
                        "redirect GitHub tidak menunjuk tag rilis");
            }
            return stripV(location.substring(marker + 5).trim());
        } finally {
            conn.disconnect();
        }
    }

    private static String apkUrl(String version) {
        return "https://github.com/Nataslamet/NataScrape/releases/download/v"
                + version + "/NataScrape-v" + version + ".apk";
    }

    private static String readBounded(InputStream in) throws Exception {
        if (in == null) return "";
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > MAX_BODY_BYTES) break;
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    private static String shortError(Throwable t) {
        if (t instanceof SocketTimeoutException) {
            return "koneksi ke GitHub timeout";
        }
        String message = t.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return t.getClass().getSimpleName();
        }
        message = message.trim();
        return message.length() > 90
                ? message.substring(0, 90) + "..." : message;
    }

    static String currentVersion(Context context) {
        try {
            String version = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            return version == null ? "" : version;
        } catch (Exception e) {
            return "";
        }
    }

    static String stripV(String version) {
        if (version == null) return "";
        String cleaned = version.trim();
        if (cleaned.startsWith("v") || cleaned.startsWith("V")) {
            cleaned = cleaned.substring(1);
        }
        return cleaned;
    }

    /**
     * Bandingkan versi "1.6.1" vs "1.6.0": positif bila a lebih baru.
     * Bagian non-angka diabaikan, jumlah bagian boleh beda.
     */
    static int compareVersions(String a, String b) {
        String[] partsA = stripV(a).split("\\.");
        String[] partsB = stripV(b).split("\\.");
        int length = Math.max(partsA.length, partsB.length);
        for (int i = 0; i < length; i++) {
            int valueA = i < partsA.length ? leadingNumber(partsA[i]) : 0;
            int valueB = i < partsB.length ? leadingNumber(partsB[i]) : 0;
            if (valueA != valueB) return valueA - valueB;
        }
        return 0;
    }

    private static int leadingNumber(String part) {
        int end = 0;
        while (end < part.length() && Character.isDigit(part.charAt(end))) {
            end++;
        }
        if (end == 0) return 0;
        try {
            return Integer.parseInt(part.substring(0, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
