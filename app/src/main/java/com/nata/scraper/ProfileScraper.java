package com.nata.scraper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Unduh dari profil (v1.7.0): tempel link profil TikTok/Instagram,
 * ambil daftar postingan terbaru yang bisa diakses publik TANPA
 * login/captcha/tanda tangan API aplikasi, lalu user mencentang
 * yang mau diunduh antre kualitas terbaik.
 *
 * Hasil uji VM riset 19 Des 2026:
 * - TikTok DIRECT terbukti: halaman embed profil
 *   tiktok.com/embed/@user memuat 10 video terbaru (id, desc,
 *   cover, playAddr; media Range 206). Item dilempar sebagai URL
 *   postingan kanonis ke rantai unduhan biasa supaya dapat
 *   kualitas terbaik + penanganan post foto. Halaman profil
 *   biasa itemList-nya kosong dan endpoint item_list butuh tanda
 *   tangan, jadi tidak dipakai. Maks 10, tanpa pagination.
 * - Instagram direct gagal total dari VM (shell kosong,
 *   web_profile_info HTTP 429). Tapi FastDL/InDown yang sudah
 *   dipakai aplikasi mendukung URL profil: terbukti 22 media
 *   (16 video + 6 foto) + avatar, media Range 206. Jadi IG
 *   profil lewat pihak ketiga di belakang saklar yang sama,
 *   dilabeli layanannya, tanpa caption/tanggal/shortcode.
 */
public final class ProfileScraper {

    public static final class Item {
        /** URL postingan (TikTok) atau URL media langsung (IG). */
        public final String url;
        public final String title;
        public final String thumbnail;
        /** true = url media langsung, unduh tanpa analisis ulang. */
        public final boolean direct;
        public final Models.Kind kind;
        public final String ext;
        public final String referer;

        Item(String url, String title, String thumbnail) {
            this(url, title, thumbnail, false, Models.Kind.VIDEO, "mp4",
                    null);
        }

        Item(String url, String title, String thumbnail, boolean direct,
             Models.Kind kind, String ext, String referer) {
            this.url = url;
            this.title = title;
            this.thumbnail = thumbnail;
            this.direct = direct;
            this.kind = kind;
            this.ext = ext;
            this.referer = referer;
        }
    }

    public static final class Profile {
        public final String platform;
        public final String username;
        public final List<Item> items = new ArrayList<>();
        public final List<String> log = new ArrayList<>();

        Profile(String platform, String username) {
            this.platform = platform;
            this.username = username;
        }
    }

    private static final Pattern TIKTOK_PROFILE = Pattern.compile(
            "tiktok\\.com/@([A-Za-z0-9._]+)/?(?:\\?.*)?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern IG_PROFILE = Pattern.compile(
            "instagram\\.com/([A-Za-z0-9._]+)/?(?:\\?.*)?$",
            Pattern.CASE_INSENSITIVE);
    private static final String[] IG_RESERVED = {
            "p", "reel", "reels", "stories", "explore", "accounts",
            "direct", "tv", "about", "developer", "legal"};

    private ProfileScraper() {
    }

    /** Username bila URL adalah link profil TikTok/IG, else null. */
    public static String profileUsername(String url) {
        if (url == null) return null;
        Matcher tt = TIKTOK_PROFILE.matcher(url.trim());
        if (tt.find()) return tt.group(1);
        Matcher ig = IG_PROFILE.matcher(url.trim());
        if (ig.find()) {
            String user = ig.group(1);
            for (String reserved : IG_RESERVED) {
                if (reserved.equalsIgnoreCase(user)) return null;
            }
            return user;
        }
        return null;
    }

    public static boolean isProfileUrl(String url) {
        return profileUsername(url) != null;
    }

    public static Profile fetch(String url, boolean thirdPartyEnabled)
            throws Exception {
        String username = profileUsername(url);
        if (username == null) {
            throw new IllegalArgumentException(
                    "Bukan link profil TikTok/Instagram.");
        }
        if (url.toLowerCase(java.util.Locale.US).contains("tiktok.com")) {
            return fetchTiktok(username);
        }
        return fetchInstagram(username, thirdPartyEnabled);
    }

