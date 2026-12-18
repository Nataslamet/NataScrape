package com.nata.scraper;

import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Foreground service tipis: menjaga proses tetap hidup dan menampilkan
 * notifikasi progress selama download, supaya download lanjut walau
 * aplikasi di-background / layar mati. Kerja download ada di
 * DownloadManager.
 */
public class DownloadService extends Service {

    public static final String ACTION_CANCEL = "com.nata.scraper.ACTION_CANCEL";

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        DownloadManager manager = DownloadManager.get(this);
        if (intent != null && ACTION_CANCEL.equals(intent.getAction())) {
            manager.cancel();
            return START_NOT_STICKY;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(DownloadManager.NOTIF_PROGRESS_ID,
                        manager.buildProgressNotification(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(DownloadManager.NOTIF_PROGRESS_ID,
                        manager.buildProgressNotification());
            }
        } catch (Exception ignored) {
            // Notifikasi gagal tampil tidak boleh menggagalkan download.
        }
        if (!manager.downloading) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
