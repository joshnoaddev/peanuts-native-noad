// PEANUTS: ConsoleTones on the JVM (peanuts/tests/test_ui_sounds.py); prints "ok <n>" or exits 1 naming the first case that differs
package dev.peanuts.ui;

import java.util.Arrays;

public final class ConsoleTonesJvmTest {
    private static int n;

    static void check(String what, Object got, Object want) {
        n++;
        if (!String.valueOf(got).equals(String.valueOf(want))) {
            System.out.println("FAIL " + what + ": got " + got + ", want " + want);
            System.exit(1);
        }
    }

    public static void main(String[] args) {
        int maxLen = UiTones.RATE * 200 / 1000;
        for (UiTones t : UiTones.values()) {
            short[] p = ConsoleTones.pcm(t);
            check(t + ": non-empty", p.length > 0, true);
            check(t + ": under 200ms", p.length <= maxLen, true);
            check(t + ": starts at zero", p[0], (short) 0);
            int peak = 0;
            for (short s : p) peak = Math.max(peak, Math.abs(s));
            check(t + ": soft peak <= 0.25", peak <= Math.round(0.25 * Short.MAX_VALUE), true);
            check(t + ": heard peak > 0.03", peak > Math.round(0.03 * Short.MAX_VALUE), true);
            check(t + ": faded at end", Math.abs(p[p.length - 1]) < Math.round(0.03 * Short.MAX_VALUE), true);
            check(t + ": distinct from default", !Arrays.equals(p, t.pcm()), true);
        }
        System.out.println("ok " + n);
    }
}
