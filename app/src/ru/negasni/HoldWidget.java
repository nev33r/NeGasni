package ru.negasni;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Date;

/**
 * Home-screen widget 4x1: one tap and the screen does not go off for N minutes
 * (30 by default); another tap switches that off again. Works even when the
 * automatic mode is switched off.
 */
public class HoldWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        manager.updateAppWidget(ids, current(c));
    }

    /** Redraw every widget of this kind (called by the service on every change). */
    static void updateAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            if (m == null) {
                return;
            }
            int[] ids = m.getAppWidgetIds(new ComponentName(c, HoldWidget.class));
            if (ids != null && ids.length > 0) {
                m.updateAppWidget(ids, current(c));
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static RemoteViews current(Context c) {
        GuardService g = GuardService.instance;
        boolean holding = g != null && g.isHolding();
        return build(c, holding, holding ? g.holdUntilWall() : 0, Prefs.durationMin(c));
    }

    /** The widget's look for a given state (kept free of the service for screenshots). */
    static RemoteViews build(Context c, boolean holding, long holdUntilWall, int durationMin) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_hold);
        if (holding) {
            long left = Math.max(0, holdUntilWall - System.currentTimeMillis());
            String until = DateFormat.getTimeFormat(c).format(new Date(holdUntilWall));
            v.setInt(R.id.w_root, "setBackgroundResource", R.drawable.widget_bg_on);
            v.setImageViewResource(R.id.w_icon, R.drawable.widget_sun_on);
            v.setTextViewText(R.id.w_title, "Не гаснет до " + until);
            v.setTextViewText(R.id.w_sub, "Нажмите, чтобы отменить");
            v.setViewVisibility(R.id.w_chip, View.GONE);
            v.setViewVisibility(R.id.w_timer, View.VISIBLE);
            v.setChronometer(R.id.w_timer, SystemClock.elapsedRealtime() + left, null, true);
            v.setChronometerCountDown(R.id.w_timer, true);
        } else {
            v.setInt(R.id.w_root, "setBackgroundResource", R.drawable.widget_bg_off);
            v.setImageViewResource(R.id.w_icon, R.drawable.widget_sun_off);
            v.setTextViewText(R.id.w_title, "Не гасить экран");
            v.setTextViewText(R.id.w_sub, "Нажмите — и не погаснет");
            v.setTextViewText(R.id.w_chip, shortDuration(durationMin));
            v.setViewVisibility(R.id.w_chip, View.VISIBLE);
            v.setViewVisibility(R.id.w_timer, View.GONE);
            v.setChronometer(R.id.w_timer, SystemClock.elapsedRealtime(), null, false);
        }
        PendingIntent tap = PendingIntent.getForegroundService(c, 10,
                new Intent(c, GuardService.class).setAction(GuardService.ACTION_HOLD_TOGGLE),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.w_root, tap);
        return v;
    }

    private static String shortDuration(int min) {
        return min == 60 ? "1 час" : min + " мин";
    }
}
