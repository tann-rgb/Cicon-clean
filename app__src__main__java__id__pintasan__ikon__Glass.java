package id.pintasan.ikon;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/** Menggambar "kaca cair": isi bening, kilau atas, pantulan bawah, cahaya tepi, dan glint. */
public class Glass {
    private final float dm;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hi = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LinearGradient fillSh, topSh, botSh, rimSh, glintSh;
    private final Matrix m = new Matrix();
    private final Path clip = new Path();
    private final RectF r = new RectF();

    public Glass(float density) {
        dm = density;
        fillSh = new LinearGradient(0, 0, 0, 1, 0x2EFFFFFF, 0x12FFFFFF, Shader.TileMode.CLAMP);
        topSh = new LinearGradient(0, 0, 0, 1, 0x14FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        botSh = new LinearGradient(0, 0, 0, 1, 0x00FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        rimSh = new LinearGradient(0, 0, 1, 1,
                new int[]{0x66FFFFFF, 0x1AFFFFFF, 0x4DFFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        glintSh = new LinearGradient(0, 0, 1, 0,
                new int[]{0x00FFFFFF, 0xD9FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.3f * dm);
        wash.setColor(0xFFFFFFFF);
    }

    public void draw(Canvas c, float l, float t, float rt, float b, float radius, float strength, float press) {
        float w = rt - l, h = b - t;
        if (w <= 2 || h <= 2) return;
        int a = Math.max(0, Math.min(255, Math.round(255 * strength)));
        r.set(l, t, rt, b);

        // isi kaca
        m.setScale(1, h);
        m.postTranslate(0, t);
        fillSh.setLocalMatrix(m);
        fill.setShader(fillSh);
        fill.setAlpha(a);
        c.drawRoundRect(r, radius, radius, fill);
        if (press > 0.01f) {
            wash.setAlpha(Math.round(46 * press * strength));
            c.drawRoundRect(r, radius, radius, wash);
        }

        // kilau atas dan pantulan bawah
        clip.reset();
        clip.addRoundRect(r, radius, radius, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        m.setScale(1, h * 0.5f);
        m.postTranslate(0, t);
        topSh.setLocalMatrix(m);
        hi.setShader(topSh);
        hi.setAlpha(a);
        c.drawRect(l, t, rt, t + h * 0.5f, hi);
        m.setScale(1, h * 0.4f);
        m.postTranslate(0, b - h * 0.4f);
        botSh.setLocalMatrix(m);
        hi.setShader(botSh);
        hi.setAlpha(a);
        c.drawRect(l, b - h * 0.4f, rt, b, hi);
        c.restore();

        // cahaya tepi
        float sw = rim.getStrokeWidth() / 2f;
        r.set(l + sw, t + sw, rt - sw, b - sw);
        m.setScale(w, h);
        m.postTranslate(l, t);
        rimSh.setLocalMatrix(m);
        rim.setShader(rimSh);
        rim.setAlpha(a);
        c.drawRoundRect(r, Math.max(0f, radius - sw), Math.max(0f, radius - sw), rim);

        // glint tipis di dekat tepi atas
        if (false && h > 18 * dm) { // kilau tipis dimatikan
            float gw = w * 0.56f, gh = 2.2f * dm;
            float gl = l + (w - gw) / 2f, gt = t + 3.2f * dm;
            m.setScale(gw, 1);
            m.postTranslate(gl, 0);
            glintSh.setLocalMatrix(m);
            glint.setShader(glintSh);
            glint.setAlpha(a);
            r.set(gl, gt, gl + gw, gt + gh);
            c.drawRoundRect(r, gh / 2f, gh / 2f, glint);
        }
    }
}
