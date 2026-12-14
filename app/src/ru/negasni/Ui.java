package ru.negasni;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.widget.TextView;

/** Design tokens and small drawable factories: one place for the look of the app. */
final class Ui {

    // Night sky
    static final int BG_TOP = 0xFF060A15;
    static final int BG_MID = 0xFF0C1326;
    static final int BG_BOTTOM = 0xFF111A33;

    // Surfaces
    static final int CARD = 0xE6131A30;
    static final int CARD_STROKE = 0x16FFFFFF;
    static final int SUNKEN = 0xFF0B1124;
    static final int DIVIDER = 0x0FFFFFFF;

    // Text
    static final int TEXT = 0xFFF6F1E7;
    static final int TEXT2 = 0xFFA5ADC4;
    static final int TEXT3 = 0xFF6C7594;

    // Sunrise accent
    static final int AMBER = 0xFFFFC66E;
    static final int ORANGE = 0xFFFF8F4E;
    static final int GOLD = 0xFFFFE3A1;
    static final int ON_ACCENT = 0xFF221404;

    // States
    static final int GOOD = 0xFF66E3B4;
    static final int WARN = 0xFFFF8C7C;
    static final int MOON = 0xFF8C9CFF;
    static final int OFF_TRACK = 0xFF29324F;

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, a)) << 24);
    }

    static int blend(int from, int to, float t) {
        float u = 1f - t;
        return Color.argb(
                Math.round(Color.alpha(from) * u + Color.alpha(to) * t),
                Math.round(Color.red(from) * u + Color.red(to) * t),
                Math.round(Color.green(from) * u + Color.green(to) * t),
                Math.round(Color.blue(from) * u + Color.blue(to) * t));
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    static Typeface light() {
        return Typeface.create("sans-serif-light", Typeface.NORMAL);
    }

    static Typeface regular() {
        return Typeface.create("sans-serif", Typeface.NORMAL);
    }

    static TextView text(Context c, CharSequence s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setIncludeFontPadding(true);
        return t;
    }

    static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static GradientDrawable card(Context c) {
        GradientDrawable g = rounded(CARD, dp(c, 26));
        g.setStroke(dp(c, 1), CARD_STROKE);
        return g;
    }

    static GradientDrawable accentGradient(float radiusPx) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{GOLD, AMBER, ORANGE});
        g.setCornerRadius(radiusPx);
        return g;
    }

    static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** Ripple on top of a background, clipped to the given rounded shape. */
    static Drawable ripple(Drawable content, float radiusPx) {
        return new RippleDrawable(ColorStateList.valueOf(0x24FFFFFF), content,
                rounded(Color.WHITE, radiusPx));
    }

    /** Set text only when it changed (the screen refreshes twice a second). */
    static void setText(TextView t, CharSequence s) {
        if (!s.toString().contentEquals(t.getText())) {
            t.setText(s);
        }
    }
}
