package ru.negasni;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * The whole main screen, built in code. It knows nothing about services or settings:
 * MainActivity gives it a UiState to show and receives user actions through Actions.
 * (So it can also be rendered on a computer for screenshots.)
 */
final class MainScreen {

    static final int P_OVERLAY = 0;
    static final int P_NOTIF = 1;
    static final int P_BATTERY = 2;
    static final int P_AUTOSTART = 3;
    static final int P_BACKGROUND = 4;
    static final int P_WRITE = 5;

    interface Actions {
        void setEnabled(boolean on);

        /** The big button: "Не гасить N минут" / "Выключить сейчас" / "Выдать разрешение". */
        void primary();

        void pickDuration(int minutes);

        void pickWindow(int seconds);

        void setVibrate(boolean on);

        void setFallback(boolean on);

        void openPermission(int which);

        /** How many dim taps in a row turn the mode on: 2 or 3. */
        void pickTaps(int n);

        /** Copy the journal to the clipboard (to send it to whoever helps). */
        void copyLog();
    }

    /** How many journal lines the screen shows (the copy has all of them). */
    private static final int LOG_LINES = 12;

    private static final int ST_OK = 0;
    private static final int ST_MISSING = 1;
    private static final int ST_CHECK = 2;
    private static final int ST_OPTIONAL = 3;

    private final Context c;
    private final Actions actions;
    private final FrameLayout root;
    private final SkyDrawable sky;
    private final LinearLayout col;

    private OrbView orb;
    private TextView title;
    private TextView subtitle;
    private TextView primary;
    private int primaryStyle = -1;
    private PillSwitch master;
    private ImageView masterIcon;
    private TextView masterSub;
    private Segmented durationSeg;
    private Segmented windowSeg;
    private Segmented tapsSeg;
    private TextView stepTwo;
    private TextView dDim;
    private TextView dLog;
    private TextView windowHint;
    private PillSwitch vibSwitch;
    private PillSwitch fallbackSwitch;
    private TextView permBadge;
    private final ImageView[] permIcon = new ImageView[6];
    private final TextView[] permState = new TextView[6];
    private TextView dTimeout;
    private TextView dWindow;
    private TextView dStreak;
    private TextView dLast;
    private TextView stepThree;

    MainScreen(Context context, Actions a, UiState s) {
        c = context;
        actions = a;
        root = new FrameLayout(c);
        sky = new SkyDrawable(c.getResources().getDisplayMetrics().density);
        root.setBackground(sky);

        ScrollView scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(6), dp(20), dp(36));
        scroll.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildHero(s);
        buildMaster(s);
        buildSettings(s);
        buildPermissions();
        buildDiagnostics();
        buildHowItWorks();

        TextView footer = Ui.text(c, "Не гасни · версия 1.3", 12, Ui.TEXT3, Ui.regular());
        footer.setGravity(Gravity.CENTER);
        col.addView(footer, lp(-1, -2, 28, 0));

