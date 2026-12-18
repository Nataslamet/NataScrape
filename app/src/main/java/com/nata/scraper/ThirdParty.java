package com.nata.scraper;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Jalur cadangan pihak ketiga (kayak Mori), pilihan user 18 Des 2026.
 *
 * Hanya dipakai kalau scraping langsung gagal, dan hanya untuk layanan
 * yang terbukti merespons tanpa API key/login dari VM riset:
 * TikTok via TikWM (www.tikwm.com/api). Instagram TIDAK punya jalur
 * pihak ketiga di sini: kandidat SnapInsta/FastDL/InDown/Cobalt tidak
 * terbukti dari VM (koneksi ditutup / butuh auth), jadi tidak dikarang.
 *
 * Konsekuensi privasi: link yang dianalisis + IP HP terkirim ke server
 * layanan itu. Bisa dimatikan lewat saklar di layar utama.
 */
public final class ThirdParty {

    private static final String PREFS = "natascrape-settings";
    private static final String KEY_ENABLED = "third_party_fallback";

    private ThirdParty() {
    }

    /** Default nyala sesuai pilihan Nata; saklar di UI bisa mematikan. */
    public static boolean isEnabled(Context context) {
        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    /**
     * TikTok via TikWM. Melempar ScrapeException dengan log gabungan
     * (log jalur langsung + log pihak ketiga) kalau gagal juga.
     */
    public static Models.ScrapeResult tiktokViaTikwm(
            String url, Models.ScrapeException directError)
            throws Models.ScrapeException {
        Models.ScrapeResult result = new Models.ScrapeResult("TikTok", url);
        if (directError != null) result.log.addAll(directError.log);
        result.addLog("Jalur langsung gagal, mencoba server pihak ketiga "
                + "TikWM (link dikirim ke server mereka)");
        try {
            String api = "https://www.tikwm.com/api/?hd=1&url="
                    + URLEncoder.encode(url, "UTF-8");
            Http.Response resp = new Http().getApi(api);
            result.addLog("TikWM HTTP " + resp.status);
            if (!resp.ok()) {
                throw new IllegalStateException("HTTP " + resp.status);
            }
            JSONObject json = new JSONObject(resp.body);
            int code = json.optInt("code", -1);
            JSONObject data = json.optJSONObject("data");
            if (code != 0 || data == null) {
                throw new IllegalStateException("TikWM code " + code
                        + " " + json.optString("msg"));
            }
            result.title = data.optString("title");
            JSONObject author = data.optJSONObject("author");
            if (author != null) {
                String nick = author.optString("nickname");
                String unique = author.optString("unique_id");
                result.author = nick.isEmpty() ? unique
                        : (unique.isEmpty() ? nick : nick + " (@" + unique + ")");
            }
            result.thumbnail = data.optString("cover");
            long duration = data.optLong("duration", -1);
            result.durationSec = duration > 0 ? duration : -1;
            result.note = "Hasil via server pihak ketiga (TikWM) — "
                    + "link dikirim ke server mereka.";

            Set<String> seen = new HashSet<>();
            addOption(result, seen, data.optString("hdplay"),
                    "Video MP4 • HD (diklaim tanpa watermark oleh TikWM)",
                    Models.Kind.VIDEO, "mp4");
            addOption(result, seen, data.optString("play"),
                    "Video MP4 • standar (diklaim tanpa watermark oleh TikWM)",
                    Models.Kind.VIDEO, "mp4");
            addOption(result, seen, data.optString("wmplay"),
                    "Video MP4 • versi watermark (dari TikWM)",
                    Models.Kind.VIDEO, "mp4");
            addOption(result, seen, data.optString("music"),
                    "Audio MP3 • musik latar (dari TikWM)",
                    Models.Kind.AUDIO, "mp3");
            // Slide foto: images[] bila ada.
            org.json.JSONArray images = data.optJSONArray("images");
            if (images != null) {
                for (int i = 0; i < images.length(); i++) {
                    String img = images.optString(i);
                    if (!img.isEmpty() && seen.add(img)) {
                        result.options.add(new Models.MediaOption(
                                "Foto " + (i + 1) + " (dari TikWM)", img,
                                Models.Kind.IMAGE, "jpg", false,
                                "https://www.tikwm.com/"));
                    }
                }
            }
            if (result.options.isEmpty()) {
                throw new IllegalStateException(
                        "respons TikWM tanpa URL media");
            }
            result.addLog("TikWM berhasil: " + result.options.size()
                    + " pilihan media");
            return result;
        } catch (Exception e) {
            result.addLog("TikWM gagal: " + e.getMessage());
            String directMsg = directError == null ? ""
                    : directError.getMessage() + " ";
            throw new Models.ScrapeException("TikTok", url,
                    directMsg + "Jalur cadangan pihak ketiga (TikWM) juga "
                            + "gagal (" + e.getMessage() + "). Coba lagi "
                            + "nanti, atau pakai NataDL untuk link ini.",
                    result.log);
        }
    }

    private static void addOption(Models.ScrapeResult result, Set<String> seen,
                                  String media, String label,
                                  Models.Kind kind, String ext) {
        if (media == null || media.isEmpty()) return;
        String absolute = media.startsWith("/")
                ? "https://www.tikwm.com" + media : media;
        if (!seen.add(absolute)) return;
        result.options.add(new Models.MediaOption(label, absolute, kind, ext,
                false, "https://www.tikwm.com/"));
    }

    /** Label ukuran file ramah, dipakai label varian TikTok langsung. */
    static String sizeLabel(long bytes) {
        if (bytes <= 0) return "";
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }
}
