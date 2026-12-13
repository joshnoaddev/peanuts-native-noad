package dev.peanuts.ui;

import android.app.Activity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.EditText;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Console mode's press under a finger, as the console's touch screen: the control a finger lands on gives at once (no wait for the scroll to rule out a
 * drag, as Android's pressed state does), stays down while held, and comes back up when the finger lifts, slides off, or the page scrolls. A tile or a
 * button gives more, a row as wide as the page only a hair. Only inside the places marked with zone() (the game page, Builds, Settings, the Theme page, the companions'
 * catalog); every touch passes here first from the window's callback (HomePinch) or the activity's own dispatch (ThemePage, CatalogActivity), and nothing here takes a touch or changes where it goes.
 */
public final class TouchSink {
    private TouchSink() {}

    private static final Map<View, Boolean> ZONES = new WeakHashMap<>();
    private static final float SMALL = 0.95f, WIDE = 0.985f;   // a tile or a button; a row
    private static final int DOWN_MS = 60;

    private static WeakReference<View> down;
    private static float x0, y0;

    /** A place whose controls sink under a finger in Console mode (its own descendants, whatever is laid in it later) */
    public static void zone(View v) { if (v != null) ZONES.put(v, Boolean.TRUE); }

    /** Every touch of the launcher's window, before it is dispatched (HomePinch's window callback) */
    public static void feed(Activity a, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                release();
                if (ZONES.isEmpty() || !Motion.on() || !ConsoleMode.on(a)) return;
                View root = a.getWindow().getDecorView();
                View v = under(root, (int) e.getRawX(), (int) e.getRawY());
                if (v == null || !inZone(v) || FocusFrame.ownsRing(v) || v instanceof EditText || v instanceof HomeShelf) return;
                if (v.getHeight() > root.getHeight() / 2) return;   // a page-sized place that takes taps (a scrim, a pane): not a control
                x0 = e.getRawX(); y0 = e.getRawY();
                press(v);
                return;
            }
            case MotionEvent.ACTION_MOVE: {
                View v = down == null ? null : down.get();
                if (v == null) return;
                int slop = ViewConfiguration.get(a).getScaledTouchSlop();
                if (Math.abs(e.getRawX() - x0) > slop || Math.abs(e.getRawY() - y0) > slop) release();   // a scroll or a drag: it lets go
                return;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                release();
                return;
            default:
        }
    }

    private static void press(View v) {
        float s = v.getHeight() > 0 && v.getWidth() > v.getHeight() * 4 ? WIDE : SMALL;   // a long row barely moves; a tile or a button gives
        // no cancel: the page's own entrance (Motion.enterPage: its alpha and rise) goes on; starting the scale stops only a scale already running
        v.setPivotX(v.getWidth() / 2f);
        v.setPivotY(v.getHeight() / 2f);
        v.animate().scaleX(s).scaleY(s).setStartDelay(0).setDuration(DOWN_MS).setInterpolator(Motion.OUT).start();
        down = new WeakReference<>(v);
    }

    private static void release() {
        View v = down == null ? null : down.get();
        down = null;
        if (v == null) return;
        v.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(Motion.SNAP).setInterpolator(Motion.OUT).start();
    }

    private static boolean inZone(View v) {
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (ZONES.containsKey(p)) return true;
        return false;
    }

    private static final int[] AT = new int[2];

    /** The deepest shown, enabled, clickable view under a point of the screen (the topmost child first), or null */
    private static View under(View v, int x, int y) {
        if (v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0f) return null;
        v.getLocationOnScreen(AT);
        if (x < AT[0] || y < AT[1] || x >= AT[0] + v.getWidth() * v.getScaleX() || y >= AT[1] + v.getHeight() * v.getScaleY()) return null;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View hit = under(g.getChildAt(i), x, y);
                if (hit != null) return hit;
            }
        }
        return v.isEnabled() && (v.isClickable() || v.isLongClickable()) ? v : null;
    }
}