    private static Profile fetchTiktok(String username) throws Exception {
        Profile profile = new Profile("TikTok", username);
        String embedUrl = "https://www.tiktok.com/embed/@" + username;
        Http.Response resp = new Http().get(embedUrl, Http.UA_MOBILE, null);
        profile.log.add("Embed profil TikTok HTTP " + resp.status
                + ", " + resp.body.length() + " char");
        if (resp.status == 400 || resp.status == 404) {
            throw new IllegalStateException("Profil TikTok @" + username
                    + " tidak ditemukan (HTTP " + resp.status + ").");
        }
        if (!resp.ok()) {
            throw new IllegalStateException("Profil TikTok @" + username
                    + " gagal diambil (HTTP " + resp.status
                    + "). Coba lagi nanti, atau tempel link videonya.");
        }
        Matcher script = Pattern.compile(
                "__FRONTITY_CONNECT_STATE__\"[^>]*>(.*?)</script>",
                Pattern.DOTALL).matcher(resp.body);
        if (script.find()) {
            try {
                JSONObject root = new JSONObject(script.group(1));
                JSONObject data = root.optJSONObject("source");
                data = data == null ? null : data.optJSONObject("data");
                if (data != null) {
                    JSONArray names = data.names();
                    for (int i = 0; names != null && i < names.length();
                            i++) {
                        JSONObject page = data.optJSONObject(
                                names.optString(i));
                        JSONArray videoList = page == null ? null
                                : page.optJSONArray("videoList");
                        if (videoList == null) continue;
                        for (int j = 0; j < videoList.length(); j++) {
                            JSONObject item = videoList.optJSONObject(j);
                            if (item == null) continue;
                            String id = item.optString("id");
                            if (id.isEmpty()) continue;
                            String desc = item.optString("desc");
                            profile.items.add(new Item(
                                    "https://www.tiktok.com/@" + username
                                            + "/video/" + id,
                                    desc.isEmpty() ? "Video " + id : desc,
                                    item.optString("coverUrl")));
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (profile.items.isEmpty()) {
            throw new IllegalStateException("Profil TikTok @" + username
                    + " ketemu, tapi daftar videonya kosong (mungkin "
                    + "privat). Tempel link videonya satu-satu ya.");
        }
        return profile;
    }

    private static Profile fetchInstagram(String username,
                                          boolean thirdPartyEnabled)
            throws Exception {
        if (!thirdPartyEnabled) {
            throw new IllegalStateException(
                    "Daftar postingan profil Instagram hanya bisa lewat "
                            + "server pihak ketiga (FastDL/InDown), dan "
                            + "saklarnya lagi mati di Pengaturan. "
                            + "Jalur langsung Instagram memblokir daftar "
                            + "profil tanpa login (uji VM: HTTP 429).");
        }
        Exception lastError = null;
        String[][] services = {{"fastdl.to", "FastDL"},
                {"indown.net", "InDown"}};
        for (String[] service : services) {
            try {
                return instagramProfileViaKsearch(service[0], service[1],
                        username);
            } catch (Exception e) {
                lastError = e;
            }
        }
        throw new IllegalStateException("Profil Instagram @" + username
                + " gagal diambil lewat FastDL/InDown"
                + (lastError == null ? "" : ": " + lastError.getMessage())
                + ". Mungkin privat/tidak ada. Tempel link postingannya "
                + "satu-satu atau banyak sekaligus ya.");
    }

    /**
     * Alur form ksearch yang sama dengan unduhan postingan IG
     * (token dari halaman form, POST ajaxSearch), q = URL profil.
     * Terbukti VM 19 Des 2026: 22 media + avatar, Range 206.
     */
    private static Profile instagramProfileViaKsearch(
            String host, String label, String username) throws Exception {
        Profile profile = new Profile("Instagram", username);
        Http http = new Http();
        String home = "https://" + host + "/en";
        Http.Response page = http.get(home, Http.UA_MOBILE, null);
        String searchUrl = formVar(page.body, "k_url_search");
        String exp = formVar(page.body, "k_exp");
        String token = formVar(page.body, "k_token");
        String lang = formVar(page.body, "k_lang");
        if (searchUrl.isEmpty() || token.isEmpty()) {
            throw new IllegalStateException(label
                    + ": token form tidak ditemukan (HTTP " + page.status
                    + ")");
        }
        String profileUrl = "https://www.instagram.com/" + username + "/";
        String form = "k_exp=" + URLEncoder.encode(exp, "UTF-8")
                + "&k_token=" + URLEncoder.encode(token, "UTF-8")
                + "&q=" + URLEncoder.encode(profileUrl, "UTF-8")
                + "&t=&lang=" + URLEncoder.encode(
                        lang.isEmpty() ? "en" : lang, "UTF-8")
                + "&v=v2&html=";
        Http.Response resp = http.postForm(searchUrl, form, home,
                "https://" + host);
        profile.log.add(label + " profil ajaxSearch HTTP " + resp.status
                + " (" + resp.body.length() + " char)");
        JSONObject json = new JSONObject(resp.body);
        String data = json.optString("data");
        if (!"ok".equals(json.optString("status")) || data.isEmpty()) {
            throw new IllegalStateException(label + " status "
                    + json.optString("status") + ", data kosong "
                    + "(profil mungkin privat/tidak ada)");
        }
        // Per blok download-items: 1 avatar + media. Lewati avatar,
        // thumbnail, dan tautan sampah (SoundCloud/other video).
        String[] blocks = data.split("download-items");
        int mediaNo = 0;
        for (int b = 1; b < blocks.length; b++) {
            String block = blocks[b];
            String thumb = "";
            Matcher img = Pattern.compile("<img[^>]+src=\"([^\"]+)\"")
                    .matcher(block);
            if (img.find()) thumb = unescapeHtml(img.group(1));
            String videoUrl = "";
            String imageUrl = "";
            Matcher links = Pattern.compile(
                    "<a[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                    Pattern.DOTALL).matcher(block);
            while (links.find()) {
                String href = unescapeHtml(links.group(1));
                String text = links.group(2).replaceAll("<[^>]+>", " ")
                        .replaceAll("\\s+", " ").trim()
                        .toLowerCase(java.util.Locale.US);
                if (!href.startsWith("http")) continue;
                if (text.contains("avatar") || text.contains("thumbnail")
                        || text.contains("soundcloud")
                        || text.contains("other")) {
                    continue;
                }
                if (text.contains("video") && videoUrl.isEmpty()) {
                    videoUrl = href;
                } else if ((text.contains("image")
                        || text.contains("photo")) && imageUrl.isEmpty()) {
                    imageUrl = href;
                }
            }
            // Blok video: tautan image di dalamnya adalah thumbnail
            // (terutama InDown), bukan foto postingan.
            if (!videoUrl.isEmpty()) {
                mediaNo++;
                profile.items.add(new Item(videoUrl,
                        "Video " + mediaNo + " (dari " + label + ")",
                        thumb, true, Models.Kind.VIDEO, "mp4", home));
            } else if (!imageUrl.isEmpty()) {
                mediaNo++;
                profile.items.add(new Item(imageUrl,
                        "Foto " + mediaNo + " (dari " + label + ")",
                        thumb, true, Models.Kind.IMAGE, "jpg", home));
            }
            if (profile.items.size() >= 30) break;
        }
        if (profile.items.isEmpty()) {
            throw new IllegalStateException(label
                    + ": respons ok tapi tanpa media profil");
        }
        return profile;
    }

    private static String formVar(String html, String name) {
        Matcher m = Pattern.compile(name + "=\"([^\"]*)\"").matcher(html);
        return m.find() ? m.group(1) : "";
    }

    private static String unescapeHtml(String text) {
        return text.replace("&amp;", "&").replace("&#38;", "&")
                .replace("&quot;", "\"").replace("&#039;", "'");
    }
}
