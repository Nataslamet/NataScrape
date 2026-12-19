package com.nata.scraper;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.app.TimePickerDialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.MediaController;
import android.widget.VideoView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * UI NataScrape: navigasi bawah Beranda/Riwayat/Pengaturan,
 * tema Terang/Gelap/Ikuti sistem (v1.7.0), Bahasa Indonesia.
 * State dipegang DownloadManager; layar ini hanya menampilkannya.
 */
public class MainActivity extends Activity implements DownloadManager.Listener {

    // Palet tema (v1.7.0): diisi applyTheme() sebelum UI dibangun,
    // sesuai pilihan Terang/Gelap/Ikuti sistem di Pengaturan.
    private static int COLOR_BG;
    private static int COLOR_CARD;
    private static int COLOR_CARD_STROKE;
    private static int COLOR_TEXT;
    private static int COLOR_MUTED;
    private static int COLOR_ACCENT;
    private static int COLOR_ACCENT_DARK;
    private static int COLOR_ERROR;
    private static int COLOR_NAV;
    private static int COLOR_PRESSED;
    private static int COLOR_DISABLED;
    private static int COLOR_RIPPLE;
    private static final String PREFS = "natascrape-settings";
    private static final String KEY_THEME = "theme_mode"; // system|light|dark
    private static final String KEY_CLIP_OFFERED = "clipboard_offered";
    private static final Pattern URL_PATTERN =
            Pattern.compile("https?://[^\\s<>\"']+", Pattern.CASE_INSENSITIVE);

