package ru.negasni

import android.widget.FrameLayout
import android.widget.ScrollView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams.RenderingMode
import org.junit.Rule
import org.junit.Test

class FullTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_7_PRO,
        theme = "android:Theme.DeviceDefault.NoActionBar",
        renderingMode = RenderingMode.V_SCROLL,
        useDeviceResolution = true,
    )

    @Test
    fun full() {
        val screen = MainScreen(paparazzi.context, Fake.noop, Fake.state("watch1"))
        paparazzi.snapshot(screen.root(), "full")
    }
}
