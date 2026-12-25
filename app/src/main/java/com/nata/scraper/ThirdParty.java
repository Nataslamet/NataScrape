package com.nata.scraper;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jalur cadangan pihak ketiga (kayak Mori), pilihan user 18 Des 2026.
 * Hanya dipakai kalau scraping langsung gagal, dan hanya layanan yang
 * terbukti merespons tanpa API key/login dari VM riset (18 Des 2026,
 * URL media dicek range 200/206):
 * - TikTok: TikWM -> FreeAPI (sumbernya sendiri TikWM) -> Cobalt publik
 *   (co.otomir23.me) -> SSSTik. SaveReelsFast TikTok tidak dipakai (media 403).
 * - Instagram: FastDL (fastdl.to) -> InDown (indown.net) -> Cobalt
 *   publik. FastDL/InDown adalah dua server yang dipakai Mori;
 *   endpoint form AJAX mereka (POST /api/ajaxSearch dengan token
 *   k_exp/k_token dari halaman form) terbukti dari VM 18 Des 2026
 *   untuk reel DhDZ4JSzXCV + Dd1GJ6QybLi (media range 206 video/mp4).
 *   Halaman/embed IG langsung shell kosong, FreeAPI 500.
 * - Facebook: SaveReelsFast -> Cobalt publik -> SnapSave.
 * - X: FxTwitter -> Cobalt publik -> TVD -> Tweeload -> SaveTWT.
 * - Reddit: RapidSave bila jalur langsung gagal.
 * Tidak terbukti, tidak diimplementasi: TiklyDown, Douyin.wtf,
 * TikMate, LoveTik, SnapTik, SnapInsta/SaveIG,
 * cobaltapi.cjs.nz, vx/ddinstagram.
 * Privasi: link + IP HP terkirim ke server layanan itu; saklar di
 * Pengaturan bisa mematikan; hasil dilabeli layanan yang dipakai.
 */
public final class ThirdParty {

    private static final String PREFS = "natascrape-settings";
    private static final String KEY_ENABLED = "third_party_fallback";
    private static final String COBALT = "https://co.otomir23.me/";

