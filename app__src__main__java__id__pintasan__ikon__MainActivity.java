package id.pintasan.ikon;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.view.Gravity;
import android.widget.SeekBar;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

public class MainActivity extends Activity {

    private static final int REQ_GALLERY = 11;
    private static final int REQ_BG = 12;
    private static final int[][] BG_COLORS = {
            {0xFF0F2027, 0xFF2C5364}, {0xFF42275A, 0xFF734B6D}, {0xFF232526, 0xFF414345},
            {0xFF1D4350, 0xFFA43931}, {0xFF0F0C29, 0xFF302B63}, {0xFF134E5E, 0xFF71B280}};
    private static final int ICON_PX = 192;
    private static final String UNSET = "__unset__";

    static class AppItem {
        String label, pkg, cls;
        Drawable icon;
        Drawable packIcon;
        boolean packChecked;
    }

    private final List<AppItem> all = new ArrayList<>();
    private final List<AppItem> shown = new ArrayList<>();
    private final List<IconPack> packs = new ArrayList<>();
    private IconPack current;

    private TextView langBtn, iconsMsg;
    private EditText search;
    private View searchBar, searchClear;
    private LinearLayout chipsApps, chipsIcons;
    private AppAdapter adapter;
    private GridView iconGrid;
    private BaseAdapter iconAdapter;
    private final List<String> iconNames = new ArrayList<>();

    private final View[] pages = new View[3];
    private LiquidBar bar;
    private GlassButton searchBtn;
    private boolean pixel, ios, errShown;
    private final List<Animator> aurora = new ArrayList<>();
    private int tabIndex = 1; // 0 = Ikon, 1 = App, 2 = Galeri
    private View scrim;
    private String bgMode = "default";

    private ImageView galleryPreview;
    private View galleryUse;
    private TextView galleryRemoveBg;
    private Bitmap galleryOriginal;
    private boolean galleryNoBg;
    private Bitmap galleryBitmap;
    private Consumer<Bitmap> galleryCallback;
    private Runnable dialogRefresh;

    /* ---------- Bahasa ---------- */

    @Override
    protected void attachBaseContext(Context base) {
        String lang = base.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("lang", null);
        if (lang != null) {
            Configuration c = new Configuration(base.getResources().getConfiguration());
            c.setLocale(new Locale(lang));
            base = base.createConfigurationContext(c);
        }
        super.attachBaseContext(base);
    }

    /* ---------- Siklus hidup ---------- */

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        goFullscreen();
        setContentView(R.layout.activity_main);
        tabIndex = b != null ? b.getInt("tab", 1) : 1;

        pixel = Theme.isPixel(this);
        ios = Theme.isIos(this);
        scrim = findViewById(R.id.scrim);
        applyBackground();
        findViewById(R.id.btnBg).setOnClickListener(v -> chooseBackground());
        langBtn = findViewById(R.id.langBtn);
        iconsMsg = findViewById(R.id.iconsMsg);
        search = findViewById(R.id.search);
        searchBar = findViewById(R.id.searchBar);
        searchClear = findViewById(R.id.searchClear);
        iconGrid = findViewById(R.id.iconGrid);
        chipsApps = findViewById(R.id.chipsApps);
        chipsIcons = findViewById(R.id.chipsIcons);
        galleryPreview = findViewById(R.id.galleryPreview);
        galleryUse = findViewById(R.id.btnGalleryUse);

        // Tombol bahasa
        langBtn.setText(R.string.lang_switch_label);
        langBtn.setOnClickListener(v -> {
            String cur = getResources().getConfiguration().getLocales().get(0).getLanguage();
            String next = "en".equals(cur) ? "id" : "en";
            getPrefs().edit().putString("lang", next).apply();
            recreate();
        });

