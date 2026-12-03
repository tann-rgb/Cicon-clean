package id.pintasan.ikon;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Bar tab "Liquid Glass": pil kaca yang bisa diketuk atau digeser dengan jari.
 * Gerakannya memakai fisika pegas: melar saat cepat, memantul saat berhenti.
 */
public class LiquidBar extends FrameLayout {

    public interface Listener { void onSelect(int index); }

    private static final int BLUE = 0xFF4DA3FF;
    private static final int ICON_OFF = 0xE6FFFFFF;
    private static final int LABEL_OFF = 0xCCC8D1E3;
    private boolean pixel, ios;
    private final Refraction refr = new Refraction();
    private android.graphics.Bitmap snap;
    private boolean capturing;
    private long lastCap;

    private final float dm;
    private final Glass barGlass;
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final LensView lensView;
    private final LinearLayout row;
    private final ArgbEvaluator ev = new ArgbEvaluator();

    private int[] normalRes = new int[0], activeRes = new int[0];
    private ImageView[] icons = new ImageView[0];
    private TextView[] labels = new TextView[0];
    private Listener listener;

    private int count = 0, selected = 0, hover = -1;
    private float cx, vx, w, vw, squash;
    private float tcx, tw;
    private float press, pressTarget;
    private boolean dragging, running;
    private long lastNanos;