    private ThirdParty() {
    }

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    public static Models.ScrapeResult tiktokChain(
            final String url, Models.ScrapeException directError)
            throws Models.ScrapeException {
        final Chain chain = new Chain("TikTok", url, directError);
        Models.ScrapeResult r = chain.tryService("TikWM", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return tiktokViaTikwm(url, chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("FreeAPI", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return tiktokViaFreeApi(url, chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("Cobalt publik", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return viaCobalt(url, chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("SSSTik", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return Scrapr.tiktokSsstik(url, chain.result);
            }
        });
        if (r != null) return r;
        throw chain.failure("Coba lagi nanti, atau pakai NataDL untuk link ini.");
    }

    public static Models.ScrapeResult instagramChain(
            final String url, Models.ScrapeException directError)
            throws Models.ScrapeException {
        final Chain chain = new Chain("Instagram (beta)", url, directError);
        Models.ScrapeResult r = chain.tryService("FastDL", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return instagramViaKsearch("fastdl.to", "FastDL", url,
                        chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("InDown", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return instagramViaKsearch("indown.net", "InDown", url,
                        chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("Cobalt publik",
                new Service() {
                    @Override public Models.ScrapeResult run() throws Exception {
                        return viaCobalt(url, chain.result);
                    }
                });
        if (r != null) return r;
        throw chain.failure("Coba postingan publik lain, atau pakai NataDL.");
    }

    public static Models.ScrapeResult facebookChain(
            final String url, Models.ScrapeException directError)
            throws Models.ScrapeException {
        final Chain chain = new Chain("Facebook", url, directError);
        Models.ScrapeResult r = chain.tryService("SaveReelsFast",
                new Service() {
                    @Override public Models.ScrapeResult run() throws Exception {
                        return facebookViaSaveReelsFast(url, chain.result);
                    }
                });
        if (r != null) return r;
        r = chain.tryService("Cobalt publik", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return viaCobalt(url, chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("SnapSave", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return Scrapr.facebookSnapsave(url, chain.result);
            }
        });
        if (r != null) return r;
        throw chain.failure("Coba lagi nanti, atau pakai NataDL untuk link ini.");
    }

    public static Models.ScrapeResult xChain(
            final String url, Models.ScrapeException directError)
            throws Models.ScrapeException {
        final Chain chain = new Chain("X/Twitter", url, directError);
        Models.ScrapeResult r = chain.tryService("FxTwitter", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return xViaFxTwitter(url, chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("Cobalt publik", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return viaCobalt(url, chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("TVD", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return Scrapr.xTvd(url, chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("Tweeload", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return Scrapr.xTweeload(url, chain.result);
            }
        });
        if (r != null) return r;
        r = chain.tryService("SaveTWT", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return Scrapr.xSavetwt(url, chain.result);
            }
        });
        if (r != null) return r;
        throw chain.failure("Coba lagi nanti, atau pakai NataDL untuk link ini.");
    }

    public static Models.ScrapeResult redditChain(
            final String url, Models.ScrapeException directError)
            throws Models.ScrapeException {
        final Chain chain = new Chain("Reddit", url, directError);
        Models.ScrapeResult r = chain.tryService("RapidSave", new Service() {
            @Override public Models.ScrapeResult run() throws Exception {
                return Scrapr.redditRapidsave(url, chain.result);
            }
        });
        if (r != null) return r;
        throw chain.failure("Coba lagi nanti, atau pakai NataDL untuk link ini.");
    }

    private interface Service {
        Models.ScrapeResult run() throws Exception;
    }

    private static final class Chain {
        final Models.ScrapeResult result;
        final Models.ScrapeException directError;
        final List<String> failures = new ArrayList<>();

        Chain(String platform, String url,
              Models.ScrapeException directError) {
            this.result = new Models.ScrapeResult(platform, url);
            this.directError = directError;
            if (directError != null) result.log.addAll(directError.log);
        }

        Models.ScrapeResult tryService(String name, Service service) {
            result.addLog("Jalur langsung gagal, mencoba server pihak "
                    + "ketiga " + name + " (link dikirim ke server mereka)");
            try {
                Models.ScrapeResult r = service.run();
                if (r.options.isEmpty()) {
                    throw new IllegalStateException("respons tanpa URL media");
                }
                result.addLog(name + " berhasil: " + r.options.size()
                        + " pilihan media");
                return r;
            } catch (Exception e) {
                result.addLog(name + " gagal: " + e.getMessage());
                failures.add(name + " (" + e.getMessage() + ")");
                return null;
            }
        }

        Models.ScrapeException failure(String advice) {
            String directMsg = directError == null ? ""
                    : directError.getMessage() + " ";
            StringBuilder sb = new StringBuilder(directMsg);
            sb.append("Jalur cadangan pihak ketiga juga gagal: ");
            for (int i = 0; i < failures.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(failures.get(i));
            }
            sb.append(". ").append(advice);
            return new Models.ScrapeException(result.platform,
                    result.sourceUrl, sb.toString(), result.log);
        }
    }

    private static Models.ScrapeResult tiktokViaTikwm(
            String url, Models.ScrapeResult result) throws Exception {
        Http.Response resp = new Http().getApi(
                "https://www.tikwm.com/api/?hd=1&url="
                        + URLEncoder.encode(url, "UTF-8"));
        result.addLog("TikWM HTTP " + resp.status);
        if (!resp.ok()) throw new IllegalStateException("HTTP " + resp.status);
        JSONObject json = new JSONObject(resp.body);
        JSONObject data = json.optJSONObject("data");
        if (json.optInt("code", -1) != 0 || data == null) {
            throw new IllegalStateException("TikWM code "
                    + json.optInt("code", -1) + " " + json.optString("msg"));
        }
        result.title = data.optString("title");
        JSONObject author = data.optJSONObject("author");
        if (author != null) {
            String nick = author.optString("nickname");
            String unique = author.optString("unique_id");
            result.author = nick.isEmpty() ? unique
                    : (unique.isEmpty() ? nick : nick + " (@" + unique + ")");
            result.username = unique;
        }
        result.thumbnail = data.optString("cover");
        long duration = data.optLong("duration", -1);
        result.durationSec = duration > 0 ? duration : -1;
        result.note = "Hasil via server pihak ketiga (TikWM) — "
                + "link dikirim ke server mereka.";
        // Post foto/foto live: TikWM memberi duration 0, semua size
        // video 0, images terisi, dan play/hdplay/wmplay menunjuk
        // file audio yang sama dengan music (terbukti VM 18 Des 2026
        // untuk @mecaa1aa/photo/7706717429212204306; di HP hasilnya
        // suara layar hitam). Pilihan video seperti itu tidak layak
        // ditawarkan: sembunyikan, ganti komposit foto+audio.
        JSONArray tikwmImages = data.optJSONArray("images");
        boolean photoPost = tikwmImages != null && tikwmImages.length() > 0
                && (duration <= 0
                        || (data.optLong("size", 0) == 0
                                && data.optLong("hd_size", 0) == 0
                                && data.optLong("wm_size", 0) == 0));
        if (photoPost) {
            result.addLog("TikWM: post foto terdeteksi (duration "
                    + duration + ", size video 0, " + tikwmImages.length()
                    + " foto); pilihan Video MP4 TikWM disembunyikan "
                    + "(isinya audio layar hitam)");
            result.note = "Hasil via server pihak ketiga (TikWM) — "
                    + "link dikirim ke server mereka. Post foto: video "
                    + "gerak foto live tidak tersedia dari TikWM, jadi "
                    + "MP4-nya dibuat dari foto diam + audio di HP.";
        }
        // TikWM tidak memberi width/height, hanya ukuran file, dan
        // hdplay tidak selalu lebih besar (uji: hd 1,92 MB < play
        // 1,96 MB). Urutkan + labeli dari ukuran nyata, tanpa angka
        // resolusi karangan ("1280p" untuk portrait 720x1280).
        List<Object[]> videos = new ArrayList<>();
        videos.add(new Object[]{data.optString("hdplay"),
                data.optLong("hd_size", 0),
                "HD (diklaim tanpa watermark oleh TikWM)"});
        videos.add(new Object[]{data.optString("play"),
                data.optLong("size", 0),
                "standar (diklaim tanpa watermark oleh TikWM)"});
        videos.add(new Object[]{data.optString("wmplay"),
                data.optLong("wm_size", 0),
                "versi watermark (dari TikWM)"});
        Collections.sort(videos, new Comparator<Object[]>() {
            @Override public int compare(Object[] a, Object[] b) {
                return Long.compare((Long) b[1], (Long) a[1]);
            }
        });
        Set<String> seen = new HashSet<>();
        if (!photoPost) {
            for (Object[] v : videos) {
                // Ukuran 0 + durasi 0 = bukan video nyata, lewati juga
                // di luar deteksi post foto di atas.
                if (duration <= 0 && (Long) v[1] == 0) continue;
                String size = sizeLabel((Long) v[1]);
                addOption(result, seen, (String) v[0],
                        "Video MP4 • " + v[2] + (size.isEmpty() ? "" : " • " + size),
                        Models.Kind.VIDEO, "mp4", "https://www.tikwm.com/");
            }
        }
        String music = absolutize(data.optString("music"));
        JSONArray images = tikwmImages;
        // (diperkaya ukuran di bawah setelah opsi foto terkumpul)
        String firstPhoto = "";
        java.util.List<String> photoUrls = new java.util.ArrayList<>();
        if (images != null) {
            for (int i = 0; i < images.length(); i++) {
                String img = absolutize(images.optString(i));
                if (!img.isEmpty() && seen.add(img)) {
                    if (firstPhoto.isEmpty()) firstPhoto = img;
                    photoUrls.add(img);
                    Models.MediaOption option = new Models.MediaOption(
                            "Foto diam " + (i + 1) + " (dari TikWM)", img,
                            Models.Kind.IMAGE, "jpg", false,
                            "https://www.tikwm.com/");
                    option.thumbnailUrl = img;
                    result.options.add(option);
                }
            }
        }
        if (photoPost && !firstPhoto.isEmpty() && !music.isEmpty()) {
            boolean slideshow = photoUrls.size() > 1;
            Models.MediaOption composite = new Models.MediaOption(
                    slideshow
                            ? "Slideshow " + photoUrls.size()
                                    + " foto + audio (MP4 dibuat di HP, "
                                    + "bukan foto live ori)"
                            : "Foto + audio (MP4 dibuat di HP, "
                                    + "bukan foto live gerak)",
                    firstPhoto, Models.Kind.VIDEO, "mp4", false,
                    "https://www.tikwm.com/");
            composite.compositeImageUrl = firstPhoto;
            composite.compositeImageUrls.addAll(photoUrls);
            composite.compositeAudioUrl = music;
            composite.thumbnailUrl = firstPhoto;
            result.options.add(0, composite);
        }
        addOption(result, seen, data.optString("music"),
                "Audio MP3 • musik latar (dari TikWM)",
                Models.Kind.AUDIO, "mp3", "https://www.tikwm.com/");
        enrichImageOptions(result);
        return result;
    }

    private static Models.ScrapeResult tiktokViaFreeApi(
            String url, Models.ScrapeResult result) throws Exception {
        Http.Response resp = new Http().getApi(
                "https://freeapi.pro/api/alldl?url="
                        + URLEncoder.encode(url, "UTF-8"));
        result.addLog("FreeAPI HTTP " + resp.status);
        JSONObject json = new JSONObject(resp.body);
        JSONObject info = json.optJSONObject("mediaInfo");
        if (!json.optBoolean("success") || info == null) {
            throw new IllegalStateException("FreeAPI: "
                    + json.optString("message", "gagal"));
        }
        result.title = info.optString("title");
        result.username = firstNonEmpty(info.optString("username"),
                firstNonEmpty(info.optString("author"),
                        info.optString("uploader")));
        result.thumbnail = info.optString("thumbnail");
        String source = info.optString("source");
        result.note = "Hasil via server pihak ketiga (FreeAPI"
                + (source.isEmpty() ? "" : ", sumber " + source)
                + ") — link dikirim ke server mereka.";
        Set<String> seen = new HashSet<>();
        String videoUrl = absolutize(info.optString("videoUrl"));
        String musicUrl = absolutize(info.optString("musicUrl"));
        // Post foto: FreeAPI (sumbernya TikWM) memberi videoUrl yang
        // sama persis dengan musicUrl dan duration kosong — itu file
        // audio layar hitam, bukan video. Sembunyikan, ganti
        // komposit foto (cover) + audio yang dibuat di HP.
        boolean photoPost = !videoUrl.isEmpty()
                && videoUrl.equals(musicUrl);
        if (photoPost) {
            result.addLog("FreeAPI: post foto terdeteksi (videoUrl = "
                    + "musicUrl); pilihan Video MP4 disembunyikan "
                    + "(isinya audio layar hitam)");
            String cover = absolutize(firstNonEmpty(
                    info.optString("coverImage"), info.optString("thumbnail")));
            if (!cover.isEmpty()) {
                Models.MediaOption composite = new Models.MediaOption(
                        "Foto + audio (MP4 dibuat di HP, bukan foto live gerak)",
                        cover, Models.Kind.VIDEO, "mp4", false,
                        "https://www.tiktok.com/");
                composite.compositeImageUrl = cover;
                composite.compositeAudioUrl = musicUrl;
                composite.thumbnailUrl = cover;
                result.options.add(composite);
                Models.MediaOption photo = new Models.MediaOption(
                        "Foto diam (dari FreeAPI)", cover,
                        Models.Kind.IMAGE, "jpg", false,
                        "https://www.tiktok.com/");
                photo.thumbnailUrl = cover;
                result.options.add(photo);
                seen.add(cover);
            }
            result.note = "Hasil via server pihak ketiga (FreeAPI"
                    + (source.isEmpty() ? "" : ", sumber " + source)
                    + ") — link dikirim ke server mereka. Post foto: "
                    + "video gerak foto live tidak tersedia, jadi "
                    + "MP4-nya dibuat dari foto diam + audio di HP.";
        } else {
            addOption(result, seen, info.optString("videoUrl"),
                    "Video MP4 (dari FreeAPI, watermark belum terverifikasi)", Models.Kind.VIDEO, "mp4",
                    "https://www.tiktok.com/");
        }
        addOption(result, seen, info.optString("musicUrl"),
                "Audio MP3 • musik latar (dari FreeAPI)",
                Models.Kind.AUDIO, "mp3", "https://www.tiktok.com/");
        return result;
    }

    /**
     * FastDL (fastdl.to) / InDown (indown.net): dua server IG yang
     * dipakai Mori. Alurnya meniru form publik situsnya sendiri:
     * GET halaman form untuk mengambil k_url_search/k_exp/k_token,
     * lalu POST form AJAX (k_exp, k_token, q, t, lang, v, html).
     * Respons JSON berisi potongan HTML download-box dengan tautan
     * "Download Video"/"Download Image" ke CDN mereka. Terbukti dari
     * VM 18 Des 2026 untuk dua reel contoh (range 206 video/mp4).
     */
    private static Models.ScrapeResult instagramViaKsearch(
            String host, String label, String url,
            Models.ScrapeResult result) throws Exception {
        Http http = new Http();
        String home = "https://" + host + "/en";
        Http.Response page = http.get(home, Http.UA_MOBILE, null);
        result.addLog(label + " halaman form HTTP " + page.status);
        String searchUrl = formVar(page.body, "k_url_search");
        String exp = formVar(page.body, "k_exp");
        String token = formVar(page.body, "k_token");
        String lang = formVar(page.body, "k_lang");
        if (searchUrl.isEmpty() || token.isEmpty()) {
            throw new IllegalStateException(label
                    + ": token form tidak ditemukan di halaman (HTTP "
                    + page.status + ", " + page.body.length() + " char)");
        }
        String form = "k_exp=" + URLEncoder.encode(exp, "UTF-8")
                + "&k_token=" + URLEncoder.encode(token, "UTF-8")
                + "&q=" + URLEncoder.encode(url, "UTF-8")
                + "&t=&lang=" + URLEncoder.encode(
                        lang.isEmpty() ? "en" : lang, "UTF-8")
                + "&v=v2&html=";
        Http.Response resp = http.postForm(searchUrl, form, home,
                "https://" + host);
        result.addLog(label + " ajaxSearch HTTP " + resp.status
                + " (" + resp.body.length() + " char)");
        JSONObject json;
        try {
            json = new JSONObject(resp.body);
        } catch (Exception e) {
            throw new IllegalStateException(label + " HTTP " + resp.status
                    + " respons bukan JSON: " + snippet(resp.body));
        }
        String status = json.optString("status");
        String data = json.optString("data");
        if (!"ok".equals(status) || data.isEmpty()) {
            throw new IllegalStateException(label + " status " + status
                    + ": " + snippet(data.isEmpty() ? resp.body : data));
        }
        parseFastDlData(data, label, home, result);
        if (result.options.isEmpty()) {
            throw new IllegalStateException(label
                    + ": respons ok tapi tanpa tautan media: "
                    + snippet(data));
        }
        result.note = "Hasil via server pihak ketiga (" + label + " "
                + host + ") \u2014 link dikirim ke server mereka.";
        enrichImageOptions(result);
        return result;
    }

    /**
     * Parse HTML hasil FastDL/InDown jadi opsi (dipisah supaya bisa
     * dites fixture tanpa jaringan, v1.8.6).
     * Carousel: satu <img> per foto sejajar tautan Download Image
     * (terbukti VM 18 Des 2026). Story campuran (video Nata
     * 25 Des 2026): urutannya Foto, Thumbnail, Video, Thumbnail,
     * Video... — Thumbnail adalah cover video SESUDAHNYA.
     * Perbaikan v1.8.6: opsi Thumbnail memakai gambarnya sendiri
     * sebagai thumbnailUrl (dulu dikecualikan, preview kartu jatuh
     * ke foto pertama), video memakai cover Thumbnail sebelumnya,
     * dan penomoran Foto tidak lagi ikut menghitung Thumbnail.
     */
    public static void parseFastDlData(String data, String label, String home,
                                Models.ScrapeResult result) {
        List<String> thumbs = new ArrayList<>();
        Matcher thumb = Pattern.compile(
                "<img[^>]+src=\"([^\"]+)\"").matcher(data);
        while (thumb.find()) thumbs.add(unescapeHtml(thumb.group(1)));
        if (!thumbs.isEmpty()) result.thumbnail = thumbs.get(0);
        Set<String> seen = new HashSet<>();
        Matcher links = Pattern.compile(
                "<a[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                Pattern.DOTALL).matcher(data);
        int videoNo = 0, imageNo = 0;
        String lastThumbnail = "";
        // Pairing <img> ke Foto hanya aman di carousel murni;
        // campuran video/thumbnail bisa menggeser pasangan
        // (temuan reviewer v1.8.6) — foto jatuh ke URL-nya sendiri.
        String lower = data.toLowerCase(Locale.US);
        boolean mixed = lower.contains("download video")
                || lower.contains("download thumbnail");
        while (links.find()) {
            String href = unescapeHtml(links.group(1));
            String text = links.group(2).replaceAll("<[^>]+>", " ")
                    .replaceAll("\\s+", " ").trim()
                    .toLowerCase(Locale.US);
            if (!href.startsWith("http") || !seen.add(href)) continue;
            if (text.contains("video")) {
                videoNo++;
                Models.MediaOption option = new Models.MediaOption(
                        "Video MP4" + (videoNo > 1 ? " " + videoNo : "")
                                + " (dari " + label + ")",
                        href, Models.Kind.VIDEO, "mp4", false, home);
                if (!lastThumbnail.isEmpty()) {
                    option.thumbnailUrl = lastThumbnail;
                    lastThumbnail = "";
                }
                result.options.add(option);
            } else if (text.contains("thumbnail")) {
                Models.MediaOption option = new Models.MediaOption(
                        "Thumbnail (dari " + label + ")",
                        href, Models.Kind.IMAGE, "jpg", false, home);
                option.thumbnailUrl = href;
                lastThumbnail = href;
                result.options.add(option);
            } else if (text.contains("image") || text.contains("photo")) {
                imageNo++;
                Models.MediaOption option = new Models.MediaOption(
                        "Foto " + imageNo + " (dari " + label + ")",
                        href, Models.Kind.IMAGE, "jpg", false, home);
                if (!mixed && imageNo - 1 < thumbs.size()) {
                    option.thumbnailUrl = thumbs.get(imageNo - 1);
                }
                lastThumbnail = "";
                result.options.add(option);
            }
        }
    }

    private static String formVar(String html, String name) {
        Matcher m = Pattern.compile(name + "=\"([^\"]*)\"").matcher(html);
        return m.find() ? m.group(1) : "";
    }

    private static String unescapeHtml(String text) {
        return text.replace("&amp;", "&").replace("&#38;", "&")
                .replace("&quot;", "\"").replace("&#039;", "'");
    }

    /** Potongan pesan error untuk log: tanpa URL, maks 160 char. */
    private static String snippet(String text) {
        String clean = text.replaceAll("<[^>]+>", " ")
                .replaceAll("https?://\\S+", "<url>")
                .replaceAll("\\s+", " ").trim();
        return clean.length() > 160 ? clean.substring(0, 160) + "..." : clean;
    }

    private static Models.ScrapeResult viaCobalt(
            String url, Models.ScrapeResult result) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("url", url);
        Http.Response resp = new Http().postJson(COBALT, payload.toString());
        result.addLog("Cobalt publik HTTP " + resp.status);
        JSONObject json = new JSONObject(resp.body);
        String status = json.optString("status");
        if ("picker".equals(status)) {
            JSONArray picker = json.optJSONArray("picker");
            if (picker != null) {
                for (int i = 0; i < picker.length(); i++) {
                    JSONObject item = picker.optJSONObject(i);
                    if (item == null) continue;
                    boolean photo = "photo".equals(item.optString("type"));
                    if (result.thumbnail.isEmpty()) {
                        result.thumbnail = item.optString("thumb");
                    }
                    Models.MediaOption option = new Models.MediaOption(
                            (photo ? "Foto " : "Video MP4 ")
                                    + (picker.length() > 1 ? (i + 1) + " " : "")
                                    + "(dari Cobalt publik"
                                    + (!photo && "TikTok".equals(result.platform)
                                            ? ", watermark belum terverifikasi"
                                            : "")
                                    + ")",
                            item.optString("url"),
                            photo ? Models.Kind.IMAGE : Models.Kind.VIDEO,
                            photo ? "jpg" : "mp4", false, null);
                    option.thumbnailUrl = item.optString("thumb");
                    result.options.add(option);
                }
            }
        } else if (("redirect".equals(status) || "tunnel".equals(status))
                && !json.optString("url").isEmpty()) {
            boolean audio = json.optString("filename")
                    .toLowerCase(Locale.US).endsWith(".mp3");
            if (result.username.isEmpty()) {
                result.username = usernameFromCobaltFilename(
                        json.optString("filename"));
            }
            result.options.add(new Models.MediaOption(
                    (audio ? "Audio MP3" : "Video MP4")
                            + " (dari Cobalt publik"
                            + (!audio && "TikTok".equals(result.platform)
                                    ? ", watermark belum terverifikasi" : "")
                            + ")",
                    json.optString("url"),
                    audio ? Models.Kind.AUDIO : Models.Kind.VIDEO,
                    audio ? "mp3" : "mp4", false, null));
        } else {
            JSONObject error = json.optJSONObject("error");
            throw new IllegalStateException("Cobalt status " + status
                    + (error == null ? "" : " " + error.optString("code")));
        }
        result.note = "Hasil via server pihak ketiga (Cobalt publik "
                + "co.otomir23.me) — link dikirim ke server mereka.";
        enrichImageOptions(result);
        return result;
    }

    private static Models.ScrapeResult facebookViaSaveReelsFast(
            String url, Models.ScrapeResult result) throws Exception {
        Http.Response resp = new Http().getApi(
                "https://www.savereelsfast.com/api/public/extract?url="
                        + URLEncoder.encode(url, "UTF-8"));
        result.addLog("SaveReelsFast HTTP " + resp.status);
        JSONObject json = new JSONObject(resp.body);
        JSONObject data = json.optJSONObject("data");
        if (!json.optBoolean("success") || data == null) {
            JSONObject error = json.optJSONObject("error");
            throw new IllegalStateException("SaveReelsFast: "
                    + (error == null ? "gagal" : error.optString("code")));
        }
        result.title = data.optString("title");
        result.author = data.optString("author");
        result.username = result.author;
        result.thumbnail = data.optString("thumbnail");
        long duration = data.optLong("duration", -1);
        result.durationSec = duration > 0 ? duration : -1;
        result.note = "Hasil via server pihak ketiga (SaveReelsFast) — "
                + "link dikirim ke server mereka.";
        Set<String> seen = new HashSet<>();
        // Field quality layanan ini ("1280p" portrait) tidak ditampilkan.
        addOption(result, seen, data.optString("video_url"),
                "Video MP4 (dari SaveReelsFast)", Models.Kind.VIDEO, "mp4",
                "https://www.facebook.com/");
        addOption(result, seen, data.optString("audio_url"),
                "Audio (dari SaveReelsFast)", Models.Kind.AUDIO, "mp3",
                "https://www.facebook.com/");
        JSONArray items = data.optJSONArray("items");
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item != null) {
                    addOption(result, seen, item.optString("url"),
                            "Media " + (i + 1) + " (dari SaveReelsFast)",
                            Models.Kind.VIDEO, "mp4",
                            "https://www.facebook.com/");
                }
            }
        }
        return result;
    }

    private static Models.ScrapeResult xViaFxTwitter(
            String url, Models.ScrapeResult result) throws Exception {
        Matcher m = Pattern.compile("(?:x|twitter)\\.com/[^/]+/status/(\\d+)")
                .matcher(url);
        if (!m.find()) throw new IllegalStateException("bukan link status X");
        Http.Response resp = new Http().getApi(
                "https://api.fxtwitter.com/status/" + m.group(1));
        result.addLog("FxTwitter HTTP " + resp.status);
        JSONObject tweet = new JSONObject(resp.body).optJSONObject("tweet");
        if (tweet == null) throw new IllegalStateException("FxTwitter tanpa tweet");
        result.title = tweet.optString("text");
        JSONObject author = tweet.optJSONObject("author");
        if (author != null) {
            result.author = author.optString("name")
                    + (author.optString("screen_name").isEmpty() ? ""
                    : " (@" + author.optString("screen_name") + ")");
            result.username = author.optString("screen_name");
        }
        result.note = "Hasil via server pihak ketiga (FxTwitter) — "
                + "link dikirim ke server mereka.";
        JSONObject media = tweet.optJSONObject("media");
        Set<String> seen = new HashSet<>();
        JSONArray videos = media == null ? null : media.optJSONArray("videos");
        if (videos != null) {
            for (int i = 0; i < videos.length(); i++) {
                JSONObject v = videos.optJSONObject(i);
                if (v == null) continue;
                if (result.thumbnail.isEmpty()) {
                    result.thumbnail = v.optString("thumbnail_url");
                }
                long millis = (long) (v.optDouble("duration", 0) * 1000);
                if (millis > 0 && result.durationSec < 0) {
                    result.durationSec = millis / 1000;
                }
                int w = v.optInt("width", 0);
                int h = v.optInt("height", 0);
                addOption(result, seen, v.optString("url"),
                        "Video MP4" + (w > 0 && h > 0 ? " • " + w + "x" + h : "")
                                + " (dari FxTwitter)",
                        Models.Kind.VIDEO, "mp4", "https://x.com/");
            }
        }
        JSONArray photos = media == null ? null : media.optJSONArray("photos");
        if (photos != null) {
            for (int i = 0; i < photos.length(); i++) {
                JSONObject photo = photos.optJSONObject(i);
                if (photo != null && !photo.optString("url").isEmpty()
                        && seen.add(photo.optString("url"))) {
                    Models.MediaOption option = new Models.MediaOption(
                            "Foto " + (i + 1) + " (dari FxTwitter)",
                            photo.optString("url"),
                            Models.Kind.IMAGE, "jpg", false, "https://x.com/");
                    option.thumbnailUrl = photo.optString("url");
                    result.options.add(option);
                }
            }
        }
        enrichImageOptions(result);
        return result;
    }

    /**
     * Untuk hasil multi-foto: deteksi ukuran tiap foto dari header
     * (Range 0-0, tanpa mengunduh isi) lalu tempel ke label, mis.
     * "Foto 1 (dari FastDL) \u2022 1.1 MB". Layanan carousel tidak
     * mencantumkan ukuran di responsnya; yang tidak terdeteksi
     * dibiarkan tanpa angka (jujur, bukan karangan).
     */
    static void enrichImageOptions(Models.ScrapeResult result) {
        List<Models.MediaOption> images = result.imageOptions();
        if (images.size() < 2) return;
        Http http = new Http();
        int known = 0;
        int attempts = 0;
        for (Models.MediaOption option : images) {
            if (attempts >= 20) break;
            if (option.sizeBytes > 0) { known++; continue; }
            attempts++;
            long size = http.probeSize(option.url, option.referer);
            if (size > 0) {
                option.sizeBytes = size;
                option.label = option.label + " \u2022 " + sizeLabel(size);
                known++;
            }
        }
        result.addLog("Ukuran foto terdeteksi untuk " + known
                + " dari " + images.size() + " foto");
    }

    /**
     * Username dari filename Cobalt pola "platform_username_....mp4"
     * (mis. instagram_namauser_123.mp4). Kosong kalau polanya beda.
     */
    static String usernameFromCobaltFilename(String filename) {
        if (filename == null) return "";
        Matcher m = Pattern.compile(
                "^(?:instagram|tiktok|twitter|facebook|reddit)_"
                        + "([A-Za-z0-9._]{2,40})_").matcher(filename);
        return m.find() ? m.group(1) : "";
    }

    private static String firstNonEmpty(String a, String b) {
        return a != null && !a.isEmpty() ? a : (b == null ? "" : b);
    }

    private static String absolutize(String media) {
        if (media == null || media.isEmpty()) return "";
        return media.startsWith("/") ? "https://www.tikwm.com" + media : media;
    }

    private static void addOption(Models.ScrapeResult result, Set<String> seen,
                                  String media, String label,
                                  Models.Kind kind, String ext, String referer) {
        if (media == null || media.isEmpty()) return;
        String absolute = absolutize(media);
        if (!seen.add(absolute)) return;
        result.options.add(new Models.MediaOption(label, absolute, kind, ext,
                false, referer));
    }

    static String sizeLabel(long bytes) {
        if (bytes <= 0) return "";
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }
}
