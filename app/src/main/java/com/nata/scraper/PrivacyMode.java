package com.nata.scraper;

import android.content.Context;

/**
 * Mode tanpa riwayat (v1.8.3). Saat aktif, unduhan baru tidak masuk
 * Riwayat Download (statistik diturunkan dari riwayat itu, jadi ikut
 * tidak bertambah) dan link yang dianalisis tidak masuk Riwayat Link.
 * Riwayat lama tidak dihapus; file hasil unduhan tetap tersimpan
 * seperti biasa di galeri/folder pilihan.
 *
 * Semantik unduhan yang sedang jalan: keputusan dicatat sekali saat
 * unduhan DIMULAI (snapshot). Mengubah saklar di tengah unduhan tidak
 * mengubah nasib unduhan yang sedang berjalan itu — unduhan yang
 * dimulai saat mode aktif tetap tidak dicatat walau saklar dimatikan
 * sebelum selesai, dan sebaliknya. Ini disengaja supaya perilaku
 * bisa ditebak dan tidak ada kejutan privasi.
 */
public final class PrivacyMode {

    private static final String PREFS = "natascrape-settings";
    private static final String KEY_NO_HISTORY = "no_history_mode";

    private PrivacyMode() {
    }

    public static boolean isNoHistoryEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_NO_HISTORY, false);
    }

    public static void setNoHistoryEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_NO_HISTORY, enabled).apply();
    }

    /**
     * Keputusan pencatatan unduhan, murni supaya bisa dites di JVM:
     * hanya snapshot saat unduhan dimulai yang menentukan; keadaan
     * saklar sekarang tidak berpengaruh untuk unduhan yang jalan.
     */
    public static boolean shouldRecordDownload(
            boolean noHistoryWhenJobStarted, boolean noHistoryNow) {
        return !noHistoryWhenJobStarted;
    }

    /** Keputusan pencatatan riwayat link: keadaan saklar saat analisis. */
    public static boolean shouldRecordLink(boolean noHistoryNow) {
        return !noHistoryNow;
    }
}
