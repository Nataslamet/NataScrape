package com.nata.scraper;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Unduh + install update di dalam aplikasi (v1.6.2, disesuaikan
 * v1.6.3), tanpa mampir Chrome. APK rilis GitHub diunduh ke cache
 * internal dengan progres + batal, diverifikasi (ukuran, magic
 * ZIP, package name dan versi dari PackageManager), lalu
 * installer Android dibuka lewat ACTION_VIEW + content URI
 * ApkProvider.
 *
 * Sejak v1.6.3 aplikasi TIDAK lagi mendeklarasikan izin
 * REQUEST_INSTALL_PACKAGES: izin sensitif itu memicu Play
 * Protect "Aplikasi berbahaya diblokir" di Galaxy A56 Nata
 * (19 Des 2026). Tanpa izin itu, alur sistem installer yang
 * meminta izin "install aplikasi tidak dikenal" untuk
 * NataScrape bila perlu. Diharapkan peringatan Play Protect
 * turun ke level scan biasa, tapi itu tidak bisa dijamin dari
 * sini; hanya tes di HP yang membuktikan. Satu-satunya cara
 * menghilangkan peringatan total adalah lewat Play Store.
 */
public final class UpdateInstaller {

    public interface Callback {
        void onProgress(long downloaded, long total);
        void onDownloaded(File apkFile);
        void onError(String message, boolean cancelled);
    }

    private static final long MIN_APK_BYTES = 50 * 1024;
    private static final long MAX_APK_BYTES = 30L * 1024 * 1024;
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static volatile boolean cancelRequested = false;

    private UpdateInstaller() {
    }

    public static boolean isRunning() {
        return RUNNING.get();
    }

    public static void cancel() {
        cancelRequested = true;
    }

