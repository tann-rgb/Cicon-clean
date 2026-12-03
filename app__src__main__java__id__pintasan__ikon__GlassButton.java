package id.pintasan.ikon;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Tombol bulat bergaya kaca cair, mengecil saat ditekan lalu membal kembali. */
public class GlassButton extends FrameLayout {
    private final float dm;
    private final Glass glass;
    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ImageView icon;
    private float press;
    private boolean pixel, ios;
    private final Refraction refr = new Refraction();
    private final int[] loc = new int[2], dl = new int[2];
    private int ver = -1;
    private ValueAnimator pressAnim;

    public GlassButton(Context c, AttributeSet a) {
        super(c, a);
        dm = c.getResources().getDisplayMetrics().density;
        glass = new Glass(dm);
        setWillNotDraw(false);
        setClickable(true);
        setFocusable(true);
        Backdrop.register(this);
        icon = new ImageView(c);
        icon.setColorFilter(0xFFFFFFFF);
        addView(icon, new LayoutParams(Math.round(26 * dm), Math.round(26 * dm), Gravity.CENTER));
    }

    public void setIos(boolean on) {
        ios = on;
        if (on) icon.setColorFilter(0xFFFFFFFF);
        invalidate();
    }

    public void setPixel(boolean on) {
        pixel = on;
        if (on) icon.setColorFilter(Theme.ON_PRIMARY_CONT);
        invalidate();
    }

    public void setIcon(int res) { icon.setImageResource(res); }

    private void animatePress(float target) {
        if (pressAnim != null) pressAnim.cancel();
        pressAnim = ValueAnimator.ofFloat(press, target);
        pressAnim.setDuration(160);
        pressAnim.addUpdateListener(an -> { press = (float) an.getAnimatedValue(); invalidate(); });
        pressAnim.start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                animate().cancel();
                animate().scaleX(0.9f).scaleY(0.9f).setDuration(120).start();
                animatePress(1f);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                animate().cancel();
                animate().scaleX(1f).scaleY(1f).setDuration(380)
                        .setInterpolator(new OvershootInterpolator(3f)).start();
                animatePress(0f);
                break;
            default:
                break;
        }
        return super.onTouchEvent(e);
    }

    @Override
    protected void onDraw(Canvas c) {
        float W = getWidth(), H = getHeight();
        float r = Math.min(W, H) / 2f;
        if (ios) {
            Backdrop.drawFrost(c, this, dm, dm, W - dm, H - dm, r - dm, base);
            base.setStyle(Paint.Style.FILL);
            base.setColor(press > 0.5f ? Theme.IOS_HI : Theme.IOS_FILL);
            c.drawCircle(W / 2f, H / 2f, r - dm, base);
            base.setStyle(Paint.Style.STROKE);
            base.setStrokeWidth(dm);
            base.setStrokeWidth(press > 0.5f ? 2 * dm : dm);
            base.setColor(press > 0.5f ? Theme.IOS_ACCENT : Theme.IOS_STROKE);
            c.drawCircle(W / 2f, H / 2f, r - dm, base);
            base.setStyle(Paint.Style.FILL);
            return;
        }
        if (pixel) {
            // bentuk kotak membulat yang berubah jadi bulat penuh saat ditekan
            float rad = 24 * dm + (r - 24 * dm) * press;
            base.setColor(Theme.PRIMARY_CONT);
            c.drawRoundRect(0, 0, W, H, rad, rad, base);
            return;
        }
        base.setColor(0x4D0B0F1A);
        c.drawCircle(W / 2f, H / 2f, r - dm, base);
        if (Backdrop.bmp != null) {
            if (ver != Backdrop.version) {
                refr.setSnapshot(Backdrop.bmp, Backdrop.SCALE);
                ver = Backdrop.version;
            }
            getLocationInWindow(loc);
            getRootView().getLocationInWindow(dl);
            refr.draw(c, dm, dm, W - 2 * dm, H - 2 * dm, r - dm, loc[0] - dl[0], loc[1] - dl[1]);
        }
        glass.draw(c, dm, dm, W - dm, H - dm, r - dm, 0.9f, press);
    }
}
