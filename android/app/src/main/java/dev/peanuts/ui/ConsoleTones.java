package dev.peanuts.ui;

/**
 * Switch-inspired synthesized UI tones (plain Java, runs on the JVM in ConsoleTonesJvmTest):
 * warm tactile pops, soft hollow edge thuds, and crisp harmonic chimes played through Sounds
 * when Console view or a Console theme is active.
 */
final class ConsoleTones {
    private ConsoleTones() {}

    private static final int RATE = UiTones.RATE;

    static short[] pcm(UiTones t) {
        switch (t) {
            case MOVE: return pop(340f, 620f, 8, 22, 0.28f, 0.15f, 0.14f);
            case TAB: return concat(
                    glide(523f, 587f, 24, 0.22f, 0.13f, 5.0),
                    tone(784f, 28, 0.22f, 0.13f, 5.0));
            case SELECT: return concat(
                    pop(659f, 659f, 3, 28, 0.20f, 0.12f, 0.15f),
                    tone(988f, 42, 0.20f, 0.15f, 5.2));
            case HEAVY: return concat(
                    tone(523f, 36, 0.25f, 0.15f, 4.8),
                    tone(659f, 36, 0.25f, 0.15f, 4.8),
                    tone(1047f, 70, 0.25f, 0.15f, 5.5));
            case OPEN: return concat(
                    tone(440f, 30, 0.20f, 0.13f, 5.0),
                    tone(659f, 44, 0.20f, 0.13f, 5.5));
            case BACK: return concat(
                    tone(659f, 24, 0.18f, 0.13f, 5.0),
                    glide(440f, 392f, 34, 0.18f, 0.13f, 5.5));
            case EDGE: return concat(
                    glide(210f, 165f, 22, 0.12f, 0.10f, 5.5),
                    glide(175f, 140f, 26, 0.12f, 0.10f, 5.5));
            case DONE: return concat(
                    tone(523f, 38, 0.22f, 0.13f, 5.0),
                    tone(659f, 38, 0.22f, 0.13f, 5.0),
                    tone(784f, 38, 0.22f, 0.13f, 5.0),
                    tone(1047f, 38, 0.22f, 0.13f, 5.5));
            default: return concat(
                    tone(280f, 34, 0.15f, 0.13f, 5.2),
                    tone(210f, 44, 0.15f, 0.13f, 5.5));
        }
    }

    private static short[] tone(float hz, int ms, float harm2, float level, double decay) {
        return glide(hz, hz, ms, harm2, level, decay);
    }

    private static short[] glide(float startHz, float endHz, int ms, float harm2, float level, double decay) {
        int n = RATE * ms / 1000;
        short[] out = new short[n];
        double phase = 0;
        double attackSamples = RATE * 0.0015;
        for (int i = 0; i < n; i++) {
            double frac = (double) i / n;
            double hz = startHz + (endHz - startHz) * frac;
            phase += 2.0 * Math.PI * hz / RATE;
            double env = Math.min(1.0, i / attackSamples) * Math.exp(-decay * frac);
            double sig = Math.sin(phase) + harm2 * Math.sin(2.0 * phase);
            double norm = 1.0 + harm2;
            out[i] = clamp(sig / norm * env * level * Short.MAX_VALUE);
        }
        return out;
    }

    private static short[] pop(float startHz, float endHz, int glideMs, int totalMs, float harm2, float click, float level) {
        int n = RATE * totalMs / 1000;
        int glideN = Math.max(1, RATE * glideMs / 1000);
        int clickN = Math.max(1, RATE * 2 / 1000);
        short[] out = new short[n];
        double phase = 0;
        double clickPhase = 0;
        double attackSamples = RATE * 0.0015;
        for (int i = 0; i < n; i++) {
            double gFrac = Math.min(1.0, (double) i / glideN);
            double hz = startHz + (endHz - startHz) * gFrac;
            phase += 2.0 * Math.PI * hz / RATE;
            clickPhase += 2.0 * Math.PI * 1800.0 / RATE;
            double env = Math.min(1.0, i / attackSamples) * Math.exp(-5.5 * i / n);
            double transientSig = i < clickN ? click * Math.sin(clickPhase) * (1.0 - (double) i / clickN) : 0.0;
            double sig = Math.sin(phase) + harm2 * Math.sin(2.0 * phase) + transientSig;
            double norm = 1.0 + harm2 + click;
            out[i] = clamp(sig / norm * env * level * Short.MAX_VALUE);
        }
        return out;
    }

    private static short[] concat(short[]... parts) {
        int total = 0;
        for (short[] p : parts) total += p.length;
        short[] out = new short[total];
        int at = 0;
        for (short[] p : parts) {
            System.arraycopy(p, 0, out, at, p.length);
            at += p.length;
        }
        return out;
    }

    private static short clamp(double v) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(v)));
    }
}
