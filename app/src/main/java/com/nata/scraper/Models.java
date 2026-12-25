package com.nata.scraper;

import java.util.ArrayList;
import java.util.List;

/** Model hasil scraping: satu konten + pilihan file yang benar-benar ditemukan. */
public final class Models {

    private Models() {
    }

    public enum Kind { VIDEO, AUDIO, IMAGE, FILE }

    // Kelompok pilihan khusus Instagram (v1.9.1): Foto (termasuk
    // Thumbnail) dan Video dipisah section. Platform lain tidak
    // dikelompokkan (tampilan lama dipertahankan, mis. TikTok).
    public static final int GROUP_NONE = -1;
    public static final int GROUP_PHOTO = 0;
    public static final int GROUP_VIDEO = 1;
    public static final int GROUP_OTHER = 2;

    public static boolean isInstagram(String platform) {
        return platform != null && platform.startsWith("Instagram");
    }

    /** Kelompok opsi IG; GROUP_NONE untuk platform selain IG. */
    public static int instagramGroup(String platform, MediaOption option) {
        if (!isInstagram(platform) || option == null) return GROUP_NONE;
        if (option.kind == Kind.IMAGE) return GROUP_PHOTO;
        if (option.kind == Kind.VIDEO || option.extractAudio) {
            return GROUP_VIDEO;
        }
        return GROUP_OTHER;
    }

    /**
     * Indeks opsi per kelompok IG, urutan asli dipertahankan di
     * dalam kelompok. Array kosong untuk platform selain IG.
     */
    public static java.util.List<java.util.List<Integer>> instagramGroups(
            String platform, java.util.List<MediaOption> options) {
        java.util.List<java.util.List<Integer>> groups =
                new java.util.ArrayList<>();
        if (!isInstagram(platform) || options == null) return groups;
        for (int g = 0; g < 3; g++) groups.add(new java.util.ArrayList<>());
        for (int i = 0; i < options.size(); i++) {
            int group = instagramGroup(platform, options.get(i));
            if (group >= 0) groups.get(group).add(i);
        }
        return groups;
    }

    /** Sumber label opsi dari akhiran " (dari X)" (+ " • ukuran"). */
    public static String optionSource(String label) {
        if (label == null) return "";
        int at = label.lastIndexOf(" (dari ");
        if (at < 0) return "";
        int close = label.indexOf(')', at);
        if (close < 0) return "";
        String tail = label.substring(close + 1);
        if (!tail.isEmpty() && !tail.startsWith(" \u2022 ")) return "";
        return label.substring(at + 7, close);
    }

    /**
     * Sumber bersama semua opsi bersumber (mis. "FastDL"), kosong
     * bila campur/tidak ada. Opsi audio ekstrak tanpa sumber
     * diabaikan (dibuat di HP, bukan dari layanan itu).
     */
    public static String commonOptionSource(
            java.util.List<MediaOption> options) {
        String found = "";
        if (options == null) return found;
        for (MediaOption option : options) {
            if (option == null) continue;
            String source = optionSource(option.label);
            if (source.isEmpty()) {
                if (option.extractAudio) continue;
                return "";
            }
            if (found.isEmpty()) found = source;
            else if (!found.equals(source)) return "";
        }
        return found;
    }

    /** Buang akhiran " (dari X)"; ukuran " • …" dipertahankan. */
    public static String stripOptionSource(String label) {
        if (label == null) return "";
        int at = label.lastIndexOf(" (dari ");
        if (at <= 0 || optionSource(label).isEmpty()) return label;
        int close = label.indexOf(')', at);
        return label.substring(0, at) + label.substring(close + 1);
    }

    public static final class MediaOption {
        public String label;
        public final String url;
        public final Kind kind;
        /** Ekstensi file tujuan tanpa titik, mis. mp4/mp3/jpg/ts. */
        public final String ext;
        public final boolean hls;
        public final String referer;
        /** UA sesi analisis yang sukses (null = default desktop). */
        public final String userAgent;
        /** Cookie sesi analisis; CDN TikTok menolak unduhan tanpa ini (403). */
        public final String cookie;
        /** Thumbnail khusus opsi ini (carousel); kosong = pakai thumbnail hasil. */
        public String thumbnailUrl = "";
        /** Ukuran file terdeteksi dari header, -1 = tidak diketahui. */
        public long sizeBytes = -1;
        /**
         * Opsi komposit foto+audio (post foto TikTok yang video
         * gerak aslinya tidak tersedia): URL foto diam + URL audio
         * yang digabung jadi MP4 di perangkat. Kosong = opsi biasa.
         */
        public String compositeImageUrl = "";
        public String compositeAudioUrl = "";
        /**
         * Audio saja dari video (IG/FB/X): url menunjuk file video,
         * trek audionya diekstrak di HP jadi M4A tanpa transcode.
         */
        public boolean extractAudio = false;
        /**
         * Unduhan POST-stream (Spotify via Spotisaver): url adalah
         * endpoint POST, body/header disiapkan saat analisis karena
         * tanda tangannya kedaluwarsa. Kosong = unduhan GET biasa.
         */
        /** Opsi cadangan duplikat: tidak dipilih antrean otomatis. */
        public boolean queueSkip = false;
        public String postBody = "";
        public String postContentType = "";
        public final java.util.Map<String, String> postHeaders =
                new java.util.LinkedHashMap<>();
        /** Slideshow: semua URL foto (bila >1, komposit slideshow). */
        public final java.util.List<String> compositeImageUrls =
                new java.util.ArrayList<>();

