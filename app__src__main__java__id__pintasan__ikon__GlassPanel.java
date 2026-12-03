package id.pintasan.ikon;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Latar kaca dengan refraksi: membelokkan potret latar di belakang view, lalu menimpanya dengan lapisan kaca. */
final class GlassPanel extends Drawable {
    private final View host;
    private final float radius;
    private final Glass glass;
    private final Refraction refr = new Refraction();
    private final int[] loc = new int[2], dl = new int[2];
    private int ver = -1;

    GlassPanel(View host, float radiusPx) {
        this.host = host;
        this.radius = radiusPx;
        this.glass = new Glass(host.getResources().getDisplayMetrics().density);
        Backdrop.register(host);
    }

    @Override
    public void draw(Canvas c) {
        if (Backdrop.capturing) return;
        Rect b = getBounds();
        float w = b.width(), h = b.height();
        if (w <= 2 || h <= 2) return;
        float rad = Math.min(radius, Math.min(w, h) / 2f);
        if (Backdrop.bmp != null) {
            if (ver != Backdrop.version) {
                refr.setSnapshot(Backdrop.bmp, Backdrop.SCALE);
                ver = Backdrop.version;
            }
            host.getLocationInWindow(loc);
            host.getRootView().getLocationInWindow(dl);
            refr.draw(c, b.left, b.top, w, h, rad, loc[0] - dl[0], loc[1] - dl[1]);
        }
        glass.draw(c, b.left, b.top, b.right, b.bottom, rad, 0.9f, 0f);
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
