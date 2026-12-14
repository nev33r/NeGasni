package ru.negasni;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import java.util.Random;

/** The window background: a night sky with a few stars and a glow that follows the state. */
final class SkyDrawable extends Drawable {

    private static final int STARS = 90;

    private final float density;
    private final Paint sky = new Paint();
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] sx = new float[STARS];
    private final float[] sy = new float[STARS];
    private final float[] sr = new float[STARS];
    private final int[] sa = new int[STARS];
    private int glowColor = Ui.AMBER;
    private int glowAlpha = 46;

    SkyDrawable(float density) {
        this.density = density;
        Random r = new Random(20261214L);
        for (int i = 0; i < STARS; i++) {
            sx[i] = r.nextFloat();
            sy[i] = (float) Math.pow(r.nextFloat(), 1.6); // denser near the top
            sr[i] = (0.5f + r.nextFloat() * r.nextFloat() * 1.3f) * density;
            sa[i] = 40 + r.nextInt(150);
        }
        star.setColor(0xFFFFFFFF);
    }

    /** OrbView modes: OFF / WARN / WATCH / HOLD. */
    void setMode(int mode) {
        int color;
        int a;
        switch (mode) {
            case OrbView.OFF:
                color = Ui.MOON;
                a = 30;
                break;
            case OrbView.WARN:
                color = Ui.WARN;
                a = 40;
                break;
            case OrbView.HOLD:
                color = Ui.AMBER;
                a = 78;
                break;
            default:
                color = Ui.AMBER;
                a = 46;
        }
        if (color != glowColor || a != glowAlpha) {
            glowColor = color;
            glowAlpha = a;
            updateShaders(getBounds());
            invalidateSelf();
        }
    }

    @Override
    protected void onBoundsChange(Rect b) {
        updateShaders(b);
    }

    private void updateShaders(Rect b) {
        if (b.isEmpty()) {
            return;
        }
        sky.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                new int[]{Ui.BG_TOP, Ui.BG_MID, Ui.BG_BOTTOM}, new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        float cx = b.exactCenterX();
        float cy = b.top + 300 * density;
        float radius = Math.max(b.width() * 1.05f, 420 * density);
        glow.setShader(new RadialGradient(cx, cy, radius,
                new int[]{Ui.alpha(glowColor, glowAlpha), Ui.alpha(glowColor, glowAlpha / 3), 0},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        c.drawRect(b, sky);
        c.drawRect(b, glow);
        float h = Math.min(b.height(), 1100 * density);
        for (int i = 0; i < STARS; i++) {
            float y = b.top + sy[i] * h;
            // Stars fade out towards the lower part of the sky.
            float fade = 1f - (y - b.top) / h;
            star.setAlpha((int) (sa[i] * fade));
            c.drawCircle(b.left + sx[i] * b.width(), y, sr[i], star);
        }
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
