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
        final long w = DimTapDetector.autoWindowMs(t); // 9 s -> dim taps after 21..31.5 s pause

        check(w == 9_000, "auto window for 30 s timeout is 9 s (got " + w + ")");
        check(DimTapDetector.autoWindowMs(15_000) == 5_250, "auto window for 15 s is 5.25 s");
        check(DimTapDetector.autoWindowMs(60_000) == 10_000, "auto window for 1 min is 10 s");
        check(DimTapDetector.autoWindowMs(600_000) == 10_000, "auto window for 10 min is 10 s");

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
        check(!DimTapDetector.isDimTap(20_000, t, w), "20 s pause: screen not dimmed yet");
        check(DimTapDetector.isDimTap(21_000, t, w), "21 s pause: start of the window");
        check(DimTapDetector.isDimTap(31_500, t, w), "31.5 s pause: still counted (grace)");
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

        System.out.println(failures == 0 ? "ALL TESTS PASSED" : failures + " TEST(S) FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
