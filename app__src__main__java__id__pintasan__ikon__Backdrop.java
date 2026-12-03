package id.pintasan.ikon;

import android.app.Activity;
import android.graphics.Bitmap;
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
    private static final ArrayList<WeakReference<View>> hosts = new ArrayList<>();
    private static final Paint paint = new Paint();

    static void register(View v) { hosts.add(new WeakReference<>(v)); }

    static void capture(Activity a) {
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
            int[] ids = {R.id.bgImage, R.id.scrim, R.id.aurora1, R.id.aurora2, R.id.aurora3};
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
            version++;
            Iterator<WeakReference<View>> it = hosts.iterator();
            while (it.hasNext()) {
                View h = it.next().get();
                if (h == null) it.remove(); else h.invalidate();
            }
        } catch (Throwable ignored) { }
    }
}
