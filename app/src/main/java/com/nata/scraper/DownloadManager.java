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

    private volatile boolean cancelled = false;
    private volatile HttpURLConnection activeConnection = null;
    private String downloadingTitle = "";

    private DownloadManager(Context context) {
        this.context = context;
        this.historyStore = new HistoryStore(context);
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
                    final Bitmap thumb = loadThumbnail(scraped.thumbnail);
                    post(new Runnable() {
                        @Override
                        public void run() {
                            analyzing = false;
                            result = scraped;
                            thumbnailBitmap = thumb;
                            lastLog = scraped.logText();
                            statusText = "Ditemukan " + scraped.options.size()
                                    + " pilihan dari " + scraped.platform
                                    + ". Pilih format lalu tekan Download.";
                            notifyListeners();
                        }
                    });
                } catch (final Models.ScrapeException e) {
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

    public void startDownload(final Models.ScrapeResult scraped,
                              final Models.MediaOption option) {
        if (isBusy() || scraped == null || option == null) return;
        downloading = true;
        cancelled = false;
        progressPercent = 0;
        progressDetail = "";
        messageText = "";
        messageIsError = false;
        downloadingTitle = scraped.title.isEmpty() ? scraped.platform : scraped.title;
        statusText = "Mengunduh dari " + scraped.platform + "…";
        notifyListeners();
        startService();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                File temp = null;
                try {
                    File dir = tempDir();
                    String baseName = MediaSaver.sanitizeTitle(scraped.title);
                    temp = new File(dir, baseName + "." + option.ext);
                    String finalExt = option.ext;
                    if (option.hls) {
                        String suggested = Hls.download(new Http(), option.url,
                                option.referer, temp, new Hls.Progress() {
                                    @Override
                                    public boolean onProgress(long done, long total,
                                                              String stage) {
                                        updateProgress(-1, stage + " • "
                                                + formatBytes(done));
                                        return !cancelled;
                                    }
                                });
                        if (suggested != null && !suggested.equals(option.ext)) {
                            finalExt = suggested;
                            File renamed = new File(dir, baseName + "." + finalExt);
                            if (temp.renameTo(renamed)) temp = renamed;
                        }
                    } else {
                        downloadDirect(scraped, option, temp);
                    }
                    if (cancelled) throw new IOException("Dibatalkan");
                    if (temp.length() == 0) {
                        throw new IOException("File hasil unduhan kosong");
                    }
                    final MediaSaver.Result saved =
                            MediaSaver.save(context, temp, option.kind);
                    historyStore.add(new HistoryStore.Entry(
                            scraped.title.isEmpty() ? saved.fileName : scraped.title,
                            scraped.platform, option.label,
                            System.currentTimeMillis(), saved.location,
                            saved.uri.toString(), saved.mime));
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
                } finally {
                    if (temp != null && temp.exists()) temp.delete();
                }
            }
        });
    }

    private void downloadDirect(final Models.ScrapeResult scraped,
                                Models.MediaOption option, File dest)
            throws IOException {
        Http http = new Http();
        // UA + cookie sesi analisis ikut: CDN TikTok 403 tanpa cookie.
        // Status HTTP tiap hop masuk log supaya gagal berikutnya jelas.
        final java.util.List<String> downloadLog = new ArrayList<>();
        downloadLog.add("Unduhan pilihan: " + option.label);
        HttpURLConnection conn;
        try {
            conn = http.openStream(option.url, option.referer,
                    option.userAgent, option.cookie, downloadLog);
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
                        updateProgress(percent, detail);
                    }
                }
                out.flush();
            }
            updateProgress(100, formatBytes(done));
        } finally {
            activeConnection = null;
            conn.disconnect();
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
