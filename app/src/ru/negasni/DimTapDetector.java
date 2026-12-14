package ru.negasni;

/**
 * Pure logic (no Android classes), so it can be unit-tested on a PC.
 *
 * Android does not tell apps "the screen has started to dim". But the moment is
 * predictable: the system dims the screen shortly before the screen-off timeout,
 * counted from the last user activity. So a touch that comes after a pause of
 * almost exactly the timeout is a touch on a dimmed screen ("dim tap").
 *
 * Two dim taps in a row (with no other touches in between, which is implied by
 * the pause length) mean: the user is reading and keeps rescuing the screen.
 */
public final class DimTapDetector {

    /**
     * A tap a little after the timeout still counts (event delivery jitter). The
     * screen goes off exactly at the timeout, so a later tap means something else
     * kept the screen on: not a dim tap.
     */
    public static final long GRACE_MS = 500;
    /** ...and a little before the dimming starts (the same jitter). */
    public static final long EARLY_MS = 300;
    /** AOSP defaults (frameworks/base config.xml): dim for min(7 s, 20% of the timeout). */
    public static final long AOSP_MAX_DIM_MS = 7000;
    public static final float AOSP_DIM_RATIO = 0.20f;
    /** Timeouts longer than this are treated as "never sleep": nothing to detect. */
    public static final long MAX_TIMEOUT_MS = 60L * 60 * 1000;

    private static final long UNKNOWN = Long.MIN_VALUE;

    private int required;
    private long lastActivity = UNKNOWN;
    private int streak;
    private long lastGap = -1;
    private boolean lastCounted;

    public DimTapDetector(int required) {
        this.required = Math.max(1, required);
    }

    /** Change how many dim taps in a row are needed; a chain in progress starts again. */
    public void setRequired(int n) {
        n = Math.max(1, n);
        if (n != required) {
            required = n;
            streak = 0;
        }
    }

    /** The screen was turned on / unlocked: the system's idle timer starts now. */
    public void activity(long now) {
        lastActivity = now;
        streak = 0;
    }

    /** Forget everything (screen off, mode switched, ...). */
    public void reset(long now) {
        activity(now);
        lastGap = -1;
        lastCounted = false;
    }

    /**
     * A touch happened anywhere on the screen.
     *
     * @return true when the required number of consecutive dim taps is reached
     *         (the counter then starts again from zero).
     */
    public boolean onTouch(long now, long timeoutMs, long windowMs) {
        boolean known = lastActivity != UNKNOWN;
        long gap = known ? now - lastActivity : -1;
        lastActivity = now;
        lastGap = gap;
        lastCounted = known && isDimTap(gap, timeoutMs, windowMs);
        if (lastCounted) {
            streak++;
        } else {
            streak = 0;
        }
        if (streak >= required) {
            streak = 0;
            return true;
        }
        return false;
    }

    public static boolean isDimTap(long gapMs, long timeoutMs, long windowMs) {
        if (gapMs < 0 || timeoutMs <= 0 || timeoutMs > MAX_TIMEOUT_MS) {
            return false;
        }
        return gapMs >= timeoutMs - windowMs && gapMs <= timeoutMs + GRACE_MS;
    }

    /** How long the screen stays dimmed before it goes off, as PowerManagerService counts it. */
    public static long dimDurationMs(long timeoutMs, long maxDimMs, float dimRatio) {
        if (timeoutMs <= 0) {
            return 0;
        }
        return Math.min(maxDimMs, (long) (timeoutMs * dimRatio));
    }

    /**
     * How long before the timeout a tap still counts as a dim tap: exactly the time the
     * screen is dimmed, plus EARLY_MS of jitter. (Version 1.2 and older added a 3 s
     * margin "for vendors that dim earlier"; that made ordinary taps count. Now the
     * phone's own dim settings are used instead, see Prefs.)
     */
    public static long autoWindowMs(long timeoutMs, long maxDimMs, float dimRatio) {
        if (timeoutMs <= 0) {
            return 0;
        }
        return dimDurationMs(timeoutMs, maxDimMs, dimRatio) + EARLY_MS;
    }

    /** The same with the AOSP defaults. */
    public static long autoWindowMs(long timeoutMs) {
        return autoWindowMs(timeoutMs, AOSP_MAX_DIM_MS, AOSP_DIM_RATIO);
    }

    public int streak() {
        return streak;
    }

    public int required() {
        return required;
    }

    public long lastGap() {
        return lastGap;
    }

    public boolean lastCounted() {
        return lastCounted;
    }
}