    /** Buka pengaturan "install aplikasi tidak dikenal" NataScrape. */
    public static Intent unknownSourcesIntent(Context context) {
        Intent intent = new Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + context.getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    /** Intent installer Android untuk APK di cache internal. */
    public static Intent installIntent(File apkFile) {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(ApkProvider.uriFor(apkFile),
                "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    public static void download(final Context context,
                                final String url,
                                final String expectedVersion,
                                final Callback callback) {
        if (!RUNNING.compareAndSet(false, true)) {
            postError(callback, "Unduhan update sedang berjalan.", false);
            return;
        }
        cancelRequested = false;
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                File part = null;
                try {
                    File dir = new File(app.getCacheDir(), "updates");
                    if (!dir.exists() && !dir.mkdirs()) {
                        throw new IllegalStateException(
                                "folder cache update tidak bisa dibuat");
                    }
                    String name = "NataScrape-v"
                            + (expectedVersion.isEmpty()
                                    ? "update" : expectedVersion) + ".apk";
                    File target = new File(dir, name);
                    part = new File(dir, name + ".part");
                    if (part.exists()) part.delete();

                    long total = downloadTo(url, part, callback);
                    if (cancelRequested) {
                        part.delete();
                        postError(callback, "Unduhan update dibatalkan.",
                                true);
                        return;
                    }
                    verify(app, part, total, expectedVersion);
                    if (target.exists()) target.delete();
                    if (!part.renameTo(target)) {
                        throw new IllegalStateException(
                                "file update tidak bisa disiapkan");
                    }
                    postDownloaded(callback, target);
                } catch (Throwable t) {
                    if (part != null && part.exists()) part.delete();
                    if (cancelRequested) {
                        postError(callback, "Unduhan update dibatalkan.",
                                true);
                    } else {
                        postError(callback, "Gagal mengunduh update ("
                                + shortError(t) + ").", false);
                    }
                } finally {
                    RUNNING.set(false);
                }
            }
        }).start();
    }

    private static long downloadTo(String url, File part,
                                   Callback callback) throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(url).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "NataScrape-Android");
        conn.setRequestProperty("Accept",
                "application/vnd.android.package-archive, "
                        + "application/octet-stream, */*");
        try {
            int status = conn.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("GitHub HTTP " + status);
            }
            String type = conn.getContentType();
            if (type != null) {
                String lower = type.toLowerCase();
                if (lower.contains("text/html")) {
                    throw new IllegalStateException(
                            "GitHub mengembalikan halaman web, bukan APK");
                }
            }
            long total = conn.getContentLengthLong();
            if (total > MAX_APK_BYTES) {
                throw new IllegalStateException(
                        "file update terlalu besar (" + total + " byte)");
            }
            long downloaded = 0;
            long lastPost = 0;
            InputStream in = conn.getInputStream();
            FileOutputStream out = new FileOutputStream(part);
            try {
                byte[] buffer = new byte[32 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (cancelRequested) break;
                    out.write(buffer, 0, read);
                    downloaded += read;
                    if (downloaded > MAX_APK_BYTES) {
                        throw new IllegalStateException(
                                "file update terlalu besar");
                    }
                    long now = System.currentTimeMillis();
                    if (now - lastPost >= 200) {
                        lastPost = now;
                        postProgress(callback, downloaded, total);
                    }
                }
            } finally {
                out.close();
                in.close();
            }
            postProgress(callback, downloaded, total);
            return downloaded;
        } finally {
            conn.disconnect();
        }
    }

    private static void verify(Context context, File file, long total,
                               String expectedVersion) throws Exception {
        long size = file.length();
        if (size < MIN_APK_BYTES) {
            throw new IllegalStateException(
                    "file update terlalu kecil (" + size + " byte)");
        }
        if (total > 0 && size != total) {
            throw new IllegalStateException("unduhan tidak lengkap ("
                    + size + "/" + total + " byte)");
        }
        // APK adalah ZIP: dua byte pertama harus "PK".
        FileInputStream in = new FileInputStream(file);
        try {
            int b1 = in.read();
            int b2 = in.read();
            if (b1 != 'P' || b2 != 'K') {
                throw new IllegalStateException(
                        "file update bukan APK (magic ZIP tidak cocok)");
            }
        } finally {
            in.close();
        }
        PackageInfo info = context.getPackageManager()
                .getPackageArchiveInfo(file.getAbsolutePath(), 0);
        if (info == null) {
            throw new IllegalStateException(
                    "APK update tidak bisa dibaca Android");
        }
        if (!context.getPackageName().equals(info.packageName)) {
            throw new IllegalStateException(
                    "APK update bukan NataScrape (" + info.packageName + ")");
        }
        if (!expectedVersion.isEmpty() && info.versionName != null
                && UpdateChecker.compareVersions(
                        info.versionName, expectedVersion) != 0) {
            throw new IllegalStateException("versi APK v"
                    + info.versionName + " tidak cocok dengan rilis v"
                    + expectedVersion);
        }
        long currentCode = currentVersionCode(context);
        long newCode = info.getLongVersionCode();
        if (currentCode > 0 && newCode <= currentCode) {
            throw new IllegalStateException(
                    "APK update tidak lebih baru dari yang terpasang");
        }
    }

    private static long currentVersionCode(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0)
                    .getLongVersionCode();
        } catch (Exception e) {
            return 0;
        }
    }

    private static String shortError(Throwable t) {
        String message = t.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return t.getClass().getSimpleName();
        }
        message = message.trim();
        return message.length() > 100
                ? message.substring(0, 100) + "..." : message;
    }

    private static void postProgress(final Callback callback,
                                     final long downloaded,
                                     final long total) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                callback.onProgress(downloaded, total);
            }
        });
    }

    private static void postDownloaded(final Callback callback,
                                       final File file) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                callback.onDownloaded(file);
            }
        });
    }

    private static void postError(final Callback callback,
                                  final String message,
                                  final boolean cancelled) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                callback.onError(message, cancelled);
            }
        });
    }
}
