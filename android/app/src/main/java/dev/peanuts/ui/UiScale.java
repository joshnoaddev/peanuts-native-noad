package dev.peanuts.ui;

import android.app.Activity;
import android.app.Application;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.DisplayMetrics;

/**
 * Console mode's screens grown with a larger screen, as a console docked to a TV draws its menus larger. Only in Console mode (ConsoleMode.on): Peanuts
 * Native's classic look keeps the system's density on every screen. Every page is laid out in dp for a handheld
 * (the Thor's top screen is 411 dp high): on a tablet of 800 dp and more the same dp leave the covers, the type and the buttons small in a sea of
 * room. Where the window's smallest side is wider than {@link #REF_DP}, the activity's density is raised so that side counts REF_DP (at most
 * {@link #MAX} times the system's), and its Configuration's dp sizes with it, so a page that asks how wide the screen is gets the same answer its views
 * are drawn at. The Thor, a phone and a small tablet are at REF_DP or below and keep the system's density exactly (a smaller screen is never drawn
 * smaller).
 * <p>
 * The activity's own Resources are changed in place, before its views are made (onActivityPreCreated) and again when it handles a size change itself
 * ({@link #apply}, MainActivity.onConfigurationChanged): Android sets the system's density back on every configuration change. Only the launcher's
 * process (ThemeStart): a game's screens keep the system's density.
 */
public final class UiScale {
    private UiScale() {}

    /**
     * The smallest side, in dp, the launcher's pages are laid out for on a larger screen. Not the Thor's 411 dp itself: Console Home's fixed covers and
     * shortcuts need about 430 dp of height and scroll on the Thor, so a tablet drawn at 411 dp lost its shortcuts under the screen's edge (a 920 dp
     * tablet at 2.2 times). At 600 dp the same tablet is about 1.5 times its system's density and every Home fits on one screen
     */
    static final int REF_DP = 600;
    /** The most the density is raised: only a guard against a nonsense display size, far above any tablet's or TV's need */
    static final float MAX = 4f;

    /** ThemeStart, the launcher's process: every activity at its scale before its views are made */
    static void start(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityPreCreated(Activity a, Bundle saved) { apply(a); }
            @Override public void onActivityCreated(Activity a, Bundle saved) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle out) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    /** The scale for a window whose smallest side is swDp at the system's density: 1 up to REF_DP, then up to MAX */
    static float scale(int swDp) {
        if (swDp <= REF_DP) return 1f;
        return Math.min(MAX, swDp / (float) REF_DP);
    }

    /**
     * The activity's Resources at its scale: Console mode's (ConsoleMode.on) on a large screen, else the system's own density, so Peanuts Native's
     * classic look is never scaled and a switch out of Console mode (the activity made again, which may keep the scaled Resources) gets the system's
     * back. The sizes go from the density they are at now to the one wanted, so a second call changes nothing
     */
    public static void apply(Activity a) {
        Resources r = a.getResources();
        Configuration cf = r.getConfiguration();
        DisplayMetrics dm = r.getDisplayMetrics();
        int system = Resources.getSystem().getConfiguration().densityDpi;
        int now = cf.densityDpi;
        if (system <= 0 || now <= 0) { density = dm.density; return; }
        int swSystem = Math.round(cf.smallestScreenWidthDp * now / (float) system);   // the smallest side at the system's density
        float s = ConsoleMode.on(a) ? scale(swSystem) : 1f;
        int dpi = s <= 1f ? system : Math.round(system * s);
        if (dpi != now) {
            float f = now / (float) dpi;
            cf.densityDpi = dpi;
            cf.screenWidthDp = Math.round(cf.screenWidthDp * f);
            cf.screenHeightDp = Math.round(cf.screenHeightDp * f);
            cf.smallestScreenWidthDp = Math.round(cf.smallestScreenWidthDp * f);
            dm.densityDpi = dpi;
            dm.density = dpi / (float) DisplayMetrics.DENSITY_DEFAULT;
            dm.scaledDensity = dm.density * cf.fontScale;
        }
        density = dm.density;
    }

    private static volatile float density;   // the last activity's, 0 before the first

    /** The density the launcher's pages are drawn at now, for code that has no context at hand (SectionUi.dp); the system's before any activity */
    public static float density() {
        float d = density;
        return d > 0 ? d : Resources.getSystem().getDisplayMetrics().density;
    }
}
