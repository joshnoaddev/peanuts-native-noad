package dev.peanuts.ui;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Console Home's way in, when Console mode is turned on (ConsoleMode.easeIn): the page fades up from the intro's ground and its parts glide in one after
 * another on a long, soft ease-out: the status bar settles down from the top, the game's name drifts in from the left, the covers glide in from the
 * right, the key bar rises from the bottom, and the shortcuts grow in one by one with the slightest settle. Short distances and long times, so it reads
 * as one fluid motion rather than pieces jumping. It starts a frame after the first frame is drawn, so the motion never shares a frame with building
 * the page, and each moving part draws on its own hardware layer meanwhile (the covers' pictures are not drawn again on every frame).
 * <p>
 * Library marks the parts as it builds them ({@link #mark}). Only alpha, translation and the shortcuts' scale move: the stage keeps its place in the
 * window, so Library's fit, which measures the stage against the page, measures what it always does. Nothing under reduced motion (ConsoleMode calls
 * this only with Motion on).
 */
final class ConsoleEntrance {
    private ConsoleEntrance() {}

    enum Part { TOP, TABS, FACTS, SHELF, ACTIONS, KEYS }

    private static final Map<View, Part> PARTS = new WeakHashMap<>();
    /** A long, soft ease-out: most of the way early, then a slow settle (an exponential's shape) */
    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final int PAGE_MS = 340, MOVE_MS = 680, SHELF_MS = 780, GROW_MS = 560, AFTER_FIRST_FRAME_MS = 32;
    private static final int[] DELAY = {0, 50, 90, 140, 260, 200};   // by Part's order
    private static final int GROW_STAGGER = 45, WAIT_FRAMES = 60;

    /** Library: v is this part of Console Home */
    static void mark(View v, Part p) { if (v != null) PARTS.put(v, p); }

    /** The page of a's window comes in, its parts each after the other; the parts are found once Library has built them (the first frames) */
    static void play(Activity a) {
        View page = a.findViewById(android.R.id.content);
        if (page == null) return;
        page.setAlpha(0f);
        page.animate().alpha(1f).setStartDelay(AFTER_FIRST_FRAME_MS).setDuration(PAGE_MS).setInterpolator(SOFT).start();
        page.postDelayed(() -> { if (page.getAlpha() < 1f && page.animate() != null) page.setAlpha(1f); }, AFTER_FIRST_FRAME_MS + PAGE_MS + 700);   // never left see-through: a fade cut short by another animation on the page
        ViewTreeObserver vto = page.getViewTreeObserver();
        vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            int frames;
            @Override public boolean onPreDraw() {
                boolean found = start(a, page);
                if (found || ++frames >= WAIT_FRAMES) {
                    ViewTreeObserver o = page.getViewTreeObserver();
                    if (o.isAlive()) o.removeOnPreDrawListener(this);
                }
                return true;
            }
        });
    }

    /** Every marked part in page set to its first pose (before this frame draws) and sent on its way; false while the covers are not built yet */
    private static boolean start(Activity a, View page) {
        boolean shelf = false;
        for (Map.Entry<View, Part> e : PARTS.entrySet()) {
            View v = e.getKey();
            if (v != null && e.getValue() == Part.SHELF && inside(v, page)) { shelf = true; break; }
        }
        if (!shelf) return false;
        for (Map.Entry<View, Part> e : PARTS.entrySet()) {
            View v = e.getKey();
            if (v == null || !inside(v, page)) continue;
            Part p = e.getValue();
            int delay = AFTER_FIRST_FRAME_MS + DELAY[p.ordinal()];
            switch (p) {
                case TOP:   slide(v, 0, -PUi.dp(a, 16), delay, MOVE_MS); break;
                case TABS:  slide(v, 0, -PUi.dp(a, 12), delay, MOVE_MS); break;
                case FACTS: slide(v, -PUi.dp(a, 28), 0, delay, MOVE_MS); break;
                case SHELF: slide(v, PUi.dp(a, 72), 0, delay, SHELF_MS); break;
                case KEYS:  slide(v, 0, PUi.dp(a, 16), delay, MOVE_MS); break;
                case ACTIONS: grow(v, delay); break;
            }
        }
        java.util.List<View> moved = new java.util.ArrayList<>();
        for (Map.Entry<View, Part> e : PARTS.entrySet()) {
            View v = e.getKey();
            if (v == null || !inside(v, page)) continue;
            moved.add(v);
            if (e.getValue() == Part.ACTIONS && v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) moved.add(((ViewGroup) v).getChildAt(i));
        }
        page.postDelayed(() -> { if (page.getAlpha() >= 1f) for (View v : moved) settled(v); }, SETTLED_MS);   // not while the page leaves (ConsoleMode's way out)   // every part in place in the end, whatever cut its move short (a key pressed meanwhile)
        PARTS.clear();
        return true;
    }

    /** The longest move's end (the caption after the last circle), and a little after */
    private static final int SETTLED_MS = AFTER_FIRST_FRAME_MS + 260 + GROW_STAGGER * 6 + GROW_MS + PAGE_MS + 300;

    /** A part where it rests: seen, unmoved, its size (a focused circle keeps the focus's own) */
    private static void settled(View v) {
        if (v.getAlpha() >= 1f && v.getTranslationX() == 0f && v.getTranslationY() == 0f) return;
        v.setAlpha(1f);
        v.setTranslationX(0f);
        v.setTranslationY(0f);
        if (!v.isFocused()) { v.setScaleX(1f); v.setScaleY(1f); }
    }

    /** From (dx, dy), faded, gliding into place */
    private static void slide(View v, float dx, float dy, int delay, int ms) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationX(dx);
        v.setTranslationY(dy);
        v.animate().alpha(1f).translationX(0f).translationY(0f).setStartDelay(delay).setDuration(ms).setInterpolator(SOFT).withLayer().start();
    }

    /** The shortcuts' circles one by one, each growing from a little smaller with the slightest settle; the row's caption fades in after the last */
    private static void grow(View row, int delay) {
        if (!(row instanceof ViewGroup)) { slide(row, 0, 0, delay, MOVE_MS); return; }
        ViewGroup g = (ViewGroup) row;
        Interpolator settle = new OvershootInterpolator(0.7f);
        int n = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            c.animate().cancel();
            c.setAlpha(0f);
            if (c.isFocusable()) {   // a circle
                c.setScaleX(0.85f);
                c.setScaleY(0.85f);
                c.setTranslationY(PUi.dp(row.getContext(), 10));
                c.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setStartDelay(delay + GROW_STAGGER * n).setDuration(GROW_MS)
                        .setInterpolator(settle).withLayer().start();
                n++;
            } else {   // the caption, as the last circle settles
                c.animate().alpha(1f).setStartDelay(delay + GROW_STAGGER * 6 + GROW_MS / 2).setDuration(PAGE_MS).setInterpolator(SOFT).start();
            }
        }
    }

    // ---- The way out ----

    private static final int LEAVE_MS = 240, LEAVE_PAGE_MS = 260;
    private static final Interpolator AWAY = new PathInterpolator(0.5f, 0f, 0.75f, 0.4f);   // starts softly, leaves briskly

    /**
     * Leaving Console mode (ConsoleMode.set): Console Home's parts step away the way they came, quicker (the top bar up, the title left, the row of games
     * to the right, the round buttons shrinking, the footer down), the page fades as they go, then then runs (the classic look made). A page without
     * Console Home's parts (the Theme page's switch) only fades. then runs once, whatever cuts the moves short
     */
    static void leave(Activity a, Runnable then) {
        View page = a.findViewById(android.R.id.content);
        boolean[] once = {false};
        Runnable go = () -> {
            if (once[0] || a.isFinishing() || a.isDestroyed()) return;
            once[0] = true;
            // Android keeps the window (and this content view) when it makes the activity again: never left see-through, whatever comes next
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { if (page.getAlpha() < 1f && !page.hasTransientState()) page.animate().alpha(1f).setStartDelay(0).setDuration(200).start(); }, 1800);
            then.run();
        };
        if (page == null || !page.isAttachedToWindow()) { go.run(); return; }
        int n = 0;
        for (Map.Entry<View, Part> e : PARTS.entrySet()) {
            View v = e.getKey();
            if (v == null || !inside(v, page) || !v.isShown()) continue;
            int delay = 20 * (5 - Math.min(5, e.getValue().ordinal()));   // the lower parts first, the top bar last: the reverse of the way in
            float d = PUi.dp(a, 1);
            switch (e.getValue()) {
                case TOP:   away(v, 0, -12 * d, 1f, delay); break;
                case TABS:  away(v, 0, -8 * d, 1f, delay); break;
                case FACTS: away(v, -20 * d, 0, 1f, delay); break;
                case SHELF: away(v, 56 * d, 0, 1f, delay); break;
                case ACTIONS: away(v, 0, 8 * d, 0.92f, delay); break;
                case KEYS:  away(v, 0, 12 * d, 1f, delay); break;
            }
            n++;
        }
        page.animate().cancel();
        page.animate().alpha(0f).setStartDelay(n > 0 ? 90 : 0).setDuration(LEAVE_PAGE_MS).setInterpolator(AWAY).withEndAction(go).start();
        page.postDelayed(go, LEAVE_PAGE_MS + 500);   // the fade cut short: the switch all the same
    }

    private static void away(View v, float dx, float dy, float scale, int delay) {
        v.animate().cancel();
        v.animate().alpha(0f).translationX(dx).translationY(dy).scaleX(scale).scaleY(scale).setStartDelay(delay).setDuration(LEAVE_MS)
                .setInterpolator(AWAY).withLayer().start();
    }

    /** The classic look after Console mode: the page comes up whole, softly (never left see-through) */
    static void fadeIn(Activity a) {
        View page = a.findViewById(android.R.id.content);
        if (page == null) return;
        page.setAlpha(0f);
        page.animate().alpha(1f).setStartDelay(AFTER_FIRST_FRAME_MS).setDuration(PAGE_MS).setInterpolator(SOFT).start();
        page.postDelayed(() -> { if (page.getAlpha() < 1f) page.setAlpha(1f); }, AFTER_FIRST_FRAME_MS + PAGE_MS + 700);
    }

    private static boolean inside(View v, View page) {
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == page) return true;
        return false;
    }
}
