package com.nata.scraper;

import android.content.Context;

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

        Entry(String title, String platform, String format, long timeMillis,
              String location, String uri, String mime) {
            this.title = title;
            this.platform = platform;
            this.format = format;
            this.timeMillis = timeMillis;
            this.location = location;
            this.uri = uri;
            this.mime = mime;
        }
    }

    private static final int MAX_ENTRIES = 100;
    private final File file;

    public HistoryStore(Context context) {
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
                        o.optString("mime", "")));
            }
        } catch (Exception ignored) {
            // Riwayat rusak tidak boleh membuat aplikasi crash.
        }
        return out;
    }

    public synchronized void add(Entry entry) {
        List<Entry> entries = load();
        entries.add(0, entry);
        while (entries.size() > MAX_ENTRIES) entries.remove(entries.size() - 1);
        save(entries);
    }

    public synchronized void clear() {
        save(new ArrayList<Entry>());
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
