package id.pintasan.ikon;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Panel tema Blur: latar di belakangnya benar-benar dikaburkan (intensitas diatur pengguna), lalu diberi warna asap dan garis tepi. */
final class FrostPanel extends Drawable {
    private final View host;
    private final float radius;
    private final int fill;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dm;

    FrostPanel(View host, float radiusPx, int fill) {
        this.host = host;
        this.radius = radiusPx;
        this.fill = fill;
        this.dm = host.getResources().getDisplayMetrics().density;
        Backdrop.register(host);
    }

    @Override
    public void draw(Canvas c) {
        if (Backdrop.capturing) return;
        Rect b = getBounds();
        float w = b.width(), h = b.height();
        if (w <= 2 || h <= 2) return;
        float rad = Math.min(radius, Math.min(w, h) / 2f);
        Backdrop.drawFrost(c, host, b.left, b.top, b.right, b.bottom, rad, p);
        p.setStyle(Paint.Style.FILL);
        // kalau blur belum tersedia, isian dipekatkan agar teks tetap terbaca
        p.setColor(Backdrop.blurBmp == null ? ((fill & 0x00FFFFFF) | 0xB8000000) : fill);
        c.drawRoundRect(b.left, b.top, b.right, b.bottom, rad, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dm);
        p.setColor(Theme.IOS_STROKE);
        c.drawRoundRect(b.left + dm / 2f, b.top + dm / 2f, b.right - dm / 2f, b.bottom - dm / 2f, rad, rad, p);
        p.setStyle(Paint.Style.FILL);
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
