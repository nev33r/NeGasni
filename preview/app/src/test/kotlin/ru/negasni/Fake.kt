package ru.negasni

internal object Fake {
    val noop = object : MainScreen.Actions {
        override fun setEnabled(on: Boolean) {}
        override fun primary() {}
        override fun pickDuration(minutes: Int) {}
        override fun pickWindow(seconds: Int) {}
        override fun setVibrate(on: Boolean) {}
        override fun setFallback(on: Boolean) {}
        override fun openPermission(which: Int) {}
    }

    fun state(kind: String): UiState {
        val s = UiState()
        s.enabled = kind != "off"
        s.overlayOk = kind != "warn"
        s.running = kind != "off" && kind != "warn"
        s.hasProbe = s.running
        s.notifOk = true
        s.batteryOk = kind != "warn"
        s.writeOk = false
        s.timeoutMs = 30_000
        s.windowMs = DimTapDetector.autoWindowMs(30_000)
        s.durationMin = 30
        when (kind) {
            "watch1" -> {
                s.streak = 1
                s.lastEvent = "Пауза 24,6 с — касание затемнённого экрана (1 из 2)"
            }
            "hold" -> {
                s.holding = true
                s.holdTotalMs = 30 * 60_000L
                s.holdLeftMs = 21 * 60_000L + 37_000L
                s.untilText = "14:35"
                s.lastEvent = "Пауза 25,1 с — второе касание затемнённого экрана → не гашу экран"
            }
            else -> s.lastEvent = "Пауза 3,2 с — обычное касание"
        }
        return s
    }
}
