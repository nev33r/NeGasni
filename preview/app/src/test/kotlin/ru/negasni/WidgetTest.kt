package ru.negasni

import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.LinearLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

class WidgetTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_7_PRO.copy(locale = "ru"),
        theme = "android:Theme.DeviceDefault.NoActionBar",
        useDeviceResolution = true,
    )

    private val left = 21 * 60_000L + 37_000L

    private fun findChrono(v: View): Chronometer? {
        if (v is Chronometer) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findChrono(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun widget(holding: Boolean): View {
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru-RU"))
        val ctx = paparazzi.context
        val holder = FrameLayout(ctx)
        val rv = HoldWidget.build(ctx, holding, System.currentTimeMillis() + left, 30)
        val v = rv.apply(ctx, holder)
        // layoutlib's clock is not a phone's: freeze the countdown text for the picture
        findChrono(v)?.let { it.stop(); it.text = "21:37" }
        holder.addView(v)
        return holder
    }

    private fun add(col: LinearLayout, holding: Boolean, wDp: Float, hDp: Float) {
        val ctx = paparazzi.context
        val lp = LinearLayout.LayoutParams(Ui.dp(ctx, wDp), Ui.dp(ctx, hDp))
        lp.topMargin = Ui.dp(ctx, 28f)
        lp.leftMargin = Ui.dp(ctx, 16f)
        col.addView(widget(holding), lp)
    }

    @Test
    fun widget() {
        val ctx = paparazzi.context
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF5B6E9A.toInt(), 0xFF9C7FA8.toInt(), 0xFFE0A98A.toInt()))
        add(col, false, 380f, 84f)
        add(col, true, 380f, 84f)
        add(col, false, 320f, 64f)
        add(col, true, 320f, 64f)
        paparazzi.snapshot(col, "widget")
    }

    @Test
    fun preview() {
        val ctx = paparazzi.context
        val col = LinearLayout(ctx)
        col.addView(widget(false), LinearLayout.LayoutParams(Ui.dp(ctx, 360f), Ui.dp(ctx, 80f)))
        paparazzi.snapshot(col, "preview")
    }
}
