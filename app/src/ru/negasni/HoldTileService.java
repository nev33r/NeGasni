package ru.negasni;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.text.format.DateFormat;

import java.util.Date;

/** Quick-settings tile "Не гасни": switches the whole app on and off. */
public class HoldTileService extends TileService {

    @Override
    public void onStartListening() {
        refresh();
    }

    @Override
    public void onClick() {
        if (Prefs.enabled(this)) {
            GuardService.disable(this);
            refresh();
            return;
        }
        Prefs.get(this).edit().putBoolean(Prefs.ENABLED, true).apply();
        boolean started = android.provider.Settings.canDrawOverlays(this)
                && GuardService.start(this, GuardService.ACTION_START);
        if (!started) {
            // Android did not let us start from here, or a permission is missing:
            // open the app, it will finish the job.
            openApp();
        }
        refresh();
    }

    private void openApp() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapseLegacy(i);
        }
    }

    @SuppressWarnings("deprecation")
    private void startActivityAndCollapseLegacy(Intent i) {
        startActivityAndCollapse(i);
    }

    private void refresh() {
        Tile t = getQsTile();
        if (t == null) {
            return;
        }
        boolean enabled = Prefs.enabled(this);
        GuardService s = GuardService.instance;
        t.setState(enabled ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Не гасни");
        if (!enabled) {
            t.setSubtitle("выключено");
        } else if (s != null && s.isHolding()) {
            t.setSubtitle("не гаснет до "
                    + DateFormat.getTimeFormat(this).format(new Date(s.holdUntilWall())));
        } else {
            t.setSubtitle("слежу");
        }
        t.updateTile();
    }
}
