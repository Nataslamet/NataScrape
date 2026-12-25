package com.nata.scraper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Scraper per platform, porting prototipe riset Python (18 Des 2026).
 * Prinsip: tanpa login, tanpa API key. Scraping langsung dari HP ke
 * platform-nya selalu dicoba dulu; kalau gagal dan saklar pihak
 * ketiga nyala, ada rantai fallback layanan pihak ketiga yang
 * terbukti dari VM (TikTok: TikWM -> FreeAPI -> Cobalt publik ->
 * SSSTik; Instagram: FastDL -> InDown -> Cobalt publik; Facebook:
 * SaveReelsFast -> Cobalt -> SnapSave; X: FxTwitter -> Cobalt ->
 * TVD -> Tweeload -> SaveTWT; Reddit: RapidSave) — lihat
 * ThirdParty.java, pilihan user
 * 18 Des 2026.
 *
 * Jalur yang terbukti dari VM riset: TikTok (JSON rehydration), X
 * (sindikasi embed), Facebook (embed plugin), Pinterest (og + pinimg),
 * Reddit (JSON/embed -> v.redd.it), SoundCloud (api-v2 + client_id
 * dinamis). Instagram beta best-effort (sering kena login wall).
 * v1.4.0 menambah jalur terinspirasi coflyn/scrapr (MIT) di
 * Scrapr.java: platform baru + ekor rantai SSSTik/SnapSave/
 * Tweeload/RapidSave + YouTube audio saja. Apple Music tetap
 * tidak didukung karena jalurnya memakai bypass Turnstile.
 */
public final class Scrapers {

    private Scrapers() {
    }

    public static final String SUPPORTED =
            "TikTok, X/Twitter, Facebook (video publik), Pinterest, Reddit, "
                    + "SoundCloud, Instagram (beta), Threads, Spotify, "
                    + "Bandcamp, Bilibili, Douyin, RedNote, Pixiv, TeraBox, "
                    + "YouTube (audio saja), dan file host "
                    + "(MediaFire, Sfile, Pixeldrain, Catbox, Google Drive)";

    public static Models.ScrapeResult scrape(String url)
            throws Models.ScrapeException {
        return scrape(url, true);
    }

    public static Models.ScrapeResult scrape(String url,
                                              boolean thirdPartyEnabled)
            throws Models.ScrapeException {
        Models.ScrapeResult result = scrapeInternal(url, thirdPartyEnabled);
        // Carousel/slide dari jalur mana pun: tempel ukuran foto yang
        // terdeteksi dari header ke label (sekali saja, dijaga di sana).
        ThirdParty.enrichImageOptions(result);
        addAudioOnlyOption(result);
        return result;
    }

    /**
     * Pilihan "Audio saja" untuk platform video: server mereka
     * tidak memberi URL audio terpisah, jadi opsi ini menunjuk file
     * video terbaik dan trek audionya diekstrak di HP jadi M4A
     * (tanpa transcode, hanya bila codec-nya AAC — lihat
     * AudioExtractor). Tidak ditambahkan bila sudah ada opsi audio
     * asli atau tidak ada video sama sekali (mis. carousel foto).
     */
    static void addAudioOnlyOption(Models.ScrapeResult result) {
        String platform = result.platform == null ? "" : result.platform;
        if (!platform.startsWith("Instagram")
                && !platform.startsWith("Facebook")
                && !platform.startsWith("X")
                && !platform.startsWith("Threads")
                && !platform.startsWith("Bilibili")
                && !platform.startsWith("Douyin")
                && !platform.startsWith("RedNote")
                && !platform.startsWith("Pinterest")) {
            return;
        }
        Models.MediaOption bestVideo = null;
        for (Models.MediaOption option : result.options) {
            if (option.kind == Models.Kind.AUDIO) return;
            if (option.kind == Models.Kind.VIDEO && !option.isComposite()
                    && !option.queueSkip) {
                if (bestVideo == null
                        || option.sizeBytes > bestVideo.sizeBytes) {
                    bestVideo = option;
                }
            }
        }
        if (bestVideo == null) return;
        Models.MediaOption audio = new Models.MediaOption(
                "Audio saja (M4A, diekstrak dari video di HP)",
                bestVideo.url, Models.Kind.AUDIO, "m4a", bestVideo.hls,
                bestVideo.referer, bestVideo.userAgent, bestVideo.cookie);
        audio.extractAudio = true;
        audio.thumbnailUrl = bestVideo.thumbnailUrl;
        result.options.add(audio);
        result.addLog("Opsi audio saja ditambahkan (ekstrak trek audio "
                + "dari video di HP, tanpa transcode)");
    }

    private static Models.ScrapeResult scrapeInternal(String url,
                                              boolean thirdPartyEnabled)
            throws Models.ScrapeException {
        String host = hostOf(url);
        try {
            if (host.endsWith("tiktok.com")) {
                try {
                    return tiktok(url);
                } catch (Models.ScrapeException directError) {
                    if (!thirdPartyEnabled) throw directError;
                    return ThirdParty.tiktokChain(url, directError);
                }
            }
            if (host.equals("x.com") || host.endsWith("twitter.com")) {
                try {
                    return twitterX(url);
                } catch (Models.ScrapeException directError) {
                    if (!thirdPartyEnabled) throw directError;
                    return ThirdParty.xChain(url, directError);
                }
            }
            if (host.endsWith("facebook.com") || host.equals("fb.watch")
                    || host.endsWith("fb.com")) {
                try {
                    return facebook(url);
                } catch (Models.ScrapeException directError) {
                    if (!thirdPartyEnabled) throw directError;
                    return ThirdParty.facebookChain(url, directError);
                }
            }
            if (host.contains("pinterest.") || host.equals("pin.it")) return pinterest(url);
            if (host.endsWith("reddit.com") || host.equals("redd.it")) {
                try {
                    return reddit(url);
                } catch (Models.ScrapeException directError) {
                    if (!thirdPartyEnabled) throw directError;
                    return ThirdParty.redditChain(url, directError);
                }
            }
            if (host.endsWith("soundcloud.com")) return soundcloud(url);
            if (host.endsWith("instagram.com")) {
                try {
                    return instagram(url);
                } catch (Models.ScrapeException directError) {
                    if (!thirdPartyEnabled) throw directError;
                    return ThirdParty.instagramChain(url, directError);
                }
            }
            if (host.endsWith("threads.net") || host.endsWith("threads.com")) {
                if (!thirdPartyEnabled) {
                    throw fail("Threads", url,
                            "Threads butuh server pihak ketiga (Threadster); "
                                    + "nyalakan saklar cadangan pihak ketiga "
                                    + "untuk mengunduhnya.", null);
                }
                return Scrapr.threads(url);
            }
            if (host.endsWith("spotify.com") || host.equals("spotify.link")) {
                if (!thirdPartyEnabled) {
                    throw fail("Spotify", url,
                            "Spotify butuh server pihak ketiga (Spotisaver); "
                                    + "nyalakan saklar cadangan pihak ketiga "
                                    + "untuk mengunduhnya.", null);
                }
                return Scrapr.spotify(url);
            }
            if (host.endsWith("bandcamp.com")) {
                if (thirdPartyEnabled) {
                    try {
                        return Scrapr.bandcampDownloader(url);
                    } catch (Models.ScrapeException e) {
                        Models.ScrapeResult direct = Scrapr.bandcamp(url);
                        direct.log.addAll(0, e.log);
                        direct.addLog("BandcampDownloader gagal ("
                                + e.getMessage()
                                + "), memakai jalur langsung 128kbps");
                        return direct;
                    }
                }
                return Scrapr.bandcamp(url);
            }
            if (host.endsWith("bilibili.tv")) {
                throw fail("Bilibili", url,
                        "Bilibili.tv belum didukung (jalur scrapr-nya "
                                + "belum terbukti); pakai link bilibili.com.",
                        null);
            }
            if (host.endsWith("bilibili.com") || host.equals("b23.tv")) {
                return Scrapr.bilibili(url);
            }
            if (host.endsWith("pixiv.net")) {
                return Scrapr.pixiv(url, thirdPartyEnabled);
            }
            if (host.endsWith("douyin.com")
                    || host.endsWith("iesdouyin.com")) {
                return Scrapr.douyin(url);
            }
            if (host.endsWith("rednote.com")
                    || host.endsWith("xiaohongshu.com")
                    || host.endsWith("xhslink.com")
                    || host.endsWith("xhslink.cn")) {
                return Scrapr.rednote(url);
            }
            if (host.contains("terabox") || host.contains("nephobox")
                    || host.contains("1024tera")) {
                if (!thirdPartyEnabled) {
                    throw fail("TeraBox", url,
                            "TeraBox butuh server pihak ketiga (Sechno); "
                                    + "nyalakan saklar cadangan pihak ketiga "
                                    + "untuk mengunduhnya.", null);
                }
                return Scrapr.terabox(url);
            }
            if (host.endsWith("mediafire.com")) return Scrapr.mediafire(url);
            if (host.endsWith("sfile.co") || host.endsWith("sfile.mobi")) {
                return Scrapr.sfile(url);
            }
            if (host.endsWith("pixeldrain.com")) {
                return Scrapr.pixeldrain(url);
            }
            if (host.endsWith("catbox.moe")) return Scrapr.catbox(url);
            if (host.equals("drive.google.com")
                    || host.equals("docs.google.com")) {
                return Scrapr.gdrive(url);
            }
            if (host.endsWith("krakenfiles.com")) {
                throw fail("Krakenfiles", url,
                        "Krakenfiles belum didukung: unduhannya memakai "
                                + "Turnstile/captcha, jadi jalur bypass "
                                + "tidak dipasang.", null);
            }
            if (host.endsWith("youtube.com") || host.equals("youtu.be")) {
                if (!thirdPartyEnabled) {
                    throw fail("YouTube (audio saja)", url,
                            "YouTube di NataScrape hanya audio saja via "
                                    + "server pihak ketiga "
                                    + "(YTMP3.gg/Convert1s); nyalakan saklar "
                                    + "cadangan pihak ketiga, atau pakai "
                                    + "NataDL untuk video YouTube.",
                            null);
                }
                return Scrapr.youtubeAudio(url);
            }
            if (host.endsWith("music.apple.com")) {
                throw fail("Apple Music", url,
                        "Apple Music belum didukung NataScrape: satu-satunya "
                                + "jalur dari scrapr (AplMate) memakai bypass "
                                + "Turnstile, jadi tidak dipasang. Yang "
                                + "didukung: " + SUPPORTED + ".", null);
            }
            throw fail("Tidak dikenal", url,
                    "Link dari " + (host.isEmpty() ? "situs itu" : host)
                            + " belum didukung. Yang didukung: " + SUPPORTED + ".", null);
        } catch (Models.ScrapeException e) {
            throw e;
        } catch (IOException e) {
            throw fail(platformName(host), url,
                    "Gagal menghubungi " + platformName(host)
                            + " (" + e.getMessage() + "). Cek koneksi lalu coba lagi.",
                    null);
        } catch (Exception e) {
            throw fail(platformName(host), url,
                    "Scraper " + platformName(host) + " gagal membaca halaman ("
                            + e.getClass().getSimpleName() + "). Platformnya mungkin "
                            + "baru mengubah tampilan; salin log dan laporkan ya.",
                    null);
        }
    }