        // Halaman App: ketuk = edit, tekan lama = pintasan cepat
        ListView list = findViewById(R.id.list);
        adapter = new AppAdapter(shown);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> showEdit(shown.get(pos), null));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            AppItem it = shown.get(pos);
            createShortcut(it, it.label, IconPack.toBitmap(iconFor(it), ICON_PX));
            return true;
        });
        // Kolom cari tersendiri: dipakai oleh tab Ikon dan tab App
        search.addTextChangedListener(new SimpleWatcher(() -> {
            searchClear.setVisibility(search.getText().length() > 0 ? View.VISIBLE : View.GONE);
            applyFilter();
            refreshIcons();
        }));
        searchClear.setOnClickListener(v -> search.setText(""));
        search.setOnEditorActionListener((tv, actionId, ev) -> {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
            search.clearFocus();
            return true;
        });

        // Halaman Ikon: ketuk ikon = pilih app untuk ikon itu
        iconAdapter = iconGridAdapter(iconNames, 64);
        iconGrid.setAdapter(iconAdapter);
        iconGrid.setOnItemClickListener((p, v, pos, id) -> {
            if (current == null) return;
            Drawable d = current.drawable(iconNames.get(pos));
            if (d != null) pickAppThen(IconPack.toBitmap(d, ICON_PX));
        });

        // Halaman Galeri
        galleryPreview.setColorFilter(getColor(R.color.muted));
        galleryPreview.setImageResource(R.drawable.ic_tab_gallery);
        galleryUse.setAlpha(0.5f);
        findViewById(R.id.btnGalleryPick).setOnClickListener(v -> pickGalleryImage());
        galleryUse.setOnClickListener(v -> {
            if (galleryBitmap != null) pickAppThen(galleryBitmap);
        });
        galleryRemoveBg = findViewById(R.id.btnGalleryRemoveBg);
        galleryRemoveBg.setOnClickListener(v -> toggleGalleryBg());
        findViewById(R.id.btnGalleryWeb).setOnClickListener(v -> openWebSearch(getString(R.string.web_query_default)));

        // Bar liquid glass + tombol kaca
        pages[0] = findViewById(R.id.pageIcons);
        pages[1] = findViewById(R.id.pageApps);
        pages[2] = findViewById(R.id.pageGallery);
        bar = findViewById(R.id.bar);
        bar.setTabs(
                new int[]{R.drawable.ic_tab_icons, R.drawable.ic_tab_apps, R.drawable.ic_tab_gallery},
                new int[]{R.string.tab_icons, R.string.tab_apps, R.string.tab_gallery});
        bar.setActiveIcons(new int[]{R.drawable.ic_act_brush, R.drawable.ic_act_widgets, R.drawable.ic_act_image});
        bar.setListener(this::onTabSelected);
        bar.select(tabIndex, false);
        searchBtn = findViewById(R.id.searchBtn);
        searchBtn.setOnClickListener(v -> onSearchPressed());
        onTabSelected(tabIndex);
        applyTheme();

        startAurora();
        new Thread(this::loadData).start();
    }

    /* ---------- Tema Pixel ---------- */

    /** Tema Kaca: panel-panel memakai kaca dengan refraksi. */
    private void applyGlassPanels() {
        searchBar.setBackground(new GlassPanel(searchBar, dp(22)));
        iconsMsg.setBackground(new GlassPanel(iconsMsg, dp(22)));
        galleryPreview.setBackground(new GlassPanel(galleryPreview, dp(22)));
        View b1 = findViewById(R.id.btnBg);
        b1.setBackground(new GlassPanel(b1, dp(22)));
        langBtn.setBackground(new GlassPanel(langBtn, dp(22)));
        for (int id : new int[]{R.id.btnGalleryRemoveBg, R.id.btnGalleryUse, R.id.btnGalleryWeb}) {
            View b = findViewById(id);
            b.setBackground(new GlassPanel(b, dp(22)));
        }
        getWindow().getDecorView().post(this::refreshBackdrop);
    }

    private final Runnable backdropTick = new Runnable() {
        @Override public void run() {
            refreshBackdrop();
            getWindow().getDecorView().postDelayed(this, ios ? 250 : 500);
        }
    };

    private void refreshBackdrop() {
        if (pixel) return;
        if (ios) {
            Backdrop.capture(this, Math.max(1, blurPct()), searchBar, (View) bar.getParent(),
                    findViewById(R.id.btnBg), langBtn);
            if (Backdrop.error != null && !errShown) {
                errShown = true;
                Toast.makeText(this, "Blur: " + Backdrop.error, Toast.LENGTH_LONG).show();
            }
        } else {
            Backdrop.capture(this, 0);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        getWindow().getDecorView().removeCallbacks(backdropTick);
    }

    /** Tema iOS 16: panel buram putih tipis, sorotan kapsul putih, aksen biru sistem. */
    private void applyIosPanels() {
        searchBar.setBackground(new FrostPanel(searchBar, dp(22), Theme.IOS_FILL));
        iconsMsg.setBackground(new FrostPanel(iconsMsg, dp(18), Theme.IOS_FILL));
        galleryPreview.setBackground(new FrostPanel(galleryPreview, dp(18), Theme.IOS_FILL));
        search.setHintTextColor(0xB3FFFFFF);
        search.setTextColor(0xFFFFFFFF);
        View b1 = findViewById(R.id.btnBg);
        b1.setBackground(new FrostPanel(b1, dp(20), Theme.IOS_FILL));
        ((ImageView) b1).setColorFilter(0xFFFFFFFF);
        langBtn.setBackground(new FrostPanel(langBtn, dp(20), Theme.IOS_FILL));
        langBtn.setTextColor(Theme.IOS_ACCENT);
        for (int id : new int[]{R.id.btnGalleryPick, R.id.btnGalleryRemoveBg,
                R.id.btnGalleryUse, R.id.btnGalleryWeb}) {
            TextView b = findViewById(id);
            boolean main = id == R.id.btnGalleryPick;
            b.setBackground(main ? Theme.rect(Theme.IOS_ACCENT, dp(14)) : new FrostPanel(b, dp(14), Theme.IOS_FILL));
            b.setTextColor(main ? Theme.ON_ACCENT : 0xFFFFFFFF);
        }
        getWindow().getDecorView().postDelayed(this::overlapContent, 150);
        bar.setIos(true);
        searchBtn.setIos(true);
    }

    /** Tema Blur: daftar memanjang sampai ke bawah, bergulir di belakang panel buram (seperti iOS). */
    private void overlapContent() {
        View row = (View) bar.getParent();
        if (searchBar.getTop() <= 0 || row.getBottom() <= 0) {
            getWindow().getDecorView().postDelayed(this::overlapContent, 150);
            return;
        }
        int ov = row.getBottom() - searchBar.getTop() + dp(12);
        View frame = (View) findViewById(R.id.pageApps).getParent();
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) frame.getLayoutParams();
        lp.bottomMargin = -ov;
        frame.setLayoutParams(lp);
        ListView list = findViewById(R.id.list);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, ov + dp(8));
        iconGrid.setClipToPadding(false);
        iconGrid.setPadding(0, 0, 0, ov + dp(8));
        ScrollView sv = findViewById(R.id.pageGallery);
        sv.setClipToPadding(false);
        sv.setPadding(0, 0, 0, ov);
        refreshBackdrop();
    }

    private void applyTheme() {
        if (ios) { applyIosPanels(); return; }
        if (!pixel) { applyGlassPanels(); return; }
        searchBar.setBackground(Theme.rect(Theme.CONTAINER_HI, dp(28)));
        iconsMsg.setBackground(Theme.rect(Theme.CONTAINER, dp(28)));
        galleryPreview.setBackground(Theme.rect(Theme.CONTAINER, dp(32)));
        findViewById(R.id.btnBg).setBackground(Theme.rect(Theme.SECONDARY_CONT, dp(20)));
        ((ImageView) findViewById(R.id.btnBg)).setColorFilter(Theme.ON_SECONDARY_CONT);
        langBtn.setBackground(Theme.rect(Theme.SECONDARY_CONT, dp(20)));
        langBtn.setTextColor(Theme.ON_SECONDARY_CONT);
        for (int id : new int[]{R.id.btnGalleryPick, R.id.btnGalleryRemoveBg,
                R.id.btnGalleryUse, R.id.btnGalleryWeb}) {
            TextView b = findViewById(id);
            boolean main = id == R.id.btnGalleryPick;
            b.setBackground(Theme.rect(main ? Theme.PRIMARY : Theme.SECONDARY_CONT, dp(24)));
            b.setTextColor(main ? Theme.ON_PRIMARY : Theme.ON_SECONDARY_CONT);
        }
        bar.setPixel(true);
        searchBtn.setPixel(true);
    }

    /* ---------- Layar penuh ---------- */

    /** Menyembunyikan status bar dan navigation bar; geser dari tepi untuk memunculkannya sebentar. */
    @SuppressWarnings("deprecation")
    private void goFullscreen() {
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goFullscreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyBlur();
        if (!pixel) {
            getWindow().getDecorView().removeCallbacks(backdropTick);
            getWindow().getDecorView().postDelayed(backdropTick, 300);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tabIndex);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        for (Animator a : aurora) a.cancel();
    }

    /* ---------- Blur & kaca ---------- */

    /** Android 12+: latar jendela diburamkan. Kalau blur tidak tersedia, scrim dibuat lebih pekat agar tetap terbaca. */
    private int blurPct() {
        SharedPreferences sp = getPrefs();
        if (sp.contains("blur")) return sp.getInt("blur", 60);
        return "image".equals(bgMode) ? 0 : (ios ? 80 : 60);
    }

    private void applyBlur() {
        boolean custom = "image".equals(bgMode) || bgMode.startsWith("color:");
        boolean blur = false;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                blur = getWindowManager().isCrossWindowBlurEnabled();
                int rad = Math.round(dp(120) * blurPct() / 100f);
                getWindow().setBackgroundBlurRadius(blur && !custom && (!pixel || "none".equals(bgMode)) ? rad : 0);
            } catch (Exception ignored) { }
        }
        if (scrim == null) return;
        scrim.setBackgroundColor(pixel ? Theme.SURFACE : 0xFF0B0E16);
        float a;
        if (pixel) {
            if ("image".equals(bgMode)) a = 0.45f;
            else if (custom) a = 0.30f;
            else if ("none".equals(bgMode)) a = blur ? 0.55f : 0.92f;
            else a = 1f;
        } else if ("image".equals(bgMode)) a = 0.40f;
        else if (custom) a = 0.18f;
        else if (ios && "default".equals(bgMode)) a = blur ? 0.38f : 0.85f;
        else if ("none".equals(bgMode)) a = blur ? 0.30f : 0.60f;
        else a = blur ? 0.5f : 0.93f;
        scrim.setAlpha(a);
    }

    /* ---------- Ganti latar belakang ---------- */

    private void chooseTheme() {
        String[] names = {getString(R.string.theme_glass), getString(R.string.theme_pixel), getString(R.string.theme_ios)};
        String[] keys = {"glass", "pixel", "ios"};
        new GlassBuilder(this).setTitle(R.string.theme_title)
                .setItems(names, (d, which) -> {
                    getPrefs().edit().putString("theme", keys[which]).apply();
                    recreate();
                }).show();
    }

    private void chooseBackground() {
        String[] items = {getString(pixel ? R.string.bg_solid : R.string.bg_default), getString(R.string.bg_image),
                getString(R.string.bg_color), getString(R.string.bg_none), getString(R.string.blur_title),
                getString(R.string.theme_pick)};
        new GlassBuilder(this).setTitle(R.string.bg_title)
                .setItems(items, (d, which) -> {
                    if (which == 0) setBg("default");
                    else if (which == 1) pickBgImage();
                    else if (which == 2) chooseBgColor();
                    else if (which == 3) setBg("none");
                    else if (which == 4) chooseBlur();
                    else chooseTheme();
                }).show();
    }

    /** Geser untuk mengatur kekuatan blur (latar gambar dan blur jendela). */
    private void chooseBlur() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(16), dp(24), dp(8));
        TextView val = new TextView(this);
        val.setTextColor(pixel ? Theme.ON_SECONDARY_CONT : getColor(R.color.text));
        val.setGravity(Gravity.CENTER);
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(blurPct());
        val.setText(sb.getProgress() + "%");
        box.addView(val, new LinearLayout.LayoutParams(-1, -2));
        box.addView(sb, new LinearLayout.LayoutParams(-1, -2));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) { val.setText(p + "%"); }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) {
                getPrefs().edit().putInt("blur", s.getProgress()).apply();
                applyBackground();
                refreshBackdrop();
            }
        });
        new GlassBuilder(this).setTitle(R.string.blur_title).setView(box)
                .setPositiveButton(android.R.string.ok, null).show();
    }

    private void setBg(String mode) {
        getPrefs().edit().putString("bg", mode).apply();
        applyBackground();
    }

    private void applyBackground() {
        bgMode = getPrefs().getString("bg", "default");
        ImageView img = findViewById(R.id.bgImage);
        if ("image".equals(bgMode)) {
            Bitmap bmp = BitmapFactory.decodeFile(new File(getFilesDir(), "bg.jpg").getPath());
            if (bmp != null) {
                img.setImageBitmap(BgBlur.blur(bmp, blurPct()));
                img.setVisibility(View.VISIBLE);
            } else {
                bgMode = "default";
                img.setImageDrawable(null);
                img.setVisibility(View.GONE);
            }
        } else if (bgMode.startsWith("color:")) {
            int i = 0;
            try { i = Integer.parseInt(bgMode.substring(6)); } catch (Exception ignored) { }
            i = Math.max(0, Math.min(BG_COLORS.length - 1, i));
            img.setImageDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR, BG_COLORS[i]));
            img.setVisibility(View.VISIBLE);
        } else {
            img.setImageDrawable(null);
            img.setVisibility(View.GONE);
        }
        boolean showAurora = !pixel && ("default".equals(bgMode) || bgMode.startsWith("color:"));
        for (int id : new int[]{R.id.aurora1, R.id.aurora2, R.id.aurora3}) {
            findViewById(id).setVisibility(showAurora ? View.VISIBLE : View.GONE);
        }
        applyBlur();
    }

    private void pickBgImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
        startActivityForResult(Intent.createChooser(i, getString(R.string.choose_image)), REQ_BG);
    }

    private void chooseBgColor() {
        GridView g = new GridView(this);
        g.setNumColumns(3);
        g.setHorizontalSpacing(dp(10));
        g.setVerticalSpacing(dp(10));
        g.setPadding(dp(16), dp(8), dp(16), dp(8));
        g.setAdapter(new BaseAdapter() {
            public int getCount() { return BG_COLORS.length; }
            public Object getItem(int i) { return i; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup parent) {
                View v = cv != null ? cv : new View(MainActivity.this);
                v.setLayoutParams(new GridView.LayoutParams(-1, dp(72)));
                GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, BG_COLORS[i]);
                gd.setCornerRadius(dp(18));
                gd.setStroke(dp(1), 0x66FFFFFF);
                v.setBackground(gd);
                return v;
            }
        });
        AlertDialog dlg = new GlassBuilder(this).setTitle(R.string.bg_color).setView(g)
                .setNegativeButton(R.string.cancel, null).create();
        g.setOnItemClickListener((p, v, pos, id) -> {
            setBg("color:" + pos);
            dlg.dismiss();
        });
        dlg.show();
    }

    private void saveBackground(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 1600) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                bmp = BitmapFactory.decodeStream(in, null, o2);
            }
            if (bmp == null) throw new Exception("decode");
            try (FileOutputStream out = new FileOutputStream(new File(getFilesDir(), "bg.jpg"))) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            setBg("image");
        } catch (Exception e) {
            Toast.makeText(this, R.string.bg_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void styleDialog(AlertDialog dlg) {
        Window w = dlg.getWindow();
        if (w == null) return;
        if (pixel) {
            w.setBackgroundDrawable(Theme.rect(Theme.CONTAINER_HI, dp(28)));
            return;
        }
        w.setBackgroundDrawableResource(R.drawable.bg_glass_dialog);
        if (Build.VERSION.SDK_INT >= 31) {
            try { w.setBackgroundBlurRadius(dp(40)); } catch (Exception ignored) { }
        }
    }

    private class GlassBuilder extends AlertDialog.Builder {
        GlassBuilder(Context c) { super(c); }
        @Override
        public AlertDialog create() {
            AlertDialog d = super.create();
            styleDialog(d);
            return d;
        }
    }

    private void startAurora() {
        int[] ids = {R.id.aurora1, R.id.aurora2, R.id.aurora3};
        for (int k = 0; k < ids.length; k++) {
            View v = findViewById(ids[k]);
            float dir = k % 2 == 0 ? 1f : -1f;
            ObjectAnimator ax = ObjectAnimator.ofFloat(v, "translationX", 0f, dp(40) * dir);
            ObjectAnimator ay = ObjectAnimator.ofFloat(v, "translationY", 0f, dp(30) * -dir);
            for (ObjectAnimator a : new ObjectAnimator[]{ax, ay}) {
                a.setDuration(7000 + k * 1500L);
                a.setRepeatCount(ValueAnimator.INFINITE);
                a.setRepeatMode(ValueAnimator.REVERSE);
                a.start();
                aurora.add(a);
            }
        }
    }

    /* ---------- Tab & tombol bulat ---------- */

    private void onTabSelected(int idx) {
        tabIndex = idx;
        // kolom cari hanya untuk tab Ikon dan App; teksnya dikosongkan tiap pindah tab
        search.setText("");
        search.setHint(idx == 0 ? R.string.search_icons : R.string.search_apps);
        searchBar.setVisibility(idx == 2 ? View.GONE : View.VISIBLE);
        for (int i = 0; i < pages.length; i++) {
            View p = pages[i];
            p.animate().cancel();
            if (i == idx) {
                p.setAlpha(0f);
                p.setTranslationY(dp(10));
                p.setVisibility(View.VISIBLE);
                p.animate().alpha(1f).translationY(0f).setDuration(240).start();
            } else {
                p.setVisibility(View.GONE);
            }
        }
        if (searchBtn != null) {
            int[] actIcons = {R.drawable.ic_shuffle, R.drawable.ic_search, R.drawable.ic_add};
            int[] actDesc = {R.string.desc_shuffle, R.string.desc_search, R.string.desc_add_image};
            searchBtn.setIcon(actIcons[idx]);
            searchBtn.setContentDescription(getString(actDesc[idx]));
        }
        if (idx == 0) refreshIcons();
    }

    /** Tombol bulat: acak ikon (tab Ikon), cari app (tab App), tambah gambar (tab Galeri). */
    private void onSearchPressed() {
        if (tabIndex == 2) {
            pickGalleryImage();
        } else if (tabIndex == 0) {
            if (current == null || iconNames.isEmpty()) {
                Toast.makeText(this, R.string.icons_pick_pack, Toast.LENGTH_SHORT).show();
                return;
            }
            String n = iconNames.get(new Random().nextInt(iconNames.size()));
            Drawable d = current.drawable(n);
            if (d != null) pickAppThen(IconPack.toBitmap(d, ICON_PX));
        } else {
            focusKeyboard(search);
        }
    }

    /** Hapus latar gambar di halaman galeri; tekan lagi untuk mengembalikan. */
    private void toggleGalleryBg() {
        if (galleryBitmap == null) {
            Toast.makeText(this, R.string.gallery_hint, Toast.LENGTH_SHORT).show();
            return;
        }
        if (galleryNoBg) {
            galleryBitmap = galleryOriginal;
            galleryNoBg = false;
            galleryRemoveBg.setText(R.string.remove_bg);
        } else {
            Bitmap nb = BgRemover.remove(galleryBitmap);
            if (nb == null) {
                Toast.makeText(this, R.string.bg_remove_failed, Toast.LENGTH_LONG).show();
                return;
            }
            galleryBitmap = nb;
            galleryNoBg = true;
            galleryRemoveBg.setText(R.string.restore_bg);
        }
        galleryPreview.setImageBitmap(galleryBitmap);
    }

    /** Buka pencarian gambar di browser, lalu hasil unduhan bisa dipilih lewat galeri. */
    private void openWebSearch(String query) {
        try {
            Uri u = Uri.parse("https://www.google.com/search?tbm=isch&q=" + Uri.encode(query));
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.web_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void focusKeyboard(EditText e) {
        e.requestFocus();
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
    }

    private void pickGalleryImage() {
        galleryCallback = bmp -> {
            galleryBitmap = bmp;
            galleryOriginal = bmp;
            galleryNoBg = false;
            galleryRemoveBg.setText(R.string.remove_bg);
            galleryPreview.clearColorFilter();
            galleryPreview.setImageBitmap(bmp);
            galleryUse.setAlpha(1f);
        };
        openGallery();
    }

    /* ---------- Data ---------- */

    private void loadData() {
        PackageManager pm = getPackageManager();

        List<AppItem> apps = new ArrayList<>();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            if (ri.activityInfo.packageName.equals(getPackageName())) continue;
            AppItem it = new AppItem();
            it.label = String.valueOf(ri.loadLabel(pm));
            it.pkg = ri.activityInfo.packageName;
            it.cls = ri.activityInfo.name;
            it.icon = ri.loadIcon(pm);
            apps.add(it);
        }
        Collections.sort(apps, (a, c) -> a.label.compareToIgnoreCase(c.label));

        Map<String, String> found = new LinkedHashMap<>();
        String[] actions = {"org.adw.launcher.THEMES", "com.novalauncher.THEME",
                "com.anddoes.launcher.THEME", "com.gau.go.launcherex.theme"};
        for (String act : actions) {
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(act), 0)) {
                found.putIfAbsent(ri.activityInfo.packageName, String.valueOf(ri.loadLabel(pm)));
            }
        }
        List<IconPack> loaded = new ArrayList<>();
        for (Map.Entry<String, String> e : found.entrySet()) {
            try { loaded.add(new IconPack(pm, e.getKey(), e.getValue())); } catch (Exception ignored) { }
        }

        runOnUiThread(() -> {
            all.clear(); all.addAll(apps);
            packs.clear(); packs.addAll(loaded);
            // Pertama kali: langsung pakai icon pack pertama supaya ikon langsung tampil.
            String saved = getPrefs().getString("pack", UNSET);
            current = null;
            if (UNSET.equals(saved)) {
                if (!packs.isEmpty()) current = packs.get(0);
            } else {
                for (IconPack p : packs) if (p.pkg.equals(saved)) current = p;
            }
            resetPackIcons();
            rebuildChips();
            applyFilter();
            refreshIcons();
        });
    }

    private SharedPreferences getPrefs() {
        return getSharedPreferences("prefs", Context.MODE_PRIVATE);
    }

    private void applyFilter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (AppItem it : all) {
            if (q.isEmpty() || it.label.toLowerCase(Locale.ROOT).contains(q)) shown.add(it);
        }
        adapter.notifyDataSetChanged();
    }

    private void refreshIcons() {
        iconNames.clear();
        boolean has = current != null;
        if (has) {
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for (String n : current.names()) {
                if (q.isEmpty() || n.toLowerCase(Locale.ROOT).contains(q)) iconNames.add(n);
            }
        } else {
            iconsMsg.setText(packs.isEmpty() ? R.string.no_pack_installed : R.string.icons_pick_pack);
        }
        iconsMsg.setVisibility(has ? View.GONE : View.VISIBLE);
        iconGrid.setVisibility(has ? View.VISIBLE : View.GONE);
        iconAdapter.notifyDataSetChanged();
    }

    private Drawable iconFor(AppItem it) {
        if (current != null) {
            if (!it.packChecked) {
                it.packChecked = true;
                String name = current.match(it.pkg, it.cls);
                it.packIcon = name == null ? null : current.drawable(name);
            }
            if (it.packIcon != null) return it.packIcon;
        }
        return it.icon;
    }

    private void resetPackIcons() {
        for (AppItem it : all) { it.packChecked = false; it.packIcon = null; }
    }

    /* ---------- Pilihan icon pack (chip langsung tampil) ---------- */

    private void setPack(IconPack p) {
        current = p;
        getPrefs().edit().putString("pack", p == null ? "" : p.pkg).apply();
        resetPackIcons();
        adapter.notifyDataSetChanged();
        rebuildChips();
        refreshIcons();
        if (dialogRefresh != null) dialogRefresh.run();
    }

    private void rebuildChips() {
        fillChips(chipsApps);
        fillChips(chipsIcons);
    }

    private void fillChips(ViewGroup container) {
        container.removeAllViews();
        if (packs.isEmpty()) {
            container.setVisibility(View.GONE);
            return;
        }
        container.setVisibility(View.VISIBLE);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(chip(getString(R.string.chip_none), current == null, v -> setPack(null)));
        for (IconPack p : packs) {
            row.addView(chip(p.label, p == current, v -> setPack(p)));
        }
        hs.addView(row);
        container.addView(hs, new ViewGroup.LayoutParams(-1, -2));
    }

    private TextView chip(String text, boolean on, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setSingleLine(true);
        t.setPadding(dp(16), dp(9), dp(16), dp(9));
        if (pixel) {
            t.setBackground(Theme.rect(on ? Theme.PRIMARY : Theme.SECONDARY_CONT, dp(16)));
            t.setTextColor(on ? Theme.ON_PRIMARY : Theme.ON_SECONDARY_CONT);
        } else if (ios) {
            t.setBackground(new FrostPanel(t, dp(16), on ? Theme.IOS_DARK : Theme.IOS_FILL));
            t.setTextColor(on ? Theme.IOS_ACCENT : 0xFFFFFFFF);
        } else {
            if (on) t.setBackgroundResource(R.drawable.bg_chip_on);
            else t.setBackground(new GlassPanel(t, dp(22)));
            t.setTextColor(on ? getColor(R.color.on_accent) : getColor(R.color.text));
        }
        if (on) t.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, 0, dp(8), 0);
        t.setLayoutParams(lp);
        t.setOnClickListener(l);
        return t;
    }

    /* ---------- Pilih app untuk sebuah ikon ---------- */

    private void pickAppThen(Bitmap bmp) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        box.setPadding(pad, pad, pad, 0);

        EditText f = new EditText(this);
        f.setHint(R.string.search_apps);
        f.setSingleLine(true);
        box.addView(f, new LinearLayout.LayoutParams(-1, -2));

        ListView lv = new ListView(this);
        box.addView(lv, new LinearLayout.LayoutParams(-1, dp(380)));

        final List<AppItem> data = new ArrayList<>(all);
        AppAdapter ad = new AppAdapter(data);
        lv.setAdapter(ad);
        f.addTextChangedListener(new SimpleWatcher(() -> {
            String q = f.getText().toString().trim().toLowerCase(Locale.ROOT);
            data.clear();
            for (AppItem it : all) if (q.isEmpty() || it.label.toLowerCase(Locale.ROOT).contains(q)) data.add(it);
            ad.notifyDataSetChanged();
        }));

        AlertDialog dlg = new GlassBuilder(this).setTitle(R.string.choose_app_title)
                .setView(box).setNegativeButton(R.string.cancel, null).create();
        lv.setOnItemClickListener((p, v, pos, id) -> {
            AppItem it = data.get(pos);
            dlg.dismiss();
            showEdit(it, bmp);
        });
        dlg.show();
    }

    /* ---------- Dialog edit: pilihan ikon langsung tampil ---------- */

    private static final int[] TINTS = {0xFFE8B84A, 0xFFFF8A4C, 0xFFFF6B6B, 0xFFFF8AC4, 0xFFB68CFF,
            0xFF6AA8FF, 0xFF55D6E0, 0xFF7BD88F, 0xFFBFC5D2};

    /** Baris pilihan warna (tinted) di bawah baris pack: "Asli" lalu lingkaran-lingkaran warna. */
    private void addTintRow(LinearLayout after, int[] tint, Runnable apply) {
        ViewGroup root = (ViewGroup) after.getParent();
        TextView label = new TextView(this);
        label.setText(R.string.tint_label);
        label.setTextSize(11);
        label.setTextColor(getColor(R.color.muted));
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.topMargin = dp(10);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(2));
        hs.addView(row);
        View[] dots = new View[TINTS.length + 1];
        Runnable mark = () -> {
            for (int i = 0; i < dots.length; i++) {
                int col = i == 0 ? 0 : TINTS[i - 1];
                boolean on = tint[0] == col;
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                g.setColor(i == 0 ? 0x33FFFFFF : col);
                g.setStroke(dp(on ? 3 : 1), on ? 0xFFFFFFFF : 0x66FFFFFF);
                dots[i].setBackground(g);
            }
        };
        for (int i = 0; i < dots.length; i++) {
            final int col = i == 0 ? 0 : TINTS[i - 1];
            View d;
            if (i == 0) {
                TextView t = new TextView(this);
                t.setText("\u2715");
                t.setTextColor(0xFFFFFFFF);
                t.setTextSize(13);
                t.setGravity(Gravity.CENTER);
                t.setContentDescription(getString(R.string.tint_none));
                d = t;
            } else {
                d = new View(this);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
            lp.setMargins(0, 0, dp(10), 0);
            row.addView(d, lp);
            dots[i] = d;
            d.setOnClickListener(x -> {
                tint[0] = col;
                mark.run();
                apply.run();
            });
        }
        mark.run();
        int at = root.indexOfChild(after) + 1;
        root.addView(label, at, ll);
        root.addView(hs, at + 1, new LinearLayout.LayoutParams(-1, -2));
    }

    private void showEdit(AppItem it, Bitmap preset) {
        View v = getLayoutInflater().inflate(R.layout.dialog_edit, null);
        ImageView preview = v.findViewById(R.id.preview);
        EditText name = v.findViewById(R.id.name);
        LinearLayout chips = v.findViewById(R.id.dialogChips);
        EditText filter = v.findViewById(R.id.iconFilter);
        GridView grid = v.findViewById(R.id.choiceGrid);
        TextView btnRemoveBg = v.findViewById(R.id.btnRemoveBg);
        TextView btnWeb = v.findViewById(R.id.btnWeb);

        name.setText(it.label);
        Bitmap[] chosen = {preset != null ? preset : IconPack.toBitmap(iconFor(it), ICON_PX)};
        preview.setImageBitmap(chosen[0]);
        final Bitmap[] raw = {chosen[0]};      // ikon asli (belum diwarnai)
        final int[] tint = {0};                // 0 = tanpa warna
        Runnable applyTint = () -> {
            chosen[0] = tint[0] == 0 ? raw[0] : Tint.apply(raw[0], tint[0]);
            preview.setImageBitmap(chosen[0]);
        };
        Consumer<Bitmap> setIcon = bmp -> { raw[0] = bmp; applyTint.run(); };
        addTintRow(chips, tint, applyTint);
        final Bitmap[] before = {null};
        // memilih ikon baru membatalkan status "latar dihapus"
        Consumer<Bitmap> pick = bmp -> {
            before[0] = null;
            btnRemoveBg.setText(R.string.remove_bg);
            setIcon.accept(bmp);
        };
        btnRemoveBg.setOnClickListener(x -> {
            if (before[0] != null) {
                setIcon.accept(before[0]);
                before[0] = null;
                btnRemoveBg.setText(R.string.remove_bg);
                return;
            }
            Bitmap nb = BgRemover.remove(raw[0]);
            if (nb == null) {
                Toast.makeText(this, R.string.bg_remove_failed, Toast.LENGTH_LONG).show();
            } else {
                before[0] = raw[0];
                setIcon.accept(nb);
                btnRemoveBg.setText(R.string.restore_bg);
            }
        });
        btnWeb.setOnClickListener(x -> {
            String n = name.getText().toString().trim();
            openWebSearch((n.isEmpty() ? it.label : n) + " " + getString(R.string.web_query_default));
        });

        final List<String> names = new ArrayList<>();
        BaseAdapter ga = new BaseAdapter() {
            public int getCount() { return 2 + names.size(); }
            public Object getItem(int i) { return i; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup parent) {
                ImageView iv = cv instanceof ImageView ? (ImageView) cv : new ImageView(MainActivity.this);
                iv.setLayoutParams(new GridView.LayoutParams(dp(52), dp(52)));
                iv.setPadding(dp(6), dp(6), dp(6), dp(6));
                iv.clearColorFilter();
                if (i == 0) {
                    if (pixel) iv.setBackground(Theme.rect(Theme.SECONDARY_CONT, dp(16)));
                    else iv.setBackgroundResource(R.drawable.bg_chip);
                    iv.setImageDrawable(it.icon);
                } else if (i == 1) {
                    if (pixel) iv.setBackground(Theme.rect(Theme.SECONDARY_CONT, dp(16)));
                    else iv.setBackgroundResource(R.drawable.bg_chip);
                    iv.setImageResource(R.drawable.ic_add);
                    iv.setColorFilter(pixel ? Theme.PRIMARY : 0xFF4DA3FF);
                } else {
                    iv.setBackground(null);
                    iv.setImageDrawable(current == null ? null : current.drawable(names.get(i - 2)));
                }
                return iv;
            }
        };
        grid.setAdapter(ga);

        Runnable refresh = () -> {
            fillChips(chips);
            boolean has = current != null;
            filter.setVisibility(has ? View.VISIBLE : View.GONE);
            names.clear();
            if (has) {
                String q = filter.getText().toString().trim().toLowerCase(Locale.ROOT);
                for (String n : current.names()) {
                    if (q.isEmpty() || n.toLowerCase(Locale.ROOT).contains(q)) names.add(n);
                }
            }
            ga.notifyDataSetChanged();
        };
        filter.addTextChangedListener(new SimpleWatcher(refresh));

        grid.setOnItemClickListener((p, view, pos, id) -> {
            if (pos == 0) {
                pick.accept(IconPack.toBitmap(it.icon, ICON_PX));
            } else if (pos == 1) {
                galleryCallback = pick;
                openGallery();
            } else if (current != null) {
                Drawable d = current.drawable(names.get(pos - 2));
                if (d != null) pick.accept(IconPack.toBitmap(d, ICON_PX));
            }
        });

        dialogRefresh = refresh;
        refresh.run();

        if (pixel) {
            for (int id : new int[]{R.id.btnRemoveBg, R.id.btnWeb}) {
                TextView tv = v.findViewById(id);
                tv.setBackground(Theme.rect(Theme.SECONDARY_CONT, dp(14)));
                tv.setTextColor(Theme.ON_SECONDARY_CONT);
            }
            v.findViewById(R.id.iconFilter).setBackground(Theme.rect(Theme.CONTAINER, dp(16)));
        }
        AlertDialog dlg = new GlassBuilder(this).setTitle(it.label).setView(v)
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.make_widget, (d, w) -> createWidget(it, chosen[0]))
                .setPositiveButton(R.string.make_shortcut, (d, w) -> {
                    String n = name.getText().toString().trim();
                    createShortcut(it, n.isEmpty() ? it.label : n, chosen[0]);
                }).create();
        dlg.setOnDismissListener(d -> dialogRefresh = null);
        dlg.show();
    }

    private BaseAdapter iconGridAdapter(List<String> list, int sizeDp) {
        return new BaseAdapter() {
            public int getCount() { return list.size(); }
            public Object getItem(int i) { return list.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup parent) {
                ImageView iv = cv instanceof ImageView ? (ImageView) cv : new ImageView(MainActivity.this);
                iv.setLayoutParams(new GridView.LayoutParams(dp(sizeDp), dp(sizeDp)));
                iv.setPadding(dp(6), dp(6), dp(6), dp(6));
                iv.setImageDrawable(current == null ? null : current.drawable(list.get(i)));
                return iv;
            }
        };
    }

    /* ---------- Galeri ---------- */

    private void openGallery() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
        startActivityForResult(Intent.createChooser(i, getString(R.string.choose_image)), REQ_GALLERY);
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == REQ_BG) {
            if (result == RESULT_OK && data != null && data.getData() != null) saveBackground(data.getData());
            return;
        }
        if (req != REQ_GALLERY || result != RESULT_OK || data == null || data.getData() == null || galleryCallback == null) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData())) {
            Bitmap src = BitmapFactory.decodeStream(in);
            if (src == null) throw new Exception("decode");
            int side = Math.min(src.getWidth(), src.getHeight());
            Bitmap sq = Bitmap.createBitmap(src, (src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);
            galleryCallback.accept(Bitmap.createScaledBitmap(sq, ICON_PX, ICON_PX, true));
        } catch (Exception e) {
            Toast.makeText(this, R.string.image_failed, Toast.LENGTH_SHORT).show();
        }
    }

    /* ---------- Pintasan & widget ---------- */

    private void createShortcut(AppItem it, String label, Bitmap icon) {
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            Toast.makeText(this, R.string.shortcut_unsupported, Toast.LENGTH_LONG).show();
            return;
        }
        Intent launch = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(it.pkg, it.cls)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ShortcutInfo info = new ShortcutInfo.Builder(this, "s_" + System.currentTimeMillis())
                .setShortLabel(label)
                .setIcon(Icon.createWithBitmap(icon))
                .setIntent(launch)
                .build();
        sm.requestPinShortcut(info, null);
        Toast.makeText(this, R.string.shortcut_hint, Toast.LENGTH_LONG).show();
    }

    /** Widget 1x1: tidak ada badge launcher di ikonnya. */
    private void createWidget(AppItem it, Bitmap icon) {
        AppWidgetManager awm = AppWidgetManager.getInstance(this);
        IconWidget.savePending(this, it.pkg, it.cls, icon);
        if (awm.isRequestPinAppWidgetSupported()) {
            awm.requestPinAppWidget(new ComponentName(this, IconWidget.class), null, null);
        } else {
            Toast.makeText(this, R.string.widget_unsupported, Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /* ---------- Util ---------- */

    private static class SimpleWatcher implements TextWatcher {
        private final Runnable r;
        SimpleWatcher(Runnable r) { this.r = r; }
        public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
        public void onTextChanged(CharSequence s, int a, int c, int d) { r.run(); }
        public void afterTextChanged(Editable s) { }
    }

    private class AppAdapter extends BaseAdapter {
        private final List<AppItem> data;
        AppAdapter(List<AppItem> data) { this.data = data; }
        public int getCount() { return data.size(); }
        public Object getItem(int i) { return data.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View cv, ViewGroup parent) {
            if (cv == null) cv = getLayoutInflater().inflate(R.layout.item_app, parent, false);
            AppItem it = data.get(i);
            ((ImageView) cv.findViewById(R.id.icon)).setImageDrawable(iconFor(it));
            ((TextView) cv.findViewById(R.id.label)).setText(it.label);
            return cv;
        }
    }
}
