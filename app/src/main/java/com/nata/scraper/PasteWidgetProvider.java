package com.nata.scraper;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

/**
 * Widget layar utama (v1.7.0): tombol "Tempel & Analisis" membuka
 * NataScrape dan langsung menganalisis link di clipboard (atau
 * antrean bila banyak link); tombol kedua membuka aplikasi biasa.
 * Clipboard dibaca aplikasi saat dibuka, karena Android hanya
 * mengizinkan aplikasi fokus membaca clipboard.
 */
public final class PasteWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager,
                         int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            RemoteViews views = new RemoteViews(
                    context.getPackageName(), R.layout.widget_paste);
            views.setOnClickPendingIntent(R.id.widget_paste_button,
                    activityIntent(context, true, 1));
            views.setOnClickPendingIntent(R.id.widget_open_button,
                    activityIntent(context, false, 2));
            manager.updateAppWidget(id, views);
        }
    }

    private PendingIntent activityIntent(Context context, boolean paste,
                                         int requestCode) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (paste) intent.putExtra("widget_paste", true);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(context, requestCode, intent, flags);
    }
}
