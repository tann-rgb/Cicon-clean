package id.pintasan.ikon;

import android.graphics.Bitmap;

/** Menghapus latar polos yang tersambung ke pinggir gambar (tanpa internet, semuanya di HP). */
public final class BgRemover {
    private BgRemover() { }

    private static final int TOL = 44;

    private static int a(int c) { return (c >>> 24) & 0xFF; }
    private static int r(int c) { return (c >>> 16) & 0xFF; }
    private static int g(int c) { return (c >>> 8) & 0xFF; }
    private static int b(int c) { return c & 0xFF; }

    /** Mengembalikan gambar baru dengan latar transparan, atau null kalau tidak ada latar yang bisa dihapus. */
    public static Bitmap remove(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        if (w < 4 || h < 4) return null;
        int total = w * h;
        int[] px = new int[total];
        src.getPixels(px, 0, w, 0, 0, w, h);

        // warna latar = rata-rata sudut yang tidak transparan
        int[] corners = {px[0], px[w - 1], px[(h - 1) * w], px[total - 1]};
        long sr = 0, sg = 0, sb = 0;
        int n = 0;
        for (int c : corners) {
            if (a(c) > 200) { sr += r(c); sg += g(c); sb += b(c); n++; }
        }
        final boolean hasBg = n > 0;
        final int br = hasBg ? (int) (sr / n) : 0;
        final int bg = hasBg ? (int) (sg / n) : 0;
        final int bb = hasBg ? (int) (sb / n) : 0;
        final int tol2 = TOL * TOL;

        boolean[] gone = new boolean[total];
        int[] queue = new int[total];
        int qh = 0, qt = 0;

        // mulai dari semua piksel di pinggir
        for (int x = 0; x < w; x++) {
            qt = seed(px, gone, queue, qt, x, hasBg, br, bg, bb, tol2);
            qt = seed(px, gone, queue, qt, (h - 1) * w + x, hasBg, br, bg, bb, tol2);
        }
        for (int y = 0; y < h; y++) {
            qt = seed(px, gone, queue, qt, y * w, hasBg, br, bg, bb, tol2);
            qt = seed(px, gone, queue, qt, y * w + (w - 1), hasBg, br, bg, bb, tol2);
        }

        // sebar ke piksel tetangga yang warnanya mirip latar
        while (qh < qt) {
            int idx = queue[qh++];
            int x = idx % w, y = idx / w;
            if (x > 0) qt = seed(px, gone, queue, qt, idx - 1, hasBg, br, bg, bb, tol2);
            if (x < w - 1) qt = seed(px, gone, queue, qt, idx + 1, hasBg, br, bg, bb, tol2);
            if (y > 0) qt = seed(px, gone, queue, qt, idx - w, hasBg, br, bg, bb, tol2);
            if (y < h - 1) qt = seed(px, gone, queue, qt, idx + w, hasBg, br, bg, bb, tol2);
        }

        int removed = qt;
        if (removed == 0 || removed > total * 0.95) return null;

        int[] out = new int[total];
        for (int i = 0; i < total; i++) {
            if (gone[i]) { out[i] = 0; continue; }
            int c = px[i];
            // haluskan tepi: piksel yang bersebelahan dengan latar dibuat semi transparan
            if (hasBg) {
                int x = i % w, y = i / w;
                boolean edge = (x > 0 && gone[i - 1]) || (x < w - 1 && gone[i + 1])
                        || (y > 0 && gone[i - w]) || (y < h - 1 && gone[i + w]);
                if (edge) {
                    int dr = r(c) - br, dg = g(c) - bg, db = b(c) - bb;
                    double d = Math.sqrt(dr * dr + dg * dg + db * db);
                    if (d < 2 * TOL) {
                        int na = (int) Math.max(0, Math.min(255, 255 * (d - TOL) / TOL));
                        na = Math.min(na, a(c));
                        c = (na << 24) | (c & 0x00FFFFFF);
                    }
                }
            }
            out[i] = c;
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int seed(int[] px, boolean[] gone, int[] queue, int qt, int idx,
                            boolean hasBg, int br, int bg, int bb, int tol2) {
        if (gone[idx]) return qt;
        int c = px[idx];
        boolean like = a(c) < 24;
        if (!like && hasBg) {
            int dr = r(c) - br, dg = g(c) - bg, db = b(c) - bb;
            like = dr * dr + dg * dg + db * db <= tol2;
        }
        if (!like) return qt;
        gone[idx] = true;
        queue[qt] = idx;
        return qt + 1;
    }
}
