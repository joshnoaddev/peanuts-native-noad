package dev.peanuts.ui;

import android.content.Context;
import android.graphics.Typeface;

import java.io.File;

import dev.peanuts.PeanutsPrefs;

/**
 * Console mode's type: the console's own system font, as its home screen draws its words. The font is the player's: the firmware's shared font that
 * Setup's firmware step already puts in the app's own storage for the games (PeanutsPrefs.fontsDir, standard.ttf), read from there at run time. The app
 * carries no copy of it, and without the firmware (or out of Console mode) every word keeps the app's own sans-serif. PUi.face asks here first, so every
 * text the app makes with it takes the font; it is chosen again before each activity is made (Themes, onActivityPreCreated), so turning Console mode on
 * or off (the activity made again) changes it.
 */
final class ConsoleFont {
    private ConsoleFont() {}

    private static volatile Typeface base;
    private static String loadedFrom;

    /** Console mode's font for what c's process shows next: the firmware's, or none */
    static synchronized void refresh(Context c) {
        if (!ConsoleMode.on(c)) { set(null, null); return; }
        File f = new File(PeanutsPrefs.fontsDir(c), "standard.ttf");
        if (!f.isFile()) { set(null, null); return; }
        String key = f.getPath() + ':' + f.length() + ':' + f.lastModified();
        if (base != null && key.equals(loadedFrom)) return;
        try { set(Typeface.createFromFile(f), key); }
        catch (RuntimeException e) { set(null, null); }   // not a font Android reads: the app's own type
    }

    private static void set(Typeface t, String key) {
        if (t == base) return;
        base = t;
        loadedFrom = key;
    }

    /** The firmware's font whatever the mode (ConsoleIntro: the way in speaks in the type it leads to), or null without the firmware */
    static Typeface peek(Context c, int weight) {
        Typeface t = face(weight);
        if (t != null) return t;
        File f = new File(PeanutsPrefs.fontsDir(c), "standard.ttf");
        if (!f.isFile()) return null;
        try { return Typeface.createFromFile(f); }   // its one weight (face)
        catch (RuntimeException e) { return null; }
    }

    /**
     * The font for any weight, or null out of Console mode or without the firmware. Always its one real weight: the firmware's font has no bold, and
     * Android's made-up bold draws each letter wider than the room measured for it, so words ran past their edges and were cut ("Console", "Build").
     * The console's own home speaks in this one weight too
     */
    static Typeface face(int weight) { return base; }
}
