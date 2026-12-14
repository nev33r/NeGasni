import ru.negasni.DimTapDetector;

/** Plain-Java checks of the detection logic (run by build.py, no phone needed). */
public class DimTapDetectorTest {

    private static int failures;

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) {
            failures++;
        }
    }

    public static void main(String[] args) {
        final long t = 30_000;                         // screen timeout 30 s
        final long w = DimTapDetector.autoWindowMs(t); // 6.3 s -> dim taps after 23.7..30.5 s pause

        // The window is exactly the time the screen is dimmed (AOSP: min(7 s, 20%)) + 0.3 s.
        check(w == 6_300, "auto window for 30 s timeout is 6.3 s (got " + w + ")");
        check(DimTapDetector.autoWindowMs(15_000) == 3_300, "auto window for 15 s is 3.3 s");
        check(DimTapDetector.autoWindowMs(60_000) == 7_300, "auto window for 1 min is 7.3 s");
        check(DimTapDetector.autoWindowMs(600_000) == 7_300, "auto window for 10 min is 7.3 s");
        check(DimTapDetector.autoWindowMs(30_000, 10_000, 0.5f) == 10_300,
                "the phone's own dim settings are used (10 s max, 50%)");

        // 1. The main scenario: dim -> tap -> dim -> tap  => fire on the 2nd tap.
        DimTapDetector d = new DimTapDetector(2);
        d.reset(0);
        check(!d.onTouch(25_000, t, w) && d.streak() == 1, "1st tap after 25 s pause counts (1 of 2)");
        check(d.onTouch(49_000, t, w), "2nd tap after another 24 s pause turns the mode on");
        check(d.streak() == 0, "counter starts again after firing");

        // 2. An ordinary tap in between breaks the chain.
        d = new DimTapDetector(2);
        d.reset(0);
        d.onTouch(25_000, t, w);
        check(!d.onTouch(30_000, t, w) && d.streak() == 0, "ordinary tap (5 s pause) resets the chain");
        check(!d.onTouch(55_000, t, w) && d.streak() == 1, "next dim tap is 1 of 2 again");

        // 3. Taps that are too early or too late are not dim taps.
        check(!DimTapDetector.isDimTap(21_000, t, w), "21 s pause: screen not dimmed yet (counted in 1.2)");
        check(!DimTapDetector.isDimTap(23_500, t, w), "23.5 s pause: still before dimming");
        check(DimTapDetector.isDimTap(23_700, t, w), "23.7 s pause: start of the window");
        check(DimTapDetector.isDimTap(30_500, t, w), "30.5 s pause: still counted (grace)");
        check(!DimTapDetector.isDimTap(31_000, t, w), "31 s pause: something else kept the screen on");
        check(!DimTapDetector.isDimTap(40_000, t, w), "40 s pause: the screen was already off");

        // 4. Screen on/unlock restarts the idle timer and the chain.
        d = new DimTapDetector(2);
        d.reset(0);
        d.onTouch(25_000, t, w);
        d.activity(100_000);
        check(d.streak() == 0, "screen on resets the chain");
        check(!d.onTouch(124_000, t, w) && d.streak() == 1, "pause is measured from screen on");

        // 5. Timeout "never" / unknown start.
        check(!DimTapDetector.isDimTap(25_000, Integer.MAX_VALUE, w), "timeout 'never' never fires");
        d = new DimTapDetector(2);
        check(!d.onTouch(25_000, t, w) && d.streak() == 0, "first touch with unknown start does not count");

        // 6. Three dim taps in a row: fires on 2nd, then counts again from 1.
        d = new DimTapDetector(2);
        d.reset(0);
        d.onTouch(26_000, t, w);
        boolean fired = d.onTouch(52_000, t, w);
        boolean third = d.onTouch(78_000, t, w);
        check(fired && !third && d.streak() == 1, "after firing the next dim tap is 1 of 2");

        // 7. "3 раза": fires only on the third dim tap in a row.
        d = new DimTapDetector(3);
        d.reset(0);
        boolean a = d.onTouch(25_000, t, w);
        boolean b = d.onTouch(50_000, t, w);
        boolean c = d.onTouch(75_000, t, w);
        check(!a && !b && c, "3 taps required: fires on the 3rd");

        // 8. Switching 2 -> 3 in the middle of a chain starts it again.
        d = new DimTapDetector(2);
        d.reset(0);
        d.onTouch(25_000, t, w);
        d.setRequired(3);
        check(d.streak() == 0 && d.required() == 3, "changing the number resets the chain");
        d.setRequired(3);
        check(d.required() == 3, "setting the same number keeps it");

        System.out.println(failures == 0 ? "ALL TESTS PASSED" : failures + " TEST(S) FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