        bind(s);
    }

    View root() {
        return root;
    }

    // ================================================================ building

    private void buildHero(UiState s) {
        TextView brand = Ui.text(c, "НЕ ГАСНИ", 12, Ui.TEXT3, Ui.medium());
        brand.setLetterSpacing(0.34f);
        brand.setGravity(Gravity.CENTER);
        col.addView(brand, lp(-1, -2, 14, 0));

        orb = new OrbView(c);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(dp(268), dp(268));
        olp.gravity = Gravity.CENTER_HORIZONTAL;
        olp.topMargin = dp(4);
        col.addView(orb, olp);

        title = Ui.text(c, "", 29, Ui.TEXT, Ui.medium());
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(-0.01f);
        col.addView(title, lp(-1, -2, 0, 0));

        subtitle = Ui.text(c, "", 15.5f, Ui.TEXT2, Ui.regular());
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setLineSpacing(dp(3), 1f);
        subtitle.setMinLines(3);
        subtitle.setPadding(dp(10), 0, dp(10), 0);
        col.addView(subtitle, lp(-1, -2, 8, 0));

        primary = Ui.text(c, "", 17, Ui.ON_ACCENT, Ui.medium());
        primary.setGravity(Gravity.CENTER);
        primary.setOnClickListener(v -> actions.primary());
        col.addView(primary, lp(-1, 58, 20, 0));
    }

    private void buildMaster(UiState s) {
        LinearLayout card = card(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(12), dp(8), dp(12));

        masterIcon = iconBadge(R.drawable.ic_power, Ui.AMBER);
        card.addView(masterIcon, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(c, "Автоматический режим", 16.5f, Ui.TEXT, Ui.medium()));
        masterSub = Ui.text(c, "", 13.5f, Ui.TEXT2, Ui.regular());
        masterSub.setLineSpacing(dp(1), 1f);
        texts.addView(masterSub, lp(-1, -2, 2, 0));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.setMarginStart(dp(14));
        tlp.setMarginEnd(dp(4));
        card.addView(texts, tlp);

        master = new PillSwitch(c, true);
        master.setChecked(s.enabled, false);
        master.setContentDescription("Автоматический режим");
        master.setOnChange(on -> actions.setEnabled(on));
        card.addView(master);
        card.setOnClickListener(v -> master.performClick());
        card.setBackground(Ui.ripple(Ui.card(c), dp(26)));
        col.addView(card, lp(-1, -2, 14, 0));
    }

    private void buildSettings(UiState s) {
        col.addView(sectionLabel("НАСТРОЙКИ"));
        LinearLayout card = card(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(18), dp(16), dp(8));

        card.addView(Ui.text(c, "Сколько не гасить экран", 15, Ui.TEXT, Ui.medium()));
        durationSeg = new Segmented(c, Prefs.DURATION_LABELS,
                Prefs.indexOf(Prefs.DURATIONS_MIN, s.durationMin, 3),
                i -> actions.pickDuration(Prefs.DURATIONS_MIN[i]));
        card.addView(durationSeg, lp(-1, -2, 10, 0));

        card.addView(Ui.text(c, "Сколько раз коснуться", 15, Ui.TEXT, Ui.medium()),
                lp(-1, -2, 20, 0));
        tapsSeg = new Segmented(c, Prefs.TAPS_LABELS,
                Prefs.indexOf(Prefs.TAPS_VALUES, s.required, 0),
                i -> actions.pickTaps(Prefs.TAPS_VALUES[i]));
        card.addView(tapsSeg, lp(-1, -2, 10, 0));
        TextView tapsHint = Ui.text(c, "3 раза — реже включается случайно, но дольше ждать.",
                13, Ui.TEXT3, Ui.regular());
        tapsHint.setLineSpacing(dp(2), 1f);
        card.addView(tapsHint, lp(-1, -2, 8, 0));

        card.addView(Ui.text(c, "Окно затемнения", 15, Ui.TEXT, Ui.medium()), lp(-1, -2, 20, 0));
        windowSeg = new Segmented(c, Prefs.WINDOW_LABELS,
                Prefs.indexOf(Prefs.WINDOWS_S, s.windowS, 0),
                i -> actions.pickWindow(Prefs.WINDOWS_S[i]));
        card.addView(windowSeg, lp(-1, -2, 10, 0));
        windowHint = Ui.text(c, "", 13, Ui.TEXT3, Ui.regular());
        windowHint.setLineSpacing(dp(2), 1f);
        card.addView(windowHint, lp(-1, -2, 8, 6));

        card.addView(divider(), lp(-1, 1, 10, 0));
        vibSwitch = new PillSwitch(c, false);
        vibSwitch.setChecked(s.vibrate, false);
        vibSwitch.setOnChange(on -> actions.setVibrate(on));
        card.addView(switchRow(R.drawable.ic_vibrate, "Вибрация при включении",
                "Два коротких толчка, когда экран перестаёт гаснуть", vibSwitch));
        card.addView(divider(), lp(-1, 1, 0, 0));
        fallbackSwitch = new PillSwitch(c, false);
        fallbackSwitch.setChecked(s.fallback, false);
        fallbackSwitch.setOnChange(on -> actions.setFallback(on));
        card.addView(switchRow(R.drawable.ic_hourglass, "Запасной способ",
                "На время режима поднимать «Тайм-аут экрана». Включайте, только если экран "
                        + "всё равно гаснет", fallbackSwitch));
        col.addView(card, lp(-1, -2, 0, 0));
    }

    private void buildPermissions() {
        LinearLayout header = new LinearLayout(c);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = sectionLabelText("РАЗРЕШЕНИЯ");
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        permBadge = Ui.text(c, "", 12.5f, Ui.GOOD, Ui.medium());
        permBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        header.addView(permBadge);
        col.addView(header, lp(-1, -2, 30, 10));

        LinearLayout card = card(LinearLayout.VERTICAL);
        card.setPadding(0, dp(6), 0, dp(6));
        String[][] rows = {
                {"Поверх других приложений", "Обязательно: видеть касания и держать экран"},
                {"Уведомления", "Чтобы Android не выгружал приложение"},
                {"Батарея без ограничений", "Чтобы система не усыпляла слежение"},
                {"Автозапуск vivo", "Включите вручную — проверить его нельзя"},
                {"Работа в фоне vivo", "«Высокое энергопотребление в фоне»"},
                {"Изменение системных настроек", "Только для запасного способа"},
        };
        int[] icons = {R.drawable.ic_layers, R.drawable.ic_bell, R.drawable.ic_battery,
                R.drawable.ic_restart, R.drawable.ic_bolt, R.drawable.ic_sliders};
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) {
                card.addView(divider(), lp(-1, 1, 0, 0, 76, 16));
            }
            card.addView(permissionRow(i, icons[i], rows[i][0], rows[i][1]));
        }
        col.addView(card, lp(-1, -2, 0, 0));
    }

    private void buildDiagnostics() {
        col.addView(sectionLabel("ЧТО ВИДИТ ПРИЛОЖЕНИЕ"));
        LinearLayout card = card(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(10), dp(18), dp(12));
        dTimeout = kvRow(card, "Тайм-аут экрана");
        dDim = kvRow(card, "Экран темнеет");
        dWindow = kvRow(card, "Засчитывается пауза");
        dStreak = kvRow(card, "Касаний подряд");
        dLast = Ui.text(c, "", 13.5f, Ui.TEXT2, Ui.regular());
        dLast.setLineSpacing(dp(2), 1f);
        TextView lastLabel = Ui.text(c, "Последнее событие", 13.5f, Ui.TEXT3, Ui.regular());
        card.addView(lastLabel, lp(-1, -2, 10, 0));
        card.addView(dLast, lp(-1, -2, 3, 0));

        card.addView(divider(), lp(-1, 1, 14, 4));
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, "Журнал", 13.5f, Ui.TEXT3, Ui.regular()),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView copy = Ui.text(c, "Скопировать", 13.5f, Ui.AMBER, Ui.medium());
        copy.setPadding(dp(12), dp(8), dp(12), dp(8));
        copy.setBackground(Ui.ripple(null, dp(18)));
        copy.setOnClickListener(v -> actions.copyLog());
        head.addView(copy);
        card.addView(head, lp(-1, -2, 0, 0, 0, -12));
        dLog = Ui.text(c, "", 12.5f, Ui.TEXT2, Ui.regular());
        dLog.setLineSpacing(dp(3), 1f);
        dLog.setFontFeatureSettings("tnum");
        card.addView(dLog, lp(-1, -2, 2, 0));
        TextView logNote = Ui.text(c, "Здесь видно, почему экран перестал гаснуть и какие были "
                + "паузы между касаниями. Если режим включается сам, скопируйте журнал и "
                + "пришлите тому, кто помогает с настройкой.", 12, Ui.TEXT3, Ui.regular());
        logNote.setLineSpacing(dp(2), 1f);
        card.addView(logNote, lp(-1, -2, 10, 0));
        col.addView(card, lp(-1, -2, 0, 0));
    }

    private void buildHowItWorks() {
        col.addView(sectionLabel("КАК ЭТО РАБОТАЕТ"));
        LinearLayout card = card(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(8), dp(18), dp(16));
        step(card, 1, "Экран начал темнеть — коснитесь его");
        stepTwo = step(card, 2, "Снова потемнел — коснитесь ещё раз");
        stepThree = step(card, 3, "");
        TextView note = Ui.text(c, "Кнопка питания сразу выключает режим. Выключить всё "
                + "можно переключателем вверху, кнопкой «Отключить» в уведомлении или "
                + "плиткой «Не гасни» в шторке.\n\nВиджет «Не гасни» для рабочего стола "
                + "(4×1) включает «не гасить экран» одним нажатием, даже когда автоматический "
                + "режим выключен.", 13, Ui.TEXT3, Ui.regular());
        note.setLineSpacing(dp(2), 1f);
        card.addView(note, lp(-1, -2, 12, 0));
        col.addView(card, lp(-1, -2, 0, 0));
    }

    // ================================================================ binding

    void bind(UiState s) {
        int mode;
        String t;
        String sub;
        String dur = GuardService.minutesText(s.durationMin);
        if (s.holding) {
            mode = OrbView.HOLD;
            t = "Экран не гаснет";
            sub = "Не погаснет до " + s.untilText
                    + ". Потом снова будет гаснуть как обычно.";
            setPrimary(2, "Выключить сейчас");
        } else if (!s.enabled) {
            mode = OrbView.OFF;
            t = "Выключено";
            sub = "Экран гаснет как обычно. Включите, чтобы снова следить за затемнением.";
            setPrimary(1, "Включить");
        } else if (!s.overlayOk) {
            mode = OrbView.WARN;
            t = "Нужно разрешение";
            sub = "Разрешите «Поверх других приложений». Без него приложение не видит "
                    + "касаний и не может держать экран.";
            setPrimary(1, "Выдать разрешение");
        } else if (!s.running) {
            mode = OrbView.WATCH;
            t = "Запускаюсь…";
            sub = "Секунду. Если надпись не меняется, проверьте разрешения ниже.";
            setPrimary(0, "");
        } else {
            mode = OrbView.WATCH;
            t = "Слежу за экраном";
            sub = s.streak == 0
                    ? "Экран начал темнеть — коснитесь его. " + timesWord(s.required)
                    + " раза подряд, и он не погаснет " + dur + "."
                    : (s.streak == 1 ? "Одно касание есть." : "Два касания есть.")
                    + " Когда экран снова потемнеет, коснитесь ещё раз.";
            setPrimary(1, "Не гасить " + dur);
        }
        orb.setMode(mode);
        orb.setStreak(s.streak, s.required);
        float frac = s.holdTotalMs > 0 ? s.holdLeftMs / (float) s.holdTotalMs : 1f;
        long secs = (s.holdLeftMs + 999) / 1000;
        orb.setHold(frac, String.format(Locale.ROOT, "%d:%02d", secs / 60, secs % 60));
        sky.setMode(mode);
        Ui.setText(title, t);
        Ui.setText(subtitle, sub);

        if (master.isChecked() != s.enabled) {
            master.setChecked(s.enabled, true);
        }
        masterIcon.setImageTintList(ColorStateList.valueOf(s.enabled ? Ui.AMBER : Ui.TEXT3));
        masterIcon.setBackground(Ui.oval(Ui.alpha(s.enabled ? Ui.AMBER : Ui.TEXT3, 0x24)));
        Ui.setText(masterSub, s.enabled
                ? timesWord(s.required) + " касания затемнённого экрана — не гаснет " + dur
                : "Выключен: экран гаснет как обычно");

        durationSeg.select(Prefs.indexOf(Prefs.DURATIONS_MIN, s.durationMin, 3));
        windowSeg.select(Prefs.indexOf(Prefs.WINDOWS_S, s.windowS, 0));
        tapsSeg.select(Prefs.indexOf(Prefs.TAPS_VALUES, s.required, 0));
        Ui.setText(windowHint, s.windowS == 0
                ? "За сколько секунд до тайм-аута касание ещё считается касанием затемнённого "
                + "экрана. «Авто» берёт время затемнения из настроек самого телефона."
                : "Касание засчитывается, если до него экран не трогали не меньше "
                + seconds(s.timeoutMs - s.windowMs) + ".");
        if (vibSwitch.isChecked() != s.vibrate) {
            vibSwitch.setChecked(s.vibrate, true);
        }
        if (fallbackSwitch.isChecked() != s.fallback) {
            fallbackSwitch.setChecked(s.fallback, true);
        }

        int missing = 0;
        missing += setPerm(P_OVERLAY, s.overlayOk ? ST_OK : ST_MISSING);
        missing += setPerm(P_NOTIF, s.notifOk ? ST_OK : ST_MISSING);
        missing += setPerm(P_BATTERY, s.batteryOk ? ST_OK : ST_MISSING);
        setPerm(P_AUTOSTART, ST_CHECK);
        setPerm(P_BACKGROUND, ST_CHECK);
        missing += setPerm(P_WRITE, s.writeOk ? ST_OK : s.fallback ? ST_MISSING : ST_OPTIONAL);
        if (missing == 0) {
            Ui.setText(permBadge, "Всё готово");
            permBadge.setTextColor(Ui.GOOD);
            permBadge.setBackground(Ui.rounded(Ui.alpha(Ui.GOOD, 0x1E), dp(20)));
        } else {
            Ui.setText(permBadge, "Нужно ещё " + missing);
            permBadge.setTextColor(Ui.WARN);
            permBadge.setBackground(Ui.rounded(Ui.alpha(Ui.WARN, 0x1E), dp(20)));
        }

        if (s.timeoutMs > DimTapDetector.MAX_TIMEOUT_MS) {
            Ui.setText(dTimeout, "никогда");
            Ui.setText(dDim, "—");
            Ui.setText(dWindow, "—");
        } else {
            Ui.setText(dTimeout, seconds(s.timeoutMs));
            Ui.setText(dDim, String.format(Locale.getDefault(), "за %.1f с до тайм-аута",
                    s.dimMs / 1000.0));
            Ui.setText(dWindow, String.format(Locale.getDefault(), "%.1f – %.1f с",
                    (s.timeoutMs - s.windowMs) / 1000.0,
                    (s.timeoutMs + DimTapDetector.GRACE_MS) / 1000.0));
        }
        Ui.setText(dStreak, s.running ? s.streak + " из " + s.required : "—");
        String last = !s.enabled ? "Слежение выключено"
                : !s.running ? "Слежение не запущено"
                : !s.hasProbe ? "Невидимое окно не создано — нет разрешения?"
                : TextUtils.isEmpty(s.lastEvent) ? "Пока касаний не было" : s.lastEvent;
        Ui.setText(dLast, last);
        Ui.setText(dLog, firstLines(s.log, LOG_LINES, "Пока пусто: здесь появятся касания "
                + "затемнённого экрана и включения режима."));
        Ui.setText(stepTwo, s.required == 3
                ? "Снова потемнел — коснитесь ещё раз, и так всего 3 раза"
                : "Снова потемнел — коснитесь ещё раз");
        Ui.setText(stepThree, "Экран не гаснет " + dur + ", потом всё как обычно");
    }

    /** 0 = hidden, 1 = glowing sunrise button, 2 = outlined button. */
    private void setPrimary(int style, String text) {
        Ui.setText(primary, text);
        if (style == primaryStyle) {
            return;
        }
        primaryStyle = style;
        primary.setVisibility(style == 0 ? View.GONE : View.VISIBLE);
        float r = dp(20);
        if (style == 1) {
            primary.setTextColor(Ui.ON_ACCENT);
            primary.setBackground(Ui.ripple(Ui.accentGradient(r), r));
            primary.setElevation(dp(14));
            primary.setOutlineSpotShadowColor(Ui.ORANGE);
            primary.setOutlineAmbientShadowColor(Ui.ORANGE);
        } else if (style == 2) {
            GradientDrawable g = Ui.rounded(Ui.alpha(Ui.AMBER, 0x14), r);
            g.setStroke(dp(1.5f), Ui.alpha(Ui.AMBER, 0xB0));
            primary.setTextColor(Ui.AMBER);
            primary.setBackground(Ui.ripple(g, r));
            primary.setElevation(0);
        }
    }

    private int setPerm(int i, int state) {
        int color;
        String label;
        switch (state) {
            case ST_OK:
                color = Ui.GOOD;
                label = "Готово";
                break;
            case ST_MISSING:
                color = Ui.WARN;
                label = "Выдать";
                break;
            case ST_CHECK:
                color = Ui.AMBER;
                label = "Проверить";
                break;
            default:
                color = Ui.TEXT3;
                label = "Не нужно";
        }
        permIcon[i].setImageTintList(ColorStateList.valueOf(color));
        permIcon[i].setBackground(Ui.rounded(Ui.alpha(color, 0x1F), dp(14)));
        Ui.setText(permState[i], label);
        permState[i].setTextColor(color);
        return state == ST_MISSING ? 1 : 0;
    }

    // ================================================================ pieces

    private int dp(float v) {
        return Ui.dp(c, v);
    }

    /** LayoutParams with width/height in dp (-1 = match, -2 = wrap) and top/bottom margins. */
    private LinearLayout.LayoutParams lp(int w, int h, int top, int bottom) {
        return lp(w, h, top, bottom, 0, 0);
    }

    private LinearLayout.LayoutParams lp(int w, int h, int top, int bottom, int start, int end) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                w < 0 ? w : dp(w), h < 0 ? h : dp(h));
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        p.setMarginStart(dp(start));
        p.setMarginEnd(dp(end));
        return p;
    }

    private LinearLayout card(int orientation) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(orientation);
        card.setBackground(Ui.card(c));
        return card;
    }

    private TextView sectionLabelText(String s) {
        TextView t = Ui.text(c, s, 12, Ui.TEXT3, Ui.medium());
        t.setLetterSpacing(0.16f);
        t.setPadding(dp(6), 0, 0, 0);
        return t;
    }

    private View sectionLabel(String s) {
        TextView t = sectionLabelText(s);
        t.setLayoutParams(lp(-1, -2, 30, 10));
        return t;
    }

    private View divider() {
        View v = new View(c);
        v.setBackgroundColor(Ui.DIVIDER);
        return v;
    }

    private ImageView iconBadge(int res, int color) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setImageTintList(ColorStateList.valueOf(color));
        iv.setBackground(Ui.oval(Ui.alpha(color, 0x24)));
        return iv;
    }

    private LinearLayout switchRow(int icon, String title, String sub, PillSwitch sw) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        ImageView iv = new ImageView(c);
        iv.setImageResource(icon);
        iv.setImageTintList(ColorStateList.valueOf(Ui.TEXT2));
        row.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(c, title, 15, Ui.TEXT, Ui.medium()));
        TextView s = Ui.text(c, sub, 13, Ui.TEXT3, Ui.regular());
        s.setLineSpacing(dp(1), 1f);
        texts.addView(s, lp(-1, -2, 2, 0));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.setMarginStart(dp(14));
        tlp.setMarginEnd(dp(8));
        row.addView(texts, tlp);
        sw.setContentDescription(title);
        row.addView(sw);
        row.setOnClickListener(v -> sw.performClick());
        return row;
    }

    private LinearLayout permissionRow(int index, int icon, String title, String sub) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(12), dp(12));
        row.setBackground(Ui.ripple(null, dp(18)));
        row.setOnClickListener(v -> actions.openPermission(index));

        ImageView iv = new ImageView(c);
        iv.setImageResource(icon);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        permIcon[index] = iv;
        row.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(c, title, 15, Ui.TEXT, Ui.medium()));
        TextView s = Ui.text(c, sub, 12.5f, Ui.TEXT3, Ui.regular());
        texts.addView(s, lp(-1, -2, 2, 0));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.setMarginStart(dp(14));
        tlp.setMarginEnd(dp(8));
        row.addView(texts, tlp);

        TextView state = Ui.text(c, "", 13, Ui.TEXT3, Ui.medium());
        permState[index] = state;
        row.addView(state);
        ImageView chevron = new ImageView(c);
        chevron.setImageResource(R.drawable.ic_chevron);
        chevron.setImageTintList(ColorStateList.valueOf(Ui.TEXT3));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(18), dp(18));
        clp.setMarginStart(dp(4));
        row.addView(chevron, clp);
        return row;
    }

    private TextView kvRow(LinearLayout card, String key) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(6));
        row.addView(Ui.text(c, key, 13.5f, Ui.TEXT3, Ui.regular()),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = Ui.text(c, "", 13.5f, Ui.TEXT, Ui.medium());
        v.setFontFeatureSettings("tnum");
        row.addView(v);
        card.addView(row);
        return v;
    }

    private TextView step(LinearLayout card, int n, String text) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        TextView num = Ui.text(c, String.valueOf(n), 14, Ui.ON_ACCENT, Ui.medium());
        num.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Ui.GOLD, Ui.ORANGE});
        g.setShape(GradientDrawable.OVAL);
        num.setBackground(g);
        row.addView(num, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView t = Ui.text(c, text, 15, Ui.TEXT, Ui.regular());
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.setMarginStart(dp(14));
        row.addView(t, tlp);
        card.addView(row);
        return t;
    }

    private static String timesWord(int n) {
        return n == 3 ? "Три" : "Два";
    }

    private static String firstLines(String text, int n, String empty) {
        if (TextUtils.isEmpty(text)) {
            return empty;
        }
        int at = -1;
        for (int i = 0; i < n; i++) {
            at = text.indexOf('\n', at + 1);
            if (at < 0) {
                return text;
            }
        }
        return text.substring(0, at);
    }

    private static String seconds(long ms) {
        if (ms >= 60_000 && ms % 60_000 == 0) {
            return (ms / 60_000) + " мин";
        }
        return String.format(Locale.getDefault(), "%.0f с", ms / 1000.0);
    }
}
