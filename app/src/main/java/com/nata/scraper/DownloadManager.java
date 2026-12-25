package com.nata.scraper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Otak aplikasi: analisis link (scraping), download file langsung/HLS,
 * progress + notifikasi, batal, simpan via MediaStore, riwayat.
 * Singleton supaya rotasi layar / pindah aplikasi tidak mengganggu.
 * Satu download dalam satu waktu.
 */
public final class DownloadManager {

    public interface Listener {
        void onStateChanged();
    }

    public static final int NOTIF_PROGRESS_ID = 2001;
    private static final int NOTIF_DONE_ID = 2002;
    private static final String CHANNEL_ID = "natascrape-download";

    private static DownloadManager instance;

    public static synchronized DownloadManager get(Context context) {
        if (instance == null) {
            instance = new DownloadManager(context.getApplicationContext());
        }
        return instance;
    }

    private final Context context;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private final HistoryStore historyStore;
    private final LinkHistoryStore linkHistoryStore;

    // State yang dibaca UI (selalu diubah lewat notifyListeners di main thread).
    public boolean analyzing = false;
    public boolean downloading = false;
    public Models.ScrapeResult result = null;
    public Bitmap thumbnailBitmap = null;
    public String statusText = "";
    public String messageText = "";
    public boolean messageIsError = false;
    public int progressPercent = -1;
    public String progressDetail = "";
    public String lastLog = "";
    public int historyVersion = 0;
    public int linkHistoryVersion = 0;
    /** File hasil unduhan terakhir untuk tombol Bagikan (v1.3.0). */
    public final List<MediaSaver.Result> lastSaved = new ArrayList<>();
    /** Antrean banyak link sedang berjalan (v1.3.0). */
    public boolean queueRunning = false;

    private volatile boolean cancelled = false;
    /** Snapshot mode tanpa riwayat saat unduhan dimulai (v1.8.3). */
    private volatile boolean currentJobNoHistory = false;
    private volatile HttpURLConnection activeConnection = null;
    private String downloadingTitle = "";

    private DownloadManager(Context context) {
        this.context = context;
        this.historyStore = new HistoryStore(context);
        this.linkHistoryStore = new LinkHistoryStore(context);
        createChannel();
    }

