package ru.negasni;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.widget.Toast;

import java.util.Date;

/** Glue between the phone (service, settings, permissions) and MainScreen. */
public class MainActivity extends Activity implements MainScreen.Actions {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            screen.bind(collect());
            handler.postDelayed(this, 500);
        }
    };

    private MainScreen screen;

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        screen = new MainScreen(this, this, collect());
        setContentView(screen.root());
        if (Build.VERSION.SDK_INT >= 33 && !Prefs.get(this).getBoolean("asked_notif", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            Prefs.get(this).edit().putBoolean("asked_notif", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Prefs.enabled(this)) {
            // Also re-adds the overlay right after the permission has been granted.
            GuardService.start(this, GuardService.ACTION_START);
        } else if (GuardService.instance == null) {
            GuardService.restoreSystemTimeout(this);
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    /** Everything the screen shows, read from the service and the phone's settings. */
    private UiState collect() {
        UiState s = new UiState();
        GuardService g = GuardService.instance;
        s.enabled = Prefs.enabled(this);
        s.overlayOk = Settings.canDrawOverlays(this);
        s.running = g != null;
        s.hasProbe = g != null && g.hasProbe();
        s.holding = g != null && g.isHolding();
        if (s.holding) {
            s.holdLeftMs = Math.max(0, g.holdUntilWall() - System.currentTimeMillis());
            s.holdTotalMs = g.holdTotalMs();
            s.untilText = DateFormat.getTimeFormat(this).format(new Date(g.holdUntilWall()));
        }
        if (g != null) {
            s.streak = g.streak();
            s.lastEvent = g.lastEvent();
        }
        s.required = Prefs.taps(this);
        s.timeoutMs = Prefs.screenTimeoutMs(this);
        s.windowMs = Prefs.windowMs(this, s.timeoutMs);
        s.dimMs = Prefs.dimMs(s.timeoutMs);
        s.log = Prefs.log(this);
        s.notifOk = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        PowerManager pm = getSystemService(PowerManager.class);
        s.batteryOk = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        s.writeOk = Settings.System.canWrite(this);
        s.durationMin = Prefs.durationMin(this);
        s.windowS = Prefs.windowS(this);
        s.vibrate = Prefs.vibrate(this);
        s.fallback = Prefs.timeoutFallback(this);
        return s;
    }

    private void refreshNow() {
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    // ---------------------------------------------------------------- MainScreen.Actions

    @Override
    public void setEnabled(boolean on) {
        if (on) {
            Prefs.get(this).edit().putBoolean(Prefs.ENABLED, true).apply();
            GuardService.start(this, GuardService.ACTION_START);
            if (!Settings.canDrawOverlays(this)) {
                askOverlay();
            }
        } else {
            GuardService.disable(this);
        }
        refreshNow();
    }

    @Override
    public void primary() {
        GuardService running = GuardService.instance;
        if (running != null && running.isHolding()) {
            running.toggleHold();
            refreshNow();
            return;
        }
        if (!Prefs.enabled(this)) {
            setEnabled(true);
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            askOverlay();
            return;
        }
        GuardService g = GuardService.instance;
        if (g != null) {
            g.toggleHold();
        }
        refreshNow();
    }

    @Override
    public void pickDuration(int minutes) {
        Prefs.get(this).edit().putInt(Prefs.DURATION_MIN, minutes).apply();
        GuardService g = GuardService.instance;
        if (g != null) {
            g.updateNotification();
        }
        HoldWidget.updateAll(this);
        refreshNow();
    }

    @Override
    public void pickTaps(int n) {
        Prefs.get(this).edit().putInt(Prefs.TAPS, n).apply();
        GuardService g = GuardService.instance;
        if (g != null) {
            g.applySettings();
        }
        refreshNow();
    }

    @Override
    public void copyLog() {
        String log = Prefs.log(this);
        if (log.isEmpty()) {
            Toast.makeText(this, "Журнал пока пуст", Toast.LENGTH_SHORT).show();
            return;
        }
        long timeout = Prefs.screenTimeoutMs(this);
        long window = Prefs.windowMs(this, timeout);
        String version = "?";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        String text = "«Не гасни» " + version + " — журнал\n"
                + "Тайм-аут экрана " + GuardService.sec(timeout)
                + "; экран темнеет за " + GuardService.sec(Prefs.dimMs(timeout))
                + "; засчитывается пауза " + GuardService.sec(timeout - window) + "–"
                + GuardService.sec(timeout + DimTapDetector.GRACE_MS)
                + "; нужно касаний: " + Prefs.taps(this)
                + "; " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE
                + "\n\n" + log;
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Не гасни — журнал", text));
            if (Build.VERSION.SDK_INT < 33) {
                Toast.makeText(this, "Журнал скопирован", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void pickWindow(int seconds) {
        Prefs.get(this).edit().putInt(Prefs.WINDOW_S, seconds).apply();
        refreshNow();
    }

    @Override
    public void setVibrate(boolean on) {
        Prefs.get(this).edit().putBoolean(Prefs.VIBRATE, on).apply();
    }

    @Override
    public void setFallback(boolean on) {
        Prefs.get(this).edit().putBoolean(Prefs.TIMEOUT_FALLBACK, on).apply();
        if (on && !Settings.System.canWrite(this)) {
            askWriteSettings();
        }
        refreshNow();
    }

    @Override
    public void openPermission(int which) {
        switch (which) {
            case MainScreen.P_OVERLAY:
                askOverlay();
                break;
            case MainScreen.P_NOTIF:
                askNotifications();
                break;
            case MainScreen.P_BATTERY:
                askBattery();
                break;
            case MainScreen.P_AUTOSTART:
                openVivo(new String[][]{
                        {"com.vivo.permissionmanager",
                                "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                        {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"},
                        {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
                });
                break;
            case MainScreen.P_BACKGROUND:
                openVivo(new String[][]{
                        {"com.vivo.abe",
                                "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity"},
                        {"com.iqoo.powersaving", "com.iqoo.powersaving.PowerSavingManagerActivity"},
                });
                break;
            default:
                askWriteSettings();
        }
    }

    // ---------------------------------------------------------------- permission screens

    private void askOverlay() {
        new AlertDialog.Builder(this)
                .setTitle("Поверх других приложений")
                .setMessage("Сейчас откроется экран настроек. Найдите «Не гасни» и разрешите "
                        + "показ поверх других приложений.\n\nПриложение ничего не рисует "
                        + "поверх: это невидимая точка размером 1 пиксель, через которую оно "
                        + "узнаёт о касаниях и держит экран включённым.")
                .setPositiveButton("Открыть", (d, w) -> open(new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("Позже", null)
                .show();
    }

    private void askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            return;
        }
        open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    private void askBattery() {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
                return;
            } catch (RuntimeException ignored) {
            }
        }
        openAppDetails();
    }

    private void askWriteSettings() {
        open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    /** vivo's own screens move between OS versions: try the known ones, else app info. */
    private void openVivo(String[][] candidates) {
        for (String[] c : candidates) {
            try {
                startActivity(new Intent().setComponent(new ComponentName(c[0], c[1]))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (RuntimeException ignored) {
            }
        }
        openAppDetails();
    }

    private void openAppDetails() {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException ignored) {
            }
        }
    }
}
