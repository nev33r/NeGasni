package ru.negasni;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;

/** A soft, glowing on/off switch in the app's sunrise colours. */
final class PillSwitch extends View {

    interface OnChange {
        void changed(boolean on);
    }

    private final Paint off = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint on = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float d;
    private final float w;
    private final float h;
    private boolean checked;
    private float pos;
    private ValueAnimator anim;
    private OnChange listener;

    PillSwitch(Context c, boolean big) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        w = (big ? 60 : 52) * d;
        h = (big ? 34 : 30) * d;
        off.setColor(Ui.OFF_TRACK);
        knob.setShadowLayer(3 * d, 0, 1.5f * d, 0x66000000);
        setClickable(true);
        setFocusable(true);
    }

    void setOnChange(OnChange l) {
        listener = l;
    }

    boolean isChecked() {
        return checked;
    }

    /** Change the state without telling the listener (used when the screen refreshes). */
    void setChecked(boolean value, boolean animate) {
        if (value == checked && anim == null) {
            pos = value ? 1f : 0f;
            invalidate();
            return;
        }
        checked = value;
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        float target = value ? 1f : 0f;
        if (!animate || !isAttachedToWindow()) {
            pos = target;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(pos, target);
        anim.setDuration(220);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            pos = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        setChecked(!checked, true);
        if (listener != null) {
            listener.changed(checked);
        }
        return true;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        // A little room around the track for the knob's shadow and a bigger touch target.
        setMeasuredDimension(Math.round(w + 8 * d), Math.round(Math.max(h + 8 * d, 44 * d)));
    }

    @Override
    protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        float left = (nw - w) / 2f;
        float top = (nh - h) / 2f;
        on.setShader(new LinearGradient(left, top, left + w, top + h,
                new int[]{Ui.GOLD, Ui.AMBER, Ui.ORANGE}, null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        float left = (getWidth() - w) / 2f;
        float top = (getHeight() - h) / 2f;
        rect.set(left, top, left + w, top + h);
        float r = h / 2f;
        c.drawRoundRect(rect, r, r, off);
        on.setAlpha(Math.round(255 * pos));
        c.drawRoundRect(rect, r, r, on);

        float kr = r - 3.5f * d;
        float kx = left + r + (w - 2 * r) * pos;
        knob.setColor(Ui.blend(0xFFB9C1DA, 0xFFFFFFFF, pos));
        c.drawCircle(kx, top + r, kr, knob);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(checked);
    }
}
