package ru.negasni;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.view.animation.LinearInterpolator;

/**
 * The big round picture at the top of the screen.
 *  OFF   - a pale crescent moon (the app is switched off);
 *  WARN  - a coral moon (a permission is missing);
 *  WATCH - a softly breathing sun with a slowly turning dashed ring and "1 of 2" dots;
 *  HOLD  - a bright sun with rays and a ring that empties as the time runs out.
 */
final class OrbView extends View {

    static final int OFF = 0;
    static final int WARN = 1;
    static final int WATCH = 2;
    static final int HOLD = 3;

    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dashed = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ray = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint digits = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint caption = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path moon = new Path();
    private final Path cut = new Path();
    private final RectF oval = new RectF();
    private final Matrix matrix = new Matrix();

    private int mode = WATCH;
    private int streak;
    private int required = 2;
    private float fraction = 1f;
    private String countdown = "";
    private float seconds;
    private ValueAnimator animator;

    OrbView(Context c) {
        super(c);
        track.setStyle(Paint.Style.STROKE);
        dashed.setStyle(Paint.Style.STROKE);
        dashed.setStrokeCap(Paint.Cap.ROUND);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        ray.setStyle(Paint.Style.STROKE);
        ray.setStrokeCap(Paint.Cap.ROUND);
        digits.setTextAlign(Paint.Align.CENTER);
        digits.setTypeface(Ui.light());
        caption.setTextAlign(Paint.Align.CENTER);
        caption.setTypeface(Ui.medium());
        caption.setLetterSpacing(0.18f);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setMode(int m) {
        if (m != mode) {
            mode = m;
            rebuildShaders();
            invalidate();
        }
    }

    void setStreak(int count, int of) {
        if (count != streak || of != required) {
            streak = count;
            required = of;
            invalidate();
        }
    }

    void setHold(float fractionLeft, String text) {
        fraction = Math.max(0f, Math.min(1f, fractionLeft));
        countdown = text == null ? "" : text;
        invalidate();
    }

    // ---------------------------------------------------------------- animation

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        final long start = AnimationUtils.currentAnimationTimeMillis();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1000);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            seconds = (AnimationUtils.currentAnimationTimeMillis() - start) / 1000f;
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        updateAnimation();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateAnimation();
    }

    /** Animate only while the screen is actually visible: no battery spent in background. */
    private void updateAnimation() {
        if (animator == null) {
            return;
        }
        boolean visible = isShown() && getWindowVisibility() == VISIBLE;
        if (visible && animator.isPaused()) {
            animator.resume();
        } else if (!visible && !animator.isPaused()) {
            animator.pause();
        }
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rebuildShaders();
    }

    private float radius() {
        return Math.min(getWidth(), getHeight()) / 2f;
    }

    private float coreRadius() {
        return radius() * (mode == HOLD ? 0.47f : 0.44f);
    }

    private void rebuildShaders() {
        float r = radius();
        if (r <= 0) {
            return;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float rc = coreRadius();

        int g;
        switch (mode) {
            case OFF:
                g = Ui.MOON;
                break;
            case WARN:
                g = Ui.WARN;
                break;
            default:
                g = Ui.ORANGE;
        }
        int strong = mode == HOLD ? 205 : mode == WATCH ? 150 : 80;
        glow.setShader(new RadialGradient(cx, cy, r,
                new int[]{Ui.alpha(g, strong), Ui.alpha(g, strong / 3), Ui.alpha(g, 0)},
                new float[]{0.30f, 0.62f, 1f}, Shader.TileMode.CLAMP));

        // A soft corona hugging the disc.
        float haloR = rc * 1.42f;
        int haloColor = mode == HOLD ? Ui.AMBER : mode == WATCH ? Ui.ORANGE : g;
        int haloA = mode == HOLD ? 0x90 : mode == WATCH ? 0x6A : 0x30;
        halo.setShader(new RadialGradient(cx, cy, haloR,
                new int[]{Ui.alpha(haloColor, haloA), Ui.alpha(haloColor, haloA),
                        Ui.alpha(haloColor, haloA / 3), Ui.alpha(haloColor, 0)},
                new float[]{0f, rc / haloR, (rc / haloR + 1f) / 2f, 1f},
                Shader.TileMode.CLAMP));

        if (mode == HOLD) {
            core.setShader(new RadialGradient(cx - rc * 0.32f, cy - rc * 0.38f, rc * 1.55f,
                    new int[]{0xFFFFFBEB, 0xFFFFDB86, 0xFFFFA24D, 0xFFF0703A},
                    new float[]{0f, 0.36f, 0.76f, 1f}, Shader.TileMode.CLAMP));
        } else if (mode == WATCH) {
            core.setShader(new RadialGradient(cx - rc * 0.32f, cy - rc * 0.38f, rc * 1.55f,
                    new int[]{0xFFFFF4D9, 0xFFFFC870, 0xFFFF924B, 0xFFD45E30},
                    new float[]{0f, 0.36f, 0.76f, 1f}, Shader.TileMode.CLAMP));
        } else {
            int light = mode == WARN ? 0xFFFFE1DA : 0xFFF2F4FC;
            int dark = mode == WARN ? 0xFFE0705F : 0xFF8F9BC6;
            core.setShader(new RadialGradient(cx - rc * 0.45f, cy - rc * 0.35f, rc * 1.7f,
                    new int[]{light, dark}, null, Shader.TileMode.CLAMP));
            // Crescent = disc minus a shifted disc.
            moon.reset();
            moon.addCircle(cx, cy, rc, Path.Direction.CW);
            cut.reset();
            cut.addCircle(cx + rc * 0.46f, cy - rc * 0.30f, rc * 0.86f, Path.Direction.CW);
            moon.op(cut, Path.Op.DIFFERENCE);
        }

        SweepGradient sweep = new SweepGradient(cx, cy,
                new int[]{Ui.ORANGE, Ui.AMBER, Ui.GOLD, Ui.ORANGE}, null);
        matrix.setRotate(-90, cx, cy);
        sweep.setLocalMatrix(matrix);
        arc.setShader(sweep);
    }

    @Override
    protected void onDraw(Canvas c) {
        float r = radius();
        if (r <= 0) {
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float rc = coreRadius();
        float ringR = r * 0.86f;
        double tau = Math.PI * 2;

        // 1. Glow, breathing slowly while watching.
        float breathe;
        if (mode == WATCH) {
            breathe = 0.78f + 0.22f * (float) Math.sin(seconds * tau / 4.8);
        } else if (mode == HOLD) {
            breathe = 0.93f + 0.07f * (float) Math.sin(seconds * tau / 3.0);
        } else {
            breathe = 0.85f + 0.15f * (float) Math.sin(seconds * tau / 7.0);
        }
        glow.setAlpha((int) (255 * breathe));
        c.drawCircle(cx, cy, r, glow);

        // 2. Ring.
        track.setStrokeWidth(3 * d);
        track.setColor(mode == HOLD ? 0x1AFFFFFF : 0x10FFFFFF);
        c.drawCircle(cx, cy, ringR, track);
        if (mode == HOLD) {
            arc.setStrokeWidth(4.5f * d);
            oval.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR);
            float sweep = 360f * fraction;
            if (sweep > 0.5f) {
                c.drawArc(oval, -90, sweep, false, arc);
                double end = Math.toRadians(-90 + sweep);
                head.setColor(0xFFFFFFFF);
                head.setShadowLayer(6 * d, 0, 0, Ui.AMBER);
                c.drawCircle(cx + ringR * (float) Math.cos(end),
                        cy + ringR * (float) Math.sin(end), 4.2f * d, head);
            }
        } else if (mode == WATCH) {
            dashed.setStrokeWidth(2.4f * d);
            dashed.setColor(Ui.alpha(Ui.AMBER, 120));
            float dash = (float) (tau * ringR / 72);
            dashed.setPathEffect(new DashPathEffect(new float[]{dash * 0.18f, dash * 0.82f}, 0));
            c.save();
            c.rotate(seconds * 4f, cx, cy); // one turn every 90 s
            c.drawCircle(cx, cy, ringR, dashed);
            c.restore();
        }

        // 3. Rays around a holding sun.
        if (mode == HOLD) {
            ray.setStrokeWidth(3.2f * d);
            c.save();
            c.rotate(seconds * 3f, cx, cy);
            for (int i = 0; i < 16; i++) {
                boolean longRay = i % 2 == 0;
                float r1 = rc + r * 0.075f;
                float r2 = rc + r * (longRay ? 0.19f : 0.13f);
                double a = tau * i / 16;
                float cos = (float) Math.cos(a);
                float sin = (float) Math.sin(a);
                ray.setColor(Ui.alpha(Ui.GOLD, (int) ((longRay ? 220 : 140) * breathe)));
                c.drawLine(cx + r1 * cos, cy + r1 * sin, cx + r2 * cos, cy + r2 * sin, ray);
            }
            c.restore();
        }

        // 4. Core: sun or moon, with its corona.
        halo.setAlpha((int) (255 * Math.min(1f, breathe + 0.1f)));
        c.drawCircle(cx, cy, rc * 1.42f, halo);
        if (mode == HOLD || mode == WATCH) {
            c.drawCircle(cx, cy, rc, core);
        } else {
            shade.setColor(0x14FFFFFF);
            c.drawCircle(cx, cy, rc, shade); // the dark side of the moon
            c.drawPath(moon, core);
        }

        // 5. Content: countdown inside the sun, or "1 of 2" dots under it.
        if (mode == HOLD && !countdown.isEmpty()) {
            digits.setColor(0xF2401F04);
            digits.setTextSize(rc * 0.52f);
            Paint.FontMetrics fm = digits.getFontMetrics();
            float base = cy - (fm.ascent + fm.descent) / 2f - rc * 0.08f;
            c.drawText(countdown, cx, base, digits);
            caption.setColor(0xB3522A06);
            caption.setTextSize(rc * 0.14f);
            c.drawText("ОСТАЛОСЬ", cx, base + rc * 0.30f, caption);
        } else if (mode == WATCH && required > 0) {
            float y = cy + (rc + ringR) / 2f + r * 0.02f;
            float gap = 16 * d;
            float startX = cx - gap * (required - 1) / 2f;
            for (int i = 0; i < required; i++) {
                float x = startX + gap * i;
                if (i < streak) {
                    dot.setStyle(Paint.Style.FILL);
                    dot.setColor(Ui.GOLD);
                    dot.setShadowLayer(8 * d, 0, 0, Ui.AMBER);
                    c.drawCircle(x, y, 4.5f * d, dot);
                    dot.clearShadowLayer();
                } else {
                    dot.setStyle(Paint.Style.STROKE);
                    dot.setStrokeWidth(1.6f * d);
                    dot.setColor(Ui.alpha(Ui.AMBER, 150));
                    c.drawCircle(x, y, 4f * d, dot);
                }
            }
        }
    }
}