        /**
         * URL gambar untuk preview kartu opsi ini (v1.8.6):
         * thumbnail khusus opsi dulu; opsi gambar (Foto/Thumbnail)
         * memakai file-nya sendiri; selain itu thumbnail hasil.
         * Dulu opsi Thumbnail FastDL tidak punya thumbnailUrl
         * sehingga preview jatuh ke foto pertama hasil.
         */
        public String previewImageUrl(String resultThumbnail) {
            if (thumbnailUrl != null && !thumbnailUrl.isEmpty()) {
                return thumbnailUrl;
            }
            if (kind == Kind.IMAGE && url != null && !url.isEmpty()) {
                return url;
            }
            return resultThumbnail == null ? "" : resultThumbnail;
        }

        public boolean isComposite() {
            return !compositeImageUrl.isEmpty()
                    && !compositeAudioUrl.isEmpty();
        }

        public MediaOption(String label, String url, Kind kind, String ext,
                           boolean hls, String referer) {
            this(label, url, kind, ext, hls, referer, null, null);
        }

        public MediaOption(String label, String url, Kind kind, String ext,
                           boolean hls, String referer, String userAgent,
                           String cookie) {
            this.label = label;
            this.url = url;
            this.kind = kind;
            this.ext = ext;
            this.hls = hls;
            this.referer = referer;
            this.userAgent = userAgent;
            this.cookie = cookie;
        }
    }

    public static final class ScrapeResult {
        public final String platform;
        public final String sourceUrl;
        public String title = "";
        public String author = "";
        /** Username/handle pembuat (tanpa @) untuk awalan nama file. */
        public String username = "";
        public String thumbnail = "";
        public String note = "";
        public long durationSec = -1;
        public final List<MediaOption> options = new ArrayList<>();
        /** Jejak tahap scraping untuk tombol Salin log (tanpa URL bertanda tangan). */
        public final List<String> log = new ArrayList<>();

        public ScrapeResult(String platform, String sourceUrl) {
            this.platform = platform;
            this.sourceUrl = sourceUrl;
        }

        /**
         * Opsi foto carousel/slide untuk tombol unduh semua.
         * Opsi "Thumbnail" sengaja dikecualikan (itu cover, bukan isi post).
         */
        public List<MediaOption> imageOptions() {
            List<MediaOption> images = new ArrayList<>();
            for (MediaOption option : options) {
                if (option.kind == Kind.IMAGE
                        && !option.label.startsWith("Thumbnail")) {
                    images.add(option);
                }
            }
            return images;
        }

        public void addLog(String line) {
            log.add(line);
        }

        public String logText() {
            StringBuilder sb = new StringBuilder();
            sb.append("NataScrape log\n");
            sb.append("Platform: ").append(platform).append('\n');
            sb.append("URL: ").append(Http.redact(sourceUrl)).append('\n');
            for (String line : log) sb.append("- ").append(line).append('\n');
            return sb.toString();
        }
    }

    private static final java.util.regex.Pattern URL_PATTERN =
            java.util.regex.Pattern.compile(
                    "https?://[^\\s<>\"'']+",
                    java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Semua link dari teks (pisah baris/spasi), tanpa duplikat. */
    public static List<String> extractUrls(String text) {
        List<String> urls = new ArrayList<>();
        if (text == null) return urls;
        java.util.regex.Matcher matcher = URL_PATTERN.matcher(text);
        while (matcher.find()) {
            String url = matcher.group();
            while (url.length() > 0
                    && ").,;:!?".indexOf(url.charAt(url.length() - 1)) >= 0) {
                url = url.substring(0, url.length() - 1);
            }
            if (!url.isEmpty() && !urls.contains(url)) urls.add(url);
        }
        return urls;
    }

    /** Error scraping dengan pesan Bahasa Indonesia + jejak log. */
    public static final class ScrapeException extends Exception {
        public final String platform;
        public final String sourceUrl;
        public final List<String> log;

        public ScrapeException(String platform, String sourceUrl, String message,
                               List<String> log) {
            super(message);
            this.platform = platform;
            this.sourceUrl = sourceUrl;
            this.log = log == null ? new ArrayList<String>() : log;
        }

        public String logText() {
            StringBuilder sb = new StringBuilder();
            sb.append("NataScrape log (gagal)\n");
            sb.append("Platform: ").append(platform).append('\n');
            sb.append("URL: ").append(Http.redact(sourceUrl)).append('\n');
            sb.append("Error: ").append(getMessage()).append('\n');
            for (String line : log) sb.append("- ").append(line).append('\n');
            return sb.toString();
        }
    }
}
