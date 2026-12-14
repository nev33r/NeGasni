package ru.negasni;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.service.quicksettings.TileService;
import android.text.format.DateFormat;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Runs in the background (foreground service with a notification) and:
 *  1. keeps an invisible 1x1 px overlay window that is told about every touch on
 *     the screen (FLAG_WATCH_OUTSIDE_TOUCH -> MotionEvent.ACTION_OUTSIDE);
 *  2. feeds touches to DimTapDetector;
 *  3. after two dim taps in a row keeps the screen on for N minutes:
 *     FLAG_KEEP_SCREEN_ON on the overlay + a screen wake lock (+ optionally a raised
 *     system screen timeout). All of it is undone after N minutes, when the screen is
 *     turned off by the power button, or from the notification.
 */
public class GuardService extends Service {

    static final String ACTION_START = "ru.negasni.action.START";
    static final String ACTION_HOLD_ON = "ru.negasni.action.HOLD_ON";
    static final String ACTION_HOLD_OFF = "ru.negasni.action.HOLD_OFF";
    static final String ACTION_DISABLE = "ru.negasni.action.DISABLE";
    /** From the home-screen widget: hold the screen on, or stop holding it. */
    static final String ACTION_HOLD_TOGGLE = "ru.negasni.action.HOLD_TOGGLE";

    private static final String CHANNEL = "guard";
    private static final int NOTIF_ID = 1;

    /** The running service, or null. Only touched on the main thread. */
    static GuardService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final DimTapDetector detector = new DimTapDetector(2);
    /** Pauses of the dim taps counted so far in the current chain (for the journal). */
    private final List<Long> chainGaps = new ArrayList<>();

    private WindowManager wm;
    private View probe;
    private WindowManager.LayoutParams probeLp;
    private PowerManager.WakeLock wakeLock;
    private boolean receiverRegistered;
    private boolean destroyed;
    /** shutdown() was called; onDestroy() follows shortly. */
    private boolean stopping;
    private int lastStartId;

    private boolean holding;
    private long holdUntilWall;
    private long holdTotalMs;
    private String lastEvent = "Пока касаний не было";