    private final Choreographer.FrameCallback frameCb = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) { step(frameTimeNanos); }
    };

    public LiquidBar(Context c, AttributeSet a) {
        super(c, a);
        dm = c.getResources().getDisplayMetrics().density;
        barGlass = new Glass(dm);
        setWillNotDraw(false);
        setClickable(true);
        setClipChildren(false);
        lensView = new LensView(c);
        addView(lensView, new LayoutParams(-1, -1));
        row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(padX(), 0, padX(), 0);
        addView(row, new LayoutParams(-1, -1));
    }

    public void setIos(boolean on) {
        ios = on;
        applyVisuals();
        invalidate();
        lensView.invalidate();
    }

    public void setPixel(boolean on) {
        pixel = on;
        applyVisuals();
        invalidate();
        lensView.invalidate();
    }

    public void setListener(Listener l) { listener = l; }

    /** Ikon khusus yang muncul (dengan animasi) saat tab dipilih, mis. kuas untuk tab Ikon. */
    public void setActiveIcons(int[] res) {
        activeRes = res;
        showIcons();
    }

    private void showIcons() {
        for (int i = 0; i < icons.length && i < normalRes.length; i++) {
            boolean on = i == selected && i < activeRes.length;
            icons[i].setImageResource(on ? activeRes[i] : normalRes[i]);
        }
    }

    /** Ikon aktif muncul memantul sambil berputar/mengayun, seperti kuas yang menyapu. */
    private void playSelect(int idx) {
        if (idx < 0 || idx >= icons.length) return;
        float[] from = {-45f, 120f, -25f};
        ImageView iv = icons[idx];
        iv.animate().cancel();
        iv.setRotation(from[idx % from.length]);
        iv.animate().rotation(0f).setDuration(520)
                .setInterpolator(new android.view.animation.OvershootInterpolator(2.6f)).start();
    }

    public void setTabs(int[] iconRes, int[] labelRes) {
        normalRes = iconRes;
        Context c = getContext();
        count = iconRes.length;
        row.removeAllViews();
        icons = new ImageView[count];
        labels = new TextView[count];
        for (int i = 0; i < count; i++) {
            LinearLayout t = new LinearLayout(c);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER);
            ImageView iv = new ImageView(c);
            iv.setImageResource(iconRes[i]);
            t.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView tv = new TextView(c);
            tv.setText(labelRes[i]);
            tv.setTextSize(11);
            tv.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.topMargin = dp(3);
            t.addView(tv, tl);
            row.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
            icons[i] = iv;
            labels[i] = tv;
        }
        applyVisuals();
    }

    /** Pilih tab dari kode (tanpa memanggil listener). */
    public void select(int idx, boolean animate) {
        selected = idx;
        showIcons();
        retarget(!animate);
    }

    /* ---------- Geometri ---------- */

    private int dp(float v) { return Math.round(v * dm); }
    private int padX() { return Math.round(4 * dm); }
    private float tabW() { return count == 0 ? 0f : (getWidth() - 2f * padX()) / count; }
    private float centerOf(int i) { return padX() + (i + 0.5f) * tabW(); }

    private int indexAt(float x) {
        int i = (int) ((x - padX()) / Math.max(1f, tabW()));
        return Math.max(0, Math.min(count - 1, i));
    }

    private void retarget(boolean snap) {
        if (getWidth() == 0 || count == 0) return;
        tcx = centerOf(selected);
        tw = tabW() - 8 * dm;
        if (snap) {
            cx = tcx; w = tw; vx = 0f; vw = 0f; squash = 0f;
            applyVisuals();
        } else {
            startLoop();
        }
    }

    @Override
    protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        super.onSizeChanged(nw, nh, ow, oh);
        retarget(true);
        post(this::captureBackdrop);
    }

    /* ---------- Sentuhan: ketuk atau geser ---------- */

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (count == 0 || getWidth() == 0) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                captureBackdrop();
                dragging = true;
                pressTarget = 1f;
                hover = indexAt(e.getX());
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                follow(e.getX());
                startLoop();
                return true;
            case MotionEvent.ACTION_MOVE: {
                follow(e.getX());
                int h = indexAt(e.getX());
                if (h != hover) {
                    hover = h;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
                startLoop();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                dragging = false;
                pressTarget = 0f;
                performClick();
                choose(indexAt(e.getX()));
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                pressTarget = 0f;
                tcx = centerOf(selected);
                tw = tabW() - 8 * dm;
                startLoop();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override
    public boolean performClick() { return super.performClick(); }

    private void follow(float x) {
        float half = tw / 2f;
        float lo = padX() + half + 2 * dm;
        float hi = getWidth() - padX() - half - 2 * dm;
        tcx = Math.max(lo, Math.min(hi, x));
    }

    private void choose(int idx) {
        boolean changed = idx != selected;
        selected = idx;
        if (changed) { showIcons(); playSelect(idx); }
        tcx = centerOf(idx);
        tw = tabW() - 8 * dm;
        startLoop();
        if (changed) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (listener != null) listener.onSelect(idx);
        }
    }

    /* ---------- Fisika pegas ---------- */

    private void startLoop() {
        if (running) return;
        running = true;
        lastNanos = 0;
        Choreographer.getInstance().postFrameCallback(frameCb);
    }

    private void step(long nanos) {
        if (getWidth() == 0) { running = false; return; }
        float dt = lastNanos == 0 ? 0.016f : Math.min((nanos - lastNanos) / 1e9f, 0.033f);
        lastNanos = nanos;
        float tabW = tabW();

        press += (pressTarget - press) * Math.min(1f, dt * 14f);

        // pegas posisi (agak memantul)
        float k = 380f, c = 2f * (float) Math.sqrt(k) * 0.60f;
        vx += (-k * (cx - tcx) - c * vx) * dt;
        cx += vx * dt;

        // melar mengikuti kecepatan, lalu kembali dengan pegas
        float stretch = Math.min(Math.abs(vx) * 0.07f, tabW * 0.7f);
        float kw = 520f, cw = 2f * (float) Math.sqrt(kw) * 0.70f;
        vw += (-kw * (w - (tw + stretch)) - cw * vw) * dt;
        w += vw * dt;
        squash = Math.min(stretch / Math.max(1f, tabW) * 0.3f, 0.14f);

        boolean settled = !dragging
                && Math.abs(cx - tcx) < 0.4f && Math.abs(vx) < 3f
                && Math.abs(w - tw) < 0.4f && Math.abs(vw) < 3f
                && Math.abs(press - pressTarget) < 0.01f;
        if (settled) {
            cx = tcx; w = tw; vx = 0f; vw = 0f; squash = 0f; press = pressTarget;
            running = false;
            lastNanos = 0;
            applyVisuals();
            captureBackdrop();
            return;
        }
        applyVisuals();
        Choreographer.getInstance().postFrameCallback(frameCb);
    }

    /** Ikon dan label membesar dan menyala biru sesuai jarak ke pil kaca. */
    private void applyVisuals() {
        lensView.update(cx, w, squash, press);
        float tabW = tabW();
        if (tabW <= 0f) return;
        for (int i = 0; i < count; i++) {
            float d = Math.abs(cx - centerOf(i)) / (tabW * 0.85f);
            float p = Math.max(0f, Math.min(1f, 1f - d));
            p = p * p * (3f - 2f * p);
            float s = 1f + 0.24f * p + 0.08f * press * p;
            icons[i].setScaleX(s);
            icons[i].setScaleY(s);
            icons[i].setTranslationY(-1.5f * dm * p);
            int off = pixel ? Theme.ON_SURFACE_VAR : (ios ? 0xCCFFFFFF : ICON_OFF);
            int loff = pixel ? Theme.ON_SURFACE_VAR : (ios ? 0xCCFFFFFF : LABEL_OFF);
            int on = pixel ? Theme.ON_PRIMARY_CONT : (ios ? Theme.IOS_ACCENT : BLUE);
            icons[i].setColorFilter((Integer) ev.evaluate(p, off, on));
            labels[i].setTextColor((Integer) ev.evaluate(p, loff, on));
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(frameCb);
        running = false;
        super.onDetachedFromWindow();
    }

    /* ---------- Potret latar untuk refraksi ---------- */

    @Override
    protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
        // saat memotret latar, lensa dan ikon tidak ikut tergambar
        if (capturing && (child == row || child == lensView)) return true;
        return super.drawChild(canvas, child, drawingTime);
    }

    private void captureBackdrop() {
        if (pixel || ios || getWidth() == 0 || getHeight() == 0 || capturing) return;
        try {
            float s = 0.5f;
            int bw = Math.max(1, Math.round(getWidth() * s)), bh = Math.max(1, Math.round(getHeight() * s));
            if (snap == null || snap.getWidth() != bw || snap.getHeight() != bh) {
                snap = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888);
            } else {
                snap.eraseColor(0);
            }
            View root = getRootView();
            int[] a = new int[2], r = new int[2];
            getLocationInWindow(a);
            root.getLocationInWindow(r);
            Canvas cv = new Canvas(snap);
            cv.scale(s, s);
            cv.translate(-(a[0] - r[0]), -(a[1] - r[1]));
            capturing = true;
            root.draw(cv);
            capturing = false;
            refr.setSnapshot(snap, s);
            lastCap = System.nanoTime();
            lensView.invalidate();
        } catch (Throwable t) {
            capturing = false;
        }
    }

    /* ---------- Gambar latar bar ---------- */

    @Override
    protected void onDraw(Canvas c) {
        float W = getWidth(), H = getHeight();
        if (ios) {
            rect.set(dm, dm, W - dm, H - dm);
            basePaint.setStyle(Paint.Style.FILL);
            basePaint.setColor(Theme.IOS_FILL);
            c.drawRoundRect(rect, H / 2f, H / 2f, basePaint);
            basePaint.setStyle(Paint.Style.STROKE);
            basePaint.setStrokeWidth(dm);
            basePaint.setColor(Theme.IOS_STROKE);
            c.drawRoundRect(rect, H / 2f, H / 2f, basePaint);
            basePaint.setStyle(Paint.Style.FILL);
            return;
        }
        if (pixel) {
            rect.set(0, 0, W, H);
            basePaint.setColor(Theme.CONTAINER_HI);
            c.drawRoundRect(rect, H / 2f, H / 2f, basePaint);
            return;
        }
        rect.set(dm, dm, W - dm, H - dm);
        basePaint.setColor(0x4D0B0F1A);
        c.drawRoundRect(rect, H / 2f, H / 2f, basePaint);
        barGlass.draw(c, dm, dm, W - dm, H - dm, (H - 2 * dm) / 2f, 0.9f, 0f);
    }

    /* ---------- Pil kaca (lensa) ---------- */

    private class LensView extends View {
        private final Glass glass = new Glass(dm);
        private final Paint pixelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RadialGradient glowSh =
                new RadialGradient(0, 0, 1, 0x884DA3FF, 0x004DA3FF, Shader.TileMode.CLAMP);
        private final Matrix gm = new Matrix();
        private final Path pill = new Path();
        private final RectF pr = new RectF();
        private float lcx, lw, lsq, lpress, pulse;
        private ValueAnimator pulseAnim;

        LensView(Context c) { super(c); }

        void update(float cx, float w, float sq, float p) {
            lcx = cx; lw = w; lsq = sq; lpress = p;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int nw, int nh, int ow, int oh) {
            super.onSizeChanged(nw, nh, ow, oh);
            pill.reset();
            pr.set(0, 0, nw, nh);
            pill.addRoundRect(pr, nh / 2f, nh / 2f, Path.Direction.CW);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            pulseAnim = ValueAnimator.ofFloat(0f, 1f);
            pulseAnim.setDuration(1800);
            pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnim.setRepeatMode(ValueAnimator.REVERSE);
            pulseAnim.addUpdateListener(a -> { pulse = (float) a.getAnimatedValue(); invalidate(); });
            pulseAnim.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (pulseAnim != null) pulseAnim.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas c) {
            float H = getHeight();
            if (lw <= 1f || H <= 0f) return;
            float hh = (H - 10 * dm) * (1f - lsq) * (1f + 0.08f * lpress);
            float ww = lw * (1f + 0.07f * lpress);
            float top = (H - hh) / 2f, left = lcx - ww / 2f;
            if (ios) {
                // sorotan: kapsul gelap (lebih gelap dari bar) dengan garis tepi tipis
                pixelPaint.setStyle(Paint.Style.FILL);
                pixelPaint.setColor(Theme.IOS_DARK);
                pr.set(left, top, left + ww, top + hh);
                c.drawRoundRect(pr, hh / 2f, hh / 2f, pixelPaint);
                pixelPaint.setStyle(Paint.Style.STROKE);
                pixelPaint.setStrokeWidth(dm);
                pixelPaint.setColor(0x40FFFFFF);
                pr.inset(dm / 2f, dm / 2f);
                c.drawRoundRect(pr, hh / 2f, hh / 2f, pixelPaint);
                pixelPaint.setStyle(Paint.Style.FILL);
                return;
            }
            if (pixel) {
                pixelPaint.setColor(Theme.PRIMARY_CONT);
                pr.set(left, top, left + ww, top + hh);
                c.drawRoundRect(pr, hh / 2f, hh / 2f, pixelPaint);
                return;
            }

            // cahaya biru di bawah pil (dipotong mengikuti bentuk bar)
            c.save();
            c.clipPath(pill);
            float rx = ww * 0.9f, ry = hh * 0.7f;
            gm.setScale(rx, ry);
            gm.postTranslate(lcx, H / 2f);
            glowSh.setLocalMatrix(gm);
            glow.setShader(glowSh);
            float ga = Math.min(1f, 0.40f + 0.25f * pulse + 0.25f * lpress);
            glow.setAlpha(Math.round(255 * ga));
            c.drawRect(lcx - rx, H / 2f - ry, lcx + rx, H / 2f + ry, glow);
            c.restore();

            refr.draw(c, left, top, ww, hh);
            glass.draw(c, left, top, left + ww, top + hh, hh / 2f, 1f, lpress);
        }
    }
}
