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
        /** Layanan pihak ketiga yang menangani daftar ini (mis.
         *  FastDL/InDown); kosong bila jalur langsung (TikTok). */
        public String service = "";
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
            "direct", "tv", "about", "developer", "legal",
            "login", "www", "help", "privacy"};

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

    // Akhiran domain yang membuat teks dianggap domain, bukan
    // username polos (mis. "instagram.com" bukan username).
    private static final String[] DOMAIN_SUFFIXES = {
            ".com", ".net", ".org", ".id", ".co", ".io", ".me",
            ".app", ".xyz", ".site", ".online", ".info", ".tv"};

    /**
     * Username polos (v1.8.4): teks tanpa domain seperti
     * "jkt48.delynn" atau "@jkt48.delynn" di kolom input utama.
     * Mengembalikan username tanpa "@", atau null bila teks bukan
     * username valid (URL/domain, kata cadangan IG, teks bebas
     * berspasi, kosong, kepanjangan). Murni, bisa dites JVM.
     */
    public static String bareUsername(String text) {
        if (text == null) return null;
        String user = text.trim();
        if (user.startsWith("@")) user = user.substring(1);
        // Slash di akhir saja diterima ("jkt48.delynn/"); slash
        // lain tetap ditolak regex di bawah.
        if (user.endsWith("/")) {
            user = user.substring(0, user.length() - 1);
        }
        if (user.isEmpty() || user.length() > 30) return null;
        if (!user.matches("[A-Za-z0-9._]+")) return null;
        if (user.startsWith(".") || user.endsWith(".")
                || user.contains("..")) {
            return null;
        }
        String lower = user.toLowerCase(java.util.Locale.US);
        for (String reserved : IG_RESERVED) {
            if (reserved.equals(lower)) return null;
        }
        for (String suffix : DOMAIN_SUFFIXES) {
            if (lower.endsWith(suffix)) return null;
        }
        return user;
    }

    private static final Pattern SCHEMELESS_PROFILE = Pattern.compile(
            "^(?:www\\.)?(instagram\\.com|tiktok\\.com)/\\S+$",
            Pattern.CASE_INSENSITIVE);

    /**
     * Link profil tanpa skema (v1.8.4): "instagram.com/jkt48.delynn",
     * "www.instagram.com/jkt48.delynn", "tiktok.com/@user".
     * Mengembalikan URL profil kanonis ber-https, atau null bila
     * bukan link profil tanpa skema (termasuk link yang sudah
     * ber-https, link postingan/reel, dan domain mirip-mirip).
     * Murni, bisa dites JVM.
     */
    public static String schemelessProfileUrl(String text) {
        if (text == null) return null;
        String raw = text.trim();
        Matcher m = SCHEMELESS_PROFILE.matcher(raw);
        if (!m.matches()) return null;
        String username = profileUsername(raw);
        if (username == null) return null;
        String platform = m.group(1).toLowerCase(java.util.Locale.US)
                .startsWith("tiktok") ? "TikTok" : "Instagram";
        return profileUrlFor(platform, username);
    }

    /** URL profil kanonis dari username polos + platform pilihan. */
    public static String profileUrlFor(String platform, String username) {
        if ("TikTok".equals(platform)) {
            return "https://www.tiktok.com/@" + username;
        }
        return "https://www.instagram.com/" + username + "/";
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
        profile.service = label;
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
            String thumb = profileThumbUrl(block, host);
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

    /**
     * URL thumbnail dari satu blok download-items (v1.8.5).
     * Parser lama hanya membaca src="..." sehingga thumbnail IG
     * kosong di grid bila layanan memakai data-src/srcset, kutip
     * tunggal, URL protocol-relative/relatif, atau slash
     * ter-escape (terbukti merah di fixture sintetis; grid TikTok
     * aman karena coverUrl-nya URL absolut biasa). Di sini semua
     * kandidat img dicoba berurutan data-src, data-lazy-src, src,
     * srcset; placeholder/data URI/avatar dilewati; URL
     * dinormalisasi jadi absolut https. Murni, bisa dites JVM.
     * Mengembalikan "" bila tidak ada kandidat layak.
     */
    public static String profileThumbUrl(String block,
                                         String serviceHost) {
        if (block == null) return "";
        Matcher imgs = Pattern.compile("<img\\b[^>]*>",
                Pattern.CASE_INSENSITIVE).matcher(block);
        String[] attrs = {"data-src", "data-lazy-src", "src",
                "srcset", "data-srcset"};
        // Kumpulkan semua kandidat dulu: img pertama bisa avatar/
        // logo layanan tanpa penanda class/alt/id, jadi utamakan
        // kandidat bukan avatar/logo dan bukan dari host layanan
        // sendiri; kandidat host layanan hanya cadangan terakhir.
        List<String> candidates = new ArrayList<>();
        while (imgs.find()) {
            String tag = imgs.group();
            String marker = (attrValue(tag, "class") + " "
                    + attrValue(tag, "alt") + " "
                    + attrValue(tag, "id"))
                    .toLowerCase(java.util.Locale.US);
            if (marker.contains("avatar")
                    || marker.contains("profile-pic")
                    || marker.contains("profile_pic")
                    || marker.contains("profile picture")
                    || marker.contains("profile_picture")
                    || marker.contains("logo")) {
                continue;
            }
            for (String attr : attrs) {
                String raw = attrValue(tag, attr);
                if (raw.isEmpty()) continue;
                if (attr.endsWith("srcset")) {
                    raw = firstSrcsetUrl(raw);
                }
                String url = normalizeThumbUrl(raw, serviceHost);
                if (!url.isEmpty()) candidates.add(url);
            }
        }
        String serviceFallback = "";
        for (String url : candidates) {
            String lower = url.toLowerCase(java.util.Locale.US);
            // Avatar/logo dari path URL, walau tanpa penanda di tag.
            if (lower.contains("avatar")
                    || lower.contains("/profile")
                    || lower.contains("profile-pic")
                    || lower.contains("profile_pic")
                    || lower.contains("/logo")
                    || lower.contains("logo.")) {
                continue;
            }
            if (isServiceHost(url, serviceHost)) {
                if (serviceFallback.isEmpty()) {
                    serviceFallback = url;
                }
                continue;
            }
            return url;
        }
        return serviceFallback;
    }

    /**
     * Kandidat pertama srcset tanpa memotong URL berkoma:
     * pemisah kandidat adalah deskriptor " <angka>w," /
     * " <angka>x,", bukan koma polos di dalam URL.
     */
    private static String firstSrcsetUrl(String raw) {
        String first = raw.trim().split(
                "\\s+\\d+(?:\\.\\d+)?[wx]\\s*,\\s*")[0].trim();
        // Buang deskriptor di akhir kandidat tunggal.
        return first.replaceFirst("\\s+\\d+(?:\\.\\d+)?[wx]$", "")
                .trim();
    }

    private static boolean isServiceHost(String url,
                                         String serviceHost) {
        if (serviceHost == null || serviceHost.trim().isEmpty()) {
            return false;
        }
        try {
            String host = new java.net.URL(url).getHost()
                    .toLowerCase(java.util.Locale.US);
            String service = serviceHost.trim()
                    .toLowerCase(java.util.Locale.US);
            return host.equals(service)
                    || host.endsWith("." + service);
        } catch (Exception e) {
            return false;
        }
    }

    /** Nilai atribut HTML (kutip ganda/tunggal/tanpa kutip). */
    private static String attrValue(String tag, String name) {
        Matcher m = Pattern.compile("(?<![-\\w])" + Pattern.quote(name)
                + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))",
                Pattern.CASE_INSENSITIVE).matcher(tag);
        if (!m.find()) return "";
        for (int g = 1; g <= 3; g++) {
            if (m.group(g) != null) return m.group(g).trim();
        }
        return "";
    }

    /** Normalisasi kandidat thumbnail jadi URL absolut https. */
    private static String normalizeThumbUrl(String raw,
                                            String serviceHost) {
        String url = unescapeHtml(raw.trim())
                .replace("\\/", "/")
                .replace("\\u0026", "&")
                .replace("\\u002F", "/")
                .replace("\\u002f", "/");
        String lower = url.toLowerCase(java.util.Locale.US);
        if (url.isEmpty() || lower.startsWith("data:")
                || lower.startsWith("blob:")
                || lower.startsWith("javascript:")
                || lower.contains("placeholder")
                || lower.contains("blank.gif")
                || lower.contains("spacer")
                || lower.contains("1x1")) {
            return "";
        }
        // Spasi mentah membuat new URL() gagal; encode.
        url = url.replace(" ", "%20");
        if (url.startsWith("//")) return "https:" + url;
        if (lower.startsWith("http://")) {
            // targetSdk 34 menolak cleartext; naikkan ke https.
            return "https://" + url.substring("http://".length());
        }
        if (lower.startsWith("https://")) {
            return url;
        }
        String host = serviceHost == null ? "" : serviceHost.trim();
        if (host.isEmpty()) return "";
        if (url.startsWith("/")) return "https://" + host + url;
        return "https://" + host + "/" + url;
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
