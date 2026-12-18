package com.nata.scraper;

import android.app.Application;

/** Titik masuk aplikasi; state download dipegang DownloadManager. */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        DownloadManager.get(this);
    }
}
