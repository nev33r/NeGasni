package ru.negasni;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.provider.Settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** User settings, stored on the phone. */
final class Prefs {

    static final int[] DURATIONS_MIN = {1, 5, 15, 30, 60};
    static final String[] DURATION_LABELS = {"1 мин", "5 мин", "15 мин", "30 мин", "1 час"};

    static final int[] WINDOWS_S = {0, 5, 8, 12, 20};
    static final String[] WINDOW_LABELS = {"Авто", "5 с", "8 с", "12 с", "20 с"};
    static final int[] TAPS_VALUES = {2, 3};
    static final String[] TAPS_LABELS = {"2 раза", "3 раза"};
    static final int LOG_MAX = 40;

    private static final String FILE = "settings";
    static final String ENABLED = "enabled";
    static final String DURATION_MIN = "duration_min";
    static final String WINDOW_S = "window_s";
    static final String TAPS = "taps";
    static final String LOG = "log";
    static final String VIBRATE = "vibrate";
    static final String TIMEOUT_FALLBACK = "timeout_fallback";
    // Fallback bookkeeping: the user's own timeout while we have raised it.
    static final String SAVED_TIMEOUT = "saved_timeout";
    static final String WRITTEN_TIMEOUT = "written_timeout";

    private Prefs() {
    }

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return get(c).getBoolean(ENABLED, true);
    }

    static int durationMin(Context c) {
        return get(c).getInt(DURATION_MIN, 30);
    }

    static long durationMs(Context c) {
        return durationMin(c) * 60_000L;
    }

    static int windowS(Context c) {
        return get(c).getInt(WINDOW_S, 0);
    }

    static boolean vibrate(Context c) {
        return get(c).getBoolean(VIBRATE, true);
    }

    static boolean timeoutFallback(Context c) {
        return get(c).getBoolean(TIMEOUT_FALLBACK, false);
    }

    /** The phone's own screen-off timeout ("Тайм-аут экрана"), in ms. */
    static long screenTimeoutMs(Context c) {
        SharedPreferences p = get(c);
        if (p.contains(SAVED_TIMEOUT)) {
            // We have raised the timeout ourselves; the user's value is the saved one.
            return p.getInt(SAVED_TIMEOUT, 30_000);
        }
        try {
            return Settings.System.getInt(c.getContentResolver(),
                    Settings.System.SCREEN_OFF_TIMEOUT, 30_000);
        } catch (Exception e) {
            return 30_000;
        }
    }

    static int taps(Context c) {
        return get(c).getInt(TAPS, 2) == 3 ? 3 : 2;
    }

    // ------------------------------------------------ the phone's own dimming settings

    private static long sysMaxDimMs = -1;
    private static float sysDimRatio = -1f;

    /**
     * The phone's own "how long to dim before screen off" (framework resources
     * config_maximumScreenDimDuration / config_maximumScreenDimRatio, which vendors
     * override in their firmware). Falls back to the AOSP defaults.
     */
    private static void loadDimConfig() {
        if (sysMaxDimMs >= 0) {
            return;
        }
        long max = DimTapDetector.AOSP_MAX_DIM_MS;
        float ratio = DimTapDetector.AOSP_DIM_RATIO;
        try {
            Resources r = Resources.getSystem();
            int id = r.getIdentifier("config_maximumScreenDimDuration", "integer", "android");
            if (id != 0) {
                int v = r.getInteger(id);
                if (v >= 500 && v <= 60_000) {
                    max = v;
                }
            }
            id = r.getIdentifier("config_maximumScreenDimRatio", "fraction", "android");
            if (id != 0) {
                float f = r.getFraction(id, 1, 1);
                if (f > 0f && f <= 1f) {
                    ratio = f;
                }
            }
        } catch (RuntimeException ignored) {
        }
        sysMaxDimMs = max;
        sysDimRatio = ratio;
    }

    /** How many ms before the timeout this phone dims the screen. */
    static long dimMs(long timeoutMs) {
        loadDimConfig();
        return DimTapDetector.dimDurationMs(timeoutMs, sysMaxDimMs, sysDimRatio);
    }

    static long windowMs(Context c, long timeoutMs) {
        int s = windowS(c);
        if (s <= 0) {
            loadDimConfig();
            return DimTapDetector.autoWindowMs(timeoutMs, sysMaxDimMs, sysDimRatio);
        }
        // A manual window can never be longer than the timeout itself.
        return Math.min(s * 1000L, timeoutMs * 9 / 10);
    }

    static int indexOf(int[] values, int v, int fallback) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == v) {
                return i;
            }
        }
        return fallback;
    }

    // ------------------------------------------------ journal: why the mode turned on

    /** Add a line to the journal (newest first, at most LOG_MAX lines). */
    static void log(Context c, String line) {
        SharedPreferences p = get(c);
        String time = new SimpleDateFormat("dd.MM HH:mm:ss", Locale.ROOT).format(new Date());
        StringBuilder b = new StringBuilder(time).append("  ").append(line);
        String old = p.getString(LOG, "");
        if (!old.isEmpty()) {
            String[] lines = old.split("\n");
            for (int i = 0; i < lines.length && i < LOG_MAX - 1; i++) {
                b.append('\n').append(lines[i]);
            }
        }
        p.edit().putString(LOG, b.toString()).apply();
    }

    static String log(Context c) {
        return get(c).getString(LOG, "");
    }
}