    private DownloadManager manager;
    private EditText urlInput;
    private Button pasteButton;
    private Button analyzeButton;
    private ProgressBar analyzeSpinner;
    private Button downloadButton;
    private Button downloadAllButton;
    private Button cancelButton;
    private Button shareButton;
    private Button previewButton;
    private Button fullscreenButton;
    private VideoView previewView;
    private Dialog fullscreenDialog;
    private VideoView fullscreenView;
    private final Handler previewHandler =
            new Handler(Looper.getMainLooper());
    private Runnable fullscreenTicker;
    private Button compress720Button;
    private Button compress480Button;
    private Button copyLogButton;
    private EditText folderInput;
    private TextView folderHint;
    private TextView updateText;
    private Button updateDownloadButton;
    private Button checkUpdateButton;
    private ProgressBar updateProgress;
    private Button updateCancelButton;
    private Button updateBrowserButton;
    private String updateUrl = "";
    private String updateVersion = "";
    private java.io.File pendingUpdateApk;
    private boolean awaitingInstallPermission = false;
    private LinearLayout infoCard;
    private ImageView thumbnailView;
    private TextView infoTitle;
    private TextView infoMeta;
    private RadioGroup optionGroup;
    private LinearLayout progressSection;
    private ProgressBar progressBar;
    private TextView progressText;
    private TextView statusText;
    private TextView messageText;
    private LinearLayout clipboardBanner;
    private TextView clipboardBannerText;
    private String clipboardBannerUrl = "";
    private TextView scheduleText;
    private Button scheduleCancelButton;
    private Button audioBatchButton;
    private final java.util.Set<String> selectedHistoryUris =
            new java.util.HashSet<>();
    private LinearLayout historyContainer;
    private LinearLayout linkHistoryContainer;
    private int shownHistoryVersion = -1;
    private int shownLinkHistoryVersion = -1;
    private Models.ScrapeResult shownResult = null;
    private boolean rebuildingOptions = false;
    private final Map<String, Bitmap> thumbCache = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyTheme();
        manager = DownloadManager.get(this);
        setContentView(buildUi());
        handleIntent(getIntent(), savedInstanceState == null);
        refresh();
        if (UpdateChecker.autoCheckDue(this)) checkUpdate(false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent, true);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        manager.addListener(this);
        checkClipboardBanner();
        refreshScheduleUi();
        refresh();
        // Balik dari pengaturan izin install: kalau APK update
        // sudah terunduh, coba buka installer-nya lagi. Sejak
        // v1.6.3 tidak ada izin REQUEST_INSTALL_PACKAGES, jadi
        // tidak ada canRequestPackageInstalls yang dicek; alur
        // sistem installer yang meminta izin bila perlu.
        if (awaitingInstallPermission && pendingUpdateApk != null
                && pendingUpdateApk.isFile()) {
            awaitingInstallPermission = false;
            launchUpdateInstaller();
        }
    }

    @Override
    protected void onPause() {
        stopPreview();
        manager.removeListener(this);
        super.onPause();
    }

    @Override
    public void onStateChanged() {
        refresh();
    }

    // ------------------------------------------------------------ intent & clipboard

    private void handleIntent(Intent intent, boolean autoAnalyze) {
        if (intent == null) return;
        if (intent.getBooleanExtra("widget_paste", false)) {
            setIntent(new Intent(Intent.ACTION_MAIN));
            showTab(0);
            List<String> clipUrls = extractUrls(readClipboard());
            if (clipUrls.isEmpty()) {
                toast("Clipboard kosong. Copy link dulu, lalu ketuk widget lagi.");
                urlInput.requestFocus();
            } else {
                String joined = joinLines(clipUrls);
                urlInput.setText(joined);
                urlInput.setSelection(joined.length());
                if (manager.isBusy()) {
                    toast("Link ditempel dari widget. Tekan Analisis "
                            + "setelah proses selesai.");
                } else if (clipUrls.size() > 1) {
                    requestDownloadPermissions();
                    manager.startQueue(clipUrls);
                } else {
                    manager.analyze(clipUrls.get(0));
                }
            }
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action)
                && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return;
        // Teks share TikTok/IG biasanya "judul + link": kumpulkan dari
        // EXTRA_TEXT (tunggal/daftar), EXTRA_SUBJECT, dan ClipData,
        // lalu ekstrak link-nya saja.
        StringBuilder shared = new StringBuilder();
        appendShared(shared, intent.getCharSequenceExtra(Intent.EXTRA_TEXT));
        ArrayList<CharSequence> texts =
                intent.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT);
        if (texts != null) {
            for (CharSequence cs : texts) appendShared(shared, cs);
        }
        appendShared(shared, intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT));
        ClipData clip = intent.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                ClipData.Item item = clip.getItemAt(i);
                if (item.getText() != null) appendShared(shared, item.getText());
                if (item.getUri() != null) {
                    appendShared(shared, item.getUri().toString());
                }
            }
        }
        // Intent dikonsumsi supaya recreate/rotasi tidak menganalisis ulang.
        setIntent(new Intent(Intent.ACTION_MAIN));
        List<String> urls = extractUrls(shared.toString());
        if (urls.isEmpty()) {
            toast("Tidak ada link di teks yang dibagikan.");
            return;
        }
        String joined = joinLines(urls);
        showTab(0);
        urlInput.setText(joined);
        urlInput.setSelection(joined.length());
        if (!autoAnalyze) return;
        if (manager.isBusy()) {
            toast("Link ditempel. Aplikasi lagi sibuk — tekan Analisis "
                    + "setelah proses sekarang selesai.");
        } else if (urls.size() > 1) {
            requestDownloadPermissions();
            manager.startQueue(urls);
        } else {
            manager.analyze(urls.get(0));
        }
    }

    private static void appendShared(StringBuilder sb, CharSequence text) {
        if (text == null || text.length() == 0) return;
        if (sb.length() > 0) sb.append('\n');
        sb.append(text);
    }

    // ------------------------------------------------------------ tema

    private void applyTheme() {
        String mode = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_THEME, "system");
        boolean dark;
        if ("dark".equals(mode)) {
            dark = true;
        } else if ("light".equals(mode)) {
            dark = false;
        } else {
            int night = getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            dark = night == Configuration.UI_MODE_NIGHT_YES;
        }
        if (dark) {
            COLOR_BG = Color.parseColor("#0F1115");
            COLOR_CARD = Color.parseColor("#1A1E26");
            COLOR_CARD_STROKE = Color.parseColor("#2A303C");
            COLOR_TEXT = Color.parseColor("#F2F4F8");
            COLOR_MUTED = Color.parseColor("#9AA3B2");
            COLOR_ACCENT = Color.parseColor("#8B7CFF");
            COLOR_ACCENT_DARK = Color.parseColor("#1D1838");
            COLOR_ERROR = Color.parseColor("#FF8A80");
            COLOR_NAV = Color.parseColor("#14181F");
            COLOR_PRESSED = Color.parseColor("#252B38");
            COLOR_DISABLED = Color.parseColor("#14181F");
            COLOR_RIPPLE = Color.parseColor("#33FFFFFF");
        } else {
            COLOR_BG = Color.parseColor("#F4F5FA");
            COLOR_CARD = Color.parseColor("#FFFFFF");
            COLOR_CARD_STROKE = Color.parseColor("#D9DEE8");
            COLOR_TEXT = Color.parseColor("#161A22");
            COLOR_MUTED = Color.parseColor("#5B6472");
            COLOR_ACCENT = Color.parseColor("#6D5DF6");
            COLOR_ACCENT_DARK = Color.parseColor("#E7E2FF");
            COLOR_ERROR = Color.parseColor("#C62828");
            COLOR_NAV = Color.parseColor("#FFFFFF");
            COLOR_PRESSED = Color.parseColor("#E9ECF3");
            COLOR_DISABLED = Color.parseColor("#D8DCE6");
            COLOR_RIPPLE = Color.parseColor("#22000000");
        }
        Window window = getWindow();
        window.setStatusBarColor(COLOR_BG);
        window.setNavigationBarColor(COLOR_NAV);
        int flags = window.getDecorView().getSystemUiVisibility();
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    // ------------------------------------------------- banner clipboard

    private static final String[] SUPPORTED_HOSTS = {
            "tiktok.com", "instagram.com", "threads.net", "threads.com",
            "spotify.com", "twitter.com", "x.com", "facebook.com",
            "fb.watch", "pinterest.", "pin.it", "reddit.com", "redd.it",
            "soundcloud.com", "bandcamp.com", "bilibili.com",
            "bilibili.tv", "douyin.com", "xiaohongshu.com", "xhslink.com",
            "pixiv.net", "terabox.com", "mediafire.com", "sfile.mobi",
            "pixeldrain.com", "catbox.moe", "drive.google.com",
            "youtube.com", "youtu.be"};

    static boolean isSupportedUrl(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.US);
        for (String host : SUPPORTED_HOSTS) {
            if (lower.contains(host)) return true;
        }
        return false;
    }

    /**
     * Deteksi clipboard (v1.7.0): link platform didukung yang belum
     * pernah ditawari -> banner tombol, BUKAN auto-analisis diam-diam
     * dan bukan auto-isi. Link sama tidak ditawari dua kali.
     */
    private void checkClipboardBanner() {
        if (clipboardBanner == null) return;
        List<String> urls = extractUrls(readClipboard());
        String candidate = "";
        for (String url : urls) {
            if (isSupportedUrl(url)) { candidate = url; break; }
        }
        if (candidate.isEmpty()
                || candidate.equals(urlInput.getText().toString().trim())) {
            clipboardBanner.setVisibility(View.GONE);
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (candidate.equals(prefs.getString(KEY_CLIP_OFFERED, ""))) {
            clipboardBanner.setVisibility(View.GONE);
            return;
        }
        prefs.edit().putString(KEY_CLIP_OFFERED, candidate).apply();
        clipboardBannerUrl = candidate;
        String host = candidate;
        try {
            String h = Uri.parse(candidate).getHost();
            if (h != null) host = h;
        } catch (Exception ignored) {
        }
        clipboardBannerText.setText(
                "Link dari clipboard terdeteksi (" + host + "). Analisis?");
        clipboardBanner.setVisibility(View.VISIBLE);
    }

    private void onClipboardBannerClicked() {
        if (clipboardBannerUrl.isEmpty()) return;
        clipboardBanner.setVisibility(View.GONE);
        showTab(0);
        urlInput.setText(clipboardBannerUrl);
        urlInput.setSelection(clipboardBannerUrl.length());
        if (manager.isBusy()) {
            toast("Link ditempel. Tekan Analisis setelah proses selesai.");
        } else {
            manager.analyze(clipboardBannerUrl);
        }
    }

    // ------------------------------------------------------- jadwal unduh

    private void onScheduleClicked() {
        final List<String> urls = extractUrls(urlInput.getText().toString());
        if (urls.isEmpty()) {
            toast("Isi link dulu, baru jadwalkan unduhannya.");
            return;
        }
        TimePickerDialog dialog = new TimePickerDialog(this,
                new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(android.widget.TimePicker view,
                                          int hour, int minute) {
                        java.util.Calendar cal =
                                java.util.Calendar.getInstance();
                        cal.set(java.util.Calendar.HOUR_OF_DAY, hour);
                        cal.set(java.util.Calendar.MINUTE, minute);
                        cal.set(java.util.Calendar.SECOND, 0);
                        cal.set(java.util.Calendar.MILLISECOND, 0);
                        if (cal.getTimeInMillis()
                                <= System.currentTimeMillis()) {
                            cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
                        }
                        ScheduleStore.schedule(MainActivity.this, urls,
                                cal.getTimeInMillis());
                        refreshScheduleUi();
                        toast("Dijadwalkan: " + urls.size() + " link diunduh "
                                + new SimpleDateFormat("d MMM HH:mm",
                                        new Locale("id", "ID"))
                                        .format(cal.getTime())
                                + ". Boleh tutup aplikasi.");
                    }
                }, 23, 0, true);
        dialog.setTitle("Jadwalkan unduhan jam");
        dialog.show();
    }

    private void refreshScheduleUi() {
        if (scheduleText == null) return;
        long trigger = ScheduleStore.triggerMillis(this);
        List<String> urls = ScheduleStore.urls(this);
        if (trigger > 0 && !urls.isEmpty()) {
            scheduleText.setText("Jadwal aktif: " + urls.size()
                    + " link, mulai "
                    + new SimpleDateFormat("d MMM yyyy HH:mm",
                            new Locale("id", "ID"))
                            .format(new Date(trigger))
                    + " (bisa bergeser beberapa menit hemat baterai).");
            scheduleText.setVisibility(View.VISIBLE);
            scheduleCancelButton.setVisibility(View.VISIBLE);
        } else {
            scheduleText.setVisibility(View.GONE);
            scheduleCancelButton.setVisibility(View.GONE);
        }
    }

    private String readClipboard() {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null && clipboard.hasPrimaryClip()) {
                ClipData clip = clipboard.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0) {
                    CharSequence text = clip.getItemAt(0).coerceToText(this);
                    if (text != null) return text.toString();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    static String extractUrl(String text) {
        if (text == null) return null;
        Matcher matcher = URL_PATTERN.matcher(text.trim());
        if (matcher.find()) {
            String url = matcher.group();
            while (url.length() > 0
                    && ").,;:!?".indexOf(url.charAt(url.length() - 1)) >= 0) {
                url = url.substring(0, url.length() - 1);
            }
            return url;
        }
        return null;
    }

    static List<String> extractUrls(String text) {
        return Models.extractUrls(text);
    }

    private static String joinLines(List<String> urls) {
        StringBuilder sb = new StringBuilder();
        for (String url : urls) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(url);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ aksi

    private void onPasteClicked() {
        String clipboard = readClipboard();
        List<String> urls = extractUrls(clipboard);
        if (!urls.isEmpty()) {
            String joined = joinLines(urls);
            urlInput.setText(joined);
            urlInput.setSelection(joined.length());
            if (urls.size() > 1) {
                toast(urls.size() + " link ditempel. Tekan Analisis "
                        + "buat unduh semuanya berurutan.");
            }
        } else if (clipboard != null && !clipboard.trim().isEmpty()) {
            urlInput.setText(clipboard.trim());
            toast("Clipboard ditempel, tapi sepertinya bukan link.");
        } else {
            toast("Clipboard kosong. Copy link dulu dari TikTok/X/dll.");
        }
    }

    private String currentUrlOrWarn() {
        String raw = urlInput.getText().toString().trim();
        String url = extractUrl(raw);
        if (url == null) {
            toast("Masukkan link yang valid dulu (diawali https://).");
            return null;
        }
        if (!url.equals(raw)) urlInput.setText(url);
        return url;
    }

    private void onAnalyzeClicked() {
        List<String> urls = extractUrls(urlInput.getText().toString());
        if (urls.isEmpty()) {
            toast("Masukkan link yang valid dulu (diawali https://).");
            return;
        }
        if (urls.size() > 1) {
            requestDownloadPermissions();
            manager.startQueue(urls);
        } else if (ProfileScraper.isProfileUrl(urls.get(0))) {
            onProfileClicked(urls.get(0));
        } else {
            manager.analyze(urls.get(0));
        }
    }

    /** Unduh dari profil (v1.7.0): daftar postingan -> centang -> antre. */
    private void onProfileClicked(String url) {
        manager.loadProfile(url, new DownloadManager.ProfileCallback() {
            @Override
            public void onProfile(ProfileScraper.Profile profile) {
                showProfileDialog(profile);
            }

            @Override
            public void onProfileError(String message) {
                // Pesan jujur sudah tampil di kartu pesan.
            }
        });
    }

    private void showProfileDialog(final ProfileScraper.Profile profile) {
        final boolean[] checked = new boolean[profile.items.size()];
        String[] labels = new String[profile.items.size()];
        for (int i = 0; i < profile.items.size(); i++) {
            String title = profile.items.get(i).title;
            if (title.length() > 90) title = title.substring(0, 90) + "\u2026";
            labels[i] = title;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(profile.platform + " @" + profile.username
                        + " (" + profile.items.size() + " postingan)")
                .setMultiChoiceItems(labels, checked,
                        new android.content.DialogInterface
                                .OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface dialog,
                                    int which, boolean isChecked) {
                                checked[which] = isChecked;
                            }
                        })
                .setPositiveButton("Unduh terpilih",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface dialog,
                                    int which) {
                                List<ProfileScraper.Item> picked =
                                        new ArrayList<>();
                                for (int i = 0; i < checked.length; i++) {
                                    if (checked[i]) {
                                        picked.add(profile.items.get(i));
                                    }
                                }
                                if (picked.isEmpty()) {
                                    toast("Centang dulu postingan yang "
                                            + "mau diunduh.");
                                    return;
                                }
                                downloadProfileItems(profile, picked);
                            }
                        })
                .setNeutralButton("Unduh semua",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface dialog,
                                    int which) {
                                downloadProfileItems(profile,
                                        profile.items);
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void downloadProfileItems(ProfileScraper.Profile profile,
                                      List<ProfileScraper.Item> items) {
        requestDownloadPermissions();
        boolean direct = !items.isEmpty() && items.get(0).direct;
        if (direct) {
            manager.startDirectBatch(profile.platform, profile.username,
                    items);
        } else {
            List<String> urls = new ArrayList<>();
            for (ProfileScraper.Item item : items) urls.add(item.url);
            manager.startQueue(urls);
        }
    }

    private Models.MediaOption selectedOption() {
        Models.ScrapeResult result = manager.result;
        if (result == null || result.options.isEmpty()) return null;
        int checkedId = optionGroup.getCheckedRadioButtonId();
        int index = checkedId >= 1000 ? checkedId - 1000 : 0;
        if (index < 0 || index >= result.options.size()) index = 0;
        return result.options.get(index);
    }

    private void stopCardPreview() {
        if (previewView != null) {
            try { previewView.stopPlayback(); } catch (Exception ignored) { }
            previewView.setVisibility(View.GONE);
        }
    }

    /** Berhenti bersih: preview kartu + dialog layar penuh. */
    private void stopPreview() {
        stopCardPreview();
        if (fullscreenDialog != null && fullscreenDialog.isShowing()) {
            fullscreenDialog.dismiss();
        }
    }

    private static boolean canPreviewVideo(Models.MediaOption option) {
        return option != null && option.kind == Models.Kind.VIDEO
                && !option.hls && !option.isComposite()
                && !option.extractAudio
                && (option.postBody == null || option.postBody.isEmpty());
    }

    /** Header sesi analisis dibawa ke preview (CDN TikTok butuh cookie). */
    private static java.util.Map<String, String> previewHeaders(
            Models.MediaOption option) {
        java.util.Map<String, String> headers = new HashMap<>();
        if (option.referer != null && !option.referer.isEmpty()) {
            headers.put("Referer", option.referer);
        }
        if (option.userAgent != null && !option.userAgent.isEmpty()) {
            headers.put("User-Agent", option.userAgent);
        }
        if (option.cookie != null && !option.cookie.isEmpty()) {
            headers.put("Cookie", option.cookie);
        }
        return headers;
    }

    private void warnPreviewUnavailable() {
        toast("Preview tidak tersedia untuk pilihan ini "
                + "(HLS/komposit/audio). Unduhannya tetap bisa.");
    }

    /** Preview opsi terpilih: video diputar di kartu, foto layar penuh. */
    private void onPreviewClicked() {
        Models.MediaOption option = selectedOption();
        if (option == null) { toast("Analisis link-nya dulu ya."); return; }
        if (option.kind == Models.Kind.IMAGE) {
            showPhotoPreview(option);
            return;
        }
        if (!canPreviewVideo(option)) {
            warnPreviewUnavailable();
            return;
        }
        try {
            stopPreview();
            previewView.setVisibility(View.VISIBLE);
            MediaController controller = new MediaController(this);
            controller.setAnchorView(previewView);
            previewView.setMediaController(controller);
            previewView.setOnPreparedListener(
                    new android.media.MediaPlayer.OnPreparedListener() {
                        @Override
                        public void onPrepared(android.media.MediaPlayer mp) {
                            // Tinggi kartu mengikuti rasio video:
                            // portrait jadi tinggi, landscape pendek.
                            // Dibatasi 200-520dp supaya tetap wajar.
                            int vw = mp.getVideoWidth();
                            int vh = mp.getVideoHeight();
                            int width = previewView.getWidth();
                            if (width <= 0 && infoCard != null) {
                                width = infoCard.getWidth() - dp(28);
                            }
                            if (vw > 0 && vh > 0 && width > 0) {
                                int height = Math.round(
                                        (float) width * vh / vw);
                                height = Math.max(dp(200),
                                        Math.min(dp(520), height));
                                ViewGroup.LayoutParams params =
                                        previewView.getLayoutParams();
                                params.height = height;
                                previewView.setLayoutParams(params);
                            }
                        }
                    });
            previewView.setOnErrorListener(
                    new android.media.MediaPlayer.OnErrorListener() {
                        @Override
                        public boolean onError(android.media.MediaPlayer mp,
                                               int what, int extra) {
                            stopPreview();
                            toast("Preview gagal diputar (server/codec). "
                                    + "Coba Download saja.");
                            return true;
                        }
                    });
            previewView.setVideoURI(Uri.parse(option.url),
                    previewHeaders(option));
            previewView.requestFocus();
            previewView.start();
            toast("Memutar preview\u2026");
        } catch (Exception e) {
            stopPreview();
            toast("Preview gagal: " + e.getMessage());
        }
    }

    /** Tombol Layar penuh: video/foto memenuhi layar. */
    private void onFullscreenClicked() {
        Models.MediaOption option = selectedOption();
        if (option == null) { toast("Analisis link-nya dulu ya."); return; }
        if (option.kind == Models.Kind.IMAGE) {
            showPhotoPreview(option);
            return;
        }
        if (!canPreviewVideo(option)) {
            warnPreviewUnavailable();
            return;
        }
        showFullscreenVideo(option);
    }

    private void showFullscreenVideo(final Models.MediaOption option) {
        stopPreview();
        final Dialog dialog = new Dialog(this,
                android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        final VideoView video = new VideoView(this);
        root.addView(video, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Kontrol bawah: Putar/Jeda + seek + waktu.
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(dp(12), dp(8), dp(12), dp(14));
        controls.setBackgroundColor(Color.parseColor("#B3000000"));
        final Button playButton = button("Jeda", false);
        controls.addView(playButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        final SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(1000);
        LinearLayout.LayoutParams seekParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        seekParams.leftMargin = dp(8);
        seekParams.rightMargin = dp(8);
        controls.addView(seekBar, seekParams);
        final TextView timeText = text("0:00 / 0:00", 13, Color.WHITE);
        controls.addView(timeText);
        FrameLayout.LayoutParams controlsParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        controlsParams.gravity = Gravity.BOTTOM;
        root.addView(controls, controlsParams);

        final Button closeButton = button("\u2715 Tutup", false);
        FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        closeParams.gravity = Gravity.TOP | Gravity.END;
        closeParams.topMargin = dp(16);
        closeParams.rightMargin = dp(16);
        root.addView(closeButton, closeParams);

        final boolean[] controlsVisible = {true};
        View.OnClickListener toggleControls = new View.OnClickListener() {
            @Override public void onClick(View v) {
                controlsVisible[0] = !controlsVisible[0];
                int visibility = controlsVisible[0]
                        ? View.VISIBLE : View.GONE;
                controls.setVisibility(visibility);
                closeButton.setVisibility(visibility);
            }
        };
        video.setOnClickListener(toggleControls);
        root.setOnClickListener(toggleControls);
        closeButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        playButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (video.isPlaying()) {
                    video.pause();
                    playButton.setText("Putar");
                } else {
                    video.start();
                    playButton.setText("Jeda");
                }
            }
        });
        seekBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar bar, int progress,
                                                  boolean fromUser) {
                        if (!fromUser) return;
                        int duration = video.getDuration();
                        if (duration > 0) {
                            video.seekTo(duration * progress / 1000);
                        }
                    }
                    @Override public void onStartTrackingTouch(SeekBar bar) { }
                    @Override public void onStopTrackingTouch(SeekBar bar) { }
                });

        final Runnable ticker = new Runnable() {
            @Override public void run() {
                if (!dialog.isShowing()) return;
                int duration = video.getDuration();
                int position = video.getCurrentPosition();
                if (duration > 0) {
                    seekBar.setProgress(position * 1000 / duration);
                }
                timeText.setText(formatDuration(position / 1000)
                        + " / " + formatDuration(
                                Math.max(0, duration) / 1000));
                playButton.setText(video.isPlaying() ? "Jeda" : "Putar");
                previewHandler.postDelayed(this, 500);
            }
        };

        video.setOnPreparedListener(
                new android.media.MediaPlayer.OnPreparedListener() {
                    @Override
                    public void onPrepared(android.media.MediaPlayer mp) {
                        int vw = mp.getVideoWidth();
                        int vh = mp.getVideoHeight();
                        if (vw > vh) {
                            setRequestedOrientation(
                                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                        } else if (vh > vw) {
                            setRequestedOrientation(
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                        }
                        video.start();
                        playButton.setText("Jeda");
                    }
                });
        video.setOnCompletionListener(
                new android.media.MediaPlayer.OnCompletionListener() {
                    @Override
                    public void onCompletion(android.media.MediaPlayer mp) {
                        playButton.setText("Putar");
                        seekBar.setProgress(1000);
                    }
                });
        video.setOnErrorListener(
                new android.media.MediaPlayer.OnErrorListener() {
                    @Override
                    public boolean onError(android.media.MediaPlayer mp,
                                           int what, int extra) {
                        toast("Preview layar penuh gagal diputar "
                                + "(server/codec). Coba Download saja.");
                        dialog.dismiss();
                        return true;
                    }
                });
        dialog.setOnDismissListener(
                new android.content.DialogInterface.OnDismissListener() {
                    @Override
                    public void onDismiss(
                            android.content.DialogInterface d) {
                        previewHandler.removeCallbacks(ticker);
                        try { video.stopPlayback(); }
                        catch (Exception ignored) { }
                        setRequestedOrientation(
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                        if (fullscreenDialog == dialog) {
                            fullscreenDialog = null;
                            fullscreenView = null;
                            fullscreenTicker = null;
                        }
                    }
                });

        fullscreenDialog = dialog;
        fullscreenView = video;
        fullscreenTicker = ticker;
        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
        try {
            video.setVideoURI(Uri.parse(option.url),
                    previewHeaders(option));
            video.requestFocus();
            video.start();
            previewHandler.post(ticker);
        } catch (Exception e) {
            toast("Preview layar penuh gagal: " + e.getMessage());
            dialog.dismiss();
        }
    }

    /** Foto layar penuh + cubit zoom / ketuk dua kali / geser. */
    private void showPhotoPreview(final Models.MediaOption option) {
        final String url = option.url;
        toast("Memuat foto\u2026");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    byte[] bytes = new Http().getBytes(url, option.referer);
                    final Bitmap bitmap = BitmapFactory.decodeByteArray(
                            bytes, 0, bytes.length);
                    if (bitmap == null) throw new Exception("foto tidak terbaca");
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            stopPreview();
                            final Dialog dialog = new Dialog(
                                    MainActivity.this,
                                    android.R.style
                                            .Theme_Black_NoTitleBar_Fullscreen);
                            FrameLayout root =
                                    new FrameLayout(MainActivity.this);
                            root.setBackgroundColor(Color.BLACK);
                            ZoomImageView image =
                                    new ZoomImageView(MainActivity.this);
                            image.setImageBitmap(bitmap);
                            root.addView(image,
                                    new FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT));
                            Button closeButton = button("\u2715 Tutup", false);
                            FrameLayout.LayoutParams closeParams =
                                    new FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.WRAP_CONTENT,
                                            ViewGroup.LayoutParams.WRAP_CONTENT);
                            closeParams.gravity = Gravity.TOP | Gravity.END;
                            closeParams.topMargin = dp(16);
                            closeParams.rightMargin = dp(16);
                            root.addView(closeButton, closeParams);
                            closeButton.setOnClickListener(
                                    new View.OnClickListener() {
                                        @Override
                                        public void onClick(View v) {
                                            dialog.dismiss();
                                        }
                                    });
                            TextView hint = text(
                                    "Cubit untuk zoom \u2022 ketuk dua kali "
                                            + "untuk perbesar \u2022 geser saat zoom",
                                    13, Color.WHITE);
                            hint.setPadding(dp(14), dp(8), dp(14), dp(14));
                            hint.setBackgroundColor(
                                    Color.parseColor("#B3000000"));
                            FrameLayout.LayoutParams hintParams =
                                    new FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.WRAP_CONTENT);
                            hintParams.gravity = Gravity.BOTTOM;
                            root.addView(hint, hintParams);
                            dialog.setOnDismissListener(
                                    new android.content.DialogInterface
                                            .OnDismissListener() {
                                        @Override
                                        public void onDismiss(
                                                android.content
                                                        .DialogInterface d) {
                                            if (fullscreenDialog == dialog) {
                                                fullscreenDialog = null;
                                            }
                                        }
                                    });
                            fullscreenDialog = dialog;
                            dialog.setContentView(root);
                            dialog.show();
                            Window window = dialog.getWindow();
                            if (window != null) {
                                window.setLayout(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT);
                                window.getDecorView().setSystemUiVisibility(
                                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            toast("Foto gagal dimuat: " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    /**
     * ImageView zoom manual tanpa library: cubit (pinch) 1-5x,
     * ketuk dua kali 1x/2,5x, geser saat sedang zoom.
     */
    static final class ZoomImageView extends ImageView {
        private final Matrix matrix = new Matrix();
        private float scale = 1f;
        private float translateX = 0f;
        private float translateY = 0f;
        private float lastX = 0f;
        private float lastY = 0f;
        private final ScaleGestureDetector scaleDetector;
        private final GestureDetector gestureDetector;

        ZoomImageView(Context context) {
            super(context);
            setScaleType(ScaleType.MATRIX);
            setBackgroundColor(Color.BLACK);
            scaleDetector = new ScaleGestureDetector(context,
                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        @Override
                        public boolean onScale(ScaleGestureDetector detector) {
                            zoomBy(detector.getScaleFactor(),
                                    detector.getFocusX(),
                                    detector.getFocusY());
                            return true;
                        }
                    });
            gestureDetector = new GestureDetector(context,
                    new GestureDetector.SimpleOnGestureListener() {
                        @Override
                        public boolean onDoubleTap(MotionEvent e) {
                            float target = scale > 1.05f ? 1f : 2.5f;
                            zoomBy(target / scale, e.getX(), e.getY());
                            return true;
                        }
                    });
        }

        private void zoomBy(float factor, float focusX, float focusY) {
            float newScale = Math.max(1f, Math.min(5f, scale * factor));
            float applied = newScale / scale;
            float centerX = getWidth() / 2f;
            float centerY = getHeight() / 2f;
            translateX = (focusX - centerX)
                    - (focusX - centerX - translateX) * applied;
            translateY = (focusY - centerY)
                    - (focusY - centerY - translateY) * applied;
            scale = newScale;
            if (scale <= 1.001f) {
                scale = 1f;
                translateX = 0f;
                translateY = 0f;
            }
            applyMatrix();
        }

        private void applyMatrix() {
            if (getDrawable() == null || getWidth() == 0
                    || getHeight() == 0) {
                return;
            }
            int imageWidth = getDrawable().getIntrinsicWidth();
            int imageHeight = getDrawable().getIntrinsicHeight();
            if (imageWidth <= 0 || imageHeight <= 0) return;
            float fit = Math.min((float) getWidth() / imageWidth,
                    (float) getHeight() / imageHeight);
            float displayWidth = imageWidth * fit * scale;
            float displayHeight = imageHeight * fit * scale;
            float maxX = Math.max(0f, (displayWidth - getWidth()) / 2f);
            float maxY = Math.max(0f, (displayHeight - getHeight()) / 2f);
            translateX = Math.max(-maxX, Math.min(maxX, translateX));
            translateY = Math.max(-maxY, Math.min(maxY, translateY));
            matrix.reset();
            matrix.setScale(fit * scale, fit * scale);
            matrix.postTranslate(
                    (getWidth() - displayWidth) / 2f + translateX,
                    (getHeight() - displayHeight) / 2f + translateY);
            setImageMatrix(matrix);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            applyMatrix();
        }

        @Override
        public void setImageBitmap(Bitmap bitmap) {
            super.setImageBitmap(bitmap);
            scale = 1f;
            translateX = 0f;
            translateY = 0f;
            applyMatrix();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            scaleDetector.onTouchEvent(event);
            gestureDetector.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = event.getX();
                    lastY = event.getY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!scaleDetector.isInProgress() && scale > 1f
                            && event.getPointerCount() == 1) {
                        translateX += event.getX() - lastX;
                        translateY += event.getY() - lastY;
                        applyMatrix();
                    }
                    lastX = event.getX();
                    lastY = event.getY();
                    break;
                default:
                    break;
            }
            return true;
        }
    }

    /** Bagikan file hasil unduhan terakhir (satu atau banyak). */
    private void onShareClicked() {
        List<MediaSaver.Result> saved;
        synchronized (manager.lastSaved) {
            saved = new ArrayList<>(manager.lastSaved);
        }
        if (saved.isEmpty()) {
            toast("Belum ada hasil unduhan buat dibagikan.");
            return;
        }
        try {
            Intent intent;
            if (saved.size() == 1) {
                intent = new Intent(Intent.ACTION_SEND);
                intent.setType(saved.get(0).mime);
                intent.putExtra(Intent.EXTRA_STREAM, saved.get(0).uri);
            } else {
                intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                intent.setType(saved.get(0).mime);
                ArrayList<Uri> uris = new ArrayList<>();
                for (MediaSaver.Result result : saved) uris.add(result.uri);
                intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Bagikan hasil unduhan"));
        } catch (Exception e) {
            toast("Tidak ada aplikasi untuk membagikan file ini.");
        }
    }

    private void onSaveFolderClicked() {
        String saved = MediaSaver.setSaveFolder(this,
                folderInput.getText().toString());
        if (saved.isEmpty()) {
            toast("Nama folder tidak valid. Pakai huruf/angka/spasi/-/_ saja.");
            return;
        }
        folderInput.setText(saved);
        updateFolderHint();
        toast("Folder simpan: " + saved);
    }

    private void updateFolderHint() {
        folderHint.setText("Hasil disimpan ke Movies/"
                + MediaSaver.saveFolder(this) + ", Music/"
                + MediaSaver.saveFolder(this) + ", Pictures/"
                + MediaSaver.saveFolder(this)
                + ". Kosongkan lalu simpan buat balik ke NataScrape.");
    }

    private void checkUpdate(final boolean manual) {
        if (manual) {
            toast("Mengecek update\u2026");
            if (checkUpdateButton != null) {
                checkUpdateButton.setEnabled(false);
                checkUpdateButton.setText("Mengecek\u2026");
            }
            if (updateText != null) {
                updateText.setText("Mengecek update ke GitHub\u2026");
                updateText.setVisibility(View.VISIBLE);
            }
        }
        UpdateChecker.check(this, manual, new UpdateChecker.Callback() {
            @Override
            public void onResult(boolean newer, String latestVersion,
                                 String downloadUrl, String message) {
                if (checkUpdateButton != null) {
                    checkUpdateButton.setEnabled(true);
                    checkUpdateButton.setText(
                            latestVersion.isEmpty() && manual
                                    ? "Coba lagi" : "Cek update");
                }
                if (newer) {
                    updateUrl = downloadUrl;
                    updateVersion = latestVersion;
                    updateText.setText(message
                            + " Pencet Unduh update, APK-nya diunduh "
                            + "di dalam aplikasi lalu installer Android "
                            + "dibuka. Play Protect mungkin minta scan "
                            + "manual, itu normal untuk APK di luar "
                            + "Play Store.");
                    updateText.setVisibility(View.VISIBLE);
                    updateDownloadButton.setText("Unduh update");
                    updateDownloadButton.setEnabled(
                            !UpdateInstaller.isRunning());
                    updateDownloadButton.setVisibility(View.VISIBLE);
                    if (updateBrowserButton != null) {
                        updateBrowserButton.setVisibility(View.GONE);
                    }
                    toast(message + " Lihat Pengaturan \u2192 Tentang.");
                } else if (manual) {
                    // Hasil akhir selalu kelihatan, bukan cuma toast
                    // yang hilang: terbaru maupun gagal + sebabnya.
                    updateUrl = "";
                    updateText.setText(message);
                    updateText.setVisibility(View.VISIBLE);
                    updateDownloadButton.setVisibility(View.GONE);
                    toast(message);
                }
                // Cek otomatis yang gagal / sudah terbaru: diam saja,
                // tapi timeout-nya pendek jadi tidak stuck di belakang.
            }
        });
    }

    /** Unduh APK update di dalam aplikasi, lalu buka installer. */
    private void onUpdateDownloadClicked() {
        if (pendingUpdateApk != null && pendingUpdateApk.isFile()
                && !UpdateInstaller.isRunning()) {
            // APK sudah terunduh (mis. izin baru diberikan):
            // langsung install, tidak unduh ulang.
            launchUpdateInstaller();
            return;
        }
        if (updateUrl.isEmpty()) {
            toast("Cek update dulu ya.");
            return;
        }
        if (UpdateInstaller.isRunning()) return;
        updateDownloadButton.setEnabled(false);
        updateDownloadButton.setText("Mengunduh update\u2026");
        if (updateProgress != null) {
            updateProgress.setProgress(0);
            updateProgress.setVisibility(View.VISIBLE);
        }
        if (updateCancelButton != null) {
            updateCancelButton.setVisibility(View.VISIBLE);
        }
        if (updateBrowserButton != null) {
            updateBrowserButton.setVisibility(View.GONE);
        }
        updateText.setText("Mengunduh NataScrape v" + updateVersion
                + " dari GitHub\u2026");
        updateText.setVisibility(View.VISIBLE);
        UpdateInstaller.download(this, updateUrl, updateVersion,
                new UpdateInstaller.Callback() {
                    @Override
                    public void onProgress(long downloaded, long total) {
                        if (updateProgress != null && total > 0) {
                            updateProgress.setProgress((int) Math.min(
                                    100, downloaded * 100 / total));
                        }
                        updateText.setText("Mengunduh update\u2026 "
                                + formatBytes(downloaded)
                                + (total > 0
                                        ? " / " + formatBytes(total)
                                        : ""));
                    }

                    @Override
                    public void onDownloaded(java.io.File apkFile) {
                        pendingUpdateApk = apkFile;
                        finishUpdateDownloadUi();
                        updateText.setText("Update v" + updateVersion
                                + " terunduh (" + formatBytes(
                                        apkFile.length())
                                + "). Membuka installer Android\u2026 "
                                + "Play Protect mungkin minta scan "
                                + "manual, itu normal.");
                        launchUpdateInstaller();
                    }

                    @Override
                    public void onError(String message,
                                        boolean cancelled) {
                        finishUpdateDownloadUi();
                        updateText.setText(message + (cancelled
                                ? ""
                                : " Pencet Unduh update untuk coba lagi,"
                                        + " atau unduh lewat browser."));
                        updateDownloadButton.setText("Unduh update");
                        if (!cancelled && updateBrowserButton != null) {
                            updateBrowserButton.setVisibility(View.VISIBLE);
                        }
                        toast(message);
                    }
                });
    }

    private void finishUpdateDownloadUi() {
        if (updateProgress != null) {
            updateProgress.setVisibility(View.GONE);
        }
        if (updateCancelButton != null) {
            updateCancelButton.setVisibility(View.GONE);
        }
        updateDownloadButton.setEnabled(true);
        updateDownloadButton.setText(pendingUpdateApk != null
                && pendingUpdateApk.isFile()
                ? "Install update" : "Unduh update");
    }

    private void launchUpdateInstaller() {
        if (pendingUpdateApk == null || !pendingUpdateApk.isFile()) {
            toast("File update belum terunduh.");
            return;
        }
        // v1.6.3: tanpa izin REQUEST_INSTALL_PACKAGES. Langsung
        // buka installer sistem lewat ACTION_VIEW; bila NataScrape
        // belum diizinkan "install aplikasi tidak dikenal", alur
        // sistem yang menuntun pengguna ke pengaturan. Bila intent
        // ditolak (ActivityNotFound/SecurityException), tampilkan
        // sebab jujur + arahan pengaturan + cadangan browser.
        try {
            startActivity(UpdateInstaller
                    .installIntent(pendingUpdateApk));
            updateText.setText("Installer Android dibuka untuk "
                    + "update v" + updateVersion + ". Kalau diminta "
                    + "izin \"install aplikasi tidak dikenal\" untuk "
                    + "NataScrape, aktifkan lalu kembali ke sini dan "
                    + "pencet Install update lagi. Play Protect "
                    + "mungkin minta scan manual, itu normal untuk "
                    + "APK di luar Play Store.");
            updateText.setVisibility(View.VISIBLE);
        } catch (android.content.ActivityNotFoundException
                | SecurityException e) {
            awaitingInstallPermission = true;
            updateText.setText("Installer Android menolak membuka "
                    + "update (" + e.getClass().getSimpleName()
                    + "). Aktifkan \"Izinkan dari sumber ini\" untuk "
                    + "NataScrape di pengaturan yang terbuka, lalu "
                    + "kembali ke sini: installer akan dicoba lagi "
                    + "otomatis. Atau unduh lewat browser.");
            updateText.setVisibility(View.VISIBLE);
            if (updateBrowserButton != null) {
                updateBrowserButton.setVisibility(View.VISIBLE);
            }
            toast("Izinkan install aplikasi untuk NataScrape dulu ya.");
            try {
                startActivity(UpdateInstaller
                        .unknownSourcesIntent(this));
            } catch (Exception settingsError) {
                awaitingInstallPermission = false;
                toast("Pengaturan izin install tidak bisa dibuka. "
                        + "Aktifkan manual di Pengaturan HP \u2192 "
                        + "Aplikasi \u2192 NataScrape \u2192 Install "
                        + "aplikasi tidak dikenal.");
            }
        } catch (Exception e) {
            updateText.setText("Installer Android tidak bisa dibuka ("
                    + e.getMessage() + "). Coba unduh lewat browser.");
            updateText.setVisibility(View.VISIBLE);
            if (updateBrowserButton != null) {
                updateBrowserButton.setVisibility(View.VISIBLE);
            }
        }
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) {
            return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        }
        return String.format(Locale.US, "%.2f MB",
                bytes / (1024.0 * 1024.0));
    }

    private void onDownloadClicked() {
        Models.ScrapeResult result = manager.result;
        if (result == null) {
            toast("Analisis link-nya dulu ya.");
            return;
        }
        int checkedId = optionGroup.getCheckedRadioButtonId();
        int index = checkedId >= 1000 ? checkedId - 1000 : 0;
        if (index < 0 || index >= result.options.size()) index = 0;
        requestDownloadPermissions();
        manager.startDownload(result, result.options.get(index));
    }

    private void onDownloadAllClicked() {
        Models.ScrapeResult result = manager.result;
        if (result == null || result.imageOptions().size() < 2) {
            toast("Tidak ada carousel foto untuk diunduh semua.");
            return;
        }
        requestDownloadPermissions();
        manager.startDownloadAll(result);
    }

    private void requestDownloadPermissions() {
        requestNotificationPermissionIfNeeded();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 11);
        }
    }

    private void onCopyLogClicked() {
        if (manager.lastLog == null || manager.lastLog.isEmpty()) {
            toast("Belum ada log. Analisis link dulu.");
            return;
        }
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(
                    ClipData.newPlainText("NataScrape log", manager.lastLog));
            toast("Log tersalin. Tempel ke chat buat lapor error.");
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, 12);
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------ refresh UI

    private void refresh() {
        boolean busy = manager.isBusy();
        analyzeButton.setEnabled(!busy);
        // Umpan balik jelas tombol Analisis: teks berubah + spinner
        // kecil selama analisis, nonaktif, kembali normal sesudahnya.
        analyzeButton.setText(manager.analyzing
                ? "Menganalisis\u2026" : "Analisis");
        analyzeSpinner.setVisibility(
                manager.analyzing ? View.VISIBLE : View.GONE);
        pasteButton.setEnabled(!busy);
        downloadButton.setEnabled(!busy && manager.result != null);
        downloadButton.setText(manager.downloading
                ? "Mengunduh\u2026" : "Download");
        int photoCount = manager.result == null
                ? 0 : manager.result.imageOptions().size();
        downloadAllButton.setVisibility(
                photoCount >= 2 ? View.VISIBLE : View.GONE);
        downloadAllButton.setEnabled(!busy && photoCount >= 2);
        if (photoCount >= 2) {
            downloadAllButton.setText(manager.downloading
                    ? "Mengunduh\u2026"
                    : "Unduh semua foto (" + photoCount + ")");
        }
        // Selama analisis/unduhan berjalan pilihan dikunci: mengganti
        // radio di tengah analisis ulang membuat tampilan berbayang
        // (hasil lama masih tampil, pilihan berubah, lalu hasil baru
        // mengganti semuanya) — terbukti di video laporan 18 Des 2026.
        for (int i = 0; i < optionGroup.getChildCount(); i++) {
            optionGroup.getChildAt(i).setEnabled(!busy);
        }
        cancelButton.setVisibility(manager.downloading ? View.VISIBLE : View.GONE);
        cancelButton.setText(manager.queueRunning
                ? "Batalkan antrean" : "Batalkan download");
        boolean hasSaved;
        synchronized (manager.lastSaved) {
            hasSaved = !manager.lastSaved.isEmpty();
        }
        shareButton.setVisibility(
                hasSaved && !busy ? View.VISIBLE : View.GONE);
        if (hasSaved) {
            int count;
            synchronized (manager.lastSaved) {
                count = manager.lastSaved.size();
            }
            shareButton.setText(count > 1
                    ? "Bagikan hasil (" + count + " file)"
                    : "Bagikan hasil");
        }
        boolean canCompress = false;
        synchronized (manager.lastSaved) {
            canCompress = manager.lastSaved.size() == 1
                    && manager.lastSaved.get(0).mime.startsWith("video/");
        }
        compress720Button.setVisibility(
                canCompress && !busy ? View.VISIBLE : View.GONE);
        compress480Button.setVisibility(
                canCompress && !busy ? View.VISIBLE : View.GONE);
        previewButton.setVisibility(
                manager.result != null && !busy ? View.VISIBLE : View.GONE);
        fullscreenButton.setVisibility(
                manager.result != null && !busy ? View.VISIBLE : View.GONE);
        copyLogButton.setVisibility(
                manager.lastLog != null && !manager.lastLog.isEmpty()
                        ? View.VISIBLE : View.GONE);

        if (manager.result != shownResult) {
            shownResult = manager.result;
            stopPreview();
            rebuildInfoCard();
        }
        infoCard.setVisibility(manager.result != null ? View.VISIBLE : View.GONE);

        progressSection.setVisibility(
                manager.downloading || manager.analyzing ? View.VISIBLE : View.GONE);
        if (manager.analyzing) {
            progressBar.setIndeterminate(true);
            progressText.setText("Menganalisis…");
        } else if (manager.downloading) {
            if (manager.progressPercent >= 0) {
                progressBar.setIndeterminate(false);
                progressBar.setProgress(manager.progressPercent);
                progressText.setText(manager.progressPercent + "%  "
                        + manager.progressDetail);
            } else {
                progressBar.setIndeterminate(true);
                progressText.setText(manager.progressDetail);
            }
        }

        if (!manager.statusText.equals(statusText.getText().toString())) {
            statusText.setText(manager.statusText);
        }
        statusText.setVisibility(manager.statusText.isEmpty() ? View.GONE : View.VISIBLE);
        if (!manager.messageText.equals(messageText.getText().toString())) {
            messageText.setText(manager.messageText);
        }
        messageText.setTextColor(manager.messageIsError ? COLOR_ERROR : COLOR_MUTED);
        messageText.setVisibility(
                manager.messageText.isEmpty() ? View.GONE : View.VISIBLE);

        if (shownHistoryVersion != manager.historyVersion) {
            shownHistoryVersion = manager.historyVersion;
            rebuildHistory();
        }
        updateAudioBatchButton();
        if (shownLinkHistoryVersion != manager.linkHistoryVersion) {
            shownLinkHistoryVersion = manager.linkHistoryVersion;
            rebuildLinkHistory();
        }
    }

    private void rebuildInfoCard() {
        Models.ScrapeResult result = manager.result;
        rebuildingOptions = true;
        try {
            // clearCheck + removeAllViews: tanpa clearCheck, RadioGroup
            // masih mengingat id terpilih dari hasil sebelumnya dan
            // radio baru bisa tampil dobel/berbayang.
            optionGroup.clearCheck();
            optionGroup.removeAllViews();
            if (result == null) return;
            infoTitle.setText(result.title.isEmpty() ? "(tanpa judul)" : result.title);
            StringBuilder meta = new StringBuilder(result.platform);
            if (!result.author.isEmpty()) meta.append(" \u2022 ").append(result.author);
            if (result.durationSec > 0) {
                meta.append(" \u2022 ").append(formatDuration(result.durationSec));
            }
            if (!result.note.isEmpty()) meta.append("\n").append(result.note);
            infoMeta.setText(meta.toString());
            for (int i = 0; i < result.options.size(); i++) {
                RadioButton radio = new RadioButton(this);
                radio.setId(1000 + i);
                radio.setText(result.options.get(i).label);
                radio.setTextColor(COLOR_TEXT);
                radio.setTextSize(15);
                radio.setPadding(dp(4), dp(8), dp(4), dp(8));
                radio.setBackgroundColor(Color.TRANSPARENT);
                optionGroup.addView(radio);
            }
            if (!result.options.isEmpty()) optionGroup.check(1000);
        } finally {
            rebuildingOptions = false;
        }
        showOptionThumbnail(result, 0);
        infoCard.requestLayout();
        infoCard.invalidate();
    }

    /**
     * Thumbnail mengikuti opsi terpilih (carousel: tiap foto punya
     * thumbnail sendiri dari respons FastDL/InDown/Cobalt). Dimuat di
     * thread latar + cache; hasil basi (pilihan sudah pindah) dibuang.
     */
    private void showOptionThumbnail(final Models.ScrapeResult result,
                                     int index) {
        if (result == null || index < 0 || index >= result.options.size()) {
            if (manager.thumbnailBitmap != null) {
                thumbnailView.setImageBitmap(manager.thumbnailBitmap);
                thumbnailView.setVisibility(View.VISIBLE);
            } else {
                thumbnailView.setVisibility(View.GONE);
            }
            return;
        }
        final String thumbUrl = result.options.get(index).thumbnailUrl;
        if (thumbUrl == null || thumbUrl.isEmpty()) {
            if (manager.thumbnailBitmap != null) {
                thumbnailView.setImageBitmap(manager.thumbnailBitmap);
                thumbnailView.setVisibility(View.VISIBLE);
            } else {
                thumbnailView.setVisibility(View.GONE);
            }
            return;
        }
        Bitmap cached = thumbCache.get(thumbUrl);
        if (cached != null) {
            thumbnailView.setImageBitmap(cached);
            thumbnailView.setVisibility(View.VISIBLE);
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] bytes = new Http().getBytes(thumbUrl, null);
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = 2;
                    final Bitmap bitmap = BitmapFactory.decodeByteArray(
                            bytes, 0, bytes.length, options);
                    if (bitmap == null) return;
                    thumbnailView.post(new Runnable() {
                        @Override
                        public void run() {
                            thumbCache.put(thumbUrl, bitmap);
                            // Hanya tampilkan kalau pilihan belum pindah.
                            int checkedId = optionGroup.getCheckedRadioButtonId();
                            int current = checkedId >= 1000
                                    ? checkedId - 1000 : 0;
                            Models.ScrapeResult now = manager.result;
                            if (now == result && current >= 0
                                    && current < now.options.size()
                                    && thumbUrl.equals(
                                            now.options.get(current).thumbnailUrl)) {
                                thumbnailView.setImageBitmap(bitmap);
                                thumbnailView.setVisibility(View.VISIBLE);
                            }
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        }).start();
    }

    private static String formatDuration(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    /**
     * Riwayat Link: link yang pernah dianalisis. Ketuk = isi ulang
     * kolom link + langsung analisis; tombol \u2715 = hapus per item.
     */
    private void rebuildLinkHistory() {
        linkHistoryContainer.removeAllViews();
        List<LinkHistoryStore.Entry> entries = manager.linkHistory();
        if (entries.isEmpty()) {
            linkHistoryContainer.addView(
                    text("Belum ada riwayat link.", 14, COLOR_MUTED));
            return;
        }
        SimpleDateFormat format =
                new SimpleDateFormat("d MMM yyyy HH:mm", new Locale("id", "ID"));
        for (final LinkHistoryStore.Entry entry : entries) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(6), dp(10));
            row.setBackground(rippleBackground(cardBackground()));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(8);
            row.setLayoutParams(rowParams);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            String heading = entry.title.isEmpty() ? entry.url : entry.title;
            TextView title = text(heading, 15, COLOR_TEXT);
            title.setMaxLines(2);
            texts.addView(title);
            StringBuilder detail = new StringBuilder();
            if (!entry.platform.isEmpty()) detail.append(entry.platform);
            if (!entry.username.isEmpty()) {
                if (detail.length() > 0) detail.append(" \u2022 ");
                detail.append("@").append(entry.username);
            }
            if (entry.timeMillis > 0) {
                if (detail.length() > 0) detail.append(" \u2022 ");
                detail.append(format.format(new Date(entry.timeMillis)));
            }
            if (!entry.title.isEmpty()) {
                if (detail.length() > 0) detail.append("\n");
                detail.append(entry.url);
            }
            TextView detailView = text(detail.toString(), 13, COLOR_MUTED);
            detailView.setMaxLines(2);
            texts.addView(detailView);
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button deleteButton = button("\u2715", false);
            deleteButton.setContentDescription("Hapus link ini dari riwayat");
            deleteButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    manager.removeLinkHistory(entry.url);
                    toast("Link dihapus dari riwayat.");
                }
            });
            row.addView(deleteButton);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (manager.isBusy()) {
                        toast("Tunggu proses yang berjalan selesai dulu.");
                        return;
                    }
                    showTab(0);
                    urlInput.setText(entry.url);
                    urlInput.setSelection(entry.url.length());
                    manager.analyze(entry.url);
                }
            });
            linkHistoryContainer.addView(row);
        }
    }

    private void rebuildHistory() {
        historyContainer.removeAllViews();
        List<HistoryStore.Entry> entries = manager.history();
        if (entries.isEmpty()) {
            TextView empty = text("Belum ada riwayat download.", 14, COLOR_MUTED);
            historyContainer.addView(empty);
            return;
        }
        SimpleDateFormat format =
                new SimpleDateFormat("d MMM yyyy HH:mm", new Locale("id", "ID"));
        for (final HistoryStore.Entry entry : entries) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(cardBackground());
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(8);
            row.setLayoutParams(rowParams);

            if (entry.mime != null && entry.mime.startsWith("video/")
                    && entry.uri != null && !entry.uri.isEmpty()) {
                CheckBox check = new CheckBox(this);
                check.setChecked(selectedHistoryUris.contains(entry.uri));
                check.setContentDescription(
                        "Pilih untuk ekstrak audio: " + entry.title);
                check.setOnCheckedChangeListener(
                        new CompoundButton.OnCheckedChangeListener() {
                            @Override
                            public void onCheckedChanged(
                                    CompoundButton buttonView,
                                    boolean isChecked) {
                                if (isChecked) {
                                    selectedHistoryUris.add(entry.uri);
                                } else {
                                    selectedHistoryUris.remove(entry.uri);
                                }
                                updateAudioBatchButton();
                            }
                        });
                row.addView(check);
            }
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView title = text(entry.title, 15, COLOR_TEXT);
            title.setMaxLines(2);
            texts.addView(title);
            String detail = entry.platform
                    + (entry.format.isEmpty() ? "" : " • " + entry.format)
                    + " • " + format.format(new Date(entry.timeMillis))
                    + "\n" + entry.location;
            texts.addView(text(detail, 13, COLOR_MUTED));
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openHistoryEntry(entry);
                }
            });
            historyContainer.addView(row);
        }
    }

    private void updateAudioBatchButton() {
        if (audioBatchButton == null) return;
        int count = selectedHistoryUris.size();
        audioBatchButton.setText("Ekstrak audio terpilih (" + count + ")");
        audioBatchButton.setEnabled(count > 0 && !manager.isBusy());
    }

    private void openHistoryEntry(HistoryStore.Entry entry) {
        if (entry.uri == null || entry.uri.isEmpty()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(Uri.parse(entry.uri),
                    entry.mime.isEmpty() ? "*/*" : entry.mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception e) {
            toast("Tidak ada aplikasi untuk membuka file ini.");
        }
    }

    // ------------------------------------------------------------ bangun UI
    // v1.6.0: UI overhaul gaya Mori + YTDLnis — navigasi bawah
    // (Beranda/Riwayat/Pengaturan), grid kartu platform di Beranda,
    // Pengaturan berkategori. Tetap Java native tanpa library;
    // ikon platform simbol generik (inisial), bukan logo resmi.

    private View[] tabPages;
    private Button[] navButtons;
    private int currentTab = 0;

    private void showTab(int tab) {
        currentTab = tab;
        if (tabPages == null) return;
        for (int i = 0; i < tabPages.length; i++) {
            tabPages[i].setVisibility(i == tab ? View.VISIBLE : View.GONE);
            navButtons[i].setTextColor(i == tab ? COLOR_ACCENT : COLOR_MUTED);
            android.graphics.drawable.Drawable[] navDrawables =
                    navButtons[i].getCompoundDrawables();
            if (navDrawables[1] != null) {
                navDrawables[1].setTint(
                        i == tab ? COLOR_ACCENT : COLOR_MUTED);
            }
            navButtons[i].setTypeface(i == tab
                    ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        if (tab != 0) stopPreview();
    }

    private ScrollView page(LinearLayout root) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);
        root.setBackgroundColor(COLOR_BG);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(28));
        scroll.addView(root);
        return scroll;
    }

    /** Ikon vektor outline (drawable), ditint sesuai warna teks. */
    private android.graphics.drawable.Drawable vectorIcon(int resId,
                                                           int tint) {
        android.graphics.drawable.Drawable icon =
                getDrawable(resId).mutate();
        int size = dp(20);
        icon.setBounds(0, 0, size, size);
        icon.setTint(tint);
        return icon;
    }

    private void setButtonIcon(Button button, int resId, int tint,
                               boolean onTop) {
        android.graphics.drawable.Drawable icon = vectorIcon(resId, tint);
        if (onTop) {
            button.setCompoundDrawables(null, icon, null, null);
        } else {
            button.setCompoundDrawables(icon, null, null, null);
        }
        button.setCompoundDrawablePadding(dp(8));
    }

    private Button iconButton(int resId, String description) {
        Button button = button("", false);
        button.setContentDescription(description);
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        setButtonIcon(button, resId, COLOR_TEXT, false);
        button.setCompoundDrawablePadding(0);
        return button;
    }

    private TextView sectionLabel(String value) {
        TextView label = text(value, 14, COLOR_MUTED);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setPadding(0, dp(22), 0, dp(10));
        return label;
    }

    /** Kartu kategori Pengaturan ala Mori: ikon + judul + deskripsi. */
    private LinearLayout settingsCard(LinearLayout parent, int iconRes,
                                      String title, String description) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(cardBackground());
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(12);
        parent.addView(card, params);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(vectorIcon(iconRes, COLOR_ACCENT));
        icon.setBackground(roundedBg(COLOR_ACCENT_DARK, false));
        icon.setPadding(dp(10), dp(10), dp(10), dp(10));
        header.addView(icon, new LinearLayout.LayoutParams(
                dp(42), dp(42)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        TextView titleView = text(title, 17, COLOR_TEXT);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(titleView);
        texts.addView(text(description, 13, COLOR_MUTED));
        header.addView(texts);
        card.addView(header);
        return card;
    }

    private View buildUi() {
        LinearLayout homeRoot = new LinearLayout(this);
        LinearLayout historyRoot = new LinearLayout(this);
        LinearLayout settingsRoot = new LinearLayout(this);
        buildHome(homeRoot);
        buildHistory(historyRoot);
        buildSettings(settingsRoot);

        android.widget.FrameLayout content = new android.widget.FrameLayout(this);
        content.setBackgroundColor(COLOR_BG);
        tabPages = new View[]{page(homeRoot), page(historyRoot),
                page(settingsRoot)};
        for (View tabPage : tabPages) {
            content.addView(tabPage, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(COLOR_BG);
        shell.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(COLOR_NAV);
        nav.setPadding(dp(8), dp(6), dp(8), dp(6));
        String[] navLabels = {"Beranda", "Riwayat", "Pengaturan"};
        int[] navIcons = {R.drawable.ic_home, R.drawable.ic_history,
                R.drawable.ic_settings};
        navButtons = new Button[navLabels.length];
        for (int i = 0; i < navLabels.length; i++) {
            final int tab = i;
            Button navButton = new Button(this);
            navButton.setText(navLabels[i]);
            setButtonIcon(navButton, navIcons[i], COLOR_MUTED, true);
            navButton.setCompoundDrawablePadding(dp(3));
            navButton.setTextSize(12);
            navButton.setAllCaps(false);
            navButton.setBackgroundColor(Color.TRANSPARENT);
            navButton.setPadding(0, dp(4), 0, dp(4));
            navButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showTab(tab); }
            });
            navButtons[i] = navButton;
            nav.addView(navButton, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        shell.addView(nav, matchWrap());
        showTab(0);
        return shell;
    }

    private void buildHome(LinearLayout root) {
        // Header ala Mori: roda gigi kiri, riwayat kanan.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button settingsButton = iconButton(R.drawable.ic_settings, "Pengaturan");
        settingsButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(2); }
        });
        header.addView(settingsButton);
        TextView spacer = text("", 14, COLOR_MUTED);
        header.addView(spacer, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button historyButton = iconButton(R.drawable.ic_history, "Riwayat");
        historyButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(1); }
        });
        header.addView(historyButton);
        root.addView(header, matchWrap());

        TextView title = text("NataScrape", 34, COLOR_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(14), 0, 0);
        root.addView(title);
        TextView subtitle = text(
                "Simpan apa saja, dari mana saja.\n"
                        + "21 platform, scraping langsung dari HP. "
                        + "Video YouTube pakai NataDL ya.",
                14, COLOR_MUTED);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        root.addView(subtitle);

        TextView linkLabel = text("Tautan media", 13, COLOR_MUTED);
        linkLabel.setPadding(dp(4), 0, 0, dp(6));
        root.addView(linkLabel);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setBackground(cardBackground());
        inputRow.setPadding(dp(6), dp(4), dp(6), dp(4));
        urlInput = new EditText(this);
        urlInput.setHint("Tempel link di sini\u2026 (bisa banyak, satu per baris)");
        urlInput.setHintTextColor(COLOR_MUTED);
        urlInput.setTextColor(COLOR_TEXT);
        urlInput.setTextSize(15);
        urlInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        urlInput.setSingleLine(false);
        urlInput.setMinLines(1);
        urlInput.setMaxLines(5);
        urlInput.setPadding(dp(10), dp(10), dp(6), dp(10));
        urlInput.setBackgroundColor(Color.TRANSPARENT);
        inputRow.addView(urlInput, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clearButton = button("\u2715", false);
        clearButton.setContentDescription("Hapus link");
        clearButton.setPadding(dp(12), dp(4), dp(12), dp(4));
        clearButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                urlInput.setText("");
                urlInput.requestFocus();
            }
        });
        inputRow.addView(clearButton);
        root.addView(inputRow, matchWrap());

        LinearLayout buttonRow = new LinearLayout(this);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = matchWrap();
        rowParams.topMargin = dp(12);
        pasteButton = button("Tempel", false);
        setButtonIcon(pasteButton, R.drawable.ic_paste, COLOR_TEXT, false);
        pasteButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onPasteClicked();
            }
        });
        analyzeButton = button("Analisis", true);
        setButtonIcon(analyzeButton, R.drawable.ic_download, Color.WHITE, false);
        analyzeButton.setTextSize(17);
        analyzeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onAnalyzeClicked();
            }
        });
        LinearLayout.LayoutParams pasteParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pasteParams.rightMargin = dp(8);
        buttonRow.addView(pasteButton, pasteParams);
        buttonRow.addView(analyzeButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        analyzeSpinner = new ProgressBar(this);
        analyzeSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
                dp(28), dp(28));
        spinnerParams.leftMargin = dp(8);
        spinnerParams.gravity = Gravity.CENTER_VERTICAL;
        buttonRow.addView(analyzeSpinner, spinnerParams);
        root.addView(buttonRow, rowParams);

        // Banner clipboard (v1.7.0): tawaran analisis, bukan auto.
        clipboardBanner = new LinearLayout(this);
        clipboardBanner.setOrientation(LinearLayout.HORIZONTAL);
        clipboardBanner.setGravity(Gravity.CENTER_VERTICAL);
        clipboardBanner.setPadding(dp(12), dp(8), dp(6), dp(8));
        clipboardBanner.setBackground(cardBackground());
        clipboardBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams bannerParams = matchWrap();
        bannerParams.topMargin = dp(12);
        clipboardBannerText = text("", 14, COLOR_TEXT);
        clipboardBanner.addView(clipboardBannerText,
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button bannerAnalyze = button("Analisis", true);
        bannerAnalyze.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onClipboardBannerClicked();
            }
        });
        clipboardBanner.addView(bannerAnalyze);
        Button bannerDismiss = button("\u2715", false);
        bannerDismiss.setContentDescription("Tutup tawaran clipboard");
        bannerDismiss.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                clipboardBanner.setVisibility(View.GONE);
            }
        });
        clipboardBanner.addView(bannerDismiss);
        root.addView(clipboardBanner, bannerParams);

        // Jadwal unduh malam (v1.7.0).
        LinearLayout scheduleRow = new LinearLayout(this);
        scheduleRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams scheduleRowParams = matchWrap();
        scheduleRowParams.topMargin = dp(10);
        Button scheduleButton = button("Jadwalkan unduh", false);
        scheduleButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onScheduleClicked(); }
        });
        LinearLayout.LayoutParams scheduleButtonParams =
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        scheduleButtonParams.rightMargin = dp(8);
        scheduleRow.addView(scheduleButton, scheduleButtonParams);
        scheduleCancelButton = button("Batalkan jadwal", false);
        scheduleCancelButton.setVisibility(View.GONE);
        scheduleCancelButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ScheduleStore.cancel(MainActivity.this);
                refreshScheduleUi();
                toast("Jadwal unduh dibatalkan.");
            }
        });
        scheduleRow.addView(scheduleCancelButton,
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(scheduleRow, scheduleRowParams);
        scheduleText = text("", 13, COLOR_MUTED);
        scheduleText.setPadding(0, dp(6), 0, 0);
        scheduleText.setVisibility(View.GONE);
        root.addView(scheduleText);

        statusText = text("", 14, COLOR_MUTED);
        statusText.setPadding(0, dp(14), 0, 0);
        root.addView(statusText);
        messageText = text("", 14, COLOR_ERROR);
        messageText.setPadding(0, dp(8), 0, 0);
        root.addView(messageText);

        progressSection = new LinearLayout(this);
        progressSection.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams progressParams = matchWrap();
        progressParams.topMargin = dp(16);
        progressBar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressSection.addView(progressBar, matchWrap());
        progressText = text("", 14, COLOR_MUTED);
        progressText.setPadding(0, dp(6), 0, 0);
        progressSection.addView(progressText);
        root.addView(progressSection, progressParams);

        infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        infoCard.setBackground(cardBackground());
        LinearLayout.LayoutParams cardParams = matchWrap();
        cardParams.topMargin = dp(16);
        thumbnailView = new ImageView(this);
        thumbnailView.setAdjustViewBounds(true);
        thumbnailView.setMaxHeight(dp(220));
        thumbnailView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnailView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onPreviewClicked(); }
        });
        infoCard.addView(thumbnailView, matchWrap());
        infoTitle = text("", 17, COLOR_TEXT);
        infoTitle.setTypeface(Typeface.DEFAULT_BOLD);
        infoTitle.setPadding(0, dp(10), 0, 0);
        infoCard.addView(infoTitle);
        infoMeta = text("", 14, COLOR_MUTED);
        infoMeta.setPadding(0, dp(4), 0, dp(6));
        infoCard.addView(infoMeta);
        optionGroup = new RadioGroup(this);
        optionGroup.setOrientation(RadioGroup.VERTICAL);
        optionGroup.setOnCheckedChangeListener(
                new RadioGroup.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(RadioGroup group, int checkedId) {
                        if (rebuildingOptions) return;
                        stopPreview();
                        int index = checkedId >= 1000 ? checkedId - 1000 : 0;
                        showOptionThumbnail(manager.result, index);
                    }
                });
        infoCard.addView(optionGroup);
        previewView = new VideoView(this);
        previewView.setVisibility(View.GONE);
        previewView.setBackgroundColor(Color.BLACK);
        // Tinggi awal sebelum rasio video diketahui; onPrepared
        // menyesuaikannya mengikuti rasio (maks 520dp).
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360));
        previewParams.topMargin = dp(10);
        infoCard.addView(previewView, previewParams);
        LinearLayout previewRow = new LinearLayout(this);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewButton = button("Preview pilihan ini", false);
        previewButton.setVisibility(View.GONE);
        previewButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onPreviewClicked(); }
        });
        LinearLayout.LayoutParams previewButtonParams =
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        previewButtonParams.rightMargin = dp(8);
        previewRow.addView(previewButton, previewButtonParams);
        fullscreenButton = button("Layar penuh", false);
        fullscreenButton.setVisibility(View.GONE);
        fullscreenButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onFullscreenClicked(); }
        });
        previewRow.addView(fullscreenButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams previewRowParams = matchWrap();
        previewRowParams.topMargin = dp(10);
        infoCard.addView(previewRow, previewRowParams);
        root.addView(infoCard, cardParams);

        downloadButton = button("Download", true);
        downloadButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onDownloadClicked();
            }
        });
        LinearLayout.LayoutParams downloadParams = matchWrap();
        downloadParams.topMargin = dp(16);
        root.addView(downloadButton, downloadParams);

        downloadAllButton = button("Unduh semua foto", false);
        downloadAllButton.setVisibility(View.GONE);
        downloadAllButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onDownloadAllClicked();
            }
        });
        LinearLayout.LayoutParams downloadAllParams = matchWrap();
        downloadAllParams.topMargin = dp(8);
        root.addView(downloadAllButton, downloadAllParams);

        cancelButton = button("Batalkan download", false);
        cancelButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                manager.cancel();
            }
        });
        LinearLayout.LayoutParams cancelParams = matchWrap();
        cancelParams.topMargin = dp(8);
        root.addView(cancelButton, cancelParams);

        shareButton = button("Bagikan hasil", false);
        shareButton.setVisibility(View.GONE);
        shareButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onShareClicked();
            }
        });
        LinearLayout.LayoutParams shareParams = matchWrap();
        shareParams.topMargin = dp(8);
        root.addView(shareButton, shareParams);

        compress720Button = button("Kompres hasil ke 720p (file terpisah)", false);
        compress720Button.setVisibility(View.GONE);
        compress720Button.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                requestDownloadPermissions();
                manager.startCompress(720);
            }
        });
        LinearLayout.LayoutParams compress720Params = matchWrap();
        compress720Params.topMargin = dp(8);
        root.addView(compress720Button, compress720Params);

        compress480Button = button("Kompres hasil ke 480p (file terpisah)", false);
        compress480Button.setVisibility(View.GONE);
        compress480Button.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                requestDownloadPermissions();
                manager.startCompress(480);
            }
        });
        LinearLayout.LayoutParams compress480Params = matchWrap();
        compress480Params.topMargin = dp(8);
        root.addView(compress480Button, compress480Params);

        copyLogButton = button("Salin log", false);
        copyLogButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onCopyLogClicked();
            }
        });
        LinearLayout.LayoutParams logParams = matchWrap();
        logParams.topMargin = dp(12);
        root.addView(copyLogButton, logParams);

        root.addView(sectionLabel("Platform Didukung"));
        buildPlatformGrid(root);

        TextView footer = text(
                "Tanpa iklan, tanpa login, tanpa tracking. "
                        + "Scraper bisa patah kalau platform mengubah halamannya; "
                        + "kalau error, salin log dan laporkan.",
                12, COLOR_MUTED);
        footer.setPadding(0, dp(18), 0, 0);
        root.addView(footer);
    }

    /** Grid kartu platform 2 kolom ala Mori, ikon inisial generik. */
    private void buildPlatformGrid(LinearLayout root) {
        String[][] platforms = {
                {"TT", "TikTok"}, {"IG", "Instagram"},
                {"Th", "Threads"}, {"Sp", "Spotify"},
                {"X", "X / Twitter"}, {"FB", "Facebook"},
                {"Pin", "Pinterest"}, {"Rd", "Reddit"},
                {"SC", "SoundCloud"}, {"BC", "Bandcamp"},
                {"Bi", "Bilibili"}, {"Dy", "Douyin"},
                {"RN", "RedNote"}, {"Px", "Pixiv"},
                {"TB", "TeraBox"}, {"MF", "MediaFire"},
                {"Sf", "Sfile"}, {"Pd", "Pixeldrain"},
                {"Cb", "Catbox"}, {"GD", "Google Drive"},
                {"YT", "YouTube audio"},
        };
        for (int i = 0; i < platforms.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowParams = matchWrap();
            rowParams.bottomMargin = dp(8);
            for (int j = i; j < Math.min(i + 2, platforms.length); j++) {
                final String name = platforms[j][1];
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(12), dp(12), dp(12), dp(12));
                card.setBackground(rippleBackground(cardBackground()));
                TextView icon = text(platforms[j][0], 14, COLOR_ACCENT);
                icon.setTypeface(Typeface.DEFAULT_BOLD);
                icon.setGravity(Gravity.CENTER);
                icon.setBackground(roundedBg(COLOR_ACCENT_DARK, false));
                icon.setPadding(dp(8), dp(6), dp(8), dp(6));
                icon.setMinWidth(dp(40));
                card.addView(icon);
                TextView label = text(name, 15, COLOR_TEXT);
                label.setTypeface(Typeface.DEFAULT_BOLD);
                label.setPadding(dp(10), 0, 0, 0);
                card.addView(label);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        toast(name + " didukung \u2014 tempel link-nya "
                                + "di atas, lalu tekan Analisis.");
                        urlInput.requestFocus();
                    }
                });
                LinearLayout.LayoutParams cardParams =
                        new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j == i && i + 1 < platforms.length) {
                    cardParams.rightMargin = dp(8);
                }
                row.addView(card, cardParams);
            }
            if (platforms.length % 2 == 1 && i == platforms.length - 1) {
                row.addView(new TextView(this), new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            root.addView(row, rowParams);
        }
    }

    private void buildHistory(LinearLayout root) {
        TextView title = text("Riwayat", 28, COLOR_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        TextView subtitle = text("Link yang pernah dianalisis dan "
                + "file yang pernah diunduh.", 14, COLOR_MUTED);
        subtitle.setPadding(0, dp(4), 0, dp(6));
        root.addView(subtitle);

        LinearLayout linkHistoryHeader = new LinearLayout(this);
        linkHistoryHeader.setOrientation(LinearLayout.HORIZONTAL);
        linkHistoryHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams linkHeaderParams = matchWrap();
        linkHeaderParams.topMargin = dp(16);
        TextView linkHistoryTitle = text("Riwayat Link", 19, COLOR_TEXT);
        linkHistoryTitle.setTypeface(Typeface.DEFAULT_BOLD);
        linkHistoryHeader.addView(linkHistoryTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clearLinkButton = button("Hapus semua", false);
        clearLinkButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                manager.clearLinkHistory();
                toast("Riwayat link dibersihkan.");
            }
        });
        linkHistoryHeader.addView(clearLinkButton);
        root.addView(linkHistoryHeader, linkHeaderParams);
        TextView linkHistoryHint = text(
                "Ketuk link untuk menganalisis ulang.", 13, COLOR_MUTED);
        linkHistoryHint.setPadding(0, dp(4), 0, 0);
        root.addView(linkHistoryHint);

        linkHistoryContainer = new LinearLayout(this);
        linkHistoryContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams linkHistoryParams = matchWrap();
        linkHistoryParams.topMargin = dp(10);
        root.addView(linkHistoryContainer, linkHistoryParams);

        LinearLayout historyHeader = new LinearLayout(this);
        historyHeader.setOrientation(LinearLayout.HORIZONTAL);
        historyHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerParams = matchWrap();
        headerParams.topMargin = dp(28);
        TextView historyTitle = text("Riwayat Download", 19, COLOR_TEXT);
        historyTitle.setTypeface(Typeface.DEFAULT_BOLD);
        historyHeader.addView(historyTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clearButton = button("Hapus riwayat", false);
        clearButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                manager.clearHistory();
                toast("Riwayat dihapus (file tidak ikut terhapus).");
            }
        });
        historyHeader.addView(clearButton);
        root.addView(historyHeader, headerParams);

        audioBatchButton = button("Ekstrak audio terpilih (0)", false);
        audioBatchButton.setEnabled(false);
        LinearLayout.LayoutParams audioBatchParams = matchWrap();
        audioBatchParams.topMargin = dp(10);
        audioBatchButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                List<HistoryStore.Entry> picked = new ArrayList<>();
                for (HistoryStore.Entry e : manager.history()) {
                    if (selectedHistoryUris.contains(e.uri)) picked.add(e);
                }
                if (picked.isEmpty()) {
                    toast("Centang dulu video di riwayat download.");
                    return;
                }
                requestDownloadPermissions();
                manager.startAudioBatch(picked);
                selectedHistoryUris.clear();
                shownHistoryVersion = -1;
                refresh();
            }
        });
        root.addView(audioBatchButton, audioBatchParams);
        TextView audioBatchHint = text(
                "Centang video hasil unduhan, lalu ekstrak audionya "
                        + "jadi M4A sekaligus (antrean).", 13, COLOR_MUTED);
        audioBatchHint.setPadding(0, dp(6), 0, 0);
        root.addView(audioBatchHint);

        historyContainer = new LinearLayout(this);
        historyContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams historyParams = matchWrap();
        historyParams.topMargin = dp(10);
        root.addView(historyContainer, historyParams);
    }

    private void buildSettings(LinearLayout root) {
        TextView title = text("Pengaturan", 28, COLOR_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        TextView subtitle = text("Konfigurasi pengalaman Anda", 14, COLOR_MUTED);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        root.addView(subtitle);

        LinearLayout general = settingsCard(root, R.drawable.ic_settings, "Umum",
                "Tema & server cadangan pihak ketiga");
        TextView themeLabel = text("Tema tampilan", 15, COLOR_TEXT);
        themeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        themeLabel.setPadding(0, dp(12), 0, dp(4));
        general.addView(themeLabel);
        RadioGroup themeGroup = new RadioGroup(this);
        themeGroup.setOrientation(RadioGroup.HORIZONTAL);
        final String[] themeModes = {"system", "light", "dark"};
        String[] themeLabels = {"Ikuti sistem", "Terang", "Gelap"};
        String currentTheme = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_THEME, "system");
        for (int i = 0; i < themeModes.length; i++) {
            RadioButton themeRadio = new RadioButton(this);
            themeRadio.setId(3000 + i);
            themeRadio.setText(themeLabels[i]);
            themeRadio.setTextColor(COLOR_TEXT);
            themeRadio.setTextSize(14);
            themeGroup.addView(themeRadio);
            if (themeModes[i].equals(currentTheme)) {
                themeGroup.check(3000 + i);
            }
        }
        themeGroup.setOnCheckedChangeListener(
                new RadioGroup.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(RadioGroup group,
                                                 int checkedId) {
                        int index = checkedId - 3000;
                        if (index < 0 || index >= themeModes.length) return;
                        String mode = themeModes[index];
                        String saved = getSharedPreferences(
                                PREFS, MODE_PRIVATE)
                                .getString(KEY_THEME, "system");
                        if (mode.equals(saved)) return;
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putString(KEY_THEME, mode).apply();
                        recreate();
                    }
                });
        general.addView(themeGroup);
        final Switch thirdPartySwitch = new Switch(this);
        thirdPartySwitch.setText("Server pihak ketiga (FastDL/InDown/TikWM/Cobalt/Threadster/Spotisaver/dll)"
                + " \u2014 link dikirim ke server mereka");
        thirdPartySwitch.setTextColor(COLOR_TEXT);
        thirdPartySwitch.setTextSize(14);
        thirdPartySwitch.setChecked(ThirdParty.isEnabled(this));
        LinearLayout.LayoutParams switchParams = matchWrap();
        switchParams.topMargin = dp(12);
        thirdPartySwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        ThirdParty.setEnabled(MainActivity.this, isChecked);
                        toast(isChecked
                                ? "Cadangan pihak ketiga nyala."
                                : "Cadangan pihak ketiga mati \u2014 murni scraping langsung.");
                    }
                });
        general.addView(thirdPartySwitch, switchParams);

        LinearLayout downloads = settingsCard(root, R.drawable.ic_download, "Unduhan",
                "Folder simpan hasil unduhan");
        LinearLayout folderRow = new LinearLayout(this);
        folderRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams folderRowParams = matchWrap();
        folderRowParams.topMargin = dp(12);
        folderInput = new EditText(this);
        folderInput.setText(MediaSaver.saveFolder(this));
        folderInput.setHint("Nama folder, mis. NataScrape");
        folderInput.setHintTextColor(COLOR_MUTED);
        folderInput.setTextColor(COLOR_TEXT);
        folderInput.setTextSize(15);
        folderInput.setSingleLine(true);
        folderInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        folderInput.setBackground(cardBackground());
        LinearLayout.LayoutParams folderInputParams =
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        folderInputParams.rightMargin = dp(8);
        folderRow.addView(folderInput, folderInputParams);
        Button saveFolderButton = button("Simpan", false);
        saveFolderButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onSaveFolderClicked();
            }
        });
        folderRow.addView(saveFolderButton);
        downloads.addView(folderRow, folderRowParams);
        folderHint = text("", 13, COLOR_MUTED);
        folderHint.setPadding(0, dp(8), 0, 0);
        updateFolderHint();
        downloads.addView(folderHint);

        LinearLayout about = settingsCard(root, R.drawable.ic_info, "Tentang & Bantuan",
                "Versi, kredit, GitHub & update");
        // Kredit pembuat + tautan GitHub. Versi diambil dari
        // PackageInfo supaya tidak pernah basi.
        String versionName = "";
        try {
            versionName = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        TextView credit = text(
                "NataScrape" + (versionName.isEmpty() ? "" : " v" + versionName)
                        + "\nDibuat oleh Nata (Nataslamet) bersama Muse."
                        + "\nJalur tambahan terinspirasi scrapr (MIT) "
                        + "github.com/coflyn/scrapr.",
                13, COLOR_MUTED);
        credit.setPadding(0, dp(12), 0, 0);
        about.addView(credit);

        updateText = text("", 14, COLOR_ACCENT);
        updateText.setPadding(0, dp(12), 0, 0);
        updateText.setVisibility(View.GONE);
        about.addView(updateText);
        updateDownloadButton = button("Unduh update", true);
        updateDownloadButton.setVisibility(View.GONE);
        updateDownloadButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onUpdateDownloadClicked();
            }
        });
        LinearLayout.LayoutParams updateParams = matchWrap();
        updateParams.topMargin = dp(8);
        about.addView(updateDownloadButton, updateParams);

        updateProgress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        updateProgress.setMax(100);
        updateProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams updateProgressParams = matchWrap();
        updateProgressParams.topMargin = dp(8);
        about.addView(updateProgress, updateProgressParams);

        updateCancelButton = button("Batalkan unduhan update", false);
        updateCancelButton.setVisibility(View.GONE);
        updateCancelButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UpdateInstaller.cancel();
                toast("Membatalkan unduhan update\u2026");
            }
        });
        LinearLayout.LayoutParams updateCancelParams = matchWrap();
        updateCancelParams.topMargin = dp(8);
        about.addView(updateCancelButton, updateCancelParams);

        // Cadangan bila unduhan di dalam aplikasi gagal.
        updateBrowserButton = button("Unduh lewat browser", false);
        updateBrowserButton.setVisibility(View.GONE);
        updateBrowserButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse(updateUrl)));
                } catch (Exception e) {
                    toast("Tidak ada browser untuk mengunduh update.");
                }
            }
        });
        LinearLayout.LayoutParams updateBrowserParams = matchWrap();
        updateBrowserParams.topMargin = dp(8);
        about.addView(updateBrowserButton, updateBrowserParams);

        checkUpdateButton = button("Cek update", false);
        checkUpdateButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkUpdate(true);
            }
        });
        LinearLayout.LayoutParams checkUpdateParams = matchWrap();
        checkUpdateParams.topMargin = dp(12);
        about.addView(checkUpdateButton, checkUpdateParams);

        TextView githubLink = text(
                "GitHub: github.com/Nataslamet/NataScrape",
                13, COLOR_ACCENT);
        githubLink.setPadding(0, dp(12), 0, dp(6));
        githubLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/Nataslamet/NataScrape")));
                } catch (Exception e) {
                    toast("Tidak ada browser untuk membuka GitHub.");
                }
            }
        });
        about.addView(githubLink);
    }

    private TextView text(String value, int sizeSp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        return view;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(15);
        button.setAllCaps(false);
        button.setTextColor(primary ? Color.WHITE : COLOR_TEXT);
        // Umpan balik sentuh jelas: ripple + warna berubah saat
        // ditekan, dan redup saat nonaktif (mis. tombol Analisis
        // selama analisis berjalan).
        int normal = primary ? COLOR_ACCENT : COLOR_CARD;
        int pressed = primary ? Color.parseColor("#6F5EF0")
                : COLOR_PRESSED;
        int disabled = primary ? Color.parseColor("#4A4468")
                : COLOR_DISABLED;
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},
                roundedBg(pressed, primary));
        states.addState(new int[]{-android.R.attr.state_enabled},
                roundedBg(disabled, primary));
        states.addState(new int[]{}, roundedBg(normal, primary));
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(COLOR_RIPPLE),
                states, null));
        button.setPadding(dp(14), dp(10), dp(14), dp(10));
        return button;
    }

    private GradientDrawable roundedBg(int color, boolean primary) {
        GradientDrawable bg;
        if (primary && color == COLOR_ACCENT) {
            bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{Color.parseColor("#8B7CFF"),
                            Color.parseColor("#5E8BFF")});
        } else {
            bg = new GradientDrawable();
            bg.setColor(color);
        }
        bg.setCornerRadius(dp(16));
        if (!primary) bg.setStroke(dp(1), COLOR_CARD_STROKE);
        return bg;
    }

    /** Ripple di atas latar kartu (baris riwayat link bisa diketuk). */
    private RippleDrawable rippleBackground(GradientDrawable bg) {
        return new RippleDrawable(
                ColorStateList.valueOf(COLOR_RIPPLE),
                bg, null);
    }

    private GradientDrawable cardBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(COLOR_CARD);
        bg.setStroke(dp(1), COLOR_CARD_STROKE);
        return bg;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
