package id.pintasan.ikon;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;

/**
 * Refraksi kaca: isi "lensa" diambil dari potret latar di belakangnya, lalu dibelokkan.
 * Android 13+: shader AGSL (tepi melengkung seperti lensa cembung + sedikit pelangi di tepi).
 * Android lama: pembesaran lembut (efek lup) tanpa AGSL.
 */
final class Refraction {
    private static final String SRC =
            "uniform shader img;\n"
            + "uniform float4 box;\n"
            + "uniform float rad;\n"
            + "half4 main(float2 fc) {\n"
            + "  float2 hs = box.zw * 0.5;\n"
            + "  float2 c = box.xy + hs;\n"
            + "  float2 p = fc - c;\n"
            + "  float r = rad;\n"
            + "  float2 q = abs(p) - (hs - float2(r));\n"
            + "  float d = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;\n"
            + "  float depth = clamp(-d / r, 0.0, 1.0);\n"
            + "  float rim = pow(1.0 - depth, 3.0);\n"
            + "  float2 n = normalize(float2(q.x > 0.0 ? sign(p.x) * q.x : 0.0,\n"
            + "                              q.y > 0.0 ? sign(p.y) * q.y : 0.0) + float2(0.0001));\n"
            + "  float2 base = c + p * (1.0 - 0.10 * depth);\n"
            + "  float2 pos = base - n * rim * r * 0.9;\n"
            + "  float ab = rim * r * 0.07;\n"
            + "  half4 g = img.eval(pos);\n"
            + "  half4 rr = img.eval(pos - n * ab);\n"
            + "  half4 bb = img.eval(pos + n * ab);\n"
            + "  return half4(rr.r, g.g, bb.b, g.a);\n"
            + "}\n";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix m = new Matrix();
    private BitmapShader bs;
    private Shader agsl;
    private float scale = 1f;
    private boolean ready;

    boolean ready() { return ready; }

    /** Potret latar di belakang bar; scale = ukuran potret dibanding ukuran bar asli. */
    void setSnapshot(Bitmap b, float s) {
        scale = s;
        bs = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        ready = true;
    }

    void draw(Canvas c, float l, float t, float w, float h) {
        draw(c, l, t, w, h, h / 2f, 0f, 0f);
    }

    /** rad = radius sudut; offX/offY = posisi view di dalam jendela (agar cocok dengan potret latar layar penuh). */
    void draw(Canvas c, float l, float t, float w, float h, float rad, float offX, float offY) {
        if (!ready) return;
        float r = Math.min(rad, Math.min(w, h) / 2f);
        m.setScale(1f / scale, 1f / scale);
        m.postTranslate(-offX, -offY);
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                bs.setLocalMatrix(m);
                if (agsl == null) agsl = Api33.create(bs);
                Api33.update(agsl, bs, l, t, w, h, r);
                paint.setShader(agsl);
                c.drawRoundRect(l, t, l + w, t + h, r, r, paint);
                return;
            } catch (Throwable ignored) { agsl = null; }
        }
        m.postScale(1.12f, 1.12f, l + w / 2f, t + h / 2f);
        bs.setLocalMatrix(m);
        paint.setShader(bs);
        c.drawRoundRect(l, t, l + w, t + h, r, r, paint);
    }

    @TargetApi(33)
    private static final class Api33 {
        static Shader create(BitmapShader bs) {
            RuntimeShader rt = new RuntimeShader(SRC);
            rt.setInputShader("img", bs);
            return rt;
        }

        static void update(Shader s, BitmapShader bs, float l, float t, float w, float h, float rad) {
            RuntimeShader rt = (RuntimeShader) s;
            rt.setInputShader("img", bs);
            rt.setFloatUniform("box", l, t, w, h);
            rt.setFloatUniform("rad", rad);
        }
    }
}
