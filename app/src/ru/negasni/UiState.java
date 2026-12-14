package ru.negasni;

/** Everything the main screen shows, collected in one snapshot. */
final class UiState {
    boolean enabled;
    boolean overlayOk;
    boolean running;
    boolean hasProbe;
    boolean holding;
    long holdLeftMs;
    long holdTotalMs;
    String untilText = "";

    int streak;
    int required = 2;
    /** How long before the timeout this phone dims the screen. */
    long dimMs = 6_000;
    /** Journal, newest line first. */
    String log = "";
    long timeoutMs = 30_000;
    long windowMs = 9_000;
    String lastEvent = "";

    boolean notifOk;
    boolean batteryOk;
    boolean writeOk;

    int durationMin = 30;
    int windowS;
    boolean vibrate = true;
    boolean fallback;
}
