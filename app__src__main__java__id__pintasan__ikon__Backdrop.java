package id.pintasan.ikon;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;

/**
 * Potret latar layar penuh (gambar latar + scrim + cahaya aurora), tanpa isi layar.
 * Semua panel kaca membelokkan potret ini, jadi tidak ada bayangan ganda dari teks atau ikon.
 */
final class Backdrop {
    private Backdrop() { }

    static Bitmap bmp;
    static final float SCALE = 0.3f;
    static int version;
    static boolean capturing;
    static String error;
    static Bitmap blurBmp;
    static float blurScale = 1f;
    private static final ArrayList<WeakReference<View>> hosts = new ArrayList<>();
    private static final Paint paint = new Paint();

    static void register(View v) { hosts.add(new WeakReference<>(v)); }

    /** Menggambar latar yang sudah dikaburkan ke dalam bentuk rounded-rect (untuk panel tema Blur). */
    static void drawFrost(Canvas c, View host, float l, float t, float r, float b, float rad, Paint paint) {
        if (blurBmp == null) return;
        int[] a = new int[2], d = new int[2];
        host.getLocationInWindow(a);
        host.getRootView().getLocationInWindow(d);
        BitmapShader sh = new BitmapShader(blurBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(1f / blurScale, 1f / blurScale);
        m.postTranslate(-(a[0] - d[0]), -(a[1] - d[1]));
        sh.setLocalMatrix(m);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(sh);
        c.drawRoundRect(l, t, r, b, rad, rad, paint);
        paint.setShader(null);
    }

    /** frostPct > 0: buat juga versi buram latar (tema Blur). */
    static void capture(Activity a, int frostPct, View... hide) {
        View decor = a.getWindow().getDecorView();
        int W = decor.getWidth(), H = decor.getHeight();
        if (W == 0 || H == 0) return;
        try {
            int bw = Math.max(1, Math.round(W * SCALE)), bh = Math.max(1, Math.round(H * SCALE));
            if (bmp == null || bmp.getWidth() != bw || bmp.getHeight() != bh) {
                bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            } else {
                bmp.eraseColor(0);
            }
            Canvas c = new Canvas(bmp);
            c.scale(SCALE, SCALE);
            int[] dl = new int[2], l = new int[2];
            decor.getLocationInWindow(dl);
            int[] layers = {R.id.bgImage, R.id.scrim, R.id.aurora1, R.id.aurora2, R.id.aurora3};
            int[] ids = layers;
            if (frostPct > 0) {
                // tema Blur: seluruh isi layar ikut dipotret (daftar yang bergulir di bawah panel), kecuali panel itu sendiri
                float[] old = new float[hide.length];
                for (int i = 0; i < hide.length; i++) { old[i] = hide[i].getAlpha(); hide[i].setAlpha(0f); }
                capturing = true;
                try { decor.draw(c); } catch (Throwable t) { error = String.valueOf(t); } finally {
                    capturing = false;
                    for (int i = 0; i < hide.length; i++) hide[i].setAlpha(old[i]);
                }
                if (hasContent(bmp)) {
                    ids = new int[0];
                } else {
                    // cadangan: gambar lapisan latar dan halaman satu per satu
                    bmp.eraseColor(0);
                    ids = new int[]{R.id.bgImage, R.id.scrim, R.id.aurora1, R.id.aurora2, R.id.aurora3,
                            R.id.pageApps, R.id.pageIcons, R.id.pageGallery};
                }
            }
            for (int id : ids) {
                View v = a.findViewById(id);
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                v.getLocationInWindow(l);
                c.save();
                c.translate(l[0] - dl[0], l[1] - dl[1]);
                if (id == R.id.scrim) {
                    Drawable bg = v.getBackground();
                    paint.setColor(bg instanceof ColorDrawable ? ((ColorDrawable) bg).getColor() : 0xFF0B0E16);
                    paint.setAlpha(Math.round(255 * v.getAlpha()));
                    c.drawRect(0, 0, v.getWidth(), v.getHeight(), paint);
                } else {
                    v.draw(c);
                }
                c.restore();
            }
            if (frostPct > 0) {
                blurBmp = BgBlur.blur(bmp, frostPct);
                blurScale = blurBmp.getWidth() / (float) W;
            } else {
                blurBmp = null;
            }
            version++;
            Iterator<WeakReference<View>> it = hosts.iterator();
            while (it.hasNext()) {
                View h = it.next().get();
                if (h == null) it.remove(); else h.invalidate();
            }
        } catch (Throwable t) {
            error = String.valueOf(t);
        }
    }

    private static boolean hasContent(Bitmap b) {
        for (int i = 1; i < 6; i++) {
            for (int j = 1; j < 6; j++) {
                if ((b.getPixel(b.getWidth() * i / 6, b.getHeight() * j / 6) >>> 24) > 8) return true;
            }
        }
        return false;
    }
}
