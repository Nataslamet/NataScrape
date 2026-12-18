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

/**
 * Riwayat link yang pernah dianalisis (berhasil atau gagal),
 * disimpan sebagai JSON di penyimpanan internal. Terpisah dari
 * riwayat unduhan (HistoryStore) supaya keduanya tidak saling
 * merusak. Link yang sama tidak diduplikat: entri lama dipindah
 * ke atas dengan metadata terbaru.
 */
public final class LinkHistoryStore {

    public static final class Entry {
        public final String url;
        public final String platform;
        public final String title;
        public final String username;
        public final long timeMillis;

        Entry(String url, String platform, String title, String username,
              long timeMillis) {
            this.url = url;
            this.platform = platform;
            this.title = title;
            this.username = username;
            this.timeMillis = timeMillis;
        }
    }

    private static final int MAX_ENTRIES = 100;
    private final File file;

    public LinkHistoryStore(Context context) {
        this.file = new File(context.getFilesDir(), "link-history.json");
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
                String url = o.optString("url", "");
                if (url.isEmpty()) continue;
                out.add(new Entry(url,
                        o.optString("platform", ""),
                        o.optString("title", ""),
                        o.optString("username", ""),
                        o.optLong("time", 0L)));
            }
        } catch (Exception ignored) {
            // Riwayat rusak tidak boleh membuat aplikasi crash.
        }
        return out;
    }

    /** Catat link; link yang sama dipindah ke atas, bukan diduplikat. */
    public synchronized void add(Entry entry) {
        if (entry == null || entry.url == null || entry.url.isEmpty()) return;
        List<Entry> entries = load();
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).url.equals(entry.url)) entries.remove(i);
        }
        entries.add(0, entry);
        while (entries.size() > MAX_ENTRIES) entries.remove(entries.size() - 1);
        save(entries);
    }

    public synchronized void remove(String url) {
        List<Entry> entries = load();
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).url.equals(url)) entries.remove(i);
        }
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
                o.put("url", e.url);
                o.put("platform", e.platform);
                o.put("title", e.title);
                o.put("username", e.username);
                o.put("time", e.timeMillis);
                array.put(o);
            }
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(array.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // Gagal menyimpan riwayat bukan kegagalan analisis.
        }
    }
}
