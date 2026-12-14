package ru.negasni

import android.widget.LinearLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

class OrbTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.DeviceDefault.NoActionBar",
    )

    @Test
    fun orbs() {
        val ctx = paparazzi.context
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.background = SkyDrawable(ctx.resources.displayMetrics.density)
        val row1 = LinearLayout(ctx)
        val row2 = LinearLayout(ctx)
        val size = Ui.dp(ctx, 190f)
        for ((i, m) in listOf(OrbView.OFF, OrbView.WARN, OrbView.WATCH, OrbView.HOLD).withIndex()) {
            val o = OrbView(ctx)
            o.setMode(m)
            o.setStreak(1, 2)
            o.setHold(0.72f, "21:37")
            (if (i < 2) row1 else row2).addView(o, LinearLayout.LayoutParams(size, size))
        }
        col.addView(row1)
        col.addView(row2)
        paparazzi.snapshot(col, "orbs")
    }
}
