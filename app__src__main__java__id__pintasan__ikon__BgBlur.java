package id.pintasan.ikon;

import android.graphics.Bitmap;

/** Blur lembut ala iOS: gambar dikecilkan lalu dikaburkan dengan box blur 3 kali (mendekati gaussian). */
final class BgBlur {
    private BgBlur() { }

    /** pct 0..100. Hasilnya bitmap kecil; ImageView memperbesarnya dengan halus. */
    static Bitmap blur(Bitmap src, int pct) {
        if (src == null || pct <= 0) return src;
        int w = Math.max(8, src.getWidth() / 8), h = Math.max(8, src.getHeight() / 8);
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true);
        int r = Math.max(1, Math.round(pct / 100f * Math.min(w, h) * 0.12f));
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        for (int i = 0; i < 3; i++) {
            box(px, tmp, w, h, r, true);
            box(tmp, px, w, h, r, false);
        }
        small.setPixels(px, 0, w, 0, 0, w, h);
        return small;
    }

    private static void box(int[] in, int[] out, int w, int h, int r, boolean horiz) {
        int lines = horiz ? h : w, len = horiz ? w : h;
        int stepIn = horiz ? 1 : w, stepLine = horiz ? w : 1;
        int div = 2 * r + 1;
        for (int l = 0; l < lines; l++) {
            int base = l * stepLine;
            long sa = 0, sr = 0, sg = 0, sb = 0;
            for (int k = -r; k <= r; k++) {
                int p = in[base + clamp(k, len) * stepIn];
                sa += p >>> 24; sr += (p >> 16) & 255; sg += (p >> 8) & 255; sb += p & 255;
            }
            for (int i = 0; i < len; i++) {
                out[base + i * stepIn] = ((int) (sa / div) << 24) | ((int) (sr / div) << 16)
                        | ((int) (sg / div) << 8) | (int) (sb / div);
                int add = in[base + clamp(i + r + 1, len) * stepIn];
                int rem = in[base + clamp(i - r, len) * stepIn];
                sa += (add >>> 24) - (rem >>> 24);
                sr += ((add >> 16) & 255) - ((rem >> 16) & 255);
                sg += ((add >> 8) & 255) - ((rem >> 8) & 255);
                sb += (add & 255) - (rem & 255);
            }
        }
    }

    private static int clamp(int i, int len) { return i < 0 ? 0 : (i >= len ? len - 1 : i); }
}
