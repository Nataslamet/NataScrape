package com.nata.scraper;

import java.util.ArrayList;
import java.util.List;

/** Model hasil scraping: satu konten + pilihan file yang benar-benar ditemukan. */
public final class Models {

    private Models() {
    }

    public enum Kind { VIDEO, AUDIO, IMAGE }

    public static final class MediaOption {
        public final String label;
        public final String url;
        public final Kind kind;
        /** Ekstensi file tujuan tanpa titik, mis. mp4/mp3/jpg/ts. */
        public final String ext;
        public final boolean hls;
        public final String referer;

        public MediaOption(String label, String url, Kind kind, String ext,
                           boolean hls, String referer) {
            this.label = label;
            this.url = url;
            this.kind = kind;
            this.ext = ext;
            this.hls = hls;
            this.referer = referer;
        }
    }

    public static final class ScrapeResult {
        public final String platform;
        public final String sourceUrl;
        public String title = "";
        public String author = "";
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
