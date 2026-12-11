package dev.peanuts.ui;

import android.app.Activity;
import android.app.Application;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.DisplayMetrics;

/**
 * The launcher's screens at the Thor's proportions on a larger screen, as a console docked to a TV draws its menus as on its own screen, only larger.
 * Every page is laid out in dp for the Thor's top screen, 411 dp high: on a tablet of 800 dp and more the same dp leave the covers, the type and the
 * buttons small in a sea of room. Where the window's smallest side is wider than {@link #REF_DP}, the activity's density is raised so that side counts
 * REF_DP (at most {@link #MAX} times the system's), and its Configuration's dp sizes with it, so a page that asks how wide the screen is gets the same
 * answer its views are drawn at: the same layout as on the Thor, filling the same share of the screen. The Thor and a phone are at REF_DP or below and
 * keep the system's density exactly (a smaller screen is never drawn smaller).
 * <p>
 * The activity's own Resources are changed in place, before its views are made (onActivityPreCreated) and again when it handles a size change itself
 * ({@link #apply}, MainActivity.onConfigurationChanged): Android sets the system's density back on every configuration change. Only the launcher's
 * process (ThemeStart): a game's screens keep the system's density.
 */
public final class UiScale {
    private UiScale() {}

    /** The smallest side, in dp, the launcher's pages are laid out for: the Thor's top screen */
    static final int REF_DP = 411;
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
     * The activity's Resources at its scale. Nothing when they are at another density than the system's already (scaled before, and no configuration
     * change since), so a second call changes nothing
     */
    public static void apply(Activity a) {
        Resources r = a.getResources();
        Configuration cf = r.getConfiguration();
        DisplayMetrics dm = r.getDisplayMetrics();
        int system = Resources.getSystem().getConfiguration().densityDpi;
        if (system <= 0 || cf.densityDpi != system) { density = dm.density; return; }
        float s = scale(cf.smallestScreenWidthDp);
        if (s <= 1f) { density = dm.density; return; }
        int dpi = Math.round(system * s);
        float f = system / (float) dpi;
        cf.densityDpi = dpi;
        cf.screenWidthDp = Math.round(cf.screenWidthDp * f);
        cf.screenHeightDp = Math.round(cf.screenHeightDp * f);
        cf.smallestScreenWidthDp = Math.round(cf.smallestScreenWidthDp * f);
        dm.densityDpi = dpi;
        dm.density = dpi / (float) DisplayMetrics.DENSITY_DEFAULT;
        dm.scaledDensity = dm.density * cf.fontScale;
        density = dm.density;
    }

    private static volatile float density;   // the last activity's, 0 before the first

    /** The density the launcher's pages are drawn at now, for code that has no context at hand (SectionUi.dp); the system's before any activity */
    public static float density() {
        float d = density;
        return d > 0 ? d : Resources.getSystem().getDisplayMetrics().density;
    }
}
