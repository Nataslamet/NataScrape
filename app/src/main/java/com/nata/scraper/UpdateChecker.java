package com.nata.scraper;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Cek update dari rilis GitHub Nataslamet/NataScrape (v1.3.0).
 * Jalur utama API publik releases/latest; bila API membatasi
 * (rate limit 403, terbukti dari VM riset 18 Des 2026), cadangan
 * membaca redirect github.com/.../releases/latest yang menunjuk
 * tag terbaru, dan URL APK mengikuti pola nama rilis kita
 * (NataScrape-vX.Y.Z.apk). Cek otomatis paling sering sekali
 * sehari dan diam saja bila gagal; cek manual melaporkan hasil.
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
        final String current = currentVersion(context);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String latest = "";
                String downloadUrl = "";
                String error = "";
                try {
                    Http.Response response = new Http().getApi(API_URL);
                    if (response.ok()) {
                        JSONObject json = new JSONObject(response.body);
                        latest = stripV(json.optString("tag_name"));
                        JSONArray assets = json.optJSONArray("assets");
                        if (assets != null) {
                            for (int i = 0; i < assets.length(); i++) {
                                JSONObject asset = assets.optJSONObject(i);
                                if (asset == null) continue;
                                String name = asset.optString("name");
                                if (name.toLowerCase().endsWith(".apk")) {
                                    downloadUrl = asset.optString(
                                            "browser_download_url");
                                    break;
                                }
                            }
                        }
                        if (downloadUrl.isEmpty()) {
                            downloadUrl = json.optString("html_url");
                        }
                    } else {
                        error = "API GitHub HTTP " + response.status;
                    }
                } catch (Exception e) {
                    error = e.getMessage() == null
                            ? e.getClass().getSimpleName() : e.getMessage();
                }
                if (latest.isEmpty()) {
                    // Cadangan: redirect releases/latest -> tag terbaru.
                    try {
                        latest = latestTagFromRedirect();
                        if (!latest.isEmpty()) {
                            downloadUrl = "https://github.com/Nataslamet/"
                                    + "NataScrape/releases/download/v"
                                    + latest + "/NataScrape-v" + latest
                                    + ".apk";
                            error = "";
                        }
                    } catch (Exception e) {
                        if (error.isEmpty()) {
                            error = e.getMessage() == null
                                    ? e.getClass().getSimpleName()
                                    : e.getMessage();
                        }
                    }
                }
                SharedPreferences prefs = context.getSharedPreferences(
                        PREFS, Context.MODE_PRIVATE);
                prefs.edit().putLong(KEY_LAST_CHECK,
                        System.currentTimeMillis()).apply();

                final boolean newer = !latest.isEmpty()
                        && compareVersions(latest, current) > 0;
                final String latestFinal = latest;
                final String urlFinal = downloadUrl;
                final String message;
                if (latest.isEmpty()) {
                    message = "Gagal cek update"
                            + (error.isEmpty() ? "." : " (" + error + ").")
                            + " Cek koneksi lalu coba lagi.";
                } else if (newer) {
                    message = "Ada versi baru: NataScrape v" + latest
                            + " (terpasang v" + current + ").";
                } else {
                    message = "Sudah versi terbaru (v" + current + ").";
                }
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        callback.onResult(newer, latestFinal, urlFinal,
                                message);
                    }
                });
            }
        }).start();
    }

    private static String latestTagFromRedirect() throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(LATEST_URL).openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", Http.UA_DESKTOP);
        try {
            String location = conn.getHeaderField("Location");
            if (location == null) return "";
            int marker = location.lastIndexOf("/tag/");
            if (marker < 0) return "";
            return stripV(location.substring(marker + 5).trim());
        } finally {
            conn.disconnect();
        }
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
     * Bandingkan versi "1.3.0" vs "1.2.0": positif bila a lebih baru.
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