    public void addListener(Listener listener) {
        if (!listeners.contains(listener)) listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public boolean isBusy() {
        return analyzing || downloading;
    }

    public List<HistoryStore.Entry> history() {
        return historyStore.load();
    }

    public void clearHistory() {
        historyStore.clear();
        historyVersion++;
        notifyListeners();
    }

    public List<LinkHistoryStore.Entry> linkHistory() {
        return linkHistoryStore.load();
    }

    public void removeLinkHistory(String url) {
        linkHistoryStore.remove(url);
        linkHistoryVersion++;
        notifyListeners();
    }

    public void clearLinkHistory() {
        linkHistoryStore.clear();
        linkHistoryVersion++;
        notifyListeners();
    }

    /**
     * Catat hasil unduhan ke riwayat, kecuali unduhan ini dimulai
     * saat mode tanpa riwayat aktif (v1.8.3). Statistik diturunkan
     * dari riwayat, jadi ikut tidak bertambah.
     */
    private void recordHistory(HistoryStore.Entry entry) {
        if (!PrivacyMode.shouldRecordDownload(currentJobNoHistory,
                PrivacyMode.isNoHistoryEnabled(context))) {
            return;
        }
        historyStore.add(entry);
    }

    /** Catat link yang dianalisis (berhasil/gagal) ke riwayat link. */
    private void recordLink(String url, String platform, String title,
                            String username) {
        if (!PrivacyMode.shouldRecordLink(
                PrivacyMode.isNoHistoryEnabled(context))) {
            return;
        }
        linkHistoryStore.add(new LinkHistoryStore.Entry(url,
                platform == null ? "" : platform,
                title == null ? "" : title,
                username == null ? "" : username,
                System.currentTimeMillis()));
        linkHistoryVersion++;
    }

    // ------------------------------------------------------------ analisis

    public void analyze(final String url) {
        if (isBusy()) return;
        analyzing = true;
        messageText = "";
        messageIsError = false;
        statusText = "Menganalisis link…";
        notifyListeners();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final Models.ScrapeResult scraped = Scrapers.scrape(url,
                            ThirdParty.isEnabled(context));
                    recordLink(url, scraped.platform, scraped.title,
                            scraped.username);
                    final Bitmap thumb = loadThumbnail(scraped.thumbnail);
                    post(new Runnable() {
                        @Override
                        public void run() {
                            analyzing = false;
                            result = scraped;
                            thumbnailBitmap = thumb;
                            lastLog = scraped.logText();
                            int photoCount = scraped.imageOptions().size();
                            statusText = "Ditemukan " + scraped.options.size()
                                    + " pilihan dari " + scraped.platform
                                    + (photoCount >= 2
                                    ? ". Pilih satu foto, atau tekan "
                                    + "\u201cUnduh semua foto (" + photoCount
                                    + ")\u201d."
                                    : ". Pilih format lalu tekan Download.");
                            notifyListeners();
                        }
                    });
                } catch (final Models.ScrapeException e) {
                    recordLink(url, e.platform, "", "");
                    post(new Runnable() {
                        @Override
                        public void run() {
                            analyzing = false;
                            result = null;
                            thumbnailBitmap = null;
                            lastLog = e.logText();
                            statusText = "";
                            messageText = e.getMessage();
                            messageIsError = true;
                            notifyListeners();
                        }
                    });
                }
            }
        });
    }

    /** Hasil muat profil untuk dialog centang (v1.7.0). */
    public interface ProfileCallback {
        void onProfile(ProfileScraper.Profile profile);
        void onProfileError(String message);
    }

    public void loadProfile(final String url,
                            final ProfileCallback callback) {
        if (isBusy()) return;
        analyzing = true;
        messageText = "";
        messageIsError = false;
        statusText = "Mengambil daftar postingan profil\u2026";
        notifyListeners();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final ProfileScraper.Profile profile =
                            ProfileScraper.fetch(url,
                                    ThirdParty.isEnabled(context));
                    recordLink(url, profile.platform,
                            "Profil @" + profile.username,
                            profile.username);
                    // Log profil (termasuk diagnostik thumbnail
                    // teredaksi dari grid) bisa disalin user.
                    StringBuilder profileLog = new StringBuilder();
                    for (String line : profile.log) {
                        profileLog.append(line).append('\n');
                    }
                    lastLog = profileLog.toString();
                    post(new Runnable() {
                        @Override
                        public void run() {
                            analyzing = false;
                            statusText = "";
                            notifyListeners();
                            callback.onProfile(profile);
                        }
                    });
                } catch (final Exception e) {
                    recordLink(url, "Profil", "", "");
                    post(new Runnable() {
                        @Override
                        public void run() {
                            analyzing = false;
                            statusText = "";
                            messageText = e.getMessage() == null
                                    ? "Profil tidak bisa diambil."
                                    : e.getMessage();
                            messageIsError = true;
                            notifyListeners();
                            callback.onProfileError(messageText);
                        }
                    });
                }
            }
        });
    }

    /**
     * Unduh batch media langsung dari profil IG (v1.7.0): item
     * FastDL/InDown tidak punya shortcode, jadi URL medianya
     * diunduh langsung berurutan tanpa analisis ulang.
     */
    public void startDirectBatch(final String platform,
                                 final String username,
                                 final List<ProfileScraper.Item> items) {
        if (isBusy() || items == null || items.isEmpty()) return;
        downloading = true;
        currentJobNoHistory =
                PrivacyMode.isNoHistoryEnabled(context);
        queueRunning = true;
        cancelled = false;
        progressPercent = 0;
        progressDetail = "";
        messageText = "";
        messageIsError = false;
        downloadingTitle = "Profil @" + username;
        statusText = "Mengunduh " + items.size() + " media dari profil @"
                + username + "\u2026";
        notifyListeners();
        startService();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                int ok = 0;
                int failed = 0;
                final List<MediaSaver.Result> savedAll = new ArrayList<>();
                for (int i = 0; i < items.size(); i++) {
                    if (cancelled) break;
                    ProfileScraper.Item item = items.get(i);
                    final int index = i;
                    final int total = items.size();
                    Models.ScrapeResult scraped =
                            new Models.ScrapeResult(platform, item.url);
                    scraped.username = username;
                    scraped.title = item.title;
                    Models.MediaOption option = new Models.MediaOption(
                            item.title, item.url, item.kind, item.ext,
                            false, item.referer);
                    try {
                        MediaSaver.Result saved = downloadOne(scraped,
                                option,
                                MediaSaver.fileBaseName(username, "",
                                        "profil", index + 1),
                                new ProgressSink() {
                                    @Override
                                    public void onProgress(int percent,
                                                           String detail) {
                                        int overall = percent >= 0
                                                ? (index * 100 + percent)
                                                        / total
                                                : index * 100 / total;
                                        updateProgress(overall,
                                                "Media " + (index + 1)
                                                        + " dari " + total
                                                        + (detail.isEmpty()
                                                                ? ""
                                                                : " \u2022 "
                                                                        + detail));
                                    }
                                });
                        ok++;
                        savedAll.add(saved);
                        recordHistory(new HistoryStore.Entry(
                                item.title, platform,
                                "Profil @" + username,
                                System.currentTimeMillis(), saved.location,
                                saved.uri.toString(), saved.mime));
                        historyVersion++;
                    } catch (Exception e) {
                        if (cancelled
                                || "Dibatalkan".equals(e.getMessage())) {
                            break;
                        }
                        failed++;
                    }
                }
                final int okCount = ok;
                final int failCount = failed;
                final boolean wasCancelled = cancelled;
                post(new Runnable() {
                    @Override
                    public void run() {
                        downloading = false;
                        queueRunning = false;
                        progressPercent = wasCancelled ? -1 : 100;
                        progressDetail = "";
                        synchronized (lastSaved) {
                            lastSaved.clear();
                            lastSaved.addAll(savedAll);
                        }
                        if (wasCancelled) {
                            statusText = "";
                            messageText = "Unduhan profil dibatalkan. "
                                    + okCount + " media sudah tersimpan.";
                            messageIsError = false;
                        } else if (failCount == 0) {
                            statusText = "Selesai. " + okCount
                                    + " media profil @" + username
                                    + " tersimpan.";
                            messageText = "";
                            messageIsError = false;
                        } else {
                            statusText = "Selesai sebagian. " + okCount
                                    + " berhasil, " + failCount + " gagal.";
                            messageText = "";
                            messageIsError = true;
                        }
                        notifyListeners();
                        stopService();
                        notifyDone("Unduhan profil selesai",
                                okCount + " berhasil"
                                        + (failCount > 0
                                                ? ", " + failCount + " gagal"
                                                : ""));
                    }
                });
            }
        });
    }

    private Bitmap loadThumbnail(String thumbnailUrl) {
        if (thumbnailUrl == null || thumbnailUrl.isEmpty()) return null;
        try {
            byte[] bytes = new Http().getBytes(thumbnailUrl, null);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 2;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------ download

    /** Penerima progres satu file; persen -1 = tidak diketahui. */
    private interface ProgressSink {
        void onProgress(int percent, String detail);
    }

    public void startDownload(final Models.ScrapeResult scraped,
                              final Models.MediaOption option) {
        if (isBusy() || scraped == null || option == null) return;
        downloading = true;
        currentJobNoHistory =
                PrivacyMode.isNoHistoryEnabled(context);
        cancelled = false;
        progressPercent = 0;
        progressDetail = "";
        messageText = "";
        messageIsError = false;
        downloadingTitle = scraped.title.isEmpty() ? scraped.platform : scraped.title;
        statusText = "Mengunduh dari " + scraped.platform + "\u2026";
        notifyListeners();
        startService();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final MediaSaver.Result saved = downloadOne(scraped, option,
                            MediaSaver.fileBaseName(scraped.username,
                                    scraped.author,
                                    scraped.title.isEmpty()
                                            ? scraped.platform
                                            : scraped.title),
                            new ProgressSink() {
                                @Override
                                public void onProgress(int percent, String detail) {
                                    updateProgress(percent, detail);
                                }
                            });
                    recordHistory(new HistoryStore.Entry(
                            scraped.title.isEmpty() ? saved.fileName : scraped.title,
                            scraped.platform, option.label,
                            System.currentTimeMillis(), saved.location,
                            saved.uri.toString(), saved.mime));
                    synchronized (lastSaved) {
                        lastSaved.clear();
                        lastSaved.add(saved);
                    }
                    post(new Runnable() {
                        @Override
                        public void run() {
                            downloading = false;
                            progressPercent = 100;
                            progressDetail = "";
                            statusText = "Selesai. Tersimpan di " + saved.location;
                            historyVersion++;
                            notifyListeners();
                            stopService();
                            notifyDone("Download selesai", saved.location);
                        }
                    });
                } catch (final Exception e) {
                    finishDownloadError(e);
                }
            }
        });
    }

    /**
     * Unduh semua foto carousel/slide berurutan (Pictures/<folder>,
     * nama username_judul_1_NataScrape.jpg, _2_NataScrape.jpg, dst). Satu foto gagal tidak
     * menghentikan sisanya; batal menghentikan semuanya. Ringkasan
     * sukses/gagal ditampilkan di akhir.
     */
    public void startDownloadAll(final Models.ScrapeResult scraped) {
        if (isBusy() || scraped == null) return;
        final List<Models.MediaOption> images = scraped.imageOptions();
        if (images.size() < 2) return;
        downloading = true;
        currentJobNoHistory =
                PrivacyMode.isNoHistoryEnabled(context);
        cancelled = false;
        progressPercent = 0;
        progressDetail = "";
        messageText = "";
        messageIsError = false;
        downloadingTitle = scraped.title.isEmpty() ? scraped.platform : scraped.title;
        statusText = "Mengunduh " + images.size() + " foto dari "
                + scraped.platform + "\u2026";
        notifyListeners();
        startService();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                int ok = 0;
                int failed = 0;
                String lastLocation = "";
                final List<MediaSaver.Result> savedAll = new ArrayList<>();
                for (int i = 0; i < images.size(); i++) {
                    if (cancelled) break;
                    final Models.MediaOption option = images.get(i);
                    final int index = i;
                    final int total = images.size();
                    updateProgress(index * 100 / total,
                            "Foto " + (index + 1) + " dari " + total);
                    try {
                        MediaSaver.Result saved = downloadOne(scraped, option,
                                MediaSaver.fileBaseName(scraped.username,
                                        scraped.author,
                                        scraped.title.isEmpty()
                                                ? scraped.platform
                                                : scraped.title,
                                        index + 1),
                                new ProgressSink() {
                                    @Override
                                    public void onProgress(int percent,
                                                           String detail) {
                                        int overall = percent >= 0
                                                ? (index * 100 + percent) / total
                                                : index * 100 / total;
                                        updateProgress(overall,
                                                "Foto " + (index + 1)
                                                        + " dari " + total
                                                        + (detail.isEmpty() ? ""
                                                        : " \u2022 " + detail));
                                    }
                                });
                        ok++;
                        savedAll.add(saved);
                        lastLocation = saved.location;
                        recordHistory(new HistoryStore.Entry(
                                scraped.title.isEmpty() ? saved.fileName
                                        : scraped.title,
                                scraped.platform, option.label,
                                System.currentTimeMillis(), saved.location,
                                saved.uri.toString(), saved.mime));
                    } catch (Exception e) {
                        if (cancelled || "Dibatalkan".equals(e.getMessage())) {
                            break;
                        }
                        failed++;
                        scraped.log.add("Unduh semua: " + option.label
                                + " gagal: " + e.getMessage());
                    }
                }
                final int okCount = ok;
                final int failCount = failed;
                final boolean wasCancelled = cancelled;
                final String location = lastLocation;
                synchronized (lastSaved) {
                    lastSaved.clear();
                    lastSaved.addAll(savedAll);
                }
                final String picturesFolder = MediaSaver.folderLabel(
                        context, Models.Kind.IMAGE);
                final String logText = scraped.logText();
                post(new Runnable() {
                    @Override
                    public void run() {
                        downloading = false;
                        progressPercent = wasCancelled ? -1 : 100;
                        progressDetail = "";
                        lastLog = logText;
                        if (wasCancelled) {
                            statusText = "";
                            messageText = "Download dibatalkan. " + okCount
                                    + " foto sudah tersimpan.";
                            messageIsError = false;
                        } else if (failCount == 0) {
                            statusText = "Selesai. " + okCount
                                    + " foto tersimpan di " + picturesFolder + ".";
                            messageText = "";
                            messageIsError = false;
                        } else {
                            statusText = okCount > 0
                                    ? "Selesai sebagian. " + okCount + " foto "
                                    + "tersimpan di " + picturesFolder + "."
                                    : "";
                            messageText = failCount + " dari " + images.size()
                                    + " foto gagal diunduh. Analisis ulang "
                                    + "lalu coba lagi, atau salin log.";
                            messageIsError = true;
                        }
                        historyVersion++;
                        notifyListeners();
                        stopService();
                        if (!wasCancelled && okCount > 0) {
                            notifyDone("Download selesai",
                                    okCount + " foto di " + picturesFolder);
                        }
                    }
                });
            }
        });
    }

    /**
     * Kompres video hasil unduhan terakhir (v1.5.0) ke sisi pendek
     * maks targetShortSide (720/480). Hasil file terpisah berlabel
     * _720p/_480p; file asli tidak dihapus/diubah.
     */
    public void startCompress(final int targetShortSide) {
        if (isBusy()) return;
        final MediaSaver.Result source;
        synchronized (lastSaved) {
            if (lastSaved.size() != 1
                    || !lastSaved.get(0).mime.startsWith("video/")) return;
            source = lastSaved.get(0);
        }
        downloading = true;
        currentJobNoHistory =
                PrivacyMode.isNoHistoryEnabled(context);
        cancelled = false;
        progressPercent = 0;
        progressDetail = "";
        messageText = "";
        messageIsError = false;
        downloadingTitle = source.fileName;
        statusText = "Mengompres ke " + targetShortSide
                + "p di HP\u2026 file asli tetap ada.";
        notifyListeners();
        startService();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                File temp = null;
                try {
                    String base = source.fileName;
                    int dot = base.lastIndexOf('.');
                    if (dot > 0) base = base.substring(0, dot);
                    temp = new File(tempDir(),
                            base + "_" + targetShortSide + "p.mp4");
                    VideoCompressor.compress(context, source.uri, temp,
                            targetShortSide,
                            new VideoCompressor.Progress() {
                                @Override
                                public boolean onProgress(int percent,
                                                          String stage) {
                                    updateProgress(percent, stage);
                                    return !cancelled;
                                }
                            });
                    if (cancelled) throw new IOException("Dibatalkan");
                    if (temp.length() == 0) {
                        throw new IOException("Hasil kompres kosong");
                    }
                    final MediaSaver.Result saved = MediaSaver.save(
                            context, temp, Models.Kind.VIDEO);
                    recordHistory(new HistoryStore.Entry(saved.fileName,
                            "Kompres " + targetShortSide + "p",
                            "MP4 hasil kompres di HP",
                            System.currentTimeMillis(), saved.location,
                            saved.uri.toString(), saved.mime));
                    synchronized (lastSaved) {
                        lastSaved.clear();
                        lastSaved.add(saved);
                    }
                    post(new Runnable() {
                        @Override
                        public void run() {
                            downloading = false;
                            progressPercent = 100;
                            progressDetail = "";
                            statusText = "Kompres selesai. Tersimpan di "
                                    + saved.location
                                    + " (file asli tetap ada).";
                            historyVersion++;
                            notifyListeners();
                            stopService();
                            notifyDone("Kompres selesai", saved.location);
                        }
                    });
                } catch (final Exception e) {
                    finishDownloadError(e);
                } finally {
                    if (temp != null && temp.exists()) temp.delete();
                }
            }
        });
    }

    private void finishDownloadError(final Exception e) {
        final boolean wasCancelled = cancelled
                || "Dibatalkan".equals(e.getMessage());
        post(new Runnable() {
            @Override
            public void run() {
                downloading = false;
                progressPercent = -1;
                progressDetail = "";
                statusText = "";
                messageText = wasCancelled
                        ? "Download dibatalkan."
                        : "Download gagal: " + e.getMessage()
                        + " Link media mungkin sudah kedaluwarsa; "
                        + "analisis ulang lalu coba lagi.";
                messageIsError = !wasCancelled;
                notifyListeners();
                stopService();
            }
        });
    }

    /** Unduh satu opsi ke file sementara lalu simpan via MediaSaver. */
    private MediaSaver.Result downloadOne(Models.ScrapeResult scraped,
                                          Models.MediaOption option,
                                          String baseName,
                                          final ProgressSink sink)
            throws Exception {
        File temp = null;
        try {
            File dir = tempDir();
            temp = new File(dir, baseName + "." + option.ext);
            if (option.isComposite()) {
                downloadComposite(scraped, option, dir, baseName, temp, sink);
            } else if (option.extractAudio) {
                downloadAudioOnly(scraped, option, dir, baseName, temp, sink);
            } else if (option.hls) {
                String suggested = Hls.download(new Http(), option.url,
                        option.referer, temp, new Hls.Progress() {
                            @Override
                            public boolean onProgress(long done, long total,
                                                      String stage) {
                                sink.onProgress(-1, stage + " \u2022 "
                                        + formatBytes(done));
                                return !cancelled;
                            }
                        });
                if (suggested != null && !suggested.equals(option.ext)) {
                    File renamed = new File(dir, baseName + "." + suggested);
                    if (temp.renameTo(renamed)) temp = renamed;
                }
            } else {
                downloadDirect(scraped, option, temp, sink);
            }
            if (cancelled) throw new IOException("Dibatalkan");
            if (temp.length() == 0) {
                throw new IOException("File hasil unduhan kosong");
            }
            return MediaSaver.save(context, temp, option.kind);
        } finally {
            if (temp != null && temp.exists()) temp.delete();
        }
    }

    /**
     * Audio saja IG/FB/X: unduh file videonya, ekstrak trek audio
     * jadi M4A di HP tanpa transcode (AudioExtractor). Gagal jujur
     * bila tidak ada trek audio atau codec-nya bukan AAC.
     */
    private void downloadAudioOnly(Models.ScrapeResult scraped,
                                   Models.MediaOption option, File dir,
                                   String baseName, File dest,
                                   final ProgressSink sink) throws Exception {
        File videoTemp = new File(dir, baseName + "-video.tmp");
        try {
            Models.MediaOption videoOption = new Models.MediaOption(
                    option.label, option.url, Models.Kind.VIDEO, "mp4",
                    option.hls, option.referer, option.userAgent,
                    option.cookie);
            sink.onProgress(0, "Mengunduh video untuk diambil audionya");
            if (option.hls) {
                Hls.download(new Http(), option.url, option.referer,
                        videoTemp, new Hls.Progress() {
                            @Override
                            public boolean onProgress(long done, long total,
                                                      String stage) {
                                sink.onProgress(-1, stage + " \u2022 "
                                        + formatBytes(done));
                                return !cancelled;
                            }
                        });
            } else {
                downloadDirect(scraped, videoOption, videoTemp,
                        new ProgressSink() {
                            @Override
                            public void onProgress(int percent, String detail) {
                                sink.onProgress(percent >= 0
                                        ? percent * 90 / 100 : -1,
                                        "Mengunduh video \u2022 " + detail);
                            }
                        });
            }
            if (cancelled) throw new IOException("Dibatalkan");
            sink.onProgress(92, "Mengekstrak audio jadi M4A");
            AudioExtractor.extract(videoTemp, dest);
            scraped.log.add("Audio diekstrak dari video jadi M4A "
                    + "tanpa transcode");
            sink.onProgress(100, "Audio selesai diekstrak");
        } finally {
            if (videoTemp.exists()) videoTemp.delete();
        }
    }

    // ------------------------------------------------------------ antrean

    /**
     * Pilihan terbaik untuk antrean: video terbesar yang diketahui
     * ukurannya (atau video pertama), komposit/slideshow bila itu
     * isinya, audio asli, terakhir foto pertama. Opsi ekstrak-audio
     * dan thumbnail tidak pernah dipilih otomatis.
     */
    static Models.MediaOption pickBestOption(Models.ScrapeResult scraped) {
        Models.MediaOption bestVideo = null;
        Models.MediaOption composite = null;
        Models.MediaOption audio = null;
        Models.MediaOption image = null;
        Models.MediaOption file = null;
        for (Models.MediaOption option : scraped.options) {
            if (option.extractAudio) continue;
            if (option.queueSkip) continue;
            if (option.label.startsWith("Thumbnail")) continue;
            if (option.isComposite()) {
                if (composite == null) composite = option;
            } else if (option.kind == Models.Kind.VIDEO) {
                if (bestVideo == null
                        || option.sizeBytes > bestVideo.sizeBytes) {
                    bestVideo = option;
                }
            } else if (option.kind == Models.Kind.AUDIO) {
                if (audio == null) audio = option;
            } else if (option.kind == Models.Kind.IMAGE) {
                if (image == null) image = option;
            } else if (option.kind == Models.Kind.FILE) {
                if (file == null) file = option;
            }
        }
        // TeraBox memberi file utuh + stream HLS: file utuh menang.
        if (file != null && bestVideo != null && bestVideo.hls) {
            return file;
        }
        if (bestVideo != null) return bestVideo;
        if (composite != null) return composite;
        if (audio != null) return audio;
        if (image != null) return image;
        return file;
    }

    /**
     * Antrean banyak link (v1.3.0): analisis + unduh berurutan,
     * kualitas tertinggi yang tersedia per link; carousel foto
     * diunduh semua. Satu link gagal tidak menghentikan sisanya;
     * Batal menghentikan semuanya. Ringkasan di akhir.
     */
    public void startQueue(final List<String> urls) {
        if (isBusy() || urls == null || urls.isEmpty()) return;
        downloading = true;
        currentJobNoHistory =
                PrivacyMode.isNoHistoryEnabled(context);
        queueRunning = true;
        cancelled = false;
        progressPercent = 0;
        progressDetail = "";
        messageText = "";
        messageIsError = false;
        downloadingTitle = "Antrean " + urls.size() + " link";
        statusText = "Antrean " + urls.size()
                + " link: kualitas tertinggi per link\u2026";
        notifyListeners();
        startService();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                int ok = 0;
                int failed = 0;
                final List<MediaSaver.Result> savedAll = new ArrayList<>();
                final StringBuilder summary = new StringBuilder();
                for (int i = 0; i < urls.size(); i++) {
                    if (cancelled) break;
                    final int index = i;
                    final int total = urls.size();
                    final String url = urls.get(i);
                    updateProgress(index * 100 / total,
                            "Link " + (index + 1) + " dari " + total
                                    + ": menganalisis\u2026");
                    try {
                        Models.ScrapeResult scraped = Scrapers.scrape(url,
                                ThirdParty.isEnabled(context));
                        recordLink(url, scraped.platform, scraped.title,
                                scraped.username);
                        final String baseTitle = scraped.title.isEmpty()
                                ? scraped.platform : scraped.title;
                        Models.MediaOption best = pickBestOption(scraped);
                        // Album/carousel: semua item sejenis terbaik
                        // diunduh (foto carousel, album Spotify/Bandcamp,
                        // album file host), kecuali opsi duplikat.
                        final List<Models.MediaOption> images =
                                new ArrayList<>();
                        if (best != null
                                && (best.kind == Models.Kind.IMAGE
                                        || best.kind == Models.Kind.AUDIO
                                        || best.kind == Models.Kind.FILE)) {
                            for (Models.MediaOption option
                                    : scraped.options) {
                                if (option.kind == best.kind
                                        && !option.extractAudio
                                        && !option.queueSkip
                                        && !option.label.startsWith(
                                                "Thumbnail")) {
                                    images.add(option);
                                }
                            }
                        }
                        if (best == null) {
                            throw new IOException(
                                    "Tidak ada file yang bisa diunduh");
                        }
                        if (images.size() >= 2) {
                            int photoOk = 0;
                            for (int j = 0; j < images.size(); j++) {
                                if (cancelled) break;
                                final int photoIndex = j;
                                MediaSaver.Result saved = downloadOne(scraped,
                                        images.get(j),
                                        MediaSaver.fileBaseName(
                                                scraped.username,
                                                scraped.author, baseTitle,
                                                j + 1),
                                        new ProgressSink() {
                                            @Override
                                            public void onProgress(int percent,
                                                                   String detail) {
                                                int itemPercent = percent >= 0
                                                        ? (photoIndex * 100
                                                                + percent)
                                                                / images.size()
                                                        : photoIndex * 100
                                                                / images.size();
                                                updateProgress(
                                                        (index * 100
                                                                + itemPercent)
                                                                / total,
                                                        "Link " + (index + 1)
                                                                + "/" + total
                                                                + " \u2022 item "
                                                                + (photoIndex + 1)
                                                                + "/"
                                                                + images.size());
                                            }
                                        });
                                photoOk++;
                                savedAll.add(saved);
                                recordHistory(new HistoryStore.Entry(
                                        baseTitle, scraped.platform,
                                        images.get(j).label,
                                        System.currentTimeMillis(),
                                        saved.location, saved.uri.toString(),
                                        saved.mime));
                            }
                            if (photoOk == 0) {
                                throw new IOException("Dibatalkan");
                            }
                            summary.append("\n\u2713 ").append(baseTitle)
                                    .append(" (").append(photoOk)
                                    .append(" item)");
                        } else {
                            MediaSaver.Result saved = downloadOne(scraped,
                                    best,
                                    MediaSaver.fileBaseName(scraped.username,
                                            scraped.author, baseTitle),
                                    new ProgressSink() {
                                        @Override
                                        public void onProgress(int percent,
                                                               String detail) {
                                            int overall = percent >= 0
                                                    ? (index * 100 + percent)
                                                            / total
                                                    : index * 100 / total;
                                            updateProgress(overall,
                                                    "Link " + (index + 1)
                                                            + " dari " + total
                                                            + " \u2022 "
                                                            + detail);
                                        }
                                    });
                            savedAll.add(saved);
                            recordHistory(new HistoryStore.Entry(baseTitle,
                                    scraped.platform, best.label,
                                    System.currentTimeMillis(),
                                    saved.location, saved.uri.toString(),
                                    saved.mime));
                            summary.append("\n\u2713 ").append(baseTitle)
                                    .append(" \u2014 ").append(best.label);
                        }
                        ok++;
                    } catch (Exception e) {
                        if (cancelled || "Dibatalkan".equals(e.getMessage())) {
                            break;
                        }
                        failed++;
                        recordLink(url, "", "", "");
                        summary.append("\n\u2715 ").append(url)
                                .append(" \u2014 ").append(e.getMessage());
                    }
                }
                final int okCount = ok;
                final int failCount = failed;
                final boolean wasCancelled = cancelled;
                synchronized (lastSaved) {
                    lastSaved.clear();
                    lastSaved.addAll(savedAll);
                }
                post(new Runnable() {
                    @Override
                    public void run() {
                        downloading = false;
                        queueRunning = false;
                        progressPercent = wasCancelled ? -1 : 100;
                        progressDetail = "";
                        statusText = (wasCancelled
                                ? "Antrean dibatalkan. " : "Antrean selesai. ")
                                + okCount + " berhasil"
                                + (failCount > 0
                                        ? ", " + failCount + " gagal" : "")
                                + " dari " + urls.size() + " link."
                                + summary.toString();
                        messageText = failCount > 0 && !wasCancelled
                                ? "Link yang gagal bisa dicoba lagi satu-satu "
                                        + "buat lihat error-nya."
                                : "";
                        messageIsError = failCount > 0 && !wasCancelled;
                        historyVersion++;
                        linkHistoryVersion++;
                        notifyListeners();
                        stopService();
                        if (!wasCancelled && okCount > 0) {
                            notifyDone("Antrean selesai",
                                    okCount + " dari " + urls.size()
                                            + " link berhasil");
                        }
                    }
                });
            }
        });
    }

    /**
     * Komposit foto + audio (post foto TikTok tanpa video gerak
     * asli): unduh foto diam dan audio, lalu gabung jadi MP4 di
     * perangkat. Bukan foto live gerak, labelnya sudah jujur di UI.
     */
    private void downloadComposite(Models.ScrapeResult scraped,
                                   Models.MediaOption option, File dir,
                                   String baseName, File dest,
                                   final ProgressSink sink) throws Exception {
        java.util.List<String> imageUrls = option.compositeImageUrls.size() > 1
                ? option.compositeImageUrls
                : java.util.Collections.singletonList(
                        option.compositeImageUrl);
        java.util.List<File> imageTemps = new java.util.ArrayList<>();
        File audioTemp = new File(dir, baseName + "-audio.tmp");
        try {
            for (int i = 0; i < imageUrls.size(); i++) {
                final int index = i;
                File imageTemp = new File(dir,
                        baseName + "-foto" + (i + 1) + ".tmp");
                imageTemps.add(imageTemp);
                Models.MediaOption imageOption = new Models.MediaOption(
                        option.label, imageUrls.get(i),
                        Models.Kind.IMAGE, "jpg", false, option.referer,
                        option.userAgent, option.cookie);
                sink.onProgress(5 + index * 15 / imageUrls.size(),
                        imageUrls.size() > 1
                                ? "Mengunduh foto " + (index + 1) + "/"
                                        + imageUrls.size()
                                : "Mengunduh foto");
                downloadDirect(scraped, imageOption, imageTemp,
                        new ProgressSink() {
                            @Override
                            public void onProgress(int percent,
                                                   String detail) {
                                int base = 5 + index * 15
                                        / imageUrls.size();
                                sink.onProgress(percent >= 0
                                        ? base + percent * 15
                                                / (100 * imageUrls.size())
                                        : base,
                                        "Mengunduh foto " + (index + 1)
                                                + "/" + imageUrls.size()
                                                + " \u2022 " + detail);
                            }
                        });
                if (cancelled) throw new IOException("Dibatalkan");
            }
            Models.MediaOption audioOption = new Models.MediaOption(
                    option.label, option.compositeAudioUrl,
                    Models.Kind.AUDIO, "mp3", false, option.referer,
                    option.userAgent, option.cookie);
            sink.onProgress(20, "Mengunduh audio");
            downloadDirect(scraped, audioOption, audioTemp,
                    new ProgressSink() {
                        @Override
                        public void onProgress(int percent, String detail) {
                            sink.onProgress(percent >= 0
                                    ? 20 + percent * 15 / 100 : 20,
                                    "Mengunduh audio \u2022 " + detail);
                        }
                    });
            if (cancelled) throw new IOException("Dibatalkan");
            sink.onProgress(35, imageUrls.size() > 1
                    ? "Membuat MP4 slideshow foto + audio"
                    : "Membuat MP4 foto + audio");
            PhotoAudioMuxer.Progress muxProgress =
                    new PhotoAudioMuxer.Progress() {
                        @Override
                        public boolean onProgress(int percent, String stage) {
                            sink.onProgress(percent, stage);
                            return !cancelled;
                        }
                    };
            if (imageTemps.size() > 1) {
                PhotoAudioMuxer.muxSlideshow(imageTemps, audioTemp, dest,
                        muxProgress);
                scraped.log.add("Slideshow " + imageTemps.size()
                        + " foto + audio selesai dibuat di HP "
                        + "(bukan foto live ori)");
            } else {
                PhotoAudioMuxer.mux(imageTemps.get(0), audioTemp, dest,
                        muxProgress);
                scraped.log.add("Komposit foto + audio selesai dibuat di HP");
            }
        } finally {
            for (File f : imageTemps) if (f.exists()) f.delete();
            if (audioTemp.exists()) audioTemp.delete();
        }
    }

    private void downloadDirect(final Models.ScrapeResult scraped,
                                Models.MediaOption option, File dest,
                                ProgressSink sink)
            throws IOException {
        Http http = new Http();
        // UA + cookie sesi analisis ikut: CDN TikTok 403 tanpa cookie.
        // Status HTTP tiap hop masuk log supaya gagal berikutnya jelas.
        final java.util.List<String> downloadLog = new ArrayList<>();
        downloadLog.add("Unduhan pilihan: " + option.label);
        HttpURLConnection conn;
        try {
            if (option.postBody != null && !option.postBody.isEmpty()) {
                conn = http.openPostStream(option.url,
                        option.postBody.getBytes(
                                java.nio.charset.StandardCharsets.UTF_8),
                        option.postContentType, option.referer,
                        option.userAgent, option.cookie,
                        option.postHeaders, downloadLog);
            } else {
                conn = http.openStream(option.url, option.referer,
                        option.userAgent, option.cookie, downloadLog);
            }
        } finally {
            scraped.log.addAll(downloadLog);
            final String logText = scraped.logText();
            post(new Runnable() {
                @Override public void run() { lastLog = logText; }
            });
        }
        activeConnection = conn;
        try {
            long total = conn.getContentLengthLong();
            long done = 0;
            try (InputStream in = Http.wrap(conn);
                 FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                long lastNotify = 0;
                while ((read = in.read(buffer)) != -1) {
                    if (cancelled) throw new IOException("Dibatalkan");
                    out.write(buffer, 0, read);
                    done += read;
                    long now = System.currentTimeMillis();
                    if (now - lastNotify > 300) {
                        lastNotify = now;
                        int percent = total > 0 ? (int) (done * 100 / total) : -1;
                        String detail = formatBytes(done)
                                + (total > 0 ? " / " + formatBytes(total) : "");
                        sink.onProgress(percent, detail);
                    }
                }
                out.flush();
            }
            sink.onProgress(100, formatBytes(done));
        } finally {
            activeConnection = null;
            conn.disconnect();
        }
    }

    // -------------------------------------------------- ekstrak audio batch

    /**
     * Ekstrak audio batch (v1.7.0): video terpilih dari riwayat
     * download diekstrak trek AAC-nya jadi M4A berurutan (antrean),
     * disimpan ke Music/<folder>. Satu gagal tidak menghentikan
     * sisanya; Batal menghentikan semuanya.
     */
    public void startAudioBatch(final List<HistoryStore.Entry> entries) {
        if (isBusy() || entries == null || entries.isEmpty()) return;
        downloading = true;
        currentJobNoHistory =
                PrivacyMode.isNoHistoryEnabled(context);
        queueRunning = true;
        cancelled = false;
        progressPercent = 0;
        progressDetail = "";
        messageText = "";
        messageIsError = false;
        downloadingTitle = "Ekstrak audio " + entries.size() + " video";
        statusText = "Mengekstrak audio dari " + entries.size()
                + " video\u2026";
        notifyListeners();
        startService();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                int ok = 0;
                int failed = 0;
                String firstError = "";
                final List<MediaSaver.Result> savedAll = new ArrayList<>();
                for (int i = 0; i < entries.size(); i++) {
                    if (cancelled) break;
                    HistoryStore.Entry entry = entries.get(i);
                    final int index = i;
                    final int total = entries.size();
                    updateProgress(total > 0 ? index * 100 / total : -1,
                            "Audio " + (index + 1) + "/" + total
                                    + " \u2022 " + entry.title);
                    File videoTemp = null;
                    File audioTemp = null;
                    try {
                        File dir = tempDir();
                        videoTemp = new File(dir, "batch-video.tmp");
                        audioTemp = new File(dir, batchAudioName(entry));
                        copyUriToFile(android.net.Uri.parse(entry.uri),
                                videoTemp);
                        if (cancelled) break;
                        AudioExtractor.extract(videoTemp, audioTemp);
                        MediaSaver.Result saved = MediaSaver.save(
                                context, audioTemp, Models.Kind.AUDIO);
                        savedAll.add(saved);
                        recordHistory(new HistoryStore.Entry(
                                entry.title, entry.platform,
                                "Audio M4A (ekstrak batch)",
                                System.currentTimeMillis(), saved.location,
                                saved.uri.toString(), saved.mime));
                        historyVersion++;
                        ok++;
                    } catch (Exception e) {
                        failed++;
                        if (firstError.isEmpty()) {
                            firstError = e.getMessage() == null
                                    ? "gagal" : e.getMessage();
                        }
                    } finally {
                        if (videoTemp != null && videoTemp.exists()) {
                            videoTemp.delete();
                        }
                        if (audioTemp != null && audioTemp.exists()) {
                            audioTemp.delete();
                        }
                    }
                }
                final int okCount = ok;
                final int failCount = failed;
                final boolean wasCancelled = cancelled;
                final String error = firstError;
                post(new Runnable() {
                    @Override
                    public void run() {
                        downloading = false;
                        queueRunning = false;
                        progressPercent = -1;
                        progressDetail = "";
                        synchronized (lastSaved) {
                            lastSaved.clear();
                            lastSaved.addAll(savedAll);
                        }
                        if (wasCancelled) {
                            statusText = "";
                            messageText = "Ekstrak audio dibatalkan. "
                                    + okCount + " selesai sebelum batal.";
                            messageIsError = true;
                        } else if (failCount == 0) {
                            statusText = "Selesai: " + okCount
                                    + " audio M4A tersimpan di "
                                    + MediaSaver.folderLabel(
                                            context, Models.Kind.AUDIO)
                                    + ".";
                            messageText = "";
                            messageIsError = false;
                        } else {
                            statusText = "Selesai: " + okCount + " berhasil, "
                                    + failCount + " gagal.";
                            messageText = error;
                            messageIsError = true;
                        }
                        notifyListeners();
                        stopService();
                        notifyDone("Ekstrak audio selesai",
                                okCount + " berhasil"
                                        + (failCount > 0
                                                ? ", " + failCount + " gagal"
                                                : "")
                                        + " \u2022 "
                                        + MediaSaver.folderLabel(
                                                context, Models.Kind.AUDIO));
                    }
                });
            }
        });
    }

    private String batchAudioName(HistoryStore.Entry entry) {
        String base = entry.location == null ? "" : entry.location;
        int slash = Math.max(base.lastIndexOf('/'),
                base.lastIndexOf('\\'));
        if (slash >= 0) base = base.substring(slash + 1);
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        if (base.isEmpty()) {
            base = MediaSaver.fileBaseName("", "", entry.title);
        }
        return MediaSaver.sanitizeFileName(base + ".m4a");
    }

    private void copyUriToFile(android.net.Uri uri, File dest)
            throws IOException {
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new IOException("File video tidak bisa dibuka lagi "
                    + "(mungkin sudah dipindah/dihapus).");
        }
        try (InputStream input = in;
             FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (cancelled) throw new IOException("Dibatalkan");
                out.write(buffer, 0, read);
            }
        }
    }

    public void cancel() {
        cancelled = true;
        HttpURLConnection conn = activeConnection;
        if (conn != null) conn.disconnect();
    }

    private File tempDir() {
        File base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (base == null) base = context.getCacheDir();
        File dir = new File(base, "tmp");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private void updateProgress(final int percent, final String detail) {
        post(new Runnable() {
            @Override
            public void run() {
                progressPercent = percent;
                progressDetail = detail;
                notifyListeners();
                updateNotification();
            }
        });
    }

    static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) {
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024 * 1024) {
            return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        }
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0);
    }

    // ------------------------------------------------------------ notifikasi

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL_ID,
                        "Download NataScrape", NotificationManager.IMPORTANCE_LOW));
            }
        }
    }

    public Notification buildProgressNotification() {
        Intent openIntent = new Intent(context, MainActivity.class);
        PendingIntent openPending = PendingIntent.getActivity(context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent cancelIntent = new Intent(context, DownloadService.class);
        cancelIntent.setAction(DownloadService.ACTION_CANCEL);
        PendingIntent cancelPending = PendingIntent.getService(context, 1, cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);
        builder.setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Mengunduh: " + downloadingTitle)
                .setContentText(progressDetail.isEmpty() ? "Menyiapkan…"
                        : progressDetail)
                .setContentIntent(openPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Batal",
                        cancelPending).build());
        if (progressPercent >= 0) {
            builder.setProgress(100, progressPercent, false);
        } else {
            builder.setProgress(0, 0, true);
        }
        return builder.build();
    }

    private void updateNotification() {
        if (!downloading) return;
        NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try {
                nm.notify(NOTIF_PROGRESS_ID, buildProgressNotification());
            } catch (Exception ignored) {
            }
        }
    }

    private void notifyDone(String title, String text) {
        NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Intent openIntent = new Intent(context, MainActivity.class);
        PendingIntent openPending = PendingIntent.getActivity(context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);
        builder.setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openPending)
                .setAutoCancel(true);
        try {
            nm.notify(NOTIF_DONE_ID, builder.build());
        } catch (Exception ignored) {
        }
    }

    private void startService() {
        try {
            Intent intent = new Intent(context, DownloadService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception ignored) {
            // Download tetap jalan walau service gagal start.
        }
    }

    private void stopService() {
        try {
            context.stopService(new Intent(context, DownloadService.class));
            NotificationManager nm = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_PROGRESS_ID);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------ util

    private void post(Runnable runnable) {
        mainHandler.post(runnable);
    }

    private void notifyListeners() {
        for (Listener listener : new ArrayList<>(listeners)) {
            listener.onStateChanged();
        }
    }
}
