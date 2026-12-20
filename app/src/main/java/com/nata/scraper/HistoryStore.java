package com.nata.scraper;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Riwayat download selesai, disimpan sebagai JSON di penyimpanan internal. */
public final class HistoryStore {

    public static final class Entry {
        public final String title;
        public final String platform;
        public final String format;
        public final long timeMillis;
        public final String location;
        public final String uri;
        public final String mime;
        /** Ukuran file byte, -1 = tidak diketahui (riwayat lama). */
        public final long sizeBytes;

        Entry(String title, String platform, String format, long timeMillis,
              String location, String uri, String mime) {
            this(title, platform, format, timeMillis, location, uri, mime, -1L);
        }

        Entry(String title, String platform, String format, long timeMillis,
              String location, String uri, String mime, long sizeBytes) {
            this.title = title;
            this.platform = platform;
            this.format = format;
            this.timeMillis = timeMillis;
            this.location = location;
            this.uri = uri;
            this.mime = mime;
            this.sizeBytes = sizeBytes;
        }
    }

    private static final int MAX_ENTRIES = 100;
    private final File file;
    private final Context appContext;

    public HistoryStore(Context context) {
        this.appContext = context.getApplicationContext();
        this.file = new File(context.getFilesDir(), "history.json");
    }

    public synchronized List<Entry> load() {
        List<Entry> out = new ArrayList<>();
        if (!file.exists()) return out;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            JSONArray array = new JSONArray(sb.toString());
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                out.add(new Entry(
                        o.optString("title", "(tanpa judul)"),
                        o.optString("platform", ""),
                        o.optString("format", ""),
                        o.optLong("time", 0L),
                        o.optString("location", ""),
                        o.optString("uri", ""),
                        o.optString("mime", ""),
                        o.optLong("size", -1L)));
            }
        } catch (Exception ignored) {
            // Riwayat rusak tidak boleh membuat aplikasi crash.
        }
        return out;
    }

    public synchronized void add(Entry entry) {
        if (entry.sizeBytes < 0 && entry.uri != null && !entry.uri.isEmpty()) {
            long size = querySize(entry.uri);
            if (size >= 0) {
                entry = new Entry(entry.title, entry.platform, entry.format,
                        entry.timeMillis, entry.location, entry.uri,
                        entry.mime, size);
            }
        }
        List<Entry> entries = load();
        entries.add(0, entry);
        while (entries.size() > MAX_ENTRIES) entries.remove(entries.size() - 1);
        save(entries);
    }

    public synchronized void clear() {
        save(new ArrayList<Entry>());
    }

    /** Ukuran file dari MediaStore/content URI; -1 bila tidak bisa. */
    private long querySize(String uriText) {
        Cursor cursor = null;
        try {
            cursor = appContext.getContentResolver().query(
                    Uri.parse(uriText),
                    new String[]{OpenableColumns.SIZE}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !cursor.isNull(idx)) return cursor.getLong(idx);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return -1L;
    }

    private void save(List<Entry> entries) {
        try {
            JSONArray array = new JSONArray();
            for (Entry e : entries) {
                JSONObject o = new JSONObject();
                o.put("title", e.title);
                o.put("platform", e.platform);
                o.put("format", e.format);
                o.put("time", e.timeMillis);
                o.put("location", e.location);
                o.put("uri", e.uri);
                o.put("mime", e.mime);
                o.put("size", e.sizeBytes);
                array.put(o);
            }
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(array.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // Gagal menyimpan riwayat bukan kegagalan download.
        }
    }
}
