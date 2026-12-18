package com.nata.scraper;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * Menyalin hasil download ke folder publik: video -> Movies/<folder>,
 * audio -> Music/<folder>, foto -> Pictures/<folder>, file umum ->
 * Downloads/<folder> (folder bisa
 * diganti user di pengaturan, default NataScrape).
 * Android 10+ memakai MediaStore (tanpa izin storage); Android lama
 * menyalin langsung. Kalau keduanya gagal, file disimpan di folder
 * eksternal aplikasi supaya hasil download tidak hilang.
 */
public final class MediaSaver {

    public static final class Result {
        public final Uri uri;
        public final String location;
        public final String fileName;
        public final String mime;

        Result(Uri uri, String location, String fileName, String mime) {
            this.uri = uri;
            this.location = location;
            this.fileName = fileName;
            this.mime = mime;
        }
    }

    private MediaSaver() {
    }

    // ------------------------------------------------- folder simpan (v1.3.0)

    private static final String PREFS = "natascrape-settings";
    private static final String KEY_FOLDER = "save_folder";
    public static final String DEFAULT_FOLDER = "NataScrape";

    /** Nama subfolder tujuan di Movies/Music/Pictures (default NataScrape). */
    public static String saveFolder(Context context) {
        String saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_FOLDER, DEFAULT_FOLDER);
        String clean = sanitizeFolderName(saved);
        return clean.isEmpty() ? DEFAULT_FOLDER : clean;
    }

    /**
     * Simpan nama folder pilihan user. Mengembalikan nama yang
     * tersimpan, atau "" bila tidak valid (pemanggil menampilkan
     * pesan). Kosong = kembali ke default NataScrape.
     */
    public static String setSaveFolder(Context context, String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().remove(KEY_FOLDER).apply();
            return DEFAULT_FOLDER;
        }
        String clean = sanitizeFolderName(raw);
        if (clean.isEmpty()) return "";
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_FOLDER, clean).apply();
        return clean;
    }

    /**
     * Nama folder aman: huruf/angka/spasi/-/_/. saja, tanpa pemisah
     * path, bukan "." atau "..", maks 40 char. "" = tidak valid.
     */
    static String sanitizeFolderName(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim()
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleaned.equals(".") || cleaned.equals("..")) return "";
        cleaned = cleaned.replaceAll("^\\.+|\\.+$", "").trim();
        if (cleaned.length() > 40) cleaned = cleaned.substring(0, 40).trim();
        return cleaned;
    }

    /** Label lokasi simpan untuk UI, mis. "Pictures/NataScrape". */
    public static String folderLabel(Context context, Models.Kind kind) {
        return folderFor(kind, saveFolder(context));
    }

    public static Result save(Context context, File source, Models.Kind kind)
            throws IOException {
        String fileName = sanitizeFileName(source.getName());
        String mime = mimeFor(fileName, kind);
        String folder = folderFor(kind, saveFolder(context));
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return saveViaMediaStore(context, source, fileName, mime, folder, kind);
            }
            return saveToPublicDir(context, source, fileName, mime, kind);
        } catch (Exception e) {
            File base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (base == null) base = context.getFilesDir();
            File dir = new File(base, saveFolder(context));
            if (!dir.exists()) dir.mkdirs();
            File dest = uniqueFile(dir, fileName);
            copy(source, dest);
            return new Result(Uri.fromFile(dest), dest.getAbsolutePath(),
                    dest.getName(), mime);
        }
    }

    private static String folderFor(Models.Kind kind, String subfolder) {
        switch (kind) {
            case AUDIO:
                return "Music/" + subfolder;
            case IMAGE:
                return "Pictures/" + subfolder;
            case FILE:
                return "Downloads/" + subfolder;
            default:
                return "Movies/" + subfolder;
        }
    }

    private static Result saveViaMediaStore(Context context, File source,
                                            String fileName, String mime,
                                            String relativePath, Models.Kind kind)
            throws IOException {
        ContentResolver resolver = context.getContentResolver();
        Uri collection;
        switch (kind) {
            case AUDIO:
                collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                break;
            case IMAGE:
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                break;
            case FILE:
                collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                break;
            default:
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
                break;
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = resolver.insert(collection, values);
        if (uri == null) throw new IOException("MediaStore menolak file");
        try {
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) throw new IOException("Tidak bisa menulis ke MediaStore");
                copyStream(in, out);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(uri, done, null, null);
        } catch (IOException | RuntimeException e) {
            try {
                resolver.delete(uri, null, null);
            } catch (Exception ignored) {
            }
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        }
        return new Result(uri, relativePath + "/" + fileName, fileName, mime);
    }

    private static Result saveToPublicDir(Context context, File source,
                                          String fileName, String mime,
                                          Models.Kind kind) throws IOException {
        String publicDir;
        switch (kind) {
            case AUDIO:
                publicDir = Environment.DIRECTORY_MUSIC;
                break;
            case IMAGE:
                publicDir = Environment.DIRECTORY_PICTURES;
                break;
            case FILE:
                publicDir = Environment.DIRECTORY_DOWNLOADS;
                break;
            default:
                publicDir = Environment.DIRECTORY_MOVIES;
                break;
        }
        File base = Environment.getExternalStoragePublicDirectory(publicDir);
        File dir = new File(base, saveFolder(context));
        if (!dir.exists()) dir.mkdirs();
        File dest = uniqueFile(dir, fileName);
        copy(source, dest);
        MediaScannerConnection.scanFile(context, new String[]{dest.getAbsolutePath()},
                new String[]{mime}, null);
        return new Result(Uri.fromFile(dest),
                folderFor(kind, saveFolder(context)) + "/" + dest.getName(), dest.getName(), mime);
    }

    static String sanitizeFileName(String name) {
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (cleaned.isEmpty()) cleaned = "download";
        if (cleaned.length() > 180) {
            int dot = cleaned.lastIndexOf('.');
            String ext = dot > 0 ? cleaned.substring(dot) : "";
            cleaned = cleaned.substring(0,
                    Math.min(180 - ext.length(), cleaned.length())) + ext;
        }
        return cleaned;
    }

    /** Akhiran nama file hasil unduhan (permintaan Nata 18 Des 2026). */
    static final String FILE_SUFFIX = "_NataScrape";

    /**
     * Nama dasar file hasil unduhan: "username_judul_NataScrape"
     * (permintaan Nata 18 Des 2026, contoh "Qwerty111_judul_NataScrape";
     * tanpa "@" di depan mengikuti contohnya). Username diambil dari
     * field username hasil analisis; kalau kosong, coba ekstrak handle
     * "@..." dari author tampilan (format "Nama (@handle)"), terakhir
     * author apa adanya. Kalau semuanya kosong: "judul_NataScrape".
     * Judul dipotong seperlunya supaya akhiran tidak pernah terpotong.
     */
    static String fileBaseName(String username, String author, String title) {
        return fileBaseName(username, author, title, 0);
    }

    /**
     * Varian berurutan untuk carousel/slide: nomor disisipkan sebelum
     * akhiran, jadi "username_judul_1_NataScrape", "_2_NataScrape", dst.
     * index <= 0 berarti tanpa nomor.
     */
    static String fileBaseName(String username, String author, String title,
                               int index) {
        String user = sanitizeUsername(username);
        if (user.isEmpty()) user = sanitizeUsername(extractHandle(author));
        if (user.isEmpty()) user = sanitizeUsername(author);
        String cleanTitle = sanitizeTitle(title);
        String prefix = user.isEmpty() ? "" : user + "_";
        String numbered = index > 0 ? "_" + index : "";
        int maxTitle = 120 - prefix.length() - numbered.length()
                - FILE_SUFFIX.length();
        if (cleanTitle.length() > maxTitle) {
            cleanTitle = cleanTitle.substring(0, Math.max(1, maxTitle)).trim();
        }
        return prefix + cleanTitle + numbered + FILE_SUFFIX;
    }

    /** Ambil handle dari author tampilan "Nama (@handle)". */
    private static String extractHandle(String author) {
        if (author == null) return "";
        int at = author.lastIndexOf('@');
        if (at < 0) return "";
        String rest = author.substring(at + 1).trim();
        int end = 0;
        while (end < rest.length()) {
            char c = rest.charAt(end);
            if (Character.isLetterOrDigit(c) || c == '.' || c == '_'
                    || c == '-') {
                end++;
            } else {
                break;
            }
        }
        return rest.substring(0, end);
    }

    /**
     * Username -> potongan nama file aman: buang @/u/ di depan,
     * spasi jadi "_", karakter ilegal dibuang, maks 40 char.
     */
    static String sanitizeUsername(String username) {
        if (username == null) return "";
        String cleaned = username.trim();
        if (cleaned.startsWith("@")) cleaned = cleaned.substring(1);
        if (cleaned.toLowerCase(Locale.US).startsWith("u/")) {
            cleaned = cleaned.substring(2);
        }
        cleaned = cleaned.replaceAll("[\\/:*?\"<>|\\p{Cntrl}]", "")
                .replaceAll("\\s+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^[._-]+|[._-]+$", "");
        if (cleaned.length() > 40) cleaned = cleaned.substring(0, 40);
        cleaned = cleaned.replaceAll("[._-]+$", "");
        return cleaned;
    }

    /** Judul -> nama file aman tanpa ekstensi. */
    static String sanitizeTitle(String title) {
        String cleaned = title == null ? "" : title
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleaned.isEmpty()) cleaned = "NataScrape";
        if (cleaned.length() > 120) cleaned = cleaned.substring(0, 120).trim();
        return cleaned;
    }

    private static File uniqueFile(File dir, String fileName) {
        File dest = new File(dir, fileName);
        if (!dest.exists()) return dest;
        int dot = fileName.lastIndexOf('.');
        String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : "";
        for (int i = 1; i < 1000; i++) {
            dest = new File(dir, stem + " (" + i + ")" + ext);
            if (!dest.exists()) return dest;
        }
        return new File(dir, stem + "-" + System.currentTimeMillis() + ext);
    }

    private static void copy(File source, File dest) throws IOException {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(dest)) {
            copyStream(in, out);
        }
    }

    private static void copyStream(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        out.flush();
    }

    static String mimeFor(String fileName, Models.Kind kind) {
        String lower = fileName.toLowerCase(Locale.US);
        if (lower.endsWith(".mp4") || lower.endsWith(".m4v")) return "video/mp4";
        if (lower.endsWith(".ts")) return "video/mp2t";
        if (lower.endsWith(".mkv")) return "video/x-matroska";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mov")) return "video/quicktime";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".m4a")) return "audio/mp4";
        if (lower.endsWith(".aac")) return "audio/aac";
        if (lower.endsWith(".ogg") || lower.endsWith(".opus")) return "audio/ogg";
        if (lower.endsWith(".flac")) return "audio/flac";
        if (lower.endsWith(".wav")) return "audio/wav";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".zip")) return "application/zip";
        if (lower.endsWith(".apk")) {
            return "application/vnd.android.package-archive";
        }
        if (lower.endsWith(".txt")) return "text/plain";
        if (lower.endsWith(".json")) return "application/json";
        switch (kind) {
            case AUDIO:
                return "audio/*";
            case IMAGE:
                return "image/*";
            case FILE:
                return "application/octet-stream";
            default:
                return "video/*";
        }
    }
}
