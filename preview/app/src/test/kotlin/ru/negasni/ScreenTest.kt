package ru.negasni

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

class ScreenTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_7_PRO,
        theme = "android:Theme.DeviceDefault.NoActionBar",
    )

    private fun shot(kind: String) {
        val screen = MainScreen(paparazzi.context, Fake.noop, Fake.state(kind))
        paparazzi.snapshot(screen.root(), kind)
    }

    @Test fun watch0() = shot("watch0")
    @Test fun watch1() = shot("watch1")
    @Test fun hold() = shot("hold")
    @Test fun off() = shot("off")
    @Test fun warn() = shot("warn")
}
