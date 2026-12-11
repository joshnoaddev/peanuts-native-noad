package dev.peanuts.ui;

/**
 * Which glyphs a controller's face buttons wear, so every key hint of the app (Home's key bar, the bottom screen, the buttons with a key) shows the
 * button the player holds: letters for an Xbox-style pad and the built-in pads of handhelds, the four shapes for a PlayStation pad. Android names the
 * buttons by place (BUTTON_A is the bottom one), and a PlayStation pad's bottom button is its cross. Plain Java (android/app/src/jvmtest's
 * PadGlyphsJvmTest); {@link Pads#style} reads the connected pad.
 */
final class PadGlyphs {
    private PadGlyphs() {}

    static final int LETTERS = 0, PLAYSTATION = 1, XBOX = 2;

    /** Sony's USB vendor ID: DualShock 4 and DualSense, wired and over Bluetooth */
    private static final int SONY = 0x054c;

    /** Resolve the pad even when a handheld's controller service reports its own USB vendor. */
    static int styleOf(int vendorId, String deviceName) {
        String name = deviceName == null ? "" : deviceName.toLowerCase(java.util.Locale.ROOT);
        if (vendorId == SONY || name.contains("dualsense") || name.contains("dualshock")
                || name.contains("playstation")) return PLAYSTATION;
        if (vendorId == 0x045e || name.contains("xbox")) return XBOX;
        return LETTERS;
    }

    /** What a key is drawn as in a style: "cross", "circle", "square", "triangle", or the key's own letters */
    static String shape(int style, String key) {
        if (key == null) return null;
        if (style != LETTERS && "+".equals(key)) return "menu";   // + is Xbox's Menu and PlayStation's Options: both three lines
        if (style == XBOX) {
            if ("L".equals(key)) return "LB";
            if ("R".equals(key)) return "RB";
        }
        if (style != PLAYSTATION) return key;
        switch (key) {
            case "A": return "cross";
            case "B": return "circle";
            case "X": return "square";
            case "Y": return "triangle";
            case "L": return "L1";
            case "R": return "R1";
            default: return key;
        }
    }

    /** A spoken name for the key, for TalkBack beside a glyph */
    static String spoken(int style, String key) {
        String s = shape(style, key);
        if ("menu".equals(s)) return style == XBOX ? "Menu" : "Options";
        return s == null ? "" : s.equals(key) ? key : s;
    }
}
