package id.pintasan.ikon;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;

/** Tema "Pixel": permukaan tonal solid, warna biru Material, bentuk besar yang ekspresif. */
final class Theme {
    private Theme() { }

    static final int SURFACE = 0xFF111318;
    static final int CONTAINER = 0xFF1D2024;
    static final int CONTAINER_HI = 0xFF282A2F;
    static final int PRIMARY = 0xFFA8C8FF;
    static final int ON_PRIMARY = 0xFF003062;
    static final int PRIMARY_CONT = 0xFF00468C;
    static final int ON_PRIMARY_CONT = 0xFFD6E3FF;
    static final int SECONDARY_CONT = 0xFF3E4759;
    static final int ON_SECONDARY_CONT = 0xFFDAE2F9;
    static final int ON_SURFACE_VAR = 0xFFC4C6D0;

    static boolean isPixel(Context c) {
        return "pixel".equals(c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("theme", "glass"));
    }

    static GradientDrawable rect(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }
}
