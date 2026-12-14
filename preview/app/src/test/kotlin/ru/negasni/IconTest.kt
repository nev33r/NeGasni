package ru.negasni

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

class IconTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun icon() {
        val ctx = paparazzi.context
        val row = LinearLayout(ctx)
        row.setBackgroundColor(Color.parseColor("#FF3A3F4A"))
        val size = Ui.dp(ctx, 150f)
        // Adaptive icon as a launcher would mask it (circle), layers scaled like the system does.
        val frame = FrameLayout(ctx)
        val mask = GradientDrawable()
        mask.shape = GradientDrawable.OVAL
        mask.setColor(Color.BLACK)
        frame.background = mask
        frame.clipToOutline = true
        val img = ImageView(ctx)
        img.setImageDrawable(LayerDrawable(arrayOf(
            ctx.getDrawable(R.drawable.ic_launcher_bg), ctx.getDrawable(R.drawable.ic_launcher_fg))))
        img.scaleX = 1.5f
        img.scaleY = 1.5f
        frame.addView(img, FrameLayout.LayoutParams(size, size))
        row.addView(frame, LinearLayout.LayoutParams(size, size))
        val stat = ImageView(ctx)
        stat.setImageResource(R.drawable.ic_stat)
        row.addView(stat, LinearLayout.LayoutParams(Ui.dp(ctx, 48f), Ui.dp(ctx, 48f)))
        paparazzi.snapshot(row, "icon")
    }
}
