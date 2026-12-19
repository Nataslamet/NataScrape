package com.nata.scraper;

import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Unduh update di dalam aplikasi (v1.6.2), jalur install
 * diperbaiki di v1.7.1. APK rilis GitHub diunduh ke cache
 * internal dengan progres + batal, diverifikasi (ukuran, magic
 * ZIP, package name dan versi dari PackageManager), lalu
 * disalin ke folder Download publik dan pengguna diarahkan
 * membuka daftar Unduhan/File HP untuk mengetuk file-nya.
 *
 * Kenapa tidak langsung ACTION_VIEW dari NataScrape: sejak
 * v1.6.3 aplikasi TIDAK mendeklarasikan izin
 * REQUEST_INSTALL_PACKAGES karena izin sensitif itu memicu
 * Play Protect "Aplikasi berbahaya diblokir" di Galaxy A56
 * Nata (19 Des 2026). Tanpa deklarasi itu NataScrape juga
 * tidak muncul di daftar "install aplikasi tidak dikenal"
 * (terbukti di HP Nata 19 Des 14:06 WIB saat update v1.7.0),
 * jadi installer yang dibuka langsung dari NataScrape buntu:
 * Android hanya mengizinkan aplikasi yang mendeklarasikan
 * izin itu + diaktifkan pengguna per aplikasi.
 *
 * Jalur v1.7.1: sumber install digeser ke aplikasi
 * Unduhan/File bawaan HP, yang memang mendeklarasikan izin
 * itu dan ada di daftar (di HP Nata: "File Saya"). Pengguna
 * mengetuk NataScrape-vX.Y.Z.apk di folder Download; bila
 * diminta, aktifkan izin untuk aplikasi File/Unduhan itu
 * sekali, kembali, ketuk file-nya lagi. Play Protect tetap
 * bisa minta scan manual, itu normal di luar Play Store.
 */
public final class UpdateInstaller {

    public interface Callback {
        void onProgress(long downloaded, long total);
        void onDownloaded(File apkFile, String publicName);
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

    /** Buka daftar Unduhan bawaan HP (sumber install-nya aplikasi File). */
    public static Intent openDownloadsIntent() {
        Intent intent = new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS);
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
                    String publicName = copyToPublicDownloads(app, target);
                    postDownloaded(callback, target, publicName);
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

    /**
     * Salin APK terverifikasi ke folder Download publik supaya
     * bisa dibuka dari aplikasi Unduhan/File HP. Mengembalikan
     * nama file publiknya (bisa beda bila MediaStore mengganti
     * nama karena bentrok).
     */
    private static String copyToPublicDownloads(Context context, File apk)
            throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return copyViaMediaStore(context, apk);
        }
        File dir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException(
                    "folder Download tidak bisa dibuka");
        }
        File dest = new File(dir, apk.getName());
        try (InputStream in = new FileInputStream(apk);
             OutputStream out = new FileOutputStream(dest)) {
            copyStream(in, out);
        }
        MediaScannerConnection.scanFile(context,
                new String[]{dest.getAbsolutePath()},
                new String[]{"application/vnd.android.package-archive"},
                null);
        return dest.getName();
    }

    private static String copyViaMediaStore(Context context, File apk)
            throws Exception {
        Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        // Hapus salinan lama milik aplikasi ini dengan nama sama
        // supaya daftar Unduhan tidak penuh versi basi.
        try (Cursor cursor = context.getContentResolver().query(
                collection,
                new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                new String[]{apk.getName()}, null)) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    long id = cursor.getLong(0);
                    try {
                        context.getContentResolver().delete(
                                Uri.withAppendedPath(collection,
                                        String.valueOf(id)), null, null);
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, apk.getName());
        values.put(MediaStore.MediaColumns.MIME_TYPE,
                "application/vnd.android.package-archive");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = context.getContentResolver().insert(collection, values);
        if (uri == null) {
            throw new IllegalStateException(
                    "folder Download menolak file update");
        }
        try {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = context.getContentResolver()
                         .openOutputStream(uri)) {
                if (out == null) {
                    throw new IllegalStateException(
                            "file update tidak bisa ditulis ke Download");
                }
                copyStream(in, out);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            context.getContentResolver().update(uri, done, null, null);
        } catch (Exception e) {
            try {
                context.getContentResolver().delete(uri, null, null);
            } catch (Exception ignored) {
            }
            throw e;
        }
        String name = apk.getName();
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String actual = cursor.getString(0);
                if (actual != null && !actual.isEmpty()) name = actual;
            }
        } catch (Exception ignored) {
        }
        return name;
    }

    private static void copyStream(InputStream in, OutputStream out)
            throws Exception {
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        out.flush();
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
                                       final File file,
                                       final String publicName) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                callback.onDownloaded(file, publicName);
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
