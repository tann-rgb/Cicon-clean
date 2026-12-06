package id.pintasan.ikon;

import android.graphics.Bitmap;

/** Ikon berwarna satu (tinted/monokrom): terang-gelap gambar dipetakan ke gradasi satu warna, transparansi tetap. */
final class Tint {
    private Tint() { }

    static Bitmap apply(Bitmap src, int color) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        float lo = 255f, hi = 0f;
        for (int p : px) {
            if ((p >>> 24) < 128) continue;
            float l = lum(p);
            if (l < lo) lo = l;
            if (l > hi) hi = l;
        }
        boolean flat = hi - lo < 20f;
        int cr = (color >> 16) & 255, cg = (color >> 8) & 255, cb = color & 255;
        // gelap = warna yang digelapkan, terang = warna yang dipucatkan
        int dr = Math.round(cr * 0.30f), dg = Math.round(cg * 0.30f), db = Math.round(cb * 0.30f);
        int lr = Math.round(cr * 0.45f + 255 * 0.55f), lg = Math.round(cg * 0.45f + 255 * 0.55f),
                lb = Math.round(cb * 0.45f + 255 * 0.55f);
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int a = p >>> 24;
            if (a == 0) continue;
            float l = lum(p);
            float t = flat ? l / 255f : Math.max(0f, Math.min(1f, (l - lo) / (hi - lo)));
            int r = Math.round(dr + (lr - dr) * t), g = Math.round(dg + (lg - dg) * t), b = Math.round(db + (lb - db) * t);
            px[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    private static float lum(int p) {
        return 0.299f * ((p >> 16) & 255) + 0.587f * ((p >> 8) & 255) + 0.114f * (p & 255);
    }
}
