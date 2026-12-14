package ru.negasni;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

/** User settings, stored on the phone. */
final class Prefs {

    static final int[] DURATIONS_MIN = {1, 5, 15, 30, 60};
    static final String[] DURATION_LABELS = {"1 мин", "5 мин", "15 мин", "30 мин", "1 час"};

    static final int[] WINDOWS_S = {0, 5, 8, 12, 20};
    static final String[] WINDOW_LABELS = {"Авто", "5 с", "8 с", "12 с", "20 с"};

    private static final String FILE = "settings";
    static final String ENABLED = "enabled";
    static final String DURATION_MIN = "duration_min";
    static final String WINDOW_S = "window_s";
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

    static long windowMs(Context c, long timeoutMs) {
        int s = windowS(c);
        if (s <= 0) {
            return DimTapDetector.autoWindowMs(timeoutMs);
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
}
