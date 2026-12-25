package com.nata.scraper;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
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
import android.widget.GridLayout;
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
 * tema Terang/Gelap/Ikuti sistem (v1.7.0) + tombol tema langsung
 * di header Beranda dan animasi halus (v1.8.1), Bahasa Indonesia.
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
    // v1.9.0 Material You: aksen dinamis Android 12+ (system_accent)
    // bila tersedia, fallback ungu lembut gaya contoh 1 Nata.
    private static int COLOR_ON_ACCENT;
    private static int COLOR_ACCENT2;
    private static final String PREFS = "natascrape-settings";
    private static final String KEY_THEME = "theme_mode"; // system|light|dark
    private static final String KEY_CLIP_OFFERED = "clipboard_offered";
    private static final String KEY_QUOTA_WARN = "quota_warn";
    /** Platform terakhir untuk username polos (v1.8.4). */
    private static final String KEY_PROFILE_PLATFORM =
            "profile_platform_last";
    /** Ambang peringatan hemat kuota di data seluler (50 MB). */
    private static final long QUOTA_WARN_BYTES = 50L * 1024 * 1024;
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
    private String pendingUpdatePublicName = "";
    private LinearLayout infoCard;
    private ImageView thumbnailView;
    private TextView infoTitle;
    private TextView infoMeta;
    // v1.9.0: pilihan kualitas jadi chip-chip kecil (bukan radio
    // list panjang). Indeks terpilih dipegang di sini; preview
    // kartu mengikuti chip seperti v1.8.6.
    private LinearLayout optionContainer;
    private TextView optionSourceView;
    private final List<Button> optionChips = new ArrayList<>();
    private int selectedOptionIndex = 0;
    private LinearLayout progressSection;
    private ProgressBar progressBar;
    private TextView progressText;
    private TextView statusText;
    private TextView messageText;
    private TextView noHistoryBanner;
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
    private final java.util.Set<String> thumbLoading =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private final java.util.Set<String> thumbFailed =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    // v1.8.0 animasi + fitur riwayat/hemat kuota.
    private final List<View> platformCards = new ArrayList<>();
    private View shimmerView;
    private ValueAnimator shimmerAnimator;
    private CheckmarkView checkmarkView;
    private boolean wasDownloading = false;
    private ObjectAnimator progressAnimator;
    private EditText historySearchInput;
    private TextView historyStatsText;
    private TextView settingsStatsText;
    private String historyFilter = "Semua";
    private int historySort = 0; // 0 terbaru,1 terlama,2 judul,3 platform
    private Button historySortButton;
    private final List<Button> historyFilterButtons = new ArrayList<>();
    private final Map<String, Bitmap> historyThumbCache = new HashMap<>();
    // v1.8.1: tombol tema Beranda + animasi halus.
    private Button themeButton;
    private boolean effectiveDark = false;
    private boolean themeSwitching = false;
    private int restoredTab = 0;
    private String restoredUrl = "";
    private ValueAnimator statsAnimator;
    private int shownStatsCount = -1;
    private long shownStatsSize = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyTheme();
        themeSwitching = false;
        if (savedInstanceState != null) {
            restoredTab = savedInstanceState.getInt("tab", 0);
            restoredUrl = savedInstanceState.getString("url", "");
        }
        manager = DownloadManager.get(this);
        setContentView(buildUi());
        if (restoredUrl != null && !restoredUrl.isEmpty()
                && urlInput != null) {
            urlInput.setText(restoredUrl);
            urlInput.setSelection(restoredUrl.length());
        }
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
    }

    @Override
    protected void onPause() {
        stopPreview();
        manager.removeListener(this);
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", currentTab);
        if (urlInput != null) {
            outState.putString("url", urlInput.getText().toString());
        }
    }

    @Override
    public void onStateChanged() {
        refresh();
    }

    // ------------------------------------------------------------ animasi v1.8.0
    // Semua native Android animation tanpa library; durasi pendek
    // supaya terasa premium tapi tidak bikin lemot.

    /** Interpolator halus konsisten (Material emphasized). */
    private static PathInterpolator smooth() {
        return new PathInterpolator(0.2f, 0f, 0f, 1f);
    }

    /** Muncul membal halus: fade + naik + scale. */
    private void animateIn(final View view, long delayMs) {
        if (view == null) return;
        view.animate().cancel();
        view.setAlpha(0f);
        view.setTranslationY(dp(18));
        view.setScaleX(0.97f);
        view.setScaleY(0.97f);
        view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(delayMs).setDuration(320)
                .setInterpolator(smooth()).start();
    }

    /** Tombol membal saat ditekan (klik + ripple tetap jalan). */
    private void addPressBounce(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (!v.isEnabled()) return false;
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.96f).scaleY(0.96f)
                            .setDuration(90).start();
                } else if (event.getAction() == MotionEvent.ACTION_UP
                        || event.getAction() == MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                            .setInterpolator(new OvershootInterpolator(2.2f))
                            .start();
                }
                return false;
            }
        });
    }

    /** Dialog muncul membal dari tengah. */
    private void animateDialog(Dialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        final View decor = dialog.getWindow().getDecorView();
        decor.setAlpha(0f);
        decor.setScaleX(0.92f);
        decor.setScaleY(0.92f);
        decor.post(new Runnable() {
            @Override public void run() {
                decor.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(320)
                        .setInterpolator(smooth())
                        .start();
            }
        });
    }

    /** Kartu platform masuk bergantian (stagger). */
    private void staggerPlatformCards() {
        for (int i = 0; i < platformCards.size(); i++) {
            animateIn(platformCards.get(i), i * 35L);
        }
    }

    /** Shimmer selama analisis: pita cahaya berjalan. */
    private void setShimmer(boolean running) {
        if (shimmerView == null) return;
        if (running) {
            shimmerView.setVisibility(View.VISIBLE);
            if (shimmerAnimator == null || !shimmerAnimator.isRunning()) {
                shimmerAnimator = ValueAnimator.ofFloat(-1f, 1f);
                shimmerAnimator.setDuration(1100);
                shimmerAnimator.setRepeatCount(ValueAnimator.INFINITE);
                shimmerAnimator.setInterpolator(smooth());
                shimmerAnimator.addUpdateListener(
                        new ValueAnimator.AnimatorUpdateListener() {
                            @Override
                            public void onAnimationUpdate(ValueAnimator a) {
                                float f = (Float) a.getAnimatedValue();
                                shimmerView.setTranslationX(
                                        f * dp(220));
                                shimmerView.setAlpha(0.35f
                                        + 0.65f * (1f - Math.abs(f)));
                            }
                        });
                shimmerAnimator.start();
            }
        } else {
            if (shimmerAnimator != null) shimmerAnimator.cancel();
            shimmerView.setVisibility(View.GONE);
        }
    }

    /** Checkmark sukses digambar, lalu hilang sendiri. */
    private void showSuccessCheck() {
        if (checkmarkView == null) return;
        checkmarkView.setVisibility(View.VISIBLE);
        checkmarkView.setAlpha(1f);
        checkmarkView.setScaleX(0.7f);
        checkmarkView.setScaleY(0.7f);
        checkmarkView.animate().scaleX(1f).scaleY(1f).setDuration(300)
                .setInterpolator(smooth()).start();
        ObjectAnimator draw = ObjectAnimator.ofFloat(
                checkmarkView, "drawProgress", 0f, 1f);
        draw.setDuration(650);
        draw.setInterpolator(smooth());
        draw.start();
        checkmarkView.postDelayed(new Runnable() {
            @Override public void run() {
                checkmarkView.animate().alpha(0f).setDuration(350)
                        .withEndAction(new Runnable() {
                            @Override public void run() {
                                checkmarkView.setVisibility(View.GONE);
                            }
                        }).start();
            }
        }, 2200);
    }

    /** Lingkaran + centang yang digambar bertahap (v1.8.0). */
    public static final class CheckmarkView extends View {
        private float drawProgress = 0f;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public CheckmarkView(Context context) {
            super(context);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        public void setDrawProgress(float value) {
            drawProgress = value;
            invalidate();
        }

        public float getDrawProgress() { return drawProgress; }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f - dpStroke();
            paint.setStrokeWidth(dpStroke());
            paint.setColor(COLOR_ACCENT);
            float circlePart = Math.min(1f, drawProgress / 0.6f);
            canvas.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r),
                    -90f, 360f * circlePart, false, paint);
            if (drawProgress > 0.5f) {
                float checkPart = Math.min(1f,
                        (drawProgress - 0.5f) / 0.5f);
                Path check = new Path();
                check.moveTo(cx - r * 0.45f, cy + r * 0.02f);
                check.lineTo(cx - r * 0.12f, cy + r * 0.38f);
                check.lineTo(cx + r * 0.5f, cy - r * 0.35f);
                PathMeasure measure = new PathMeasure(check, false);
                Path partial = new Path();
                measure.getSegment(0, measure.getLength() * checkPart,
                        partial, true);
                canvas.drawPath(partial, paint);
            }
        }

        private float dpStroke() {
            return 5f * getResources().getDisplayMetrics().density;
        }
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
        effectiveDark = dark;
        if (dark) {
            // Ungu gelap lembut gaya contoh 1 (mockup pilihan Nata).
            COLOR_BG = Color.parseColor("#131022");
            COLOR_CARD = Color.parseColor("#1E1A33");
            COLOR_CARD_STROKE = Color.parseColor("#332C52");
            COLOR_TEXT = Color.parseColor("#F4F1FF");
            COLOR_MUTED = Color.parseColor("#B3ABD1");
            COLOR_ACCENT = Color.parseColor("#C4B0FF");
            COLOR_ACCENT2 = Color.parseColor("#9D7BFF");
            COLOR_ON_ACCENT = Color.parseColor("#2A1A5E");
            COLOR_ACCENT_DARK = Color.parseColor("#2E2660");
            COLOR_ERROR = Color.parseColor("#FF8A80");
            COLOR_NAV = Color.parseColor("#171331");
            COLOR_PRESSED = Color.parseColor("#2A2450");
            COLOR_DISABLED = Color.parseColor("#1B1736");
            COLOR_RIPPLE = Color.parseColor("#33FFFFFF");
        } else {
            COLOR_BG = Color.parseColor("#F6F3FF");
            COLOR_CARD = Color.parseColor("#FFFFFF");
            COLOR_CARD_STROKE = Color.parseColor("#DDD3F7");
            COLOR_TEXT = Color.parseColor("#1D1838");
            COLOR_MUTED = Color.parseColor("#625A85");
            COLOR_ACCENT = Color.parseColor("#6D5DF6");
            COLOR_ACCENT2 = Color.parseColor("#8B7CFF");
            COLOR_ON_ACCENT = Color.WHITE;
            COLOR_ACCENT_DARK = Color.parseColor("#E9E2FF");
            COLOR_ERROR = Color.parseColor("#C62828");
            COLOR_NAV = Color.parseColor("#FFFFFF");
            COLOR_PRESSED = Color.parseColor("#EDE8FF");
            COLOR_DISABLED = Color.parseColor("#DCD4F2");
            COLOR_RIPPLE = Color.parseColor("#22000000");
        }
        applyDynamicColor(dark);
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

    /**
     * Material You tanpa AndroidX (v1.9.0): Android 12+ menyediakan
     * palet dinamis dari wallpaper lewat android.R.color.system_*.
     * Aksen + kontainer aksen mengikuti wallpaper; latar/kartu
     * tetap ungu lembut contoh 1 supaya kontras teks terjaga.
     * Di bawah Android 12 fallback ungu di atas yang dipakai.
     */
    private void applyDynamicColor(boolean dark) {
        if (Build.VERSION.SDK_INT < 31) return;
        try {
            if (dark) {
                COLOR_ACCENT = getColor(
                        android.R.color.system_accent1_200);
                COLOR_ACCENT2 = getColor(
                        android.R.color.system_accent1_300);
                COLOR_ON_ACCENT = getColor(
                        android.R.color.system_accent1_900);
                COLOR_ACCENT_DARK = getColor(
                        android.R.color.system_accent1_800);
            } else {
                COLOR_ACCENT = getColor(
                        android.R.color.system_accent1_600);
                COLOR_ACCENT2 = getColor(
                        android.R.color.system_accent1_500);
                COLOR_ON_ACCENT = Color.WHITE;
                COLOR_ACCENT_DARK = getColor(
                        android.R.color.system_accent1_100);
            }
        } catch (Exception ignored) {
            // Fallback ungu tetap dipakai.
        }
    }

    /** Warna teks tombol: redup terbaca saat nonaktif (review v1.9.0). */
    private ColorStateList textColors(int normal) {
        return new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{COLOR_MUTED, normal});
    }

    /** Campur dua warna (t 0..1 ke arah b), untuk state tombol. */
    private static int blend(int a, int b, float t) {
        return Color.rgb(
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a)
                        + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a)
                        + (Color.blue(b) - Color.blue(a)) * t));
    }

    /**
     * v1.8.1: ganti tema langsung dari header Beranda. Sekali ketuk
     * Terang <-> Gelap; bila pilihan sekarang Ikuti sistem, ketukan
     * pertama menetapkan kebalikan tema efektif sekarang. Pilihan
     * tersimpan di KEY_THEME yang sama dengan Pengaturan, jadi radio
     * di sana ikut sinkron. Ikon berputar, lalu layar fade keluar dan
     * masuk lagi (fade silang) lewat recreate.
     */
    private void onThemeToggleClicked() {
        if (themeSwitching) return;
        themeSwitching = true;
        final String nextMode = effectiveDark ? "light" : "dark";
        // commit() (bukan apply) supaya pilihan pasti tersimpan
        // sebelum recreate membaca ulang tema.
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_THEME, nextMode).commit();
        if (themeButton != null) themeButton.setEnabled(false);
        // Recreate bersih TANPA fade decor: fade alpha decor +
        // recreate di v1.8.1 meninggalkan ghost/overlap dan
        // tombol tema macet di Galaxy A56. Transisi jendela
        // bawaan Android saja yang dipakai.
        recreate();
    }

    /** Recreate bersih untuk radio tema Pengaturan. */
    private void recreateWithThemeFade() {
        if (themeSwitching) return;
        themeSwitching = true;
        recreate();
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
        animateIn(clipboardBanner, 0);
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
        animateDialog(dialog);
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
            // Link profil tanpa skema (v1.8.4):
            // "instagram.com/jkt48.delynn" / "tiktok.com/@user"
            // langsung ke alur profil, platform sudah jelas.
            String schemeless = ProfileScraper.schemelessProfileUrl(
                    urlInput.getText().toString());
            if (schemeless != null) {
                onProfileClicked(schemeless);
                return;
            }
            // Username polos (v1.8.4): "jkt48.delynn" / "@jkt48.delynn"
            // tanpa domain -> tanya platform, lalu alur profil biasa.
            String bare = ProfileScraper.bareUsername(
                    urlInput.getText().toString());
            if (bare != null) {
                showBareUsernameDialog(bare);
            } else {
                toast("Masukkan link yang valid dulu (diawali https://).");
            }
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
        if (manager.isBusy()) {
            toast("Lagi ada proses jalan. Tunggu selesai dulu, "
                    + "baru buka profil.");
            return;
        }
        manager.loadProfile(url, new DownloadManager.ProfileCallback() {
            @Override
            public void onProfile(ProfileScraper.Profile profile) {
                // Callback bisa tiba setelah activity ditutup
                // (Back saat daftar dimuat); menampilkan dialog
                // sesudah itu melempar BadTokenException.
                if (isFinishing() || isDestroyed()) return;
                showProfileDialog(profile);
            }

            @Override
            public void onProfileError(String message) {
                // Pesan jujur sudah tampil di kartu pesan.
            }
        });
    }

    /** Pilihan platform untuk username polos (v1.8.4); pilihan
     *  terakhir diingat dan jadi pilihan awal berikutnya. */
    private void showBareUsernameDialog(final String username) {
        final String[] platforms = {"Instagram", "TikTok"};
        String last = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_PROFILE_PLATFORM, "Instagram");
        final int[] chosen = {"TikTok".equals(last) ? 1 : 0};
        android.app.AlertDialog dialog =
                new android.app.AlertDialog.Builder(this)
                .setTitle("Profil @" + username + " di mana?")
                .setSingleChoiceItems(platforms, chosen[0],
                        new android.content.DialogInterface
                                .OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d,
                                    int which) {
                                chosen[0] = which;
                            }
                        })
                .setPositiveButton("Lihat profil",
                        new android.content.DialogInterface
                                .OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d,
                                    int which) {
                                String platform = platforms[chosen[0]];
                                getSharedPreferences(PREFS, MODE_PRIVATE)
                                        .edit()
                                        .putString(KEY_PROFILE_PLATFORM,
                                                platform)
                                        .apply();
                                onProfileClicked(ProfileScraper
                                        .profileUrlFor(platform,
                                                username));
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        styleAppDialog(dialog);
        animateDialog(dialog);
    }

    /** Samakan warna dialog bawaan dengan tema aplikasi (v1.8.4). */
    private void styleAppDialog(
            final android.app.AlertDialog dialog) {
        if (dialog.getWindow() != null) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(20));
            bg.setColor(COLOR_CARD);
            bg.setStroke(dp(1), COLOR_CARD_STROKE);
            dialog.getWindow().setBackgroundDrawable(bg);
        }
        View title = dialog.findViewById(getResources().getIdentifier(
                "alertTitle", "id", "android"));
        if (title instanceof TextView) {
            ((TextView) title).setTextColor(COLOR_TEXT);
        }
        int[] buttonIds = {
                android.content.DialogInterface.BUTTON_POSITIVE,
                android.content.DialogInterface.BUTTON_NEGATIVE,
                android.content.DialogInterface.BUTTON_NEUTRAL};
        for (int id : buttonIds) {
            Button button = dialog.getButton(id);
            if (button != null) button.setTextColor(COLOR_ACCENT);
        }
        if (dialog.getListView() != null) {
            dialog.getListView().post(new Runnable() {
                @Override public void run() {
                    for (int i = 0;
                            i < dialog.getListView().getChildCount();
                            i++) {
                        View child =
                                dialog.getListView().getChildAt(i);
                        if (child instanceof TextView) {
                            ((TextView) child)
                                    .setTextColor(COLOR_TEXT);
                        }
                    }
                }
            });
        }
    }

    /**
     * Dialog profil (v1.8.4): grid pratinjau 3 kolom. Ketuk =
     * centang/batal dengan nomor urut pilihan, tekan lama =
     * pratinjau besar. Thumbnail dimuat malas hanya untuk baris
     * yang terlihat + 1 baris di bawahnya, di-cache per dialog.
     */
    private void showProfileDialog(final ProfileScraper.Profile profile) {
        if (isFinishing() || isDestroyed()) return;
        final List<Integer> pickedOrder = new ArrayList<>();
        final Map<Integer, Bitmap> thumbCacheDialog = new HashMap<>();
        final java.util.Set<Integer> thumbLoading =
                new java.util.HashSet<>();
        // Percobaan muat thumbnail per sel (v1.8.5): gagal tidak
        // permanen, boleh dicoba lagi saat sel kembali terlihat,
        // dibatasi 3 putaran per dialog supaya tidak loop.
        final Map<Integer, Integer> thumbAttempts = new HashMap<>();
        final Map<Integer, Long> thumbLastTry = new HashMap<>();
        // Fallback foto asli (unduhan file penuh) maks sekali per
        // sel per dialog, supaya retry tidak mengulang biaya
        // kuota yang sama berkali-kali.
        final java.util.Set<Integer> thumbFallbackTried =
                new java.util.HashSet<>();
        final java.util.concurrent.ExecutorService thumbPool =
                java.util.concurrent.Executors.newFixedThreadPool(3);
        final android.app.AlertDialog[] dialogRef =
                new android.app.AlertDialog[1];

        int screenW = getResources().getDisplayMetrics().widthPixels;
        // Ukuran sel awal hanya tebakan dari lebar layar; setelah
        // dialog ter-layout, ukuran sebenarnya dihitung dari lebar
        // ScrollView (dialog bisa lebih sempit dari 90% layar,
        // mis. landscape) dan disesuaikan lagi saat rotasi.
        final int[] cellSize = {Math.max(dp(72),
                Math.min(dp(150),
                        ((int) (screenW * 0.90f) - dp(32)) / 3
                                - dp(6)))};

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(4));

        StringBuilder sub = new StringBuilder();
        sub.append(profile.items.size()).append(" postingan");
        if (profile.service != null && !profile.service.isEmpty()) {
            sub.append(" \u2022 via ").append(profile.service);
        }
        sub.append("\nKetuk buat centang, tekan lama buat pratinjau.");
        content.addView(text(sub.toString(), 13, COLOR_MUTED),
                matchWrap());

        final List<ImageView> cellImages = new ArrayList<>();
        final List<TextView> cellNumbers = new ArrayList<>();
        final List<View> cellOverlays = new ArrayList<>();
        final Runnable refreshSelection = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < cellOverlays.size(); i++) {
                    int order = pickedOrder.indexOf(i);
                    cellOverlays.get(i).setVisibility(
                            order >= 0 ? View.VISIBLE : View.GONE);
                    TextView number = cellNumbers.get(i);
                    number.setVisibility(
                            order >= 0 ? View.VISIBLE : View.GONE);
                    if (order >= 0) {
                        number.setText("\u2713 " + (order + 1));
                    }
                }
            }
        };

        final GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        final List<FrameLayout> cells = new ArrayList<>();
        for (int i = 0; i < profile.items.size(); i++) {
            final int index = i;
            final ProfileScraper.Item item = profile.items.get(i);
            boolean video = item.kind == Models.Kind.VIDEO;

            FrameLayout cell = new FrameLayout(this);
            GradientDrawable cellBg = new GradientDrawable();
            cellBg.setCornerRadius(dp(10));
            cellBg.setColor(COLOR_PRESSED);
            cell.setBackground(cellBg);
            cell.setContentDescription(
                    (video ? "Video " : "Foto ") + (i + 1));

            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cell.addView(image, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            cellImages.add(image);

            TextView badge = text(video ? "Video" : "Foto", 11,
                    Color.WHITE);
            badge.setPadding(dp(6), dp(2), dp(6), dp(2));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(8));
            badgeBg.setColor(Color.parseColor("#B3000000"));
            badge.setBackground(badgeBg);
            FrameLayout.LayoutParams badgeParams =
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            badgeParams.gravity = Gravity.BOTTOM | Gravity.START;
            badgeParams.leftMargin = dp(6);
            badgeParams.bottomMargin = dp(6);
            cell.addView(badge, badgeParams);

            FrameLayout overlay = new FrameLayout(this);
            GradientDrawable overlayBg = new GradientDrawable();
            overlayBg.setCornerRadius(dp(10));
            overlayBg.setColor(Color.parseColor("#336D5DF6"));
            overlayBg.setStroke(dp(3), COLOR_ACCENT);
            overlay.setBackground(overlayBg);
            overlay.setVisibility(View.GONE);
            cell.addView(overlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            cellOverlays.add(overlay);

            TextView number = text("", 13, COLOR_ON_ACCENT);
            number.setTypeface(Typeface.DEFAULT_BOLD);
            number.setGravity(Gravity.CENTER);
            number.setPadding(dp(7), 0, dp(7), 0);
            GradientDrawable numberBg = new GradientDrawable();
            numberBg.setCornerRadius(dp(13));
            numberBg.setColor(COLOR_ACCENT);
            number.setBackground(numberBg);
            number.setVisibility(View.GONE);
            FrameLayout.LayoutParams numberParams =
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            dp(26));
            numberParams.gravity = Gravity.TOP | Gravity.END;
            numberParams.topMargin = dp(6);
            numberParams.rightMargin = dp(6);
            cell.addView(number, numberParams);
            cellNumbers.add(number);

            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (pickedOrder.contains(index)) {
                        pickedOrder.remove(Integer.valueOf(index));
                    } else {
                        pickedOrder.add(index);
                    }
                    refreshSelection.run();
                }
            });
            cell.setOnLongClickListener(
                    new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View v) {
                            showProfileItemPreview(profile, item,
                                    thumbCacheDialog.get(index));
                            return true;
                        }
                    });

            GridLayout.LayoutParams params =
                    new GridLayout.LayoutParams();
            params.width = cellSize[0];
            params.height = cellSize[0];
            params.setMargins(dp(3), dp(3), dp(3), dp(3));
            grid.addView(cell, params);
            cells.add(cell);
        }

        final ScrollView scroll = new ScrollView(this);
        FrameLayout.LayoutParams gridParams =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        gridParams.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        scroll.addView(grid, gridParams);
        final LinearLayout.LayoutParams scrollParams = matchWrap();
        final int rows = (profile.items.size() + 2) / 3;
        scrollParams.height = Math.min(
                (int) (getResources().getDisplayMetrics()
                        .heightPixels * 0.55f),
                rows * (cellSize[0] + dp(6)));
        scrollParams.topMargin = dp(10);
        content.addView(scroll, scrollParams);

        final Runnable[] loadVisibleRef = new Runnable[1];
        final Runnable loadVisible = new Runnable() {
            @Override public void run() {
                // Retry terjadwal jangan jalan setelah dialog
                // ditutup (buang kuota untuk sel tak terlihat).
                if (dialogRef[0] == null
                        || !dialogRef[0].isShowing()) {
                    return;
                }
                // Hanya baris yang terlihat + 1 baris di bawahnya.
                int rowH = cellSize[0] + dp(6);
                int viewH = scroll.getHeight();
                if (viewH <= 0) viewH = rowH * 3;
                int firstRow = Math.max(0,
                        scroll.getScrollY() / rowH);
                int lastRow = (scroll.getScrollY() + viewH - 1)
                        / rowH + 1;
                int from = firstRow * 3;
                int to = Math.min(profile.items.size() - 1,
                        (lastRow + 1) * 3 - 1);
                for (int i = from; i <= to; i++) {
                    loadProfileThumb(profile, i, cellImages.get(i),
                            thumbCacheDialog, thumbLoading, thumbAttempts,
                            thumbLastTry, thumbFallbackTried,
                            thumbPool, dialogRef, cellSize[0],
                            loadVisibleRef[0]);
                }
            }
        };
        loadVisibleRef[0] = loadVisible;

        // Sesuaikan ukuran sel dengan lebar dialog sebenarnya
        // (bukan tebakan 90% layar) dan tinggi scroll dengan
        // orientasi sekarang; dipanggil setelah layout pertama
        // dan tiap lebar ScrollView berubah (rotasi). Batas atas
        // 150dp supaya sel tidak raksasa di landscape/tablet;
        // grid yang lebih sempit dari dialog ditengahkan.
        final int[] lastScrollW = {0};
        final Runnable resizeGrid = new Runnable() {
            @Override public void run() {
                int scrollW = scroll.getWidth();
                if (scrollW <= 0 || scrollW == lastScrollW[0]) {
                    return;
                }
                lastScrollW[0] = scrollW;
                int desired = (scrollW - dp(18)) / 3;
                int size = Math.max(dp(72),
                        Math.min(dp(150), desired));
                if (size != cellSize[0]) {
                    cellSize[0] = size;
                    for (FrameLayout cell : cells) {
                        GridLayout.LayoutParams p =
                                (GridLayout.LayoutParams)
                                        cell.getLayoutParams();
                        p.width = size;
                        p.height = size;
                        cell.setLayoutParams(p);
                    }
                }
                int height = Math.min(
                        (int) (getResources().getDisplayMetrics()
                                .heightPixels * 0.55f),
                        rows * (cellSize[0] + dp(6)));
                if (scrollParams.height != height) {
                    scrollParams.height = height;
                    scroll.setLayoutParams(scrollParams);
                }
                scroll.post(loadVisible);
            }
        };
        scroll.addOnLayoutChangeListener(
                new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int left,
                            int top, int right, int bottom,
                            int oldLeft, int oldTop, int oldRight,
                            int oldBottom) {
                        if (right - left != oldRight - oldLeft) {
                            resizeGrid.run();
                        }
                    }
                });
        scroll.setOnScrollChangeListener(
                new View.OnScrollChangeListener() {
                    @Override
                    public void onScrollChange(View v, int scrollX,
                            int scrollY, int oldScrollX,
                            int oldScrollY) {
                        loadVisible.run();
                    }
                });

        final android.app.AlertDialog profileDialog =
                new android.app.AlertDialog.Builder(this)
                .setTitle(profile.platform + " @" + profile.username)
                .setView(content)
                .setPositiveButton("Unduh terpilih", null)
                .setNeutralButton("Unduh semua", null)
                .setNegativeButton("Batal", null)
                .create();
        dialogRef[0] = profileDialog;
        profileDialog.setOnDismissListener(
                new android.content.DialogInterface
                        .OnDismissListener() {
                    @Override
                    public void onDismiss(
                            android.content.DialogInterface d) {
                        thumbPool.shutdownNow();
                    }
                });
        profileDialog.show();
        styleAppDialog(profileDialog);
        animateDialog(profileDialog);
        // Tombol di-override supaya toast "belum dicentang" tidak
        // ikut menutup dialog.
        profileDialog.getButton(
                android.content.DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (pickedOrder.isEmpty()) {
                            toast("Centang dulu postingan yang "
                                    + "mau diunduh.");
                            return;
                        }
                        List<ProfileScraper.Item> picked =
                                new ArrayList<>();
                        for (int index : pickedOrder) {
                            picked.add(profile.items.get(index));
                        }
                        profileDialog.dismiss();
                        downloadProfileItems(profile, picked);
                    }
                });
        profileDialog.getButton(
                android.content.DialogInterface.BUTTON_NEUTRAL)
                .setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        profileDialog.dismiss();
                        downloadProfileItems(profile, profile.items);
                    }
                });
        // Ukur lebar dialog sebenarnya dulu, baru muat thumbnail
        // yang terlihat; loadVisible kedua sebagai pengaman bila
        // lebar tidak berubah (idempoten lewat cache/loading).
        scroll.post(resizeGrid);
        scroll.post(loadVisible);
    }

    /**
     * Muat satu thumbnail grid di thread latar (v1.8.5); hasil
     * diposting ke UI thread dan hanya ditampilkan bila dialog
     * masih tampil. Urutan coba: thumbnail + referer layanan,
     * thumbnail tanpa referer, lalu khusus foto direct URL media
     * aslinya di-decode sampled (kuota sebesar foto asli, hanya
     * sel terlihat karena lazy). Video tidak pernah diunduh
     * sebagai thumbnail. Gagal tidak permanen: sel boleh dicoba
     * lagi saat kembali terlihat, maks 3 putaran per dialog.
     * Kegagalan dicatat teredaksi (host/status/content-type,
     * tanpa query/token) ke log profil.
     */
    private void loadProfileThumb(final ProfileScraper.Profile profile,
            final int index, final ImageView image,
            final Map<Integer, Bitmap> cache,
            final java.util.Set<Integer> loading,
            final Map<Integer, Integer> attempts,
            final Map<Integer, Long> lastTry,
            final java.util.Set<Integer> fallbackTried,
            java.util.concurrent.ExecutorService pool,
            final android.app.AlertDialog[] dialogRef,
            final int targetPx,
            final Runnable retryVisible) {
        if (cache.containsKey(index) || loading.contains(index)) {
            return;
        }
        Integer tried = attempts.get(index);
        if (tried != null && tried >= 3) return;
        // Jeda antar putaran supaya 3 percobaan tidak habis
        // dalam satu gerakan scroll yang sama.
        Long last = lastTry.get(index);
        long now = System.currentTimeMillis();
        if (last != null && now - last < 3000) return;
        lastTry.put(index, now);
        final int attemptNo = tried == null ? 1 : tried + 1;
        attempts.put(index, attemptNo);
        final ProfileScraper.Item item = profile.items.get(index);
        // Fallback foto asli hanya sekali per sel per dialog:
        // putaran retry berikutnya hanya thumbnail kecil.
        final boolean allowFallback = fallbackTried.add(index);
        loading.add(index);
        try {
            pool.execute(new Runnable() {
                @Override public void run() {
                    Bitmap bitmap = null;
                    final List<String> diag = new ArrayList<>();
                    // Kandidat: {url, referer, label, batasByte}
                    // Thumbnail maks 4 MB, foto asli maks 16 MB;
                    // keduanya wajib image/* dan dicek sebelum
                    // body dibaca (Http.getBytesInfo).
                    List<String[]> candidates = new ArrayList<>();
                    if (item.thumbnail != null
                            && !item.thumbnail.isEmpty()) {
                        candidates.add(new String[]{item.thumbnail,
                                item.referer, "thumbnail",
                                String.valueOf(4L * 1024 * 1024)});
                        if (item.referer != null
                                && !item.referer.isEmpty()) {
                            candidates.add(new String[]{
                                    item.thumbnail, null,
                                    "thumbnail tanpa referer",
                                    String.valueOf(4L * 1024 * 1024)});
                        }
                    }
                    if (allowFallback && item.direct
                            && item.kind == Models.Kind.IMAGE
                            && item.url != null
                            && !item.url.equals(item.thumbnail)) {
                        candidates.add(new String[]{item.url,
                                item.referer, "foto asli",
                                String.valueOf(16L * 1024 * 1024)});
                    }
                    final boolean noCandidate = candidates.isEmpty();
                    if (noCandidate && attemptNo == 1) {
                        diag.add("Thumbnail item " + (index + 1)
                                + ": URL thumbnail kosong, tanpa "
                                + "fallback");
                    }
                    for (String[] candidate : candidates) {
                        try {
                            Http.BytesResult result = new Http()
                                    .getBytesInfo(candidate[0],
                                            candidate[1],
                                            Long.parseLong(candidate[3]),
                                            true);
                            bitmap = decodeSampled(result.bytes,
                                    targetPx);
                            if (bitmap != null) break;
                            diag.add("Thumbnail item " + (index + 1)
                                    + " " + candidate[2] + " dari "
                                    + thumbHost(candidate[0])
                                    + ": HTTP " + result.status
                                    + ", tipe " + result.contentType
                                    + ", " + result.bytes.length
                                    + " byte, decode gagal");
                        } catch (OutOfMemoryError e) {
                            // Jangan lanjut ke kandidat lebih besar;
                            // sel harus lepas dari status loading.
                            diag.add("Thumbnail item " + (index + 1)
                                    + " " + candidate[2] + " dari "
                                    + thumbHost(candidate[0])
                                    + ": kehabisan memori");
                            break;
                        } catch (Exception e) {
                            String msg = e.getMessage() == null
                                    ? e.getClass().getSimpleName()
                                    : e.getMessage().replaceAll(
                                            "https?://\\S+", "<url>");
                            if (msg.length() > 120) {
                                msg = msg.substring(0, 120);
                            }
                            diag.add("Thumbnail item " + (index + 1)
                                    + " " + candidate[2] + " dari "
                                    + thumbHost(candidate[0])
                                    + ": " + msg);
                        }
                    }
                    final Bitmap result = bitmap;
                    image.post(new Runnable() {
                        @Override public void run() {
                            loading.remove(index);
                            boolean showing = dialogRef[0] != null
                                    && dialogRef[0].isShowing();
                            if (!diag.isEmpty()
                                    && profile.log.size() < 40) {
                                profile.log.addAll(diag);
                                // Jangan timpa log unduhan setelah
                                // dialog ditutup.
                                if (showing) {
                                    StringBuilder sb =
                                            new StringBuilder();
                                    for (String line : profile.log) {
                                        sb.append(line).append('\n');
                                    }
                                    manager.lastLog = sb.toString();
                                }
                            }
                            if (result == null) {
                                if (noCandidate) {
                                    // Tidak ada yang bisa dicoba
                                    // lagi; jangan retry kosong.
                                    attempts.put(index, 3);
                                } else if (showing
                                        && retryVisible != null
                                        && attemptNo < 3) {
                                    // Pulih sendiri tanpa scroll
                                    // pergi-balik.
                                    image.postDelayed(retryVisible,
                                            3100);
                                }
                                return;
                            }
                            cache.put(index, result);
                            if (showing) {
                                image.setImageBitmap(result);
                            }
                        }
                    });
                }
            });
        } catch (Exception e) {
            loading.remove(index);
        }
    }

    /** Host saja untuk log thumbnail teredaksi (tanpa query). */
    private static String thumbHost(String url) {
        try {
            return new java.net.URL(url).getHost();
        } catch (Exception e) {
            return "(host tidak valid)";
        }
    }

    /** Dekode bitmap dengan sampling supaya tidak boros memori. */
    private static Bitmap decodeSampled(byte[] bytes, int targetPx) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= targetPx
                && bounds.outHeight / (sample * 2) >= targetPx) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(
                bytes, 0, bytes.length, options);
    }

    /**
     * Pratinjau besar item profil (tekan lama, v1.8.4). Foto:
     * gambar besar dari URL media langsung bila ada. Video:
     * thumbnail besar + badge, tidak diputar streaming di sini.
     */
    private void showProfileItemPreview(
            final ProfileScraper.Profile profile,
            final ProfileScraper.Item item, Bitmap cached) {
        final boolean video = item.kind == Models.Kind.VIDEO;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(4));

        final ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setAdjustViewBounds(true);
        image.setMinimumHeight(dp(240));
        GradientDrawable placeholder = new GradientDrawable();
        placeholder.setCornerRadius(dp(12));
        placeholder.setColor(COLOR_PRESSED);
        image.setBackground(placeholder);
        if (cached != null) image.setImageBitmap(cached);
        content.addView(image, matchWrap());

        TextView note = text(video
                ? "Video \u2022 pratinjau thumbnail saja, video tidak "
                        + "diputar di sini."
                : "Foto", 13, COLOR_MUTED);
        LinearLayout.LayoutParams noteParams = matchWrap();
        noteParams.topMargin = dp(10);
        content.addView(note, noteParams);

        final android.app.AlertDialog dialog =
                new android.app.AlertDialog.Builder(this)
                .setTitle((video ? "Video" : "Foto")
                        + " @" + profile.username)
                .setView(content)
                .setPositiveButton("Tutup", null)
                .show();
        styleAppDialog(dialog);
        animateDialog(dialog);

        final String url = (!video && item.direct
                && item.url != null && item.url.startsWith("http"))
                ? item.url : item.thumbnail;
        if (url == null || url.isEmpty()) return;
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap bitmap = null;
                try {
                    byte[] bytes = new Http().getBytes(
                            url, item.referer);
                    bitmap = decodeSampled(bytes, dp(360));
                } catch (Exception ignored) {
                }
                final Bitmap result = bitmap;
                if (result == null) return;
                image.post(new Runnable() {
                    @Override public void run() {
                        if (dialog.isShowing()) {
                            image.setImageBitmap(result);
                        }
                    }
                });
            }
        }).start();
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
        int index = selectedOptionIndex;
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
        pulseThumbnailForPreview();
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

    /**
     * v1.8.1 shared-element-like: thumbnail membesar sebentar lalu
     * dialog layar penuh tumbuh dari skala kecil, terasa menyambung
     * dari kartu hasil (tanpa library transisi).
     */
    private void pulseThumbnailForPreview() {
        if (thumbnailView == null
                || thumbnailView.getVisibility() != View.VISIBLE) return;
        thumbnailView.animate().cancel();
        thumbnailView.setScaleX(1f);
        thumbnailView.setScaleY(1f);
        thumbnailView.animate().scaleX(1.04f).scaleY(1.04f)
                .setDuration(160).setInterpolator(smooth())
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        thumbnailView.animate().scaleX(1f).scaleY(1f)
                                .setDuration(260)
                                .setInterpolator(smooth()).start();
                    }
                }).start();
        if (infoCard != null) infoCard.setElevation(dp(8));
    }

    /** Tombol Layar penuh: video/foto memenuhi layar. */
    private void onFullscreenClicked() {
        pulseThumbnailForPreview();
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
        animateDialog(dialog);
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
        animateDialog(dialog);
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
                            + "di dalam aplikasi lalu disalin ke folder "
                            + "Download; ketuk file-nya di aplikasi "
                            + "Unduhan/File HP untuk install. Play "
                            + "Protect mungkin minta scan "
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
            // APK sudah terunduh: buka lagi daftar Unduhan,
            // tidak unduh ulang.
            openDownloadsForUpdate();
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
                    public void onDownloaded(java.io.File apkFile,
                                             String publicName) {
                        pendingUpdateApk = apkFile;
                        pendingUpdatePublicName = publicName;
                        finishUpdateDownloadUi();
                        updateText.setText("Update v" + updateVersion
                                + " terunduh (" + formatBytes(
                                        apkFile.length())
                                + ") dan disalin ke folder Download "
                                + "sebagai " + publicName + ". "
                                + "Membuka daftar Unduhan\u2026 ketuk "
                                + "file itu untuk install. Play "
                                + "Protect mungkin minta scan manual, "
                                + "itu normal.");
                        openDownloadsForUpdate();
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
                ? "Buka folder Download" : "Unduh update");
    }

    /**
     * Buka daftar Unduhan/File HP. Sejak v1.7.1 install update
     * TIDAK dibuka langsung dari NataScrape: tanpa deklarasi
     * REQUEST_INSTALL_PACKAGES (dicabut v1.6.3 karena Play
     * Protect), NataScrape tidak ada di daftar "install
     * aplikasi tidak dikenal" dan installer-nya buntu (terbukti
     * di HP Nata 19 Des 2026). Aplikasi Unduhan/File bawaan HP
     * yang jadi sumber install; izinnya diaktifkan untuk
     * aplikasi itu sekali bila diminta.
     */
    private void openDownloadsForUpdate() {
        if (pendingUpdateApk == null || !pendingUpdateApk.isFile()) {
            toast("File update belum terunduh.");
            return;
        }
        String name = pendingUpdatePublicName.isEmpty()
                ? pendingUpdateApk.getName() : pendingUpdatePublicName;
        try {
            startActivity(UpdateInstaller.openDownloadsIntent());
            updateText.setText("Ketuk " + name + " di daftar "
                    + "Unduhan/File HP untuk install update v"
                    + updateVersion + ". Kalau diminta izin "
                    + "\"install aplikasi tidak dikenal\", aktifkan "
                    + "untuk aplikasi Unduhan/File itu (bukan "
                    + "NataScrape), kembali, lalu ketuk file-nya "
                    + "lagi. Play Protect mungkin minta scan "
                    + "manual, itu normal untuk APK di luar Play "
                    + "Store.");
            updateText.setVisibility(View.VISIBLE);
        } catch (Exception e) {
            updateText.setText("Daftar Unduhan tidak bisa dibuka ("
                    + e.getClass().getSimpleName() + "). Buka "
                    + "aplikasi File Saya/Unduhan manual, masuk "
                    + "folder Download, ketuk " + name + ". Atau "
                    + "unduh lewat browser.");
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
        if (bytes < 1024L * 1024 * 1024) {
            return String.format(Locale.US, "%.2f MB",
                    bytes / (1024.0 * 1024.0));
        }
        return String.format(Locale.US, "%.2f GB",
                bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private void onDownloadClicked() {
        Models.ScrapeResult result = manager.result;
        if (result == null) {
            toast("Analisis link-nya dulu ya.");
            return;
        }
        int index = selectedOptionIndex;
        if (index < 0 || index >= result.options.size()) index = 0;
        final Models.MediaOption option = result.options.get(index);
        confirmQuotaIfNeeded(option.sizeBytes, new Runnable() {
            @Override public void run() {
                requestDownloadPermissions();
                manager.startDownload(result, option);
            }
        });
    }

    /** v1.8.0 hemat kuota: peringatan file besar di data seluler. */
    private void confirmQuotaIfNeeded(long sizeBytes,
                                      final Runnable proceed) {
        boolean warn = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getBoolean(KEY_QUOTA_WARN, true);
        if (!warn || sizeBytes < QUOTA_WARN_BYTES || !isCellular()) {
            proceed.run();
            return;
        }
        android.app.AlertDialog dialog =
                new android.app.AlertDialog.Builder(this)
                .setTitle("Hemat kuota")
                .setMessage("File ini sekitar " + formatBytes(sizeBytes)
                        + " dan kamu lagi pakai data seluler. "
                        + "Tetap unduh sekarang?")
                .setPositiveButton("Tetap unduh",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d,
                                    int which) {
                                proceed.run();
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        animateDialog(dialog);
    }

    private boolean isCellular() {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network network = cm.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities caps =
                    cm.getNetworkCapabilities(network);
            return caps != null
                    && caps.hasTransport(
                            NetworkCapabilities.TRANSPORT_CELLULAR)
                    && !caps.hasTransport(
                            NetworkCapabilities.TRANSPORT_WIFI);
        } catch (Exception e) {
            return false;
        }
    }

    private void onDownloadAllClicked() {
        Models.ScrapeResult result = manager.result;
        if (result == null || result.imageOptions().size() < 2) {
            toast("Tidak ada carousel foto untuk diunduh semua.");
            return;
        }
        long total = 0;
        for (Models.MediaOption o : result.imageOptions()) {
            if (o.sizeBytes > 0) total += o.sizeBytes;
        }
        confirmQuotaIfNeeded(total, new Runnable() {
            @Override public void run() {
                requestDownloadPermissions();
                manager.startDownloadAll(result);
            }
        });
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
        if (noHistoryBanner != null) {
            noHistoryBanner.setVisibility(
                    PrivacyMode.isNoHistoryEnabled(this)
                            ? View.VISIBLE : View.GONE);
        }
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
                ? "Mengunduh\u2026" : "Unduh Sekarang");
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
        for (Button chip : optionChips) {
            if (chip != null) chip.setEnabled(!busy);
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
            if (manager.result != null) animateIn(infoCard, 0);
        }
        infoCard.setVisibility(manager.result != null ? View.VISIBLE : View.GONE);

        progressSection.setVisibility(
                manager.downloading || manager.analyzing ? View.VISIBLE : View.GONE);
        setShimmer(manager.analyzing);
        if (manager.analyzing) {
            progressBar.setIndeterminate(true);
            progressText.setText("Menganalisis…");
        } else if (manager.downloading) {
            if (manager.progressPercent >= 0) {
                progressBar.setIndeterminate(false);
                // v1.8.0: progres bergerak halus, tidak loncat.
                if (progressAnimator != null) progressAnimator.cancel();
                progressAnimator = ObjectAnimator.ofInt(progressBar,
                        "progress", progressBar.getProgress(),
                        manager.progressPercent);
                progressAnimator.setDuration(420);
                progressAnimator.setInterpolator(smooth());
                progressAnimator.start();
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

        // v1.8.0: transisi unduhan selesai -> checkmark digambar.
        if (wasDownloading && !manager.downloading
                && manager.progressPercent >= 100) {
            boolean hasSavedNow;
            synchronized (manager.lastSaved) {
                hasSavedNow = !manager.lastSaved.isEmpty();
            }
            if (hasSavedNow) showSuccessCheck();
        }
        wasDownloading = manager.downloading;
        if (shownHistoryVersion != manager.historyVersion) {
            shownHistoryVersion = manager.historyVersion;
            rebuildHistory();
            updateStatsTexts();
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
            optionContainer.removeAllViews();
            optionChips.clear();
            selectedOptionIndex = 0;
            if (result == null) return;
            infoTitle.setText(result.title.isEmpty() ? "(tanpa judul)" : result.title);
            StringBuilder meta = new StringBuilder(result.platform);
            if (!result.author.isEmpty()) meta.append(" \u2022 ").append(result.author);
            if (result.durationSec > 0) {
                meta.append(" \u2022 ").append(formatDuration(result.durationSec));
            }
            if (!result.note.isEmpty()) meta.append("\n").append(result.note);
            infoMeta.setText(meta.toString());
            // v1.9.0: chip-chip kecil menggantikan radio list
            // panjang (story bisa 20 pilihan). Label + ukuran,
            // terpilih jelas (aksen + centang), target sentuh
            // minimal 48dp, preview mengikuti chip (v1.8.6).
            // v1.9.1: khusus Instagram dipisah section Foto
            // (termasuk Thumbnail) dan Video; platform lain
            // (termasuk TikTok) tampilan lama satu aliran.
            boolean grouped = Models.isInstagram(result.platform);
            String source = grouped
                    ? Models.commonOptionSource(result.options) : "";
            optionSourceView.setText(source.isEmpty()
                    ? "" : "Sumber: " + source);
            optionSourceView.setVisibility(source.isEmpty()
                    ? View.GONE : View.VISIBLE);
            for (int i = 0; i < result.options.size(); i++) {
                optionChips.add(null);
            }
            if (grouped) {
                java.util.List<java.util.List<Integer>> groups =
                        Models.instagramGroups(result.platform,
                                result.options);
                String[] groupNames = {"Foto & thumbnail", "Video", "Lainnya"};
                boolean firstShown = true;
                for (int g = 0; g < groups.size(); g++) {
                    java.util.List<Integer> members = groups.get(g);
                    if (members.isEmpty()) continue;
                    TextView header = text(groupNames[g] + " ("
                            + members.size() + ")", 14, COLOR_ACCENT);
                    header.setTypeface(Typeface.DEFAULT_BOLD);
                    header.setPadding(0, firstShown ? 0 : dp(14), 0, dp(8));
                    firstShown = false;
                    optionContainer.addView(header);
                    ChipFlowLayout flow = new ChipFlowLayout(this);
                    for (int index : members) {
                        flow.addView(buildOptionChip(result, index,
                                !source.isEmpty()));
                    }
                    optionContainer.addView(flow, matchWrap());
                }
            } else {
                ChipFlowLayout flow = new ChipFlowLayout(this);
                for (int i = 0; i < result.options.size(); i++) {
                    flow.addView(buildOptionChip(result, i, false));
                }
                optionContainer.addView(flow, matchWrap());
            }
            styleOptionChips();
        } finally {
            rebuildingOptions = false;
        }
        showOptionThumbnail(result, 0);
        infoCard.requestLayout();
        infoCard.invalidate();
    }

    /** Satu chip pilihan; indeks asli opsi dipertahankan. */
    private Button buildOptionChip(Models.ScrapeResult result,
                                   final int index, boolean stripSource) {
        Models.MediaOption option = result.options.get(index);
        Button chip = new Button(this);
        chip.setSaveEnabled(false);
        chip.setAllCaps(false);
        chip.setTextSize(14);
        chip.setMinWidth(0);
        chip.setMinimumWidth(0);
        chip.setMinHeight(dp(48));
        chip.setMinimumHeight(dp(48));
        chip.setPadding(dp(14), dp(8), dp(14), dp(8));
        String label = chipLabel(option);
        if (stripSource) label = Models.stripOptionSource(label);
        chip.setTag(label);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (rebuildingOptions || manager.isBusy()) return;
                if (selectedOptionIndex == index) return;
                selectedOptionIndex = index;
                styleOptionChips();
                stopPreview();
                showOptionThumbnail(manager.result, index);
            }
        });
        chip.setEnabled(!manager.isBusy());
        addPressBounce(chip);
        optionChips.set(index, chip);
        return chip;
    }

    /** Label chip: label opsi + ukuran bila belum tertulis di label. */
    private static String chipLabel(Models.MediaOption option) {
        String label = option.label == null ? "" : option.label;
        if (option.sizeBytes > 0
                && !label.contains("MB") && !label.contains("KB")
                && !label.contains("GB")) {
            label = label + " \u2022 " + formatBytes(option.sizeBytes);
        }
        return label;
    }

    /** Gaya chip terpilih/tidak; dipanggil tiap pilihan berubah. */
    private void styleOptionChips() {
        for (int i = 0; i < optionChips.size(); i++) {
            Button chip = optionChips.get(i);
            if (chip == null) continue;
            boolean selected = i == selectedOptionIndex;
            String label = String.valueOf(chip.getTag());
            chip.setText(selected ? "\u2713 " + label : label);
            chip.setTextColor(textColors(selected ? COLOR_ON_ACCENT : COLOR_TEXT));
            chip.setTypeface(selected
                    ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            chip.setSelected(selected);
            chip.setContentDescription("Pilihan unduhan: " + label
                    + (selected ? ", terpilih" : ""));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            if (selected) {
                bg.setColor(COLOR_ACCENT);
            } else {
                bg.setColor(COLOR_BG);
                bg.setStroke(dp(1), COLOR_CARD_STROKE);
            }
            StateListDrawable states = new StateListDrawable();
            states.addState(new int[]{-android.R.attr.state_enabled},
                    roundedBg(COLOR_DISABLED, false));
            states.addState(new int[]{}, bg);
            chip.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(COLOR_RIPPLE), states, null));
        }
    }

    /**
     * Layout chip mengalir (wrap) tanpa library: anak disusun
     * kiri-ke-kanan, pindah baris bila tidak muat. Dipakai chip
     * pilihan kualitas v1.9.0 menggantikan RadioGroup vertikal.
     */
    private final class ChipFlowLayout extends ViewGroup {
        ChipFlowLayout(Context context) { super(context); }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int maxWidth = MeasureSpec.getSize(widthSpec)
                    - getPaddingLeft() - getPaddingRight();
            int gap = dp(8);
            int x = 0;
            int y = 0;
            int rowHeight = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                measureChild(child,
                        MeasureSpec.makeMeasureSpec(maxWidth,
                                MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0,
                                MeasureSpec.UNSPECIFIED));
                int w = child.getMeasuredWidth();
                int h = child.getMeasuredHeight();
                if (x > 0 && x + w > maxWidth) {
                    x = 0;
                    y += rowHeight + gap;
                    rowHeight = 0;
                }
                x += w + gap;
                rowHeight = Math.max(rowHeight, h);
            }
            int height = y + rowHeight
                    + getPaddingTop() + getPaddingBottom();
            setMeasuredDimension(
                    MeasureSpec.getSize(widthSpec),
                    resolveSize(height, heightSpec));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t,
                                int r, int b) {
            int maxWidth = r - l - getPaddingLeft() - getPaddingRight();
            int gap = dp(8);
            int x = getPaddingLeft();
            int y = getPaddingTop();
            int rowHeight = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                int w = child.getMeasuredWidth();
                int h = child.getMeasuredHeight();
                if (x > getPaddingLeft()
                        && x - getPaddingLeft() + w > maxWidth) {
                    x = getPaddingLeft();
                    y += rowHeight + gap;
                    rowHeight = 0;
                }
                child.layout(x, y, x + w, y + h);
                x += w + gap;
                rowHeight = Math.max(rowHeight, h);
            }
        }
    }

    /**
     * Thumbnail mengikuti opsi terpilih (carousel: tiap foto punya
     * thumbnail sendiri dari respons FastDL/InDown/Cobalt). Dimuat di
     * thread latar + cache; hasil basi (pilihan sudah pindah) dibuang.
     */
    private void showOptionThumbnail(final Models.ScrapeResult result,
                                     int index) {
        if (result == null || index < 0 || index >= result.options.size()) {
            thumbnailView.setAlpha(1f);
            if (manager.thumbnailBitmap != null) {
                thumbnailView.setImageBitmap(manager.thumbnailBitmap);
                thumbnailView.setVisibility(View.VISIBLE);
            } else {
                thumbnailView.setVisibility(View.GONE);
            }
            return;
        }
        final String thumbUrl = result.options.get(index)
                .previewImageUrl(result.thumbnail);
        if (thumbUrl == null || thumbUrl.isEmpty()) {
            thumbnailView.setAlpha(1f);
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
            thumbnailView.setAlpha(1f);
            thumbnailView.setImageBitmap(cached);
            thumbnailView.setVisibility(View.VISIBLE);
            return;
        }
        // Loading jelas (v1.8.6): gambar lama diredupkan sampai
        // gambar pilihan baru tiba, bukan diam seolah tidak berubah.
        // Dedup in-flight + cache gagal: toggle cepat tidak
        // mengunduh URL sama berkali-kali (hemat kuota).
        if (thumbFailed.contains(thumbUrl)) {
            thumbnailView.setAlpha(1f);
            return;
        }
        if (thumbnailView.getVisibility() == View.VISIBLE) {
            thumbnailView.setAlpha(0.35f);
        }
        if (!thumbLoading.add(thumbUrl)) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] bytes = new Http().getBytesInfo(thumbUrl,
                            result.options.get(index).referer,
                            4L * 1024 * 1024, true).bytes;
                    final Bitmap bitmap = decodeSampled(bytes, dp(360));
                    if (bitmap == null) {
                        thumbFailed.add(thumbUrl);
                        thumbnailView.post(new Runnable() {
                            @Override
                            public void run() {
                                thumbnailView.setAlpha(1f);
                            }
                        });
                        return;
                    }
                    thumbnailView.post(new Runnable() {
                        @Override
                        public void run() {
                            if (thumbCache.size() > 12) thumbCache.clear();
                            thumbCache.put(thumbUrl, bitmap);
                            // Hanya tampilkan kalau pilihan belum pindah.
                            int current = selectedOptionIndex;
                            Models.ScrapeResult now = manager.result;
                            if (now == result && current >= 0
                                    && current < now.options.size()
                                    && thumbUrl.equals(now.options.get(current)
                                            .previewImageUrl(now.thumbnail))) {
                                thumbnailView.setAlpha(1f);
                                thumbnailView.setImageBitmap(bitmap);
                                thumbnailView.setVisibility(View.VISIBLE);
                            }
                        }
                    });
                } catch (Exception | OutOfMemoryError ignored) {
                    thumbFailed.add(thumbUrl);
                    thumbnailView.post(new Runnable() {
                        @Override
                        public void run() {
                            thumbnailView.setAlpha(1f);
                        }
                    });
                } finally {
                    thumbLoading.remove(thumbUrl);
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
            row.setElevation(dp(2));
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
            animateIn(row, Math.min(10,
                    linkHistoryContainer.getChildCount()) * 30L);
        }
    }

    private void rebuildHistory() {
        if (historyContainer == null) return;
        historyContainer.removeAllViews();
        List<HistoryStore.Entry> all = manager.history();
        if (all.isEmpty()) {
            TextView empty = text("Belum ada riwayat download.", 14, COLOR_MUTED);
            historyContainer.addView(empty);
            return;
        }
        // v1.8.0: cari + filter jenis + urutkan.
        String query = historySearchInput == null ? ""
                : historySearchInput.getText().toString()
                        .trim().toLowerCase(Locale.US);
        List<HistoryStore.Entry> entries = new ArrayList<>();
        for (HistoryStore.Entry e : all) {
            String mime = e.mime == null ? "" : e.mime;
            boolean kindOk;
            if ("Video".equals(historyFilter)) {
                kindOk = mime.startsWith("video/");
            } else if ("Foto".equals(historyFilter)) {
                kindOk = mime.startsWith("image/");
            } else if ("Audio".equals(historyFilter)) {
                kindOk = mime.startsWith("audio/");
            } else if ("File".equals(historyFilter)) {
                kindOk = !mime.startsWith("video/")
                        && !mime.startsWith("image/")
                        && !mime.startsWith("audio/");
            } else {
                kindOk = true;
            }
            if (!kindOk) continue;
            if (!query.isEmpty()
                    && !(e.title + " " + e.platform + " " + e.format)
                            .toLowerCase(Locale.US).contains(query)) {
                continue;
            }
            entries.add(e);
        }
        java.util.Collections.sort(entries,
                new java.util.Comparator<HistoryStore.Entry>() {
                    @Override
                    public int compare(HistoryStore.Entry a,
                                       HistoryStore.Entry b) {
                        if (historySort == 1) {
                            return Long.compare(a.timeMillis, b.timeMillis);
                        }
                        if (historySort == 2) {
                            return a.title.compareToIgnoreCase(b.title);
                        }
                        if (historySort == 3) {
                            int byPlatform = a.platform
                                    .compareToIgnoreCase(b.platform);
                            return byPlatform != 0 ? byPlatform
                                    : Long.compare(b.timeMillis,
                                            a.timeMillis);
                        }
                        return Long.compare(b.timeMillis, a.timeMillis);
                    }
                });
        if (entries.isEmpty()) {
            historyContainer.addView(text(
                    "Tidak ada riwayat yang cocok dengan cari/filter.",
                    14, COLOR_MUTED));
            return;
        }
        SimpleDateFormat format =
                new SimpleDateFormat("d MMM yyyy HH:mm", new Locale("id", "ID"));
        for (final HistoryStore.Entry entry : entries) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(rippleBackground(cardBackground()));
            row.setElevation(dp(2));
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
            // v1.8.0: thumbnail besar, ketuk baris untuk buka file.
            ImageView thumb = new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(roundedBg(COLOR_ACCENT_DARK, false));
            thumb.setContentDescription("Thumbnail " + entry.title);
            LinearLayout.LayoutParams thumbParams =
                    new LinearLayout.LayoutParams(dp(64), dp(64));
            thumbParams.rightMargin = dp(12);
            row.addView(thumb, thumbParams);
            loadHistoryThumb(entry, thumb);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView title = text(entry.title, 15, COLOR_TEXT);
            title.setMaxLines(2);
            texts.addView(title);
            String detail = entry.platform
                    + (entry.format.isEmpty() ? "" : " • " + entry.format)
                    + (entry.sizeBytes > 0
                            ? " • " + formatBytes(entry.sizeBytes) : "")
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
            addPressBounce(row);
            historyContainer.addView(row);
            animateIn(row, Math.min(10, historyContainer.getChildCount())
                    * 30L);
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
        if (tabPages == null) { currentTab = tab; return; }
        if (tab < 0 || tab >= tabPages.length) tab = 0;
        int previousTab = currentTab;
        currentTab = tab;
        // Halaman lama LANGSUNG GONE (v1.8.2). Crossfade v1.8.1
        // membiarkan halaman lama VISIBLE di atas halaman baru
        // selama animasi: teks tumpang tindih (ghosting) dan
        // sentuhan ketelan halaman tak terlihat, termasuk tombol
        // tema Beranda yang jadi macet.
        for (int i = 0; i < tabPages.length; i++) {
            tabPages[i].animate().cancel();
            tabPages[i].setAlpha(1f);
            tabPages[i].setTranslationX(0f);
            tabPages[i].setVisibility(i == tab
                    ? View.VISIBLE : View.GONE);
            navButtons[i].animate().cancel();
            navButtons[i].setScaleX(1f);
            navButtons[i].setScaleY(1f);
            navButtons[i].setTextColor(i == tab ? COLOR_ACCENT : COLOR_MUTED);
            android.graphics.drawable.Drawable[] navDrawables =
                    navButtons[i].getCompoundDrawables();
            if (navDrawables[1] != null) {
                navDrawables[1].setTint(
                        i == tab ? COLOR_ACCENT : COLOR_MUTED);
            }
            navButtons[i].setTypeface(i == tab
                    ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            navButtons[i].setSelected(i == tab);
            navButtons[i].setContentDescription(
                    navButtons[i].getText()
                            + (i == tab ? ", tab terpilih" : ""));
            // v1.9.0: tab aktif jadi pil aksen lembut ala contoh 1.
            if (i == tab) {
                GradientDrawable pill = new GradientDrawable();
                pill.setCornerRadius(dp(20));
                pill.setColor(COLOR_ACCENT_DARK);
                navButtons[i].setBackground(pill);
            } else {
                navButtons[i].setBackgroundColor(Color.TRANSPARENT);
            }
        }
        // Hanya halaman masuk yang beranimasi, dari alpha penuh
        // sebagian supaya tidak pernah ada dua halaman terlihat.
        if (previousTab != tab) {
            final View incoming = tabPages[tab];
            final int direction = tab >= previousTab ? 1 : -1;
            incoming.setAlpha(0.35f);
            incoming.setTranslationX(direction * dp(24));
            incoming.animate().alpha(1f).translationX(0f)
                    .setDuration(220).setInterpolator(smooth()).start();
        }
        if (tab == 0) staggerPlatformCards();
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
        // Ukuran tetap kecil (v1.8.2): Button bawaan punya
        // minWidth besar sehingga tombol header jadi pil raksasa
        // kosong dan ikon menyatu di v1.8.1.
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(0, 0, 0, 0);
        button.setGravity(Gravity.CENTER);
        setButtonIcon(button, resId, COLOR_TEXT, false);
        button.setCompoundDrawablePadding(0);
        // v1.9.0: tombol ikon header lingkaran kartu ala contoh 1.
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(COLOR_CARD);
        circle.setStroke(dp(1), COLOR_CARD_STROKE);
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(COLOR_RIPPLE), circle, null));
        button.setLayoutParams(new LinearLayout.LayoutParams(
                dp(44), dp(44)));
        return button;
    }

    private TextView sectionLabel(String value) {
        TextView label = text(value, 19, COLOR_TEXT);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setPadding(0, dp(26), 0, dp(12));
        return label;
    }

    /** Kartu kategori Pengaturan ala Mori: ikon + judul + deskripsi. */
    private LinearLayout settingsCard(LinearLayout parent, int iconRes,
                                      String title, String description) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(cardBackground());
        card.setElevation(dp(2));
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
            addPressBounce(navButton);
            navButtons[i] = navButton;
            nav.addView(navButton, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        shell.addView(nav, matchWrap());
        currentTab = restoredTab;
        showTab(restoredTab);
        return shell;
    }

    private void buildHome(LinearLayout root) {
        // Header ala contoh 1 (v1.9.0): logo N gradasi ungu +
        // judul dua warna, tombol tema + riwayat lingkaran kanan.
        // Pengaturan tetap lewat navigasi bawah.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = text("N", 26, COLOR_ON_ACCENT);
        logo.setTypeface(Typeface.DEFAULT_BOLD);
        logo.setGravity(Gravity.CENTER);
        GradientDrawable logoBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{COLOR_ACCENT2, COLOR_ACCENT});
        logoBg.setCornerRadius(dp(16));
        logo.setBackground(logoBg);
        logo.setContentDescription("Logo NataScrape");
        header.addView(logo, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, 0, 0);
        TextView title = new TextView(this);
        android.text.SpannableString titleText =
                new android.text.SpannableString("NataScrape");
        titleText.setSpan(new android.text.style.ForegroundColorSpan(
                COLOR_TEXT), 0, 4,
                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        titleText.setSpan(new android.text.style.ForegroundColorSpan(
                COLOR_ACCENT), 4, 10,
                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(titleText);
        title.setTextSize(30);
        title.setSingleLine(true);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(title);
        titles.addView(text("Simpan apa saja, dari mana saja",
                14, COLOR_MUTED));
        header.addView(titles, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // v1.8.1: ganti tema langsung dari Beranda. Ikon
        // menunjukkan tujuan: bulan = ke Gelap, matahari = Terang.
        themeButton = iconButton(
                effectiveDark ? R.drawable.ic_sun : R.drawable.ic_moon,
                effectiveDark ? "Ganti ke tema terang"
                        : "Ganti ke tema gelap");
        themeButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onThemeToggleClicked();
            }
        });
        LinearLayout.LayoutParams themeParams =
                new LinearLayout.LayoutParams(dp(44), dp(44));
        themeParams.rightMargin = dp(8);
        header.addView(themeButton, themeParams);
        Button historyButton = iconButton(R.drawable.ic_history, "Riwayat");
        historyButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(1); }
        });
        header.addView(historyButton);
        root.addView(header, matchWrap());

        TextView subtitle = text(
                "21 platform, scraping langsung dari HP. "
                        + "Video YouTube pakai NataDL ya.",
                13, COLOR_MUTED);
        subtitle.setPadding(0, dp(12), 0, dp(16));
        root.addView(subtitle);

        // Indikator mode tanpa riwayat (v1.8.3): selalu kelihatan di
        // Beranda selama mode aktif, supaya tidak lupa sedang nyala.
        noHistoryBanner = text(
                "Mode tanpa riwayat aktif \u2014 unduhan & link baru "
                        + "tidak dicatat ke riwayat/statistik.",
                13, COLOR_ACCENT);
        noHistoryBanner.setTypeface(Typeface.DEFAULT_BOLD);
        noHistoryBanner.setPadding(dp(12), dp(10), dp(12), dp(10));
        noHistoryBanner.setBackground(cardBackground());
        LinearLayout.LayoutParams noHistoryParams = matchWrap();
        noHistoryParams.bottomMargin = dp(14);
        noHistoryBanner.setVisibility(
                PrivacyMode.isNoHistoryEnabled(this)
                        ? View.VISIBLE : View.GONE);
        root.addView(noHistoryBanner, noHistoryParams);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setBackground(cardBackground());
        inputRow.setElevation(dp(2));
        inputRow.setPadding(dp(6), dp(4), dp(6), dp(4));
        urlInput = new EditText(this);
        urlInput.setHint("Tempel tautan di sini\u2026");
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
        final Button clearButton = button("\u2715", false);
        clearButton.setContentDescription("Hapus link");
        clearButton.setMinWidth(0);
        clearButton.setMinimumWidth(0);
        clearButton.setMinHeight(dp(48));
        clearButton.setPadding(dp(10), dp(4), dp(6), dp(4));
        clearButton.setVisibility(View.GONE);
        urlInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c,
                    int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence c,
                    int a, int b, int d) { }
            @Override public void afterTextChanged(Editable e) {
                clearButton.setVisibility(e.length() > 0
                        ? View.VISIBLE : View.GONE);
            }
        });
        clearButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                urlInput.setText("");
                urlInput.requestFocus();
            }
        });
        inputRow.addView(clearButton);
        // v1.9.0: Tempel jadi chip di dalam kolom tautan ala
        // contoh 1; Analisis selebar layar di bawahnya.
        pasteButton = button("Tempel", false);
        pasteButton.setMinWidth(0);
        pasteButton.setMinimumWidth(0);
        pasteButton.setMinHeight(dp(48));
        pasteButton.setPadding(dp(12), dp(6), dp(12), dp(6));
        setButtonIcon(pasteButton, R.drawable.ic_paste, COLOR_ACCENT, false);
        pasteButton.setTextColor(textColors(COLOR_ACCENT));
        pasteButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onPasteClicked();
            }
        });
        inputRow.addView(pasteButton);
        root.addView(inputRow, matchWrap());

        LinearLayout buttonRow = new LinearLayout(this);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = matchWrap();
        rowParams.topMargin = dp(12);
        analyzeButton = button("Analisis", true);
        setButtonIcon(analyzeButton, R.drawable.ic_download,
                COLOR_ON_ACCENT, false);
        analyzeButton.setTextSize(17);
        analyzeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onAnalyzeClicked();
            }
        });
        analyzeButton.setMinHeight(dp(56));
        buttonRow.addView(analyzeButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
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
        // v1.8.0: shimmer saat analisis.
        shimmerView = new View(this);
        GradientDrawable shimmerBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.TRANSPARENT, COLOR_ACCENT,
                        Color.TRANSPARENT});
        shimmerBg.setCornerRadius(dp(4));
        shimmerView.setBackground(shimmerBg);
        shimmerView.setVisibility(View.GONE);
        LinearLayout.LayoutParams shimmerParams =
                new LinearLayout.LayoutParams(dp(180), dp(6));
        shimmerParams.topMargin = dp(8);
        shimmerParams.gravity = Gravity.CENTER_HORIZONTAL;
        progressSection.addView(shimmerView, shimmerParams);
        root.addView(progressSection, progressParams);
        // v1.8.0: checkmark sukses digambar.
        checkmarkView = new CheckmarkView(this);
        checkmarkView.setVisibility(View.GONE);
        LinearLayout.LayoutParams checkParams =
                new LinearLayout.LayoutParams(dp(84), dp(84));
        checkParams.topMargin = dp(14);
        checkParams.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(checkmarkView, checkParams);

        infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        infoCard.setBackground(cardBackground());
        infoCard.setElevation(dp(3));
        LinearLayout.LayoutParams cardParams = matchWrap();
        cardParams.topMargin = dp(16);
        thumbnailView = new ImageView(this);
        thumbnailView.setAdjustViewBounds(true);
        // v1.9.0: thumbnail hasil gede ala contoh 1, sudut bulat.
        thumbnailView.setMaxHeight(dp(340));
        thumbnailView.setMinimumHeight(dp(180));
        thumbnailView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable thumbBg = new GradientDrawable();
        thumbBg.setCornerRadius(dp(18));
        thumbBg.setColor(COLOR_BG);
        thumbnailView.setBackground(thumbBg);
        thumbnailView.setClipToOutline(true);
        thumbnailView.setContentDescription(
                "Pratinjau pilihan unduhan, ketuk untuk layar penuh");
        thumbnailView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onPreviewClicked(); }
        });
        infoCard.addView(thumbnailView, matchWrap());
        infoTitle = text("", 19, COLOR_TEXT);
        infoTitle.setTypeface(Typeface.DEFAULT_BOLD);
        infoTitle.setPadding(0, dp(10), 0, 0);
        infoCard.addView(infoTitle);
        infoMeta = text("", 14, COLOR_MUTED);
        infoMeta.setPadding(0, dp(4), 0, dp(6));
        infoCard.addView(infoMeta);
        LinearLayout chipHeader = new LinearLayout(this);
        chipHeader.setOrientation(LinearLayout.HORIZONTAL);
        chipHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams chipHeaderParams = matchWrap();
        chipHeaderParams.topMargin = dp(10);
        chipHeaderParams.bottomMargin = dp(10);
        TextView chipLabelView = text("Pilih jenis unduhan", 15, COLOR_TEXT);
        chipLabelView.setTypeface(Typeface.DEFAULT_BOLD);
        chipHeader.addView(chipLabelView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView analyzedView = text("\u2713 Berhasil dianalisis",
                13, COLOR_ACCENT);
        analyzedView.setTypeface(Typeface.DEFAULT_BOLD);
        chipHeader.addView(analyzedView);
        infoCard.addView(chipHeader, chipHeaderParams);
        optionSourceView = text("", 12, COLOR_MUTED);
        optionSourceView.setVisibility(View.GONE);
        optionSourceView.setPadding(0, 0, 0, dp(8));
        infoCard.addView(optionSourceView);
        optionContainer = new LinearLayout(this);
        optionContainer.setOrientation(LinearLayout.VERTICAL);
        infoCard.addView(optionContainer, matchWrap());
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

        downloadButton = button("Unduh Sekarang", true);
        downloadButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onDownloadClicked();
            }
        });
        downloadButton.setTextSize(17);
        downloadButton.setTypeface(Typeface.DEFAULT_BOLD);
        downloadButton.setMinHeight(dp(56));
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

        root.addView(sectionLabel("Platform"));
        buildPlatformGrid(root);

        TextView footer = text(
                "Tanpa iklan, tanpa login, tanpa tracking. "
                        + "Scraper bisa patah kalau platform mengubah halamannya; "
                        + "kalau error, salin log dan laporkan.",
                12, COLOR_MUTED);
        footer.setPadding(0, dp(18), 0, 0);
        root.addView(footer);
    }

    /**
     * Grid platform 4 kolom (v1.9.1): ikon digambar sendiri di
     * Canvas menyerupai logo tiap layanan (PlatformIconView),
     * bukan aset unduhan. Nama di bawah ikon, ubin kecil rapi.
     */
    private void buildPlatformGrid(LinearLayout root) {
        String[][] platforms = {
                {"tiktok", "TikTok"}, {"instagram", "Instagram"},
                {"threads", "Threads"}, {"spotify", "Spotify"},
                {"x", "X / Twitter"}, {"facebook", "Facebook"},
                {"pinterest", "Pinterest"}, {"reddit", "Reddit"},
                {"soundcloud", "SoundCloud"}, {"bandcamp", "Bandcamp"},
                {"bilibili", "Bilibili"}, {"douyin", "Douyin"},
                {"rednote", "RedNote"}, {"pixiv", "Pixiv"},
                {"terabox", "TeraBox"}, {"mediafire", "MediaFire"},
                {"sfile", "Sfile"}, {"pixeldrain", "Pixeldrain"},
                {"catbox", "Catbox"}, {"drive", "Google Drive"},
                {"youtube", "YT Audio"},
        };
        for (int i = 0; i < platforms.length; i += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowParams = matchWrap();
            rowParams.bottomMargin = dp(8);
            for (int j = i; j < Math.min(i + 4, platforms.length); j++) {
                final String name = platforms[j][1];
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER_HORIZONTAL);
                card.setPadding(dp(4), dp(10), dp(4), dp(8));
                card.setBackground(rippleBackground(cardBackground()));
                card.setElevation(dp(2));
                card.setContentDescription(
                        ("YT Audio".equals(name) ? "YouTube audio" : name)
                                + " didukung, ketuk untuk tempel link");
                card.addView(new PlatformIconView(this, platforms[j][0]),
                        new LinearLayout.LayoutParams(dp(44), dp(44)));
                TextView label = text(name, 11, COLOR_TEXT);
                label.setTypeface(Typeface.DEFAULT_BOLD);
                label.setGravity(Gravity.CENTER);
                label.setPadding(0, dp(6), 0, 0);
                label.setMaxLines(1);
                label.setImportantForAccessibility(
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                card.addView(label);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        toast(name + " didukung \u2014 tempel link-nya "
                                + "di atas, lalu tekan Analisis.");
                        urlInput.requestFocus();
                    }
                });
                platformCards.add(card);
                LinearLayout.LayoutParams cardParams =
                        new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j < i + 3) {
                    cardParams.rightMargin = dp(8);
                }
                row.addView(card, cardParams);
            }
            // Baris terakhir (1 ubin) tetap selebar 1/4: spacer sisa.
            int inRow = Math.min(4, platforms.length - i);
            for (int k = inRow; k < 4; k++) {
                LinearLayout.LayoutParams spacerParams =
                        new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (k < 3) spacerParams.rightMargin = dp(8);
                row.addView(new View(this), spacerParams);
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

        // v1.8.0: statistik unduhan.
        historyStatsText = text("", 14, COLOR_MUTED);
        historyStatsText.setPadding(dp(14), dp(12), dp(14), dp(12));
        historyStatsText.setBackground(cardBackground());
        LinearLayout.LayoutParams statsParams = matchWrap();
        statsParams.topMargin = dp(16);
        root.addView(historyStatsText, statsParams);

        // v1.8.0: cari riwayat download.
        historySearchInput = new EditText(this);
        historySearchInput.setHint("Cari judul / platform di riwayat\u2026");
        historySearchInput.setHintTextColor(COLOR_MUTED);
        historySearchInput.setTextColor(COLOR_TEXT);
        historySearchInput.setTextSize(15);
        historySearchInput.setSingleLine(true);
        historySearchInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        historySearchInput.setBackground(cardBackground());
        LinearLayout.LayoutParams searchParams = matchWrap();
        searchParams.topMargin = dp(12);
        root.addView(historySearchInput, searchParams);
        historySearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c,
                    int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence c,
                    int a, int b, int d) { }
            @Override public void afterTextChanged(Editable e) {
                rebuildHistory();
            }
        });

        // v1.8.0: filter jenis + urutkan.
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams filterParams = matchWrap();
        filterParams.topMargin = dp(10);
        String[] filters = {"Semua", "Video", "Foto", "Audio", "File"};
        for (final String filter : filters) {
            Button filterButton = button(filter, false);
            filterButton.setTextSize(13);
            filterButton.setPadding(dp(8), dp(6), dp(8), dp(6));
            filterButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    historyFilter = filter;
                    updateHistoryFilterButtons();
                    rebuildHistory();
                }
            });
            historyFilterButtons.add(filterButton);
            LinearLayout.LayoutParams fbParams =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            fbParams.rightMargin = dp(6);
            filterRow.addView(filterButton, fbParams);
        }
        root.addView(filterRow, filterParams);
        historySortButton = button("Urutkan: Terbaru", false);
        LinearLayout.LayoutParams sortParams = matchWrap();
        sortParams.topMargin = dp(8);
        historySortButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                historySort = (historySort + 1) % 4;
                String[] names = {"Terbaru", "Terlama", "Judul A-Z",
                        "Platform"};
                historySortButton.setText(
                        "Urutkan: " + names[historySort]);
                rebuildHistory();
            }
        });
        root.addView(historySortButton, sortParams);
        updateHistoryFilterButtons();

        historyContainer = new LinearLayout(this);
        historyContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams historyParams = matchWrap();
        historyParams.topMargin = dp(10);
        root.addView(historyContainer, historyParams);
        updateStatsTexts();
    }

    private void updateHistoryFilterButtons() {
        for (Button b : historyFilterButtons) {
            boolean active = b.getText().toString().equals(historyFilter);
            b.setTextColor(active ? COLOR_ACCENT : COLOR_TEXT);
            b.setTypeface(active
                    ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
    }

    /** Statistik total file/ukuran/platform (v1.8.0, count-up v1.8.1). */
    private void updateStatsTexts() {
        if (historyStatsText == null && settingsStatsText == null) return;
        List<HistoryStore.Entry> entries = manager.history();
        long totalSize = 0;
        int knownSize = 0;
        Map<String, Integer> byPlatform = new HashMap<>();
        for (HistoryStore.Entry e : entries) {
            if (e.sizeBytes > 0) {
                totalSize += e.sizeBytes;
                knownSize++;
            }
            if (e.platform != null && !e.platform.isEmpty()) {
                Integer count = byPlatform.get(e.platform);
                byPlatform.put(e.platform,
                        count == null ? 1 : count + 1);
            }
        }
        String topPlatform = "-";
        int topCount = 0;
        for (Map.Entry<String, Integer> e : byPlatform.entrySet()) {
            if (e.getValue() > topCount) {
                topCount = e.getValue();
                topPlatform = e.getKey();
            }
        }
        final int fileCount = entries.size();
        final long sizeBytes = totalSize;
        final int known = knownSize;
        final String top = topPlatform;
        final int topN = topCount;
        // Count-up hanya dari nilai yang sudah tampil; tampilan
        // pertama langsung nilai akhir (bukan mulai dari 0 B).
        if (statsAnimator != null) statsAnimator.cancel();
        if (shownStatsCount < 0) {
            shownStatsCount = fileCount;
            shownStatsSize = sizeBytes;
            setStatsText(fileCount, sizeBytes, known, top, topN);
            return;
        }
        final int fromCount = shownStatsCount;
        final long fromSize = shownStatsSize;
        if (fromCount == fileCount && fromSize == sizeBytes) {
            setStatsText(fileCount, sizeBytes, known, top, topN);
            return;
        }
        statsAnimator = ValueAnimator.ofFloat(0f, 1f);
        statsAnimator.setDuration(650);
        statsAnimator.setInterpolator(smooth());
        statsAnimator.addUpdateListener(
                new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator a) {
                        float f = (Float) a.getAnimatedValue();
                        int count = Math.round(
                                fromCount + (fileCount - fromCount) * f);
                        long size = Math.round(
                                fromSize + (sizeBytes - fromSize) * f);
                        setStatsText(count, size, known, top, topN);
                    }
                });
        statsAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                shownStatsCount = fileCount;
                shownStatsSize = sizeBytes;
                setStatsText(fileCount, sizeBytes, known, top, topN);
            }
        });
        statsAnimator.start();
    }

    private void setStatsText(int fileCount, long sizeBytes, int knownSize,
                              String topPlatform, int topCount) {
        String sizePart;
        if (fileCount == 0) {
            sizePart = "";
        } else if (knownSize == 0) {
            // Riwayat lama belum mencatat ukuran: jangan tampilkan
            // "total 0 B" yang membingungkan.
            sizePart = " \u2022 ukuran belum tercatat (riwayat lama)";
        } else if (knownSize < fileCount) {
            sizePart = " \u2022 total " + formatBytes(sizeBytes)
                    + " (dari " + knownSize + " file yang ukurannya "
                    + "tercatat)";
        } else {
            sizePart = " \u2022 total " + formatBytes(sizeBytes);
        }
        String stats = "Statistik unduhan: " + fileCount + " file"
                + sizePart
                + "\nPlatform tersering: " + topPlatform
                + (topCount > 0 ? " (" + topCount + "x)" : "");
        if (historyStatsText != null) historyStatsText.setText(stats);
        if (settingsStatsText != null) settingsStatsText.setText(stats);
    }

    /** v1.8.0: thumbnail riwayat dari file hasil unduhan. */
    private void loadHistoryThumb(final HistoryStore.Entry entry,
                                  final ImageView view) {
        if (entry.uri == null || entry.uri.isEmpty()) return;
        Bitmap cached = historyThumbCache.get(entry.uri);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap bitmap = null;
                try {
                    Uri uri = Uri.parse(entry.uri);
                    if (Build.VERSION.SDK_INT >= 29) {
                        bitmap = getContentResolver().loadThumbnail(
                                uri, new android.util.Size(160, 160),
                                null);
                    } else if (entry.mime != null
                            && entry.mime.startsWith("image/")) {
                        java.io.InputStream in =
                                getContentResolver().openInputStream(uri);
                        if (in != null) {
                            BitmapFactory.Options opts =
                                    new BitmapFactory.Options();
                            opts.inSampleSize = 8;
                            bitmap = BitmapFactory.decodeStream(
                                    in, null, opts);
                            in.close();
                        }
                    }
                } catch (Exception ignored) {
                }
                if (bitmap == null) return;
                final Bitmap result = bitmap;
                view.post(new Runnable() {
                    @Override public void run() {
                        historyThumbCache.put(entry.uri, result);
                        view.setImageBitmap(result);
                    }
                });
            }
        }).start();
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
        // Jangan simpan/pulihkan state radio (v1.8.2): state
        // checked lama yang dipulihkan Android setelah recreate
        // membuat dua radio tampil terpilih sekaligus.
        themeGroup.setSaveEnabled(false);
        final String[] themeModes = {"system", "light", "dark"};
        String[] themeLabels = {"Ikuti sistem", "Terang", "Gelap"};
        String currentTheme = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_THEME, "system");
        for (int i = 0; i < themeModes.length; i++) {
            RadioButton themeRadio = new RadioButton(this);
            themeRadio.setSaveEnabled(false);
            themeRadio.setId(3000 + i);
            themeRadio.setText(themeLabels[i]);
            themeRadio.setTextColor(COLOR_TEXT);
            themeRadio.setTextSize(14);
            themeGroup.addView(themeRadio);
        }
        themeGroup.clearCheck();
        for (int i = 0; i < themeModes.length; i++) {
            if (themeModes[i].equals(currentTheme)) {
                themeGroup.check(3000 + i);
                break;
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
                                .putString(KEY_THEME, mode).commit();
                        recreateWithThemeFade();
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
        // v1.8.0: statistik + hemat kuota.
        settingsStatsText = text("", 13, COLOR_MUTED);
        settingsStatsText.setPadding(0, dp(12), 0, 0);
        downloads.addView(settingsStatsText);
        final Switch quotaSwitch = new Switch(this);
        quotaSwitch.setText("Hemat kuota: peringatkan sebelum unduh "
                + "file di atas 50 MB pakai data seluler");
        quotaSwitch.setTextColor(COLOR_TEXT);
        quotaSwitch.setTextSize(14);
        quotaSwitch.setChecked(getSharedPreferences(PREFS, MODE_PRIVATE)
                .getBoolean(KEY_QUOTA_WARN, true));
        LinearLayout.LayoutParams quotaParams = matchWrap();
        quotaParams.topMargin = dp(12);
        quotaSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putBoolean(KEY_QUOTA_WARN, isChecked)
                                .apply();
                        toast(isChecked
                                ? "Peringatan hemat kuota nyala."
                                : "Peringatan hemat kuota mati.");
                    }
                });
        downloads.addView(quotaSwitch, quotaParams);
        final Switch noHistorySwitch = new Switch(this);
        noHistorySwitch.setText("Mode tanpa riwayat: unduhan & link baru "
                + "tidak masuk riwayat dan statistik");
        noHistorySwitch.setTextColor(COLOR_TEXT);
        noHistorySwitch.setTextSize(14);
        noHistorySwitch.setChecked(PrivacyMode.isNoHistoryEnabled(this));
        LinearLayout.LayoutParams noHistorySwitchParams = matchWrap();
        noHistorySwitchParams.topMargin = dp(12);
        noHistorySwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView,
                                                 boolean isChecked) {
                        PrivacyMode.setNoHistoryEnabled(
                                MainActivity.this, isChecked);
                        refresh();
                        toast(isChecked
                                ? "Mode tanpa riwayat nyala."
                                : "Mode tanpa riwayat mati.");
                    }
                });
        downloads.addView(noHistorySwitch, noHistorySwitchParams);
        TextView noHistoryHint = text(
                "Riwayat lama tidak dihapus dan file hasil unduhan "
                        + "tetap tersimpan seperti biasa. Unduhan yang "
                        + "sedang jalan mengikuti keadaan saklar saat "
                        + "unduhan itu dimulai.",
                13, COLOR_MUTED);
        noHistoryHint.setPadding(0, dp(6), 0, 0);
        downloads.addView(noHistoryHint);
        updateStatsTexts();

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
        button.setTextColor(textColors(primary ? COLOR_ON_ACCENT : COLOR_TEXT));
        // Umpan balik sentuh jelas: ripple + warna berubah saat
        // ditekan, dan redup saat nonaktif (mis. tombol Analisis
        // selama analisis berjalan).
        int normal = primary ? COLOR_ACCENT : COLOR_CARD;
        int pressed = primary ? blend(COLOR_ACCENT, COLOR_ACCENT2, 0.6f)
                : COLOR_PRESSED;
        int disabled = primary ? blend(COLOR_ACCENT, COLOR_BG, 0.65f)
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
        if (primary) button.setElevation(dp(3));
        addPressBounce(button);
        return button;
    }

    private GradientDrawable roundedBg(int color, boolean primary) {
        GradientDrawable bg;
        if (primary && color == COLOR_ACCENT) {
            bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{COLOR_ACCENT, COLOR_ACCENT2});
        } else {
            bg = new GradientDrawable();
            bg.setColor(color);
        }
        bg.setCornerRadius(dp(18));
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
        bg.setCornerRadius(dp(22));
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
