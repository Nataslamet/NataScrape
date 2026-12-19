package com.nata.scraper;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/**
 * Jadwal unduh (v1.7.0): antrean link dijalankan pada jam pilihan
 * user (mis. malam hemat kuota). AlarmManager inexact hemat baterai
 * (setAndAllowWhileIdle) tanpa izin exact-alarm, jadi mulai bisa
 * bergeser beberapa menit dari jam yang dipilih. Jadwal disimpan di
 * SharedPreferences dan dipasang ulang setelah HP restart
 * (ScheduleReceiver BOOT_COMPLETED).
 */
public final class ScheduleStore {

    private static final String PREFS = "natascrape-schedule";
    private static final String KEY_URLS = "urls";
    private static final String KEY_TRIGGER = "trigger_millis";
    static final int REQUEST_CODE = 1701;

    private ScheduleStore() {
    }

    public static void schedule(Context context, List<String> urls,
                                long triggerMillis) {
        StringBuilder sb = new StringBuilder();
        for (String url : urls) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(url);
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_URLS, sb.toString())
                .putLong(KEY_TRIGGER, triggerMillis)
                .apply();
        arm(context, triggerMillis);
    }

    /** Pasang ulang alarm dari jadwal tersimpan (mis. setelah boot). */
    public static void rearm(Context context) {
        long trigger = triggerMillis(context);
        if (trigger > 0 && !urls(context).isEmpty()) {
            // Jadwal yang sudah lewat saat HP mati dijalankan segera.
            arm(context, Math.max(trigger, System.currentTimeMillis() + 5000));
        }
    }

    private static void arm(Context context, long triggerMillis) {
        AlarmManager alarm = (AlarmManager)
                context.getSystemService(Context.ALARM_SERVICE);
        if (alarm == null) return;
        PendingIntent pending = pendingIntent(context);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    triggerMillis, pending);
        } else {
            alarm.set(AlarmManager.RTC_WAKEUP, triggerMillis, pending);
        }
    }

    public static void cancel(Context context) {
        AlarmManager alarm = (AlarmManager)
                context.getSystemService(Context.ALARM_SERVICE);
        if (alarm != null) alarm.cancel(pendingIntent(context));
        clear(context);
    }

    public static void clear(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_URLS).remove(KEY_TRIGGER).apply();
    }

    public static long triggerMillis(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_TRIGGER, 0L);
    }

    public static List<String> urls(Context context) {
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_URLS, "");
        List<String> out = new ArrayList<>();
        if (raw != null) {
            for (String line : raw.split("\n")) {
                if (!line.trim().isEmpty()) out.add(line.trim());
            }
        }
        return out;
    }

    private static PendingIntent pendingIntent(Context context) {
        Intent intent = new Intent(context, ScheduleReceiver.class);
        intent.setAction("com.nata.scraper.SCHEDULED_DOWNLOAD");
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
    }
}
