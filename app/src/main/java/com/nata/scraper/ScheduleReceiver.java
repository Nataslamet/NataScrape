package com.nata.scraper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

/**
 * Penerima alarm jadwal unduh + boot (v1.7.0). Saat alarm bunyi:
 * notifikasi mulai, lalu antrean unduh kualitas terbaik dijalankan
 * lewat DownloadManager (notifikasi progres/selesai dari sana).
 * Bila aplikasi lagi sibuk, jadwal digeser 10 menit.
 */
public final class ScheduleReceiver extends BroadcastReceiver {

    private static final String CHANNEL_ID = "natascrape-schedule";
    private static final int NOTIF_ID = 2003;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null
                && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            ScheduleStore.rearm(context);
            return;
        }
        List<String> urls = ScheduleStore.urls(context);
        if (urls.isEmpty()) {
            ScheduleStore.clear(context);
            return;
        }
        DownloadManager manager = DownloadManager.get(context);
        if (manager.isBusy()) {
            ScheduleStore.schedule(context, urls,
                    System.currentTimeMillis() + 10 * 60 * 1000L);
            notify(context, "Jadwal unduh digeser",
                    "Aplikasi lagi sibuk, antrean " + urls.size()
                            + " link dicoba lagi 10 menit lagi.");
            return;
        }
        ScheduleStore.clear(context);
        notify(context, "Jadwal unduh mulai",
                "Mengunduh " + urls.size()
                        + " link terjadwal, kualitas terbaik per link.");
        manager.startQueue(urls);
    }

    private void notify(Context context, String title, String text) {
        NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "Jadwal unduh",
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(context, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pending = PendingIntent.getActivity(
                context, 0, open, flags);
        Notification.Builder builder = Build.VERSION.SDK_INT
                >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);
        builder.setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pending)
                .setAutoCancel(true);
        try {
            nm.notify(NOTIF_ID, builder.build());
        } catch (Exception ignored) {
        }
    }
}
