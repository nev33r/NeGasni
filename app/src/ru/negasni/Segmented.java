package ru.negasni;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A row of choices, one of them highlighted: "1 мин · 5 мин · 15 мин · 30 мин · 1 час". */
final class Segmented extends LinearLayout {

    interface OnPick {
        void pick(int index);
    }

    private final TextView[] items;
    private int selected = -1;

    Segmented(Context c, String[] labels, int initial, OnPick onPick) {
        super(c);
        setOrientation(HORIZONTAL);
        int pad = Ui.dp(c, 4);
        setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable bg = Ui.rounded(Ui.SUNKEN, Ui.dp(c, 18));
        bg.setStroke(Ui.dp(c, 1), Ui.CARD_STROKE);
        setBackground(bg);

        items = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView t = Ui.text(c, labels[i], 14, Ui.TEXT2, Ui.medium());
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(0, Ui.dp(c, 11), 0, Ui.dp(c, 11));
            final int index = i;
            t.setOnClickListener(v -> {
                if (index != selected) {
                    select(index);
                    onPick.pick(index);
                }
            });
            addView(t, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
            items[i] = t;
        }
        select(initial);
    }

    void select(int index) {
        if (index == selected) {
            return;
        }
        selected = index;
        float radius = Ui.dp(getContext(), 14);
        for (int i = 0; i < items.length; i++) {
            TextView t = items[i];
            boolean on = i == index;
            t.setTextColor(on ? Ui.ON_ACCENT : Ui.TEXT2);
            t.setBackground(on ? Ui.accentGradient(radius)
                    : Ui.ripple(null, radius));
            t.setSelected(on);
        }
    }
}
