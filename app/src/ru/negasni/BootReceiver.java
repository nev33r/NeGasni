package ru.negasni;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the watcher after a reboot or an app update (if it was switched on). */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        GuardService.restoreSystemTimeout(c);
        if (Prefs.enabled(c)) {
            GuardService.start(c, GuardService.ACTION_START);
        }
    }
}
