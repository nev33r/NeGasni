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
        override fun pickTaps(n: Int) {}
        override fun copyLog() {}
    }

    private val sampleLog = listOf(
        "14.12 14:05:51  ▶ Не гаснет 30 минут — автоматически: паузы 24,6 с и 25,1 с; засчитывается 23,7 с–30,5 с (тайм-аут 30,0 с)",
        "14.12 14:05:51  Касание затемнённого экрана 2 из 2 · пауза 25,1 с",
        "14.12 14:05:26  Касание затемнённого экрана 1 из 2 · пауза 24,6 с",
        "14.12 13:58:02  ■ Снова гаснет: кнопкой в уведомлении",
        "14.12 13:41:17  ▶ Не гаснет 30 минут — виджетом",
        "14.12 13:40:09  Обычное касание · пауза 2,8 с — счёт сброшен",
        "14.12 13:39:44  Касание затемнённого экрана 1 из 2 · пауза 26,3 с",
    ).joinToString("\n")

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
        s.dimMs = 6_000
        s.log = if (kind == "off") "" else sampleLog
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