    private final Runnable holdTimeout = () -> endHold(true, "время вышло");

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            long now = SystemClock.elapsedRealtime();
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                if (holding) {
                    endHold(false, "экран выключили");
                } else if (detector.streak() > 0) {
                    Prefs.log(GuardService.this, "Экран погас — счёт сброшен (было "
                            + detector.streak() + " из " + detector.required() + ")");
                }
                detector.reset(now);
                chainGaps.clear();
                lastEvent = "Экран погас — счётчик сброшен";
            } else {
                // SCREEN_ON / USER_PRESENT: the system's idle timer starts again now.
                detector.activity(now);
                chainGaps.clear();
            }
        }
    };

    // ---------------------------------------------------------------- helpers for other classes

    /**
     * Start (or poke) the service. Safe to call from an activity or the boot receiver.
     * Returns false if Android refused (a start from the background); the app starts it
     * the next time it is opened.
     */
    static boolean start(Context c, String action) {
        Intent i = new Intent(c, GuardService.class).setAction(action);
        try {
            c.startForegroundService(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Switch the whole thing off: no watching, no holding, no notification. */
    static void disable(Context c) {
        Prefs.get(c).edit().putBoolean(Prefs.ENABLED, false).apply();
        GuardService s = instance;
        if (s != null) {
            s.shutdown();
        } else {
            restoreSystemTimeout(c);
            c.stopService(new Intent(c, GuardService.class));
        }
    }

    private void shutdown() {
        if (destroyed || stopping) {
            return;
        }
        stopping = true;
        endHold(false, Prefs.enabled(this) ? "служба остановлена" : null);
        removeProbe();
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (RuntimeException ignored) {
        }
        // With the id, a start request that has just arrived (a widget tap) is not lost.
        stopSelf(lastStartId);
        HoldWidget.updateAll(this);
    }

    boolean isHolding() {
        return holding;
    }

    long holdUntilWall() {
        return holdUntilWall;
    }

    long holdTotalMs() {
        return holdTotalMs;
    }

    boolean hasProbe() {
        return probe != null;
    }

    String lastEvent() {
        return lastEvent;
    }

    int streak() {
        return detector.streak();
    }

    int required() {
        return detector.required();
    }

    void toggleHold() {
        if (holding) {
            endHold(false, "кнопкой в приложении");
        } else {
            startHold("кнопкой в приложении");
        }
    }

    /** Settings changed in the app: apply what the service keeps in memory. */
    void applySettings() {
        int before = detector.required();
        detector.setRequired(Prefs.taps(this));
        if (before != detector.required()) {
            chainGaps.clear();
        }
        updateNotification();
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        wm = getSystemService(WindowManager.class);
        createChannel();
        goForeground();

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenReceiver, f);
        }
        receiverRegistered = true;

        // If the app was killed while it had raised the screen timeout, put it back.
        restoreSystemTimeout(this);
        detector.reset(SystemClock.elapsedRealtime());
        ensureProbe();
        updateNotification();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        stopping = false;
        goForeground();
        if (intent != null && ACTION_DISABLE.equals(intent.getAction())) {
            toast("«Не гасни» отключено. Включить снова можно в приложении.");
            disable(this);
            return START_NOT_STICKY;
        }
        String action = intent != null ? intent.getAction() : null;
        boolean enabled = Prefs.enabled(this);
        boolean wantsHold = ACTION_HOLD_ON.equals(action)
                || (ACTION_HOLD_TOGGLE.equals(action) && !holding);
        if (!enabled && !holding && !wantsHold) {
            // Automatic mode is off and there is nothing to hold: nothing to do.
            shutdown();
            return START_NOT_STICKY;
        }
        ensureProbe();
        String how = ACTION_HOLD_TOGGLE.equals(action) ? "виджетом" : "кнопкой в уведомлении";
        if (wantsHold) {
            // Works even with the automatic mode off ("hold only": the service stops
            // by itself when the time is up).
            startHold(how);
        } else if (ACTION_HOLD_OFF.equals(action) || ACTION_HOLD_TOGGLE.equals(action)) {
            endHold(false, how);
            if (stopping) {
                return START_NOT_STICKY;
            }
        }
        updateNotification();
        return enabled ? START_STICKY : START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        endHold(false, "служба остановлена системой");
        handler.removeCallbacksAndMessages(null);
        removeProbe();
        if (receiverRegistered) {
            try {
                unregisterReceiver(screenReceiver);
            } catch (RuntimeException ignored) {
            }
            receiverRegistered = false;
        }
        if (instance == this) {
            instance = null;
        }
        requestTileUpdate();
        HoldWidget.updateAll(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------------------------------------------------------------- overlay ("probe")

    /** A context meant for overlay windows (the recommended way from a Service). */
    private Context overlayContext() {
        try {
            Display display = getSystemService(DisplayManager.class)
                    .getDisplay(Display.DEFAULT_DISPLAY);
            return createDisplayContext(display).createWindowContext(
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        } catch (RuntimeException e) {
            return this;
        }
    }

    private void ensureProbe() {
        if (probe != null || !Settings.canDrawOverlays(this)) {
            return;
        }
        Context wc = overlayContext();
        wm = wc.getSystemService(WindowManager.class);
        View v = new View(wc);
        v.setOnTouchListener((view, e) -> {
            int m = e.getActionMasked();
            if (m == MotionEvent.ACTION_OUTSIDE || m == MotionEvent.ACTION_DOWN) {
                onUserTouch();
            }
            return false;
        });
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.setTitle("NeGasni");
        if (holding) {
            lp.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        }
        try {
            wm.addView(v, lp);
            probe = v;
            probeLp = lp;
        } catch (RuntimeException e) {
            probe = null;
            probeLp = null;
        }
    }

    private void removeProbe() {
        if (probe != null) {
            try {
                wm.removeView(probe);
            } catch (RuntimeException ignored) {
            }
        }
        probe = null;
        probeLp = null;
    }

    private void setKeepScreenOn(boolean on) {
        if (probe == null) {
            return;
        }
        if (on) {
            probeLp.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        } else {
            probeLp.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        }
        try {
            wm.updateViewLayout(probe, probeLp);
        } catch (RuntimeException ignored) {
        }
    }

    // ---------------------------------------------------------------- detection

    private void onUserTouch() {
        long now = SystemClock.elapsedRealtime();
        if (!Prefs.enabled(this)) {
            return; // "hold only" run from the widget: no watching
        }
        if (holding) {
            detector.reset(now);
            lastEvent = "Касание (экран уже удерживается)";
            return;
        }
        long timeout = Prefs.screenTimeoutMs(this);
        long window = Prefs.windowMs(this, timeout);
        detector.setRequired(Prefs.taps(this));
        int before = detector.streak();
        int need = detector.required();
        boolean fire = detector.onTouch(now, timeout, window);
        long gap = detector.lastGap();
        String pause = gap < 0 ? "" : "Пауза " + sec(gap) + " — ";
        if (fire) {
            chainGaps.add(gap);
            lastEvent = pause + "касание затемнённого экрана " + need + " из " + need
                    + " → не гашу экран";
            Prefs.log(this, "Касание затемнённого экрана " + need + " из " + need
                    + " · пауза " + sec(gap));
            StringBuilder gaps = new StringBuilder();
            for (int i = 0; i < chainGaps.size(); i++) {
                gaps.append(i == 0 ? "" : i == chainGaps.size() - 1 ? " и " : ", ")
                        .append(sec(chainGaps.get(i)));
            }
            chainGaps.clear();
            startHold("автоматически: паузы " + gaps + "; засчитывается "
                    + sec(timeout - window) + "–" + sec(timeout + DimTapDetector.GRACE_MS)
                    + " (тайм-аут " + sec(timeout) + ")");
        } else if (detector.lastCounted()) {
            chainGaps.add(gap);
            lastEvent = pause + "касание затемнённого экрана (" + detector.streak() + " из "
                    + need + ")";
            Prefs.log(this, "Касание затемнённого экрана " + detector.streak() + " из " + need
                    + " · пауза " + sec(gap));
        } else {
            lastEvent = pause + "обычное касание";
            if (before > 0) {
                Prefs.log(this, "Обычное касание · пауза " + sec(gap) + " — счёт сброшен");
            }
            chainGaps.clear();
        }
    }

    // ---------------------------------------------------------------- keeping the screen on

    static String sec(long ms) {
        return String.format(Locale.getDefault(), "%.1f с", ms / 1000.0);
    }

    /** @param how who turned it on, for the journal; starts with "автоматически" for the auto mode. */
    void startHold(String how) {
        boolean automatic = how.startsWith("автоматически");
        long dur = Prefs.durationMs(this);
        holding = true;
        holdTotalMs = dur;
        holdUntilWall = System.currentTimeMillis() + dur;
        handler.removeCallbacks(holdTimeout);
        handler.postDelayed(holdTimeout, dur);

        setKeepScreenOn(true);
        acquireWakeLock(dur);
        if (Prefs.timeoutFallback(this)) {
            raiseSystemTimeout(dur);
        }
        detector.reset(SystemClock.elapsedRealtime());
        if (!automatic) {
            lastEvent = "Включено вручную";
        }
        if (Prefs.vibrate(this)) {
            buzz(new long[]{0, 45, 90, 45});
        }
        String words = minutesText(Prefs.durationMin(this));
        Prefs.log(this, "▶ Не гаснет " + words + " — " + how);
        toast(automatic
                ? "Экран не погаснет " + words + ". Случайно? «Выключить сейчас» — в уведомлении"
                : "Экран не погаснет " + words);
        updateNotification();
    }

    void endHold(boolean byTimer) {
        endHold(byTimer, null);
    }

    /** @param why for the journal (null: do not log). */
    void endHold(boolean byTimer, String why) {
        if (!holding) {
            return;
        }
        if (why != null) {
            Prefs.log(this, "■ Снова гаснет: " + why);
        }
        holding = false;
        holdUntilWall = 0;
        holdTotalMs = 0;
        handler.removeCallbacks(holdTimeout);
        // Order matters: first give the phone its own timeout back, then let go of the
        // screen. Both the window flag and the wake lock "poke" the idle timer on
        // release, so the screen then stays on for one normal timeout and dims as usual.
        restoreSystemTimeout(this);
        setKeepScreenOn(false);
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (RuntimeException ignored) {
        }
        detector.reset(SystemClock.elapsedRealtime());
        lastEvent = byTimer ? "Время вышло — экран снова гаснет как обычно" : "Удержание выключено";
        if (destroyed) {
            return;
        }
        if (byTimer) {
            toast("«Не гасить экран» закончилось");
        }
        if (!Prefs.enabled(this)) {
            // Started from the widget while the automatic mode is off: we are done.
            shutdown();
            return;
        }
        updateNotification();
    }

    @SuppressWarnings("deprecation")
    private void acquireWakeLock(long durMs) {
        try {
            if (wakeLock == null) {
                PowerManager pm = getSystemService(PowerManager.class);
                // Deprecated but still honoured; the overlay flag above is the main way.
                wakeLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                        | PowerManager.ON_AFTER_RELEASE, "NeGasni:hold");
                wakeLock.setReferenceCounted(false);
            }
            // The timeout is a safety net: the lock frees itself even if our timer is lost.
            wakeLock.acquire(durMs + 2000);
        } catch (RuntimeException ignored) {
        }
    }

    /** Optional fallback: temporarily set the phone's screen timeout to N minutes + 1. */
    private void raiseSystemTimeout(long durMs) {
        if (!Settings.System.canWrite(this)) {
            return;
        }
        ContentResolver cr = getContentResolver();
        SharedPreferences p = Prefs.get(this);
        try {
            int current = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 30_000);
            int target = (int) Math.min(Integer.MAX_VALUE, durMs + 60_000);
            SharedPreferences.Editor e = p.edit();
            if (!p.contains(Prefs.SAVED_TIMEOUT)) {
                e.putInt(Prefs.SAVED_TIMEOUT, current);
            }
            e.putInt(Prefs.WRITTEN_TIMEOUT, target).commit();
            Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, target);
        } catch (RuntimeException ignored) {
        }
    }

    /** Put the user's own screen timeout back, if we had raised it. Safe to call any time. */
    static void restoreSystemTimeout(Context c) {
        SharedPreferences p = Prefs.get(c);
        if (!p.contains(Prefs.SAVED_TIMEOUT)) {
            return;
        }
        int saved = p.getInt(Prefs.SAVED_TIMEOUT, 30_000);
        int written = p.getInt(Prefs.WRITTEN_TIMEOUT, -1);
        try {
            if (Settings.System.canWrite(c)) {
                ContentResolver cr = c.getContentResolver();
                int current = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, -1);
                // If the user has changed the timeout by hand meanwhile, keep their choice.
                if (current == written && saved > 0) {
                    Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, saved);
                }
            }
        } catch (RuntimeException ignored) {
        }
        p.edit().remove(Prefs.SAVED_TIMEOUT).remove(Prefs.WRITTEN_TIMEOUT).commit();
    }

    // ---------------------------------------------------------------- notification, feedback

    private void createChannel() {
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Работа в фоне",
                NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Постоянное уведомление, без которого Android выгрузит приложение");
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    private void goForeground() {
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (RuntimeException ignored) {
            // E.g. the system restarted us in the background; keep working as far as allowed.
        }
    }

    void updateNotification() {
        if (destroyed || stopping) {
            return;
        }
        try {
            getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotification());
        } catch (RuntimeException ignored) {
        }
        requestTileUpdate();
        HoldWidget.updateAll(this);
    }

    private void requestTileUpdate() {
        try {
            TileService.requestListeningState(this, new ComponentName(this, HoldTileService.class));
        } catch (RuntimeException ignored) {
        }
    }

    private Notification buildNotification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(Ui.ORANGE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(open);
        int min = Prefs.durationMin(this);
        if (holding) {
            String until = DateFormat.getTimeFormat(this).format(new Date(holdUntilWall));
            b.setContentTitle("Экран не погаснет до " + until)
                    .setContentText("Потом снова будет гаснуть как обычно")
                    .setShowWhen(true)
                    .setWhen(holdUntilWall)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .addAction(action("Выключить сейчас", ACTION_HOLD_OFF, 2));
            if (Prefs.enabled(this)) {
                b.addAction(action("Отключить совсем", ACTION_DISABLE, 3));
            }
        } else if (probe == null && !Settings.canDrawOverlays(this)) {
            b.setContentTitle("Нужно разрешение «Поверх других приложений»")
                    .setContentText("Откройте «Не гасни» и выдайте разрешение")
                    .setShowWhen(false)
                    .addAction(action("Отключить", ACTION_DISABLE, 3));
        } else {
            b.setContentTitle("Слежу за затемнением экрана")
                    .setContentText(Prefs.taps(this) + " касания затемнённого экрана подряд — не гасить "
                            + minutesText(min))
                    .setShowWhen(false)
                    .addAction(action("Не гасить " + minutesText(min), ACTION_HOLD_ON, 1))
                    .addAction(action("Отключить", ACTION_DISABLE, 3));
        }
        return b.build();
    }

    private Notification.Action action(String title, String action, int requestCode) {
        PendingIntent pi = PendingIntent.getService(this, requestCode,
                new Intent(this, GuardService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_stat), title, pi).build();
    }

    static String minutesText(int min) {
        if (min == 60) {
            return "1 час";
        }
        int m10 = min % 10;
        int m100 = min % 100;
        String word;
        if (m10 == 1 && m100 != 11) {
            word = "минуту";
        } else if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) {
            word = "минуты";
        } else {
            word = "минут";
        }
        return min + " " + word;
    }

    private void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_LONG).show();
        } catch (RuntimeException ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private void buzz(long[] pattern) {
        try {
            Vibrator v;
            if (Build.VERSION.SDK_INT >= 31) {
                v = getSystemService(VibratorManager.class).getDefaultVibrator();
            } else {
                v = getSystemService(Vibrator.class);
            }
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createWaveform(pattern, -1));
            }
        } catch (RuntimeException ignored) {
        }
    }
}
