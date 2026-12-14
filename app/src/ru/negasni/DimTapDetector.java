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

    /** A tap that arrives a bit after the timeout is still counted (event latency). */
    public static final long GRACE_MS = 1500;
    /** Timeouts longer than this are treated as "never sleep": nothing to detect. */
    public static final long MAX_TIMEOUT_MS = 60L * 60 * 1000;

    private static final long UNKNOWN = Long.MIN_VALUE;

    private final int required;
    private long lastActivity = UNKNOWN;
    private int streak;
    private long lastGap = -1;
    private boolean lastCounted;

    public DimTapDetector(int required) {
        this.required = required;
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

    /**
     * How long before the timeout a tap still counts as a dim tap.
     * AOSP dims for min(7 s, 20% of the timeout); we add a margin of 3 s, because
     * vendors (vivo included) may dim a little earlier, and cap it at 35% of the
     * timeout so that ordinary taps are not mistaken for dim taps.
     */
    public static long autoWindowMs(long timeoutMs) {
        if (timeoutMs <= 0) {
            return 0;
        }
        long aospDim = Math.min(7000, timeoutMs / 5);
        return Math.min(timeoutMs * 35 / 100, aospDim + 3000);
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