    // ------------------------------------------------------------ TikTok

    private static Models.ScrapeResult tiktok(String url) throws Exception {
        Models.ScrapeResult result = new Models.ScrapeResult("TikTok", url);

        // Metadata cadangan dari oEmbed resmi. Selain judul/thumbnail,
        // embed_product_id memberi ID video walau link-nya pendek
        // (vt.tiktok.com) — ID itu cukup untuk membangun URL kanonis.
        String oeTitle = "", oeAuthor = "", oeThumb = "", videoId = "";
        try {
            Http.Response oe = new Http().getApi("https://www.tiktok.com/oembed?url="
                    + URLEncoder.encode(url, "UTF-8"));
            result.addLog("oEmbed HTTP " + oe.status);
            if (oe.ok()) {
                JSONObject j = new JSONObject(oe.body);
                oeTitle = j.optString("title");
                oeAuthor = j.optString("author_name");
                oeThumb = j.optString("thumbnail_url");
                videoId = j.optString("embed_product_id");
            }
        } catch (Exception e) {
            result.addLog("oEmbed gagal: " + e.getMessage());
        }
        if (videoId.isEmpty()) videoId = tiktokVideoId(url);
        if (!videoId.isEmpty()) result.addLog("ID video: " + videoId);

        // Multi-strategi. Di sebagian HP TikTok memberi halaman
        // challenge/interstitial kecil (teramati 1.462 char) untuk
        // request aplikasi, bukan halaman video penuh berisi JSON
        // rehydration — padahal videonya publik dan URL yang sama
        // dari komputer mengembalikan halaman penuh ratusan KB.
        // Jadi jangan menyerah di percobaan pertama. Bukti log HP
        // (v1.0.1): semua percobaan UA desktop kena halaman
        // challenge kecil, sedangkan UA mobile mengembalikan
        // halaman penuh — jadi setelah URL asli (untuk resolve
        // redirect link pendek), strategi mobile didahulukan dan
        // desktop jadi cadangan. Tiap percobaan dicatat di log
        // supaya laporan berikutnya menunjukkan persis strategi
        // mana yang mentok.
        List<String[]> attempts = new ArrayList<>();
        // {label, url, userAgent, warmup(1/0), referer}
        attempts.add(new String[]{"URL asli desktop", url, Http.UA_DESKTOP, "0", ""});

        JSONObject item = null;
        String successUa = Http.UA_MOBILE;
        String successCookie = "";
        String canonical = "";
        boolean sawSmallPage = false;
        boolean sawLoginWall = false;
        int attemptNo = 0;
        while (attemptNo < attempts.size()) {
            String[] attempt = attempts.get(attemptNo);
            attemptNo++;
            String label = attempt[0];
            String attemptUrl = attempt[1];
            String ua = attempt[2];
            boolean warmup = "1".equals(attempt[3]);
            String referer = attempt[4].isEmpty() ? null : attempt[4];
            try {
                Http http = new Http();
                if (warmup) {
                    Http.Response home = http.get("https://www.tiktok.com/", ua, null);
                    result.addLog("Pemanasan cookie (" + label + "): beranda HTTP "
                            + home.status + " (" + home.body.length() + " char)");
                }
                Http.Response page = http.get(attemptUrl, ua, referer);
                String[] foundPath = {""};
                JSONObject found = tiktokItem(page.body, videoId, foundPath);
                boolean small = page.body.length() < 20000 && found == null;
                if (small) sawSmallPage = true;
                if (page.body.contains("Log in to TikTok")
                        || page.finalUrl.contains("/login")) {
                    sawLoginWall = true;
                }
                result.addLog("Percobaan " + attemptNo + " " + label + ": HTTP "
                        + page.status + ", " + page.body.length() + " char, URL akhir "
                        + Http.redact(page.finalUrl) + ", data video "
                        + (found != null ? "ditemukan (jalur " + foundPath[0] + ")"
                                : small ? "tidak ada (halaman kecil/challenge)"
                                : "tidak ada"));
                if (found != null) {
                    item = found;
                    // UA + cookie sesi ini wajib ikut ke unduhan media:
                    // CDN TikTok memberi 403 tanpa cookie analisis.
                    successUa = ua;
                    successCookie = http.cookieHeader();
                    break;
                }
                // URL kanonis baru ketahuan setelah redirect link pendek
                // ter-resolve; susun strategi sisanya dari situ.
                if (attemptNo == 1) {
                    canonical = tiktokCanonical(page.finalUrl, videoId);
                    if (!canonical.isEmpty()) {
                        result.addLog("URL kanonis: " + Http.redact(canonical));
                        attempts.add(new String[]{"kanonis mobile", canonical,
                                Http.UA_MOBILE, "0", ""});
                        attempts.add(new String[]{"pemanasan cookie + kanonis mobile",
                                canonical, Http.UA_MOBILE, "1",
                                "https://www.tiktok.com/"});
                        attempts.add(new String[]{"kanonis desktop", canonical,
                                Http.UA_DESKTOP, "0", ""});
                        attempts.add(new String[]{"pemanasan cookie + kanonis desktop",
                                canonical, Http.UA_DESKTOP, "1",
                                "https://www.tiktok.com/"});
                        attempts.add(new String[]{"kanonis query webapp desktop",
                                canonical + "?is_from_webapp=1&sender_device=pc",
                                Http.UA_DESKTOP, "0", "https://www.tiktok.com/"});
                        // Username placeholder terbukti diterima TikTok dan
                        // mengembalikan item yang sama (diuji dari komputer
                        // riset); berguna kalau URL kanonis asli yang
                        // ditantang. Hanya kalau beda dari kanonis di atas.
                        if (!videoId.isEmpty()
                                && !canonical.contains("/@x/video/")) {
                            attempts.add(new String[]{"kanonis ID saja desktop",
                                    "https://www.tiktok.com/@x/video/" + videoId,
                                    Http.UA_DESKTOP, "0", ""});
                        }
                    }
                }
            } catch (Exception e) {
                result.addLog("Percobaan " + attemptNo + " " + label
                        + " gagal jaringan: " + e.getMessage());
                if (attemptNo == 1 && canonical.isEmpty()) {
                    canonical = tiktokCanonical("", videoId);
                    if (!canonical.isEmpty()) {
                        attempts.add(new String[]{"kanonis mobile", canonical,
                                Http.UA_MOBILE, "0", ""});
                        attempts.add(new String[]{"pemanasan cookie + kanonis mobile",
                                canonical, Http.UA_MOBILE, "1",
                                "https://www.tiktok.com/"});
                        attempts.add(new String[]{"kanonis desktop", canonical,
                                Http.UA_DESKTOP, "0", ""});
                    }
                }
            }
        }

        if (item == null) {
            String message;
            if (sawLoginWall && !sawSmallPage) {
                message = "TikTok meminta login untuk link ini. "
                        + "Coba link video publik lain.";
            } else if (sawSmallPage) {
                message = "TikTok memberi halaman challenge/kecil ke aplikasi, "
                        + "bukan halaman video penuh, jadi data videonya tidak "
                        + "terbaca. Ini bukan berarti videonya privat. Coba lagi "
                        + "beberapa saat lagi, atau buka link-nya di browser lalu "
                        + "salin URL panjangnya (yang ada @username/video/...) "
                        + "dan tempel ke sini.";
            } else {
                message = "Data video tidak ditemukan di halaman TikTok setelah "
                        + attemptNo + " percobaan. Link mungkin privat/terhapus, "
                        + "atau TikTok mengubah halamannya. Salin log dan "
                        + "laporkan ya.";
            }
            throw fail("TikTok", url, message, result.log);
        }

        result.title = firstNonEmpty(item.optString("desc"), oeTitle);
        JSONObject author = item.optJSONObject("author");
        result.author = firstNonEmpty(
                author == null ? "" : author.optString("nickname"), oeAuthor);
        if (author != null) {
            result.username = firstNonEmpty(author.optString("uniqueId"),
                    author.optString("unique_id"));
        }
        JSONObject video = item.optJSONObject("video");
        if (video == null) video = new JSONObject();
        result.thumbnail = firstNonEmpty(video.optString("cover"), oeThumb);
        long duration = video.optLong("duration", -1);
        result.durationSec = duration > 0 ? duration : -1;

        // Post foto (termasuk foto live): imagePost terisi. Untuk post
        // begini playAddr/downloadAddr TikTok isinya audio layar hitam
        // (terbukti di HP Nata + uji VM 18 Des 2026: halaman web post
        // foto live malah statusCode 10231 tanpa itemStruct), jadi
        // keduanya tidak ditawarkan. Varian bitrateInfo berdimensi
        // nyata adalah satu-satunya kandidat video gerak asli.
        JSONObject imagePost = item.optJSONObject("imagePost");
        JSONArray postImages = imagePost == null ? null
                : imagePost.optJSONArray("images");
        boolean photoPost = postImages != null && postImages.length() > 0;
        JSONObject music = item.optJSONObject("music");
        String musicUrl = music == null ? "" : music.optString("playUrl");
        if (photoPost) {
            result.addLog("Post foto TikTok terdeteksi ("
                    + postImages.length() + " foto); playAddr/"
                    + "downloadAddr tidak ditawarkan (audio layar hitam)");
        }

        Set<String> seen = new HashSet<>();
        // Varian bitrate yang benar-benar ada di JSON.
        JSONArray bitrates = video.optJSONArray("bitrateInfo");
        List<JSONObject> variants = new ArrayList<>();
        if (bitrates != null) {
            for (int i = 0; i < bitrates.length(); i++) {
                JSONObject v = bitrates.optJSONObject(i);
                if (v != null) variants.add(v);
            }
        }
        // Urut kualitas tertinggi di atas: sisi panjang terbesar dulu,
        // lalu bitrate terbesar. Field JSON-nya "Bitrate" (bukan
        // "BitRate") dan "CodecType" — terverifikasi dari halaman asli.
        Collections.sort(variants, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                int bySize = Integer.compare(longSide(b), longSide(a));
                if (bySize != 0) return bySize;
                return Long.compare(bitrateOf(b), bitrateOf(a));
            }
        });
        int variantNo = 1;
        for (JSONObject v : variants) {
            JSONObject play = v.optJSONObject("PlayAddr");
            String media = firstUrlList(play);
            if (media.isEmpty()) continue;
            int width = play == null ? 0 : play.optInt("Width", 0);
            int height = play == null ? 0 : play.optInt("Height", 0);
            // Di post foto, varian tanpa dimensi nyata bukan video
            // gerak (itu jalur audio); jangan tawarkan sebagai video.
            if (photoPost && (width == 0 || height == 0)) continue;
            if (!seen.add(media)) continue;
            StringBuilder label = new StringBuilder(photoPost
                    ? "Foto live (video gerak)" : "Video MP4");
            if (width > 0 && height > 0) {
                label.append(" \u2022 ").append(width).append('x').append(height);
            }
            // Tanpa lebar+tinggi asli tidak ada angka resolusi:
            // label "1280p" untuk portrait 720x1280 menyesatkan.
            long bitrate = bitrateOf(v);
            if (bitrate > 0) {
                label.append(" \u2022 ").append(String.format(Locale.US,
                        "%.1f Mbps", bitrate / 1000000.0));
            }
            String codec = codecLabel(v.optString("CodecType"));
            if (!codec.isEmpty()) label.append(" \u2022 ").append(codec);
            long dataSize = play == null ? 0 : play.optLong("DataSize", 0);
            String size = ThirdParty.sizeLabel(dataSize);
            if (!size.isEmpty()) label.append(" \u2022 ").append(size);
            if (width == 0 && height == 0 && bitrate == 0) {
                label.append(" \u2022 varian ").append(variantNo);
            }
            // Jalur langsung belum terverifikasi visual soal
            // watermark: jangan klaim tanpa watermark.
            if (!photoPost) label.append(" \u2022 watermark belum terverifikasi");
            variantNo++;
            result.options.add(new Models.MediaOption(label.toString(), media,
                    Models.Kind.VIDEO, "mp4", false, "https://www.tiktok.com/",
                        successUa, successCookie));
        }
        if (!photoPost) {
            String playAddr = video.optString("playAddr");
            if (!playAddr.isEmpty() && seen.add(playAddr)) {
                result.options.add(new Models.MediaOption("Video MP4 \u2022 standar (playAddr TikTok, watermark belum terverifikasi)", playAddr,
                        Models.Kind.VIDEO, "mp4", false, "https://www.tiktok.com/",
                            successUa, successCookie));
            }
            String downloadAddr = video.optString("downloadAddr");
            if (!downloadAddr.isEmpty() && seen.add(downloadAddr)) {
                result.options.add(new Models.MediaOption("Video MP4 \u2022 versi unduhan resmi TikTok (mungkin ada watermark)",
                        downloadAddr, Models.Kind.VIDEO, "mp4", false,
                        "https://www.tiktok.com/", successUa, successCookie));
            }
        }
        // Foto diam slide + komposit foto+audio bila tidak ada video
        // gerak asli. Komposit dibuat di HP (MediaCodec/MediaMuxer)
        // dan dilabeli jujur, bukan diklaim foto live.
        String firstPhoto = "";
        java.util.List<String> photoUrls = new java.util.ArrayList<>();
        if (postImages != null) {
            for (int i = 0; i < postImages.length(); i++) {
                JSONObject img = postImages.optJSONObject(i);
                String media = img == null ? ""
                        : firstUrlList(img.optJSONObject("imageURL"));
                if (!media.isEmpty() && seen.add(media)) {
                    if (firstPhoto.isEmpty()) firstPhoto = media;
                    photoUrls.add(media);
                    Models.MediaOption option = new Models.MediaOption(
                            "Foto diam " + (i + 1), media, Models.Kind.IMAGE,
                            extOf(media, "jpg"), false, "https://www.tiktok.com/",
                            successUa, successCookie);
                    option.thumbnailUrl = media;
                    result.options.add(option);
                }
            }
        }
        boolean hasLiveVideo = false;
        for (Models.MediaOption option : result.options) {
            if (option.kind == Models.Kind.VIDEO) hasLiveVideo = true;
        }
        if (photoPost && !hasLiveVideo && !firstPhoto.isEmpty()
                && !musicUrl.isEmpty()) {
            boolean slideshow = photoUrls.size() > 1;
            Models.MediaOption composite = new Models.MediaOption(
                    slideshow
                            ? "Slideshow " + photoUrls.size()
                                    + " foto + audio (MP4 dibuat di HP, "
                                    + "bukan foto live ori)"
                            : "Foto + audio (MP4 dibuat di HP, "
                                    + "bukan foto live gerak)",
                    firstPhoto, Models.Kind.VIDEO, "mp4", false,
                    "https://www.tiktok.com/", successUa, successCookie);
            composite.compositeImageUrl = firstPhoto;
            composite.compositeImageUrls.addAll(photoUrls);
            composite.compositeAudioUrl = musicUrl;
            composite.thumbnailUrl = firstPhoto;
            result.options.add(0, composite);
            result.note = "Post foto TikTok: video gerak foto live "
                    + "tidak tersedia dari jalur ini, jadi MP4-nya "
                    + "dibuat dari foto diam + audio di HP.";
            result.addLog("Foto live gerak asli tidak ditemukan; "
                    + "ditawarkan komposit foto + audio");
        }
        if (!musicUrl.isEmpty() && seen.add(musicUrl)) {
            result.options.add(new Models.MediaOption("Audio MP3 • musik latar",
                    musicUrl, Models.Kind.AUDIO, "mp3", false,
                    "https://www.tiktok.com/", successUa, successCookie));
        }

        if (result.options.isEmpty()) {
            throw fail("TikTok", url,
                    "Video tidak ditemukan (mungkin privat/terhapus, atau TikTok "
                            + "mengubah format halamannya).", result.log);
        }
        result.addLog("Pilihan media: " + result.options.size());
        return result;
    }

    private static long bitrateOf(JSONObject variant) {
        long b = variant.optLong("Bitrate", 0);
        return b > 0 ? b : variant.optLong("BitRate", 0);
    }

    private static int longSide(JSONObject variant) {
        JSONObject play = variant.optJSONObject("PlayAddr");
        if (play == null) return 0;
        return Math.max(play.optInt("Width", 0), play.optInt("Height", 0));
    }

    private static String codecLabel(String codecType) {
        if (codecType == null || codecType.isEmpty()) return "";
        String c = codecType.toLowerCase(Locale.US);
        if (c.contains("h265") || c.contains("hevc") || c.contains("bytevc")) {
            return "H.265/HEVC";
        }
        if (c.contains("h264") || c.contains("avc")) return "H.264";
        return codecType;
    }

    /**
     * Ambil itemStruct dari JSON rehydration halaman TikTok.
     * Null kalau halaman tidak berisi data video yang bisa dipakai
     * (halaman challenge kecil, login wall, statusCode bukan 0, dsb).
     *
     * Jalur datanya beda per User-Agent (terbukti dari log HP +
     * halaman contoh): desktop menaruh item di
     * "webapp.video-detail", mobile (reflow) di
     * "webapp.reflow.video.detail". Keduanya dicoba, lalu pencarian
     * rekursif terbatas untuk itemStruct ber-ID cocok sebagai
     * jaga-jaga TikTok mengganti nama kunci lagi. foundPath[0]
     * diisi jalur yang ketemu untuk log.
     */
    private static JSONObject tiktokItem(String body, String videoId,
                                         String[] foundPath) {
        if (body == null) return null;
        Matcher m = Pattern.compile(
                "<script id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>",
                Pattern.DOTALL).matcher(body);
        if (!m.find()) return null;
        try {
            JSONObject data = new JSONObject(m.group(1));
            JSONObject scope = data.optJSONObject("__DEFAULT_SCOPE__");
            if (scope == null) return null;
            String[] paths = {"webapp.video-detail",
                    "webapp.reflow.video.detail"};
            for (String path : paths) {
                JSONObject detail = scope.optJSONObject(path);
                if (detail == null) continue;
                if (detail.has("statusCode")
                        && detail.optInt("statusCode", -1) != 0) continue;
                JSONObject itemInfo = detail.optJSONObject("itemInfo");
                JSONObject item = itemInfo == null ? null
                        : itemInfo.optJSONObject("itemStruct");
                if (item != null && tiktokItemUsable(item)) {
                    foundPath[0] = path;
                    return item;
                }
            }
            JSONObject item = findItemStruct(scope, videoId, 0, new int[]{0});
            if (item != null) {
                foundPath[0] = "pencarian rekursif itemStruct";
                return item;
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Item dianggap bisa dipakai hanya kalau ada media nyata:
     * playAddr/downloadAddr, varian bitrateInfo dengan UrlList,
     * atau gambar slide foto. Objek video kosong tidak cukup.
     */
    private static boolean tiktokItemUsable(JSONObject item) {
        JSONObject video = item.optJSONObject("video");
        if (video != null) {
            if (!video.optString("playAddr").isEmpty()
                    || !video.optString("downloadAddr").isEmpty()) {
                return true;
            }
            JSONArray bitrates = video.optJSONArray("bitrateInfo");
            if (bitrates != null) {
                for (int i = 0; i < bitrates.length(); i++) {
                    JSONObject v = bitrates.optJSONObject(i);
                    if (v != null && !firstUrlList(
                            v.optJSONObject("PlayAddr")).isEmpty()) {
                        return true;
                    }
                }
            }
        }
        JSONObject imagePost = item.optJSONObject("imagePost");
        if (imagePost != null) {
            JSONArray images = imagePost.optJSONArray("images");
            if (images != null) {
                for (int i = 0; i < images.length(); i++) {
                    JSONObject img = images.optJSONObject(i);
                    if (img != null && !firstUrlList(
                            img.optJSONObject("imageURL")).isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Cari rekursif objek "itemStruct" di bawah node, kedalaman dan
     * jumlah node dibatasi. Kalau videoId diketahui, hanya item
     * ber-ID sama yang diterima; kalau tidak, item pertama yang
     * medianya bisa dipakai.
     */
    private static JSONObject findItemStruct(Object node, String videoId,
                                             int depth, int[] budget) {
        if (node == null || depth > 8 || budget[0]++ > 20000) return null;
        if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            JSONObject item = obj.optJSONObject("itemStruct");
            if (item != null && tiktokItemUsable(item)
                    && (videoId == null || videoId.isEmpty()
                            || videoId.equals(item.optString("id")))) {
                return item;
            }
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                JSONObject found = findItemStruct(obj.opt(keys.next()),
                        videoId, depth + 1, budget);
                if (found != null) return found;
            }
        } else if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject found = findItemStruct(arr.opt(i),
                        videoId, depth + 1, budget);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** ID video TikTok dari URL /video/<id>, kosong kalau tidak ada. */
    private static String tiktokVideoId(String url) {
        if (url == null) return "";
        Matcher m = Pattern.compile("/video/(\\d+)").matcher(url);
        return m.find() ? m.group(1) : "";
    }

    /**
     * URL kanonis tanpa query pelacak (_r/_t dibuang): dari URL akhir
     * redirect kalau bentuknya /@user/video/<id>, selain itu dibangun
     * dari ID saja. Kosong kalau dua-duanya tidak diketahui.
     */
    private static String tiktokCanonical(String finalUrl, String videoId) {
        if (finalUrl != null) {
            Matcher m = Pattern.compile(
                    "https?://[^/]*tiktok\\.com/(@[^/?#]+/video/\\d+)")
                    .matcher(finalUrl);
            if (m.find()) return "https://www.tiktok.com/" + m.group(1);
        }
        if (videoId != null && !videoId.isEmpty()) {
            // /video/<id> saja mengembalikan halaman 404; username
            // placeholder @x terbukti diterima dan item-nya sama.
            return "https://www.tiktok.com/@x/video/" + videoId;
        }
        return "";
    }

    // ------------------------------------------------------------ X/Twitter

    private static Models.ScrapeResult twitterX(String url) throws Exception {
        Models.ScrapeResult result = new Models.ScrapeResult("X/Twitter", url);
        Matcher m = Pattern.compile("(?:x|twitter)\\.com/[^/]+/status/(\\d+)")
                .matcher(url);
        if (!m.find()) {
            throw fail("X/Twitter", url,
                    "Link X harus link postingan (…/status/…), bukan profil/home.",
                    result.log);
        }
        String id = m.group(1);
        Http http = new Http();
        Http.Response r = http.getApi("https://cdn.syndication.twimg.com/tweet-result?id="
                + id + "&lang=en&token=" + syndicationToken(id));
        result.addLog("Sindikasi embed HTTP " + r.status);
        if (!r.ok()) {
            throw fail("X/Twitter", url,
                    "Postingan tidak bisa dibaca (HTTP " + r.status
                            + "). Mungkin privat, terhapus, atau dibatasi umur.",
                    result.log);
        }
        JSONObject j = new JSONObject(r.body);
        result.title = j.optString("text");
        JSONObject user = j.optJSONObject("user");
        if (user != null) {
            result.author = user.optString("name")
                    + (user.optString("screen_name").isEmpty() ? ""
                    : " (@" + user.optString("screen_name") + ")");
            result.username = user.optString("screen_name");
        }
        JSONArray mediaList = j.optJSONArray("mediaDetails");
        if (mediaList == null || mediaList.length() == 0) {
            throw fail("X/Twitter", url,
                    "Postingan ini tidak punya video/foto yang bisa diunduh.",
                    result.log);
        }
        for (int i = 0; i < mediaList.length(); i++) {
            JSONObject md = mediaList.optJSONObject(i);
            if (md == null) continue;
            String thumb = md.optString("media_url_https");
            if (result.thumbnail.isEmpty()) result.thumbnail = thumb;
            JSONObject videoInfo = md.optJSONObject("video_info");
            List<JSONObject> variants = new ArrayList<>();
            if (videoInfo != null) {
                long millis = videoInfo.optLong("duration_millis", 0);
                if (millis > 0 && result.durationSec < 0) {
                    result.durationSec = millis / 1000;
                }
                JSONArray vs = videoInfo.optJSONArray("variants");
                if (vs != null) {
                    for (int k = 0; k < vs.length(); k++) {
                        JSONObject v = vs.optJSONObject(k);
                        if (v != null && "video/mp4".equals(v.optString("content_type"))) {
                            variants.add(v);
                        }
                    }
                }
            }
            Collections.sort(variants, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject a, JSONObject b) {
                    return Long.compare(b.optLong("bitrate", 0), a.optLong("bitrate", 0));
                }
            });
            String prefix = mediaList.length() > 1 ? "Media " + (i + 1) + " • " : "";
            for (JSONObject v : variants) {
                String label = prefix + "Video MP4";
                long bitrate = v.optLong("bitrate", 0);
                if (bitrate > 0) {
                    label += " • " + String.format(Locale.US, "%.1f Mbps",
                            bitrate / 1000000.0);
                }
                result.options.add(new Models.MediaOption(label, v.optString("url"),
                        Models.Kind.VIDEO, "mp4", false, "https://x.com/"));
            }
            if (variants.isEmpty() && !thumb.isEmpty()) {
                String original = thumb + (thumb.contains("?") ? "&" : "?") + "name=orig";
                result.options.add(new Models.MediaOption(prefix + "Foto ukuran asli",
                        original, Models.Kind.IMAGE, extOf(thumb, "jpg"), false,
                        "https://x.com/"));
            }
        }
        if (result.options.isEmpty()) {
            throw fail("X/Twitter", url,
                    "Media postingan tidak ditemukan.", result.log);
        }
        result.addLog("Pilihan media: " + result.options.size());
        return result;
    }

    /** Token sindikasi embed X: base36 dari (id/1e15)*pi, ala widget resmi. */
    static String syndicationToken(String tweetId) {
        double n = (Double.parseDouble(tweetId) / 1e15) * Math.PI;
        String digits = "0123456789abcdefghijklmnopqrstuvwxyz";
        long intPart = (long) n;
        double frac = n - intPart;
        StringBuilder out = new StringBuilder();
        if (intPart == 0) out.append('0');
        StringBuilder reversed = new StringBuilder();
        while (intPart > 0) {
            reversed.append(digits.charAt((int) (intPart % 36)));
            intPart /= 36;
        }
        out.append(reversed.reverse());
        if (frac > 0) {
            out.append('.');
            for (int i = 0; i < 12; i++) {
                frac *= 36;
                int d = (int) frac;
                out.append(digits.charAt(d));
                frac -= d;
                if (frac == 0) break;
            }
        }
        return out.toString().replace("0", "").replace(".", "");
    }

    // ------------------------------------------------------------ Facebook

    private static Models.ScrapeResult facebook(String url) throws Exception {
        Models.ScrapeResult result = new Models.ScrapeResult("Facebook", url);
        Http http = new Http();
        Http.Response page = http.get(url);
        result.addLog("Halaman video HTTP " + page.status);
        Map<String, String> og = ogTags(page.body);
        result.title = firstNonEmpty(og.get("og:title"), og.get("og:description"));
        result.thumbnail = og.get("og:image") == null ? "" : og.get("og:image");
        result.username = usernameFromOgTitle(result.title);

        String embed = "https://www.facebook.com/plugins/video.php?href="
                + URLEncoder.encode(url, "UTF-8") + "&show_text=false";
        Http.Response embedPage = http.get(embed);
        result.addLog("Embed plugin HTTP " + embedPage.status);
        String html = embedPage.body.replace("\\/", "/");

        String[][] keys = {
                {"hd_src", "Video MP4 • HD"},
                {"playable_url_quality_hd", "Video MP4 • HD"},
                {"sd_src", "Video MP4 • SD"},
                {"playable_url", "Video MP4 • SD"},
        };
        Set<String> seen = new HashSet<>();
        for (String[] pair : keys) {
            Matcher m = Pattern.compile("\"" + pair[0] + "\"\\s*:\\s*\"([^\"]+)\"")
                    .matcher(html);
            boolean found = m.find();
            result.addLog(pair[0] + ": " + (found ? "ada" : "tidak ada"));
            if (!found) continue;
            String media = unescape(m.group(1));
            if (seen.add(media)) {
                result.options.add(new Models.MediaOption(pair[1], media,
                        Models.Kind.VIDEO, "mp4", false, "https://www.facebook.com/"));
            }
        }
        if (result.options.isEmpty()) {
            throw fail("Facebook", url,
                    "Video tidak ditemukan. NataScrape hanya bisa video Facebook "
                            + "publik; reels/story/konten privat biasanya butuh login.",
                    result.log);
        }
        return result;
    }

    // ------------------------------------------------------------ Pinterest

    private static Models.ScrapeResult pinterest(String url) throws Exception {
        Models.ScrapeResult result = new Models.ScrapeResult("Pinterest", url);
        Http http = new Http();
        Http.Response page = http.get(url);
        result.addLog("Halaman pin HTTP " + page.status);
        Map<String, String> og = ogTags(page.body);
        result.title = firstNonEmpty(og.get("og:title"), og.get("og:description"));
        result.username = firstNonEmpty(jsonStringField(page.body, "username"),
                usernameFromOgTitle(result.title));
        String ogImage = og.get("og:image") == null ? "" : og.get("og:image");
        result.thumbnail = ogImage;

        String ogVideo = firstNonEmpty(og.get("og:video"), og.get("og:video:url"));
        Set<String> seen = new HashSet<>();
        if (!ogVideo.isEmpty() && seen.add(ogVideo)) {
            result.options.add(new Models.MediaOption("Video MP4", ogVideo,
                    Models.Kind.VIDEO, "mp4", false, "https://www.pinterest.com/"));
        }
        Matcher vm = Pattern.compile("https://v\\.pinimg\\.com/[^\"'\\\\ ]+\\.mp4")
                .matcher(page.body);
        while (vm.find()) {
            String media = vm.group();
            if (seen.add(media)) {
                result.options.add(new Models.MediaOption("Video MP4", media,
                        Models.Kind.VIDEO, "mp4", false, "https://www.pinterest.com/"));
            }
        }
        if (!result.options.isEmpty()) return result;

        // Foto: varian pinimg dengan nama file yang sama, urut terbesar.
        String fileName = ogImage.contains("/")
                ? ogImage.substring(ogImage.lastIndexOf('/') + 1) : "";
        List<String[]> variants = new ArrayList<>(); // [lebar, url]
        Matcher im = Pattern.compile("https://i\\.pinimg\\.com/[^\"'\\\\ ]+")
                .matcher(page.body);
        Set<String> seenUrls = new HashSet<>();
        while (im.find()) {
            String candidate = im.group();
            if (!seenUrls.add(candidate)) continue;
            if (!fileName.isEmpty() && !candidate.endsWith("/" + fileName)) continue;
            Matcher wm = Pattern.compile("pinimg\\.com/(\\d+)x").matcher(candidate);
            int width = wm.find() ? Integer.parseInt(wm.group(1)) : 0;
            variants.add(new String[]{String.valueOf(width), candidate});
        }
        Collections.sort(variants, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                return Integer.compare(Integer.parseInt(b[0]), Integer.parseInt(a[0]));
            }
        });
        // /originals/ hanya ditawarkan kalau terbukti hidup (sering 403).
        if (!ogImage.isEmpty()) {
            String originals = ogImage.replaceFirst("pinimg\\.com/\\d+x/",
                    "pinimg.com/originals/");
            if (!originals.equals(ogImage)) {
                int status = http.headStatus(originals, "https://www.pinterest.com/");
                result.addLog("Cek /originals/ HTTP " + status);
                if (status == 200 || status == 206) {
                    result.options.add(new Models.MediaOption("Foto • original",
                            originals, Models.Kind.IMAGE, extOf(originals, "jpg"),
                            false, "https://www.pinterest.com/"));
                }
            }
        }
        for (String[] variant : variants) {
            int width = Integer.parseInt(variant[0]);
            String label = width > 0 ? "Foto • " + width + "x" : "Foto";
            if (seen.add(variant[1])) {
                result.options.add(new Models.MediaOption(label, variant[1],
                        Models.Kind.IMAGE, extOf(variant[1], "jpg"), false,
                        "https://www.pinterest.com/"));
            }
        }
        if (result.options.isEmpty() && !ogImage.isEmpty()) {
            result.options.add(new Models.MediaOption("Foto", ogImage,
                    Models.Kind.IMAGE, extOf(ogImage, "jpg"), false,
                    "https://www.pinterest.com/"));
        }
        if (result.options.isEmpty()) {
            throw fail("Pinterest", url,
                    "Media pin tidak ditemukan di halaman.", result.log);
        }
        result.addLog("Pilihan media: " + result.options.size());
        return result;
    }

    // ------------------------------------------------------------ Reddit

    private static Models.ScrapeResult reddit(String url) throws Exception {
        Models.ScrapeResult result = new Models.ScrapeResult("Reddit", url);
        Http http = new Http();
        Matcher m = Pattern.compile("comments/([a-z0-9]+)(?:/([^/?#]+))?")
                .matcher(url);
        String postId = m.find() ? m.group(1) : null;
        String slugTitle = m.group(2) == null ? "" : m.group(2).replace('_', ' ');
        result.title = slugTitle;

        // 1) JSON publik (di HP sering lolos, di datacenter sering 403).
        if (postId != null) {
            try {
                Http.Response json = http.getApi(
                        "https://www.reddit.com/comments/" + postId + ".json");
                result.addLog("JSON publik HTTP " + json.status);
                if (json.ok()) {
                    JSONArray root = new JSONArray(json.body);
                    JSONObject post = root.getJSONObject(0).getJSONObject("data")
                            .getJSONArray("children").getJSONObject(0)
                            .getJSONObject("data");
                    if (fillRedditPost(http, result, post)) return result;
                }
            } catch (Exception e) {
                result.addLog("JSON publik gagal: " + e.getMessage());
            }
        }

        // 2) Embed -> ID v.redd.it / gambar i.redd.it.
        String embed = url.replaceFirst("^(https?://)(www\\.|old\\.)?reddit\\.com",
                "$1embed.reddit.com");
        Http.Response embedPage = http.get(embed);
        result.addLog("Embed HTTP " + embedPage.status);
        String html = embedPage.body.replace("\\/", "/");
        Map<String, String> og = ogTags(html);
        if (result.title.isEmpty()) {
            result.title = firstNonEmpty(og.get("og:title"), og.get("og:description"));
        }
        if (result.thumbnail.isEmpty() && og.get("og:image") != null) {
            result.thumbnail = og.get("og:image");
        }
        Matcher vm = Pattern.compile("https://v\\.redd\\.it/([a-z0-9]+)").matcher(html);
        if (vm.find()) {
            String vid = vm.group(1);
            result.addLog("ID v.redd.it ditemukan");
            addRedditHlsOptions(http, result,
                    "https://v.redd.it/" + vid + "/HLSPlaylist.m3u8");
            if (!result.options.isEmpty()) return result;
        }
        Matcher im = Pattern.compile("https://i\\.redd\\.it/[^\"'\\\\ ]+").matcher(html);
        Set<String> seen = new HashSet<>();
        int photoNo = 1;
        while (im.find()) {
            String media = im.group();
            if (seen.add(media)) {
                result.options.add(new Models.MediaOption("Foto " + photoNo++, media,
                        Models.Kind.IMAGE, extOf(media, "jpg"), false,
                        "https://www.reddit.com/"));
            }
        }
        if (!result.options.isEmpty()) return result;
        throw fail("Reddit", url,
                "Media postingan tidak ditemukan. Mungkin postingan teks/link, "
                        + "privat, atau Reddit memblokir permintaan ini.", result.log);
    }

    private static boolean fillRedditPost(Http http, Models.ScrapeResult result,
                                          JSONObject post) throws Exception {
        result.title = firstNonEmpty(post.optString("title"), result.title);
        result.author = post.optString("author");
        result.username = result.author;
        String thumb = post.optString("thumbnail");
        if (thumb.startsWith("http")) result.thumbnail = thumb;

        JSONObject media = post.optJSONObject("media");
        JSONObject rv = media == null ? null : media.optJSONObject("reddit_video");
        if (rv == null) {
            JSONObject secure = post.optJSONObject("secure_media");
            rv = secure == null ? null : secure.optJSONObject("reddit_video");
        }
        if (rv != null) {
            long duration = rv.optLong("duration", -1);
            if (duration > 0) result.durationSec = duration;
            String hls = rv.optString("hls_url");
            if (!hls.isEmpty()) {
                addRedditHlsOptions(http, result, hls);
            }
            String fallback = rv.optString("fallback_url");
            if (!fallback.isEmpty()) {
                result.options.add(new Models.MediaOption(
                        "Video MP4 • DASH (mungkin tanpa suara)", fallback,
                        Models.Kind.VIDEO, "mp4", false, "https://www.reddit.com/"));
            }
            if (!result.options.isEmpty()) return true;
        }
        // Crosspost: media ada di postingan asal.
        JSONArray crossposts = post.optJSONArray("crosspost_parent_list");
        if (crossposts != null && crossposts.length() > 0) {
            JSONObject parent = crossposts.optJSONObject(0);
            if (parent != null && fillRedditPost(http, result, parent)) return true;
        }
        // Galeri foto.
        JSONObject metadata = post.optJSONObject("media_metadata");
        if (metadata != null) {
            JSONArray order = null;
            JSONObject gallery = post.optJSONObject("gallery_data");
            if (gallery != null) order = gallery.optJSONArray("items");
            List<String> ids = new ArrayList<>();
            if (order != null) {
                for (int i = 0; i < order.length(); i++) {
                    JSONObject item = order.optJSONObject(i);
                    if (item != null) ids.add(item.optString("media_id"));
                }
            } else {
                java.util.Iterator<String> keys = metadata.keys();
                while (keys.hasNext()) ids.add(keys.next());
            }
            int photoNo = 1;
            for (String id : ids) {
                JSONObject entry = metadata.optJSONObject(id);
                JSONObject source = entry == null ? null : entry.optJSONObject("s");
                String imageUrl = source == null ? "" : unescape(source.optString("u"));
                if (!imageUrl.isEmpty()) {
                    result.options.add(new Models.MediaOption("Foto " + photoNo++,
                            imageUrl, Models.Kind.IMAGE, extOf(imageUrl, "jpg"), false,
                            "https://www.reddit.com/"));
                }
            }
            if (!result.options.isEmpty()) return true;
        }
        String dest = post.optString("url_overridden_by_dest");
        if (dest.contains("i.redd.it")) {
            result.options.add(new Models.MediaOption("Foto", dest,
                    Models.Kind.IMAGE, extOf(dest, "jpg"), false,
                    "https://www.reddit.com/"));
            return true;
        }
        if (dest.contains("v.redd.it")) {
            addRedditHlsOptions(http, result, dest + "/HLSPlaylist.m3u8");
            return !result.options.isEmpty();
        }
        return false;
    }

    /** Ambil playlist master HLS Reddit, tawarkan tiap varian resolusi. */
    private static void addRedditHlsOptions(Http http, Models.ScrapeResult result,
                                            String masterUrl) {
        try {
            Http.Response playlist = http.getApi(masterUrl, Http.UA_DESKTOP,
                    "https://www.reddit.com/");
            result.addLog("Playlist HLS HTTP " + playlist.status);
            if (!playlist.ok()) return;
            List<String[]> variants = Hls.parseMasterVariants(playlist.body, masterUrl);
            for (String[] variant : variants) {
                // variant: [bandwidth, resolution, url]
                String label = "Video HLS";
                if (!variant[1].isEmpty()) label += " • " + variant[1];
                long bandwidth = parseLong(variant[0]);
                if (bandwidth > 0) {
                    label += " • " + String.format(Locale.US, "%.1f Mbps",
                            bandwidth / 1000000.0);
                }
                result.options.add(new Models.MediaOption(label, variant[2],
                        Models.Kind.VIDEO, "ts", true, "https://www.reddit.com/"));
            }
            if (variants.isEmpty() && playlist.body.contains("#EXTINF")) {
                result.options.add(new Models.MediaOption("Video HLS", masterUrl,
                        Models.Kind.VIDEO, "ts", true, "https://www.reddit.com/"));
            }
        } catch (Exception e) {
            result.addLog("Playlist HLS gagal: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------ SoundCloud

    private static Models.ScrapeResult soundcloud(String url) throws Exception {
        Models.ScrapeResult result = new Models.ScrapeResult("SoundCloud", url);
        Http http = new Http();
        String clientId = findSoundCloudClientId(http, result);
        if (clientId == null) {
            throw fail("SoundCloud", url,
                    "Gagal mengambil client_id publik SoundCloud. "
                            + "Situsnya mungkin berubah; coba lagi nanti.", result.log);
        }
        Http.Response resolve = http.getApi("https://api-v2.soundcloud.com/resolve?url="
                + URLEncoder.encode(url, "UTF-8") + "&client_id=" + clientId);
        result.addLog("Resolve HTTP " + resolve.status);
        if (!resolve.ok()) {
            throw fail("SoundCloud", url,
                    "Track tidak bisa dibaca (HTTP " + resolve.status
                            + "). Mungkin privat, terhapus, atau dibatasi wilayah.",
                    result.log);
        }
        JSONObject track = new JSONObject(resolve.body);
        String kind = track.optString("kind");
        result.addLog("kind: " + kind);
        if ("playlist".equals(kind)) {
            throw fail("SoundCloud", url,
                    "Link playlist belum didukung di v1. Tempel link track-nya "
                            + "satu per satu ya.", result.log);
        }
        result.title = track.optString("title");
        JSONObject user = track.optJSONObject("user");
        if (user != null) {
            result.author = user.optString("username");
            result.username = firstNonEmpty(user.optString("permalink"),
                    user.optString("username"));
        }
        String artwork = track.optString("artwork_url");
        result.thumbnail = artwork.replace("-large", "-t500x500");
        long durationMs = track.optLong("duration", 0);
        if (durationMs > 0) result.durationSec = durationMs / 1000;
        if ("SNIP".equals(track.optString("policy"))) {
            result.note = "Track ini kemungkinan hanya preview (Go+).";
        }

        JSONObject media = track.optJSONObject("media");
        JSONArray transcodings = media == null ? null
                : media.optJSONArray("transcodings");
        if (transcodings == null || transcodings.length() == 0) {
            throw fail("SoundCloud", url,
                    "Track ini tidak punya stream yang bisa diunduh "
                            + "(mungkin Go+/preview).", result.log);
        }
        // Progressive (file langsung) dulu, lalu HLS.
        List<JSONObject> ordered = new ArrayList<>();
        for (String proto : new String[]{"progressive", "hls"}) {
            for (int i = 0; i < transcodings.length(); i++) {
                JSONObject t = transcodings.optJSONObject(i);
                if (t == null) continue;
                JSONObject format = t.optJSONObject("format");
                if (format != null && proto.equals(format.optString("protocol"))) {
                    ordered.add(t);
                }
            }
        }
        for (JSONObject t : ordered) {
            JSONObject format = t.optJSONObject("format");
            String protocol = format == null ? "" : format.optString("protocol");
            String mime = format == null ? "" : format.optString("mime_type");
            String preset = t.optString("preset");
            try {
                Http.Response stream = http.getApi(t.optString("url")
                        + "?client_id=" + clientId);
                result.addLog("Stream " + protocol + " HTTP " + stream.status);
                if (!stream.ok()) continue;
                String streamUrl = new JSONObject(stream.body).optString("url");
                if (streamUrl.isEmpty()) continue;
                boolean hls = "hls".equals(protocol);
                String ext = extForAudioMime(mime);
                String label = "Audio " + ext.toUpperCase(Locale.US)
                        + (hls ? " • HLS" : " • file langsung");
                if (!preset.isEmpty()) label += " • " + preset;
                result.options.add(new Models.MediaOption(label, streamUrl,
                        Models.Kind.AUDIO, ext, hls, "https://soundcloud.com/"));
            } catch (Exception e) {
                result.addLog("Stream " + protocol + " gagal: " + e.getMessage());
            }
        }
        if (result.options.isEmpty()) {
            throw fail("SoundCloud", url,
                    "Stream track tidak bisa diambil (mungkin dibatasi wilayah/Go+).",
                    result.log);
        }
        return result;
    }

    private static String findSoundCloudClientId(Http http, Models.ScrapeResult result)
            throws IOException {
        Http.Response home = http.get("https://soundcloud.com/");
        result.addLog("Halaman SoundCloud HTTP " + home.status);
        List<String> scripts = new ArrayList<>();
        Matcher m = Pattern.compile("src=\"(https://a-v2\\.sndcdn\\.com/assets/[^\"]+\\.js)\"")
                .matcher(home.body);
        while (m.find()) scripts.add(m.group(1));
        result.addLog("Bundle JS ditemukan: " + scripts.size());
        int from = Math.max(0, scripts.size() - 8);
        for (int i = scripts.size() - 1; i >= from; i--) {
            try {
                Http.Response js = http.getApi(scripts.get(i));
                Matcher cm = Pattern.compile("client_id\\s*[:=]\\s*\"([A-Za-z0-9]{20,})\"")
                        .matcher(js.body);
                if (cm.find()) {
                    result.addLog("client_id dinamis ditemukan");
                    return cm.group(1);
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    // ------------------------------------------------------------ Instagram (beta)

    private static Models.ScrapeResult instagram(String url) throws Exception {
        Models.ScrapeResult result = new Models.ScrapeResult("Instagram (beta)", url);
        Http http = new Http();
        Matcher codeMatcher = Pattern.compile(
                "instagram\\.com/(?:p|reel|reels|tv)/([\\w-]+)").matcher(url);
        String code = codeMatcher.find() ? codeMatcher.group(1) : null;

        Http.Response page = http.get(url);
        result.addLog("Halaman post HTTP " + page.status);
        boolean loginWall = page.finalUrl.contains("/accounts/login")
                || (!page.body.contains("scontent")
                && !page.body.contains("video_url")
                && page.body.toLowerCase(Locale.US).contains("login"));
        result.addLog("Login wall: " + loginWall);
        Map<String, String> og = ogTags(page.body);
        result.title = firstNonEmpty(og.get("og:title"), og.get("og:description"));
        result.thumbnail = og.get("og:image") == null ? "" : og.get("og:image");
        result.username = firstNonEmpty(jsonStringField(page.body, "username"),
                usernameFromOgTitle(result.title));
        String ogVideo = firstNonEmpty(og.get("og:video"), og.get("og:video:url"));
        Set<String> seen = new HashSet<>();
        if (!ogVideo.isEmpty() && seen.add(ogVideo)) {
            result.options.add(new Models.MediaOption("Video MP4", ogVideo,
                    Models.Kind.VIDEO, "mp4", false, "https://www.instagram.com/"));
        }

        if (code != null && result.options.isEmpty()) {
            Http.Response embed = http.get(
                    "https://www.instagram.com/p/" + code + "/embed/captioned/");
            result.addLog("Embed HTTP " + embed.status);
            String html = embed.body.replace("\\/", "/").replace("&quot;", "\"");
            Matcher vm = Pattern.compile("\"video_url\"\\s*:\\s*\"([^\"]+)\"").matcher(html);
            while (vm.find()) {
                String media = unescape(vm.group(1));
                if (seen.add(media)) {
                    result.options.add(new Models.MediaOption("Video MP4", media,
                            Models.Kind.VIDEO, "mp4", false,
                            "https://www.instagram.com/"));
                }
            }
            if (result.options.isEmpty()) {
                Matcher dm = Pattern.compile("\"display_url\"\\s*:\\s*\"([^\"]+)\"")
                        .matcher(html);
                int photoNo = 1;
                while (dm.find()) {
                    String media = unescape(dm.group(1));
                    if (seen.add(media)) {
                        if (result.thumbnail.isEmpty()) result.thumbnail = media;
                        result.options.add(new Models.MediaOption("Foto " + photoNo++,
                                media, Models.Kind.IMAGE, extOf(media, "jpg"), false,
                                "https://www.instagram.com/"));
                    }
                }
            }
        }
        if (result.options.isEmpty()) {
            throw fail("Instagram (beta)", url, loginWall
                    ? "Instagram meminta login untuk link ini (beta: sering kena "
                    + "login wall). Coba postingan publik lain, atau pakai NataDL."
                    : "Media Instagram tidak ditemukan di halaman embed (beta).",
                    result.log);
        }
        result.note = "Instagram masih beta: kadang kena login wall.";
        return result;
    }

    // ------------------------------------------------------------ helper

    /**
     * Username dari og:title pola umum: "Nama (@username) ...",
     * "username on Instagram: ...", "username (@...)".
     * Kosong kalau tidak ketemu (nama file kembali ke judul saja).
     */
    static String usernameFromOgTitle(String title) {
        if (title == null) return "";
        Matcher handle = Pattern.compile("\\(@([A-Za-z0-9._]+)\\)")
                .matcher(title);
        if (handle.find()) return handle.group(1);
        Matcher onIg = Pattern.compile(
                "^([A-Za-z0-9._]+) on Instagram").matcher(title.trim());
        if (onIg.find()) return onIg.group(1);
        return "";
    }

    /** Nilai string pertama "field":"..." di JSON halaman, bila ada. */
    static String jsonStringField(String html, String field) {
        if (html == null) return "";
        Matcher m = Pattern.compile(
                "\"" + field + "\"\\s*:\\s*\"([A-Za-z0-9._-]{2,40})\"")
                .matcher(html);
        return m.find() ? m.group(1) : "";
    }

    static Map<String, String> ogTags(String html) {
        Map<String, String> tags = new LinkedHashMap<>();
        Pattern[] patterns = {
                Pattern.compile("<meta[^>]+(?:property|name)=[\"']"
                        + "(og:[^\"']+|twitter:[^\"']+)[\"'][^>]+content=[\"']([^\"']*)[\"']",
                        Pattern.CASE_INSENSITIVE),
                Pattern.compile("<meta[^>]+content=[\"']([^\"']*)[\"'][^>]+"
                        + "(?:property|name)=[\"'](og:[^\"']+|twitter:[^\"']+)[\"']",
                        Pattern.CASE_INSENSITIVE),
        };
        for (int p = 0; p < patterns.length; p++) {
            Matcher m = patterns[p].matcher(html);
            while (m.find()) {
                String key = (p == 0 ? m.group(1) : m.group(2)).toLowerCase(Locale.US);
                String value = unescapeHtml(p == 0 ? m.group(2) : m.group(1));
                if (!tags.containsKey(key)) tags.put(key, value);
            }
        }
        return tags;
    }

    /** Unescape string JSON/HTML seadanya: \\/, \\uXXXX, &amp; dll. */
    static String unescape(String s) {
        if (s == null) return "";
        String out = s.replace("\\/", "/");
        Matcher m = Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(out);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            char c = (char) Integer.parseInt(m.group(1), 16);
            m.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf(c)));
        }
        m.appendTail(sb);
        return unescapeHtml(sb.toString());
    }

    static String unescapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    private static String firstUrlList(JSONObject holder) {
        if (holder == null) return "";
        JSONArray list = holder.optJSONArray("UrlList");
        if (list == null) list = holder.optJSONArray("urlList");
        if (list == null || list.length() == 0) return "";
        return list.optString(0);
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    static String extOf(String url, String fallback) {
        try {
            String path = new java.net.URL(url).getPath().toLowerCase(Locale.US);
            int dot = path.lastIndexOf('.');
            if (dot > 0) {
                String ext = path.substring(dot + 1);
                if (ext.matches("[a-z0-9]{2,5}")) return ext;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private static String extForAudioMime(String mime) {
        if (mime == null) return "mp3";
        String m = mime.toLowerCase(Locale.US);
        if (m.contains("mpeg")) return "mp3";
        if (m.contains("mp4")) return "m4a";
        if (m.contains("ogg") || m.contains("opus")) return "ogg";
        if (m.contains("aac")) return "aac";
        return "mp3";
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static String hostOf(String url) {
        try {
            String host = new java.net.URL(url).getHost();
            return host == null ? "" : host.toLowerCase(Locale.US);
        } catch (Exception e) {
            return "";
        }
    }

    private static String platformName(String host) {
        if (host.endsWith("tiktok.com")) return "TikTok";
        if (host.equals("x.com") || host.endsWith("twitter.com")) return "X/Twitter";
        if (host.endsWith("facebook.com") || host.equals("fb.watch")) return "Facebook";
        if (host.contains("pinterest.") || host.equals("pin.it")) return "Pinterest";
        if (host.endsWith("reddit.com") || host.equals("redd.it")) return "Reddit";
        if (host.endsWith("soundcloud.com")) return "SoundCloud";
        if (host.endsWith("instagram.com")) return "Instagram (beta)";
        if (host.contains("threads.")) return "Threads";
        if (host.contains("spotify")) return "Spotify";
        if (host.endsWith("bandcamp.com")) return "Bandcamp";
        if (host.contains("bilibili")) return "Bilibili";
        if (host.endsWith("pixiv.net")) return "Pixiv";
        if (host.contains("douyin")) return "Douyin";
        if (host.contains("rednote") || host.contains("xiaohongshu")
                || host.contains("xhslink")) return "RedNote";
        if (host.contains("youtube") || host.equals("youtu.be")) {
            return "YouTube (audio saja)";
        }
        if (host.contains("music.apple")) return "Apple Music";
        if (host.contains("terabox")) return "TeraBox";
        if (host.endsWith("mediafire.com")) return "MediaFire";
        if (host.contains("sfile.")) return "Sfile";
        if (host.endsWith("pixeldrain.com")) return "Pixeldrain";
        if (host.endsWith("catbox.moe")) return "Catbox";
        if (host.contains("google.com")) return "Google Drive";
        if (host.endsWith("krakenfiles.com")) return "Krakenfiles";
        return "platform itu";
    }

    private static Models.ScrapeException fail(String platform, String url,
                                               String message, List<String> log) {
        return new Models.ScrapeException(platform, url, message, log);
    }
}
