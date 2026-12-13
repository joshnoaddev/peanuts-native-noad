package dev.peanuts.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Row's, Carousel's and Console's strip of covers (HomeViews): every game's cover in one strip. Row and Carousel show the chosen one large and the others
 * small beside it (Row at the left edge, Carousel in the middle); Console shows uniform square tiles with a pulsing focus border. One focusable view for a
 * controller: left and right choose the game before or after it (the covers glide, 150 ms in Row/Console, 200 ms in Carousel; a fade under reduced motion),
 * A is the cover's tap, up and down leave the strip. A finger swipes it (a drag follows the finger, a flick carries on, it settles on a game, never past the
 * ends); a tap on another cover chooses it, a tap on the chosen one is its tap (Play, the sheet), a long press its second action. Covers move by their
 * translation and scale only: a move lays nothing out. TalkBack reads the chosen game and scrolls with its gestures.
 */
final class HomeShelf extends ViewGroup implements FocusGlide.Part {
    /** What the strip tells its owner (Library) */
    interface Listener {
        /** Another game is the chosen one; byUser: a key, a swipe or a tap (not a rebuild) */
        void chosen(int index, boolean byUser);
        void tap(int index);
        void hold(int index);
        /** What TalkBack says for the game at index */
        CharSequence describe(int index);
    }

    private final int mode;
    private final Listener listener;
    private final List<View> covers = new ArrayList<>();
    private int big, small, gap;
    private int sel;
    private float pos;   // the strip's place in games: sel when it rests, fractional while it moves
    private ValueAnimator settle;
    private Drawable frame;   // the app's focus frame (PadFocus puts it on the focused view as its foreground): drawn round the chosen cover, not the strip
    private ConsoleHome.PulseBorder pulse;
    private Runnable onPlace;
    private final android.graphics.Rect fr = new android.graphics.Rect();
    private final int slop, minFling;
    private VelocityTracker tracker;
    private float downX, downY, downPos;
    private boolean dragging, pressed;
    private final Runnable longPress;
    private final int[] at = new int[2];

    HomeShelf(Context c, int mode, Listener l) {
        super(c);
        this.mode = mode;
        listener = l;
        setFocusable(true);
        setFocusableInTouchMode(mode == HomeViews.CONSOLE);   // Console: a tap takes the cursor too, as the console's touch screen (the round buttons' own first tap)
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setDefaultFocusHighlightEnabled(false);   // the frame round the chosen cover is the focus: no grey over the whole strip
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity();
        longPress = () -> {
            if (!pressed || dragging) return;
            pressed = false;
            rise();
            int i = under(downX, downY);
            if (i < 0) return;
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            if (i != sel) choose(i, true, true);
            listener.hold(i);
        };
    }

    /** The covers (one per game, in the order shown) and the game chosen; sizes in px */
    void set(List<View> views, int chosen, int bigPx, int smallPx, int gapPx) {
        removeAllViews();
        covers.clear();
        covers.addAll(views);
        big = bigPx; small = smallPx; gap = gapPx;
        for (View v : views) {
            v.setClickable(false);
            v.setFocusable(false);
            v.setLongClickable(false);
            v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            addView(v, new LayoutParams(big, big));
        }
        sel = covers.isEmpty() ? 0 : Math.max(0, Math.min(covers.size() - 1, chosen));
        pos = sel;
        place();
        describe();
    }

    int chosen() { return sel; }

    /** The covers' sizes again (Library fits the large one to the room the page leaves): laid out anew */
    void resize(int bigPx, int smallPx) {
        if (bigPx == big && smallPx == small) return;
        big = bigPx; small = smallPx;
        for (View v : covers) { ViewGroup.LayoutParams lp = v.getLayoutParams(); lp.width = big; lp.height = big; }
        requestLayout();
    }
    int count() { return covers.size(); }
    View cover(int i) { return i >= 0 && i < covers.size() ? covers.get(i) : null; }
    void setOnPlace(Runnable r) { onPlace = r; }

    float chosenCenterX() {
        if (covers.isEmpty()) return 0f;
        View v = covers.get(sel);
        return v.getLeft() + v.getTranslationX() + (big * v.getScaleX()) / 2f;
    }

    /** Chooses a game: glides there (animate), else jumps; byUser tells the listener a person did it */
    void choose(int i, boolean animate, boolean byUser) {
        if (covers.isEmpty()) return;
        i = Math.max(0, Math.min(covers.size() - 1, i));
        boolean changed = i != sel;
        sel = i;
        if (settle != null) settle.cancel();
        if (animate && Motion.on() && Math.abs(pos - i) > 0.001f) {
            settle = ValueAnimator.ofFloat(pos, i);
            settle.setDuration(mode == HomeViews.CAROUSEL ? 200 : mode == HomeViews.CONSOLE ? 190 : 150);   // Console: the cursor jumps, the row glides when it has to
            settle.setInterpolator(mode == HomeViews.CONSOLE ? GLIDE : Motion.OUT);
            settle.addUpdateListener(x -> { pos = (float) x.getAnimatedValue(); place(); });
            settle.start();
        } else {
            pos = i;
            place();
            if (animate && changed) {   // reduced motion: the new cover fades in where it is, nothing glides
                View v = covers.get(i);
                v.setAlpha(0.35f);
                v.animate().alpha(1f).setDuration(Motion.ENTER).setInterpolator(Motion.OUT);
            }
        }
        describe();
        if (changed && byUser) landPop();
        if (changed) listener.chosen(i, byUser);
    }

    // ---- Console: the frame's landing pop and the bump at an end, as a console's home moves its cursor ----

    private static final int POP_MS = 120, BUMP_MS = 240, POP_DP = 3, BUMP_DP = 6;
    private static final float SINK = 0.965f;   // a finger on the framed game: it sinks this far while held, as a press of the console's screen
    private float pop, bump;   // pop: the frame's swell, 0 to 1; bump: the chosen cover's push toward an end, in px
    private ValueAnimator popAnim, bumpAnim;

    /** The frame swells a hair as it lands on the next cover and settles back (Console, with Motion on) */
    private void landPop() {
        if (mode != HomeViews.CONSOLE || !Motion.on() || Motion.isHeld() || dragging) return;   // a drag or a held direction runs along the row: the frame does not flicker at each cover
        if (popAnim != null) popAnim.cancel();
        popAnim = ValueAnimator.ofFloat(0f, 1f);
        popAnim.setDuration(POP_MS);
        popAnim.setInterpolator(Motion.LINEAR);
        popAnim.addUpdateListener(x -> { float v = (float) x.getAnimatedValue(); pop = (float) Math.sin(Math.PI * Math.pow(v, 0.5)); invalidate(); });   // out at once, settles back
        popAnim.start();
    }

    /** A press past an end: the chosen cover and its frame nudge toward it and spring back (dir -1 the left end, 1 the right) */
    private void edgeBump(int dir) {
        if (mode != HomeViews.CONSOLE || !Motion.on()) return;
        if (bumpAnim != null) bumpAnim.cancel();
        float amp = PUi.dp(getContext(), BUMP_DP) * dir;
        bumpAnim = ValueAnimator.ofFloat(0f, 1f);
        bumpAnim.setDuration(BUMP_MS);
        bumpAnim.setInterpolator(Motion.LINEAR);
        bumpAnim.addUpdateListener(x -> {
            float v = (float) x.getAnimatedValue();
            bump = amp * (float) (Math.sin(Math.PI * Math.min(1f, v * 1.15f)) * Math.pow(1f - v, 0.6));   // out fast, back with a soft settle
            place();
        });
        bumpAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) { bump = 0f; place(); }
        });
        bumpAnim.start();
    }

    // ---- Layout: every cover is laid out large once; where it shows and how large is its translation and scale ----

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        for (View v : covers) v.measure(MeasureSpec.makeMeasureSpec(big, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(big, MeasureSpec.EXACTLY));
        setMeasuredDimension(width, big);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int left = mode == HomeViews.CAROUSEL ? (getWidth() - big) / 2 : 0;
        for (View v : covers) v.layout(left, 0, left + big, big);
        place();
    }

    // ---- Console: the row as the console's, from a lead at the left out past the screen's right edge ----

    private static final float LEAD = 0.083f;   // the first game's left edge, as a part of the window's width (the console's: 83 of 1000)
    private static final android.view.animation.Interpolator GLIDE = new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.3f, 1f);   // the row's glide: quick away, soft landing   // the first game's left edge, as a part of the window's width
    private float lead, cScroll, dragScroll;   // lead: in the strip's own px; cScroll: how far the row has moved left; dragScroll: cScroll when a drag began

    /**
     * Where the row stands for pos, as the console's moves it: the cursor walks across the games that show, and the row moves only when the cursor would
     * leave them (past the right edge, less a quarter of a game so the next one looks in, or back before the lead); a finger's drag moves the row itself
     */
    /**
     * The strip's place in its window as laid out, into at: its own and its parents' slides left out (Console Home's entrance slides the row in from the
     * right; read mid-slide, the lead stayed short of the margin by what was left of the slide)
     */
    private void restingAt() {
        float x = 0f, y = 0f;
        View v = this;
        while (true) {
            x += v.getLeft();
            y += v.getTop();
            android.view.ViewParent p = v.getParent();
            if (!(p instanceof View)) break;
            View pv = (View) p;
            x -= pv.getScrollX();
            y -= pv.getScrollY();
            v = pv;
        }
        at[0] = Math.round(x);
        at[1] = Math.round(y);
    }

    /** Console: where the first game's left edge stands in the strip, px (the title line above it starts there too) */
    float lead() { return lead; }

    /** Console: where the chosen game's left edge stands now, px in the strip (the title follows it, as the console's name over the cursor) */
    float selLeft() {
        if (covers.isEmpty()) return lead;
        View v = covers.get(Math.max(0, Math.min(covers.size() - 1, sel)));
        return v.getLeft() + v.getTranslationX();
    }

    private void consoleScroll(float screenLeft, float screenRight) {
        float step = big + gap, total = covers.size() * big + Math.max(0, covers.size() - 1) * gap;
        lead = Math.max(0f, (screenRight - screenLeft) * LEAD + screenLeft);
        float right = screenRight - big * 0.25f;
        if (dragging) cScroll = dragScroll + (pos - downPos) * step;
        else {
            float tl = lead + pos * step - cScroll;
            if (tl + big > right) cScroll = lead + pos * step + big - right;
            if (tl < lead) cScroll = pos * step;
        }
        cScroll = Math.max(0f, Math.min(Math.max(0f, lead + total - right), cScroll));
    }

    /** Each cover's place for pos: size, then where (Row: bottoms in a line, Carousel: centres, Console: uniform tiles); covers far off the screen are not drawn */
    private void place() {
        int w = getWidth();
        if (w == 0 || big == 0) return;
        restingAt();
        float screenLeft = -at[0], screenRight = screenLeft + getRootView().getWidth();
        if (mode == HomeViews.CONSOLE) {
            consoleScroll(screenLeft, screenRight);
            float scroll = cScroll;
            for (int i = 0; i < covers.size(); i++) {
                View v = covers.get(i);
                v.setPivotX(big / 2f); v.setPivotY(big / 2f);   // about its middle, always: a press gives there, and a place() during it moves nothing
                float x0 = lead + i * (big + gap) - scroll + (i == sel ? bump : 0f);   // the chosen one nudges at an end (edgeBump)
                v.setTranslationX(x0);
                if (v != pressing) { v.setScaleX(1f); v.setScaleY(1f); }   // a cover under a press keeps its press
                v.setAlpha(1f);
                boolean on = x0 + big > screenLeft - big && x0 < screenRight + big;
                v.setVisibility(on ? VISIBLE : INVISIBLE);
            }
            invalidate();
            if (onPlace != null) onPlace.run();
            return;
        }
        boolean carousel = mode == HomeViews.CAROUSEL;
        for (int i = 0; i < covers.size(); i++) {
            View v = covers.get(i);
            float d = i - pos, s = HomeViews.size(d, big, small), k = s / big;
            float x0;
            if (carousel) {
                v.setPivotX(big / 2f); v.setPivotY(big / 2f);
                v.setTranslationX(HomeViews.carouselX(d, big, small, gap));
                x0 = (w - big) / 2f + v.getTranslationX() + (big - s) / 2f;
            } else {
                v.setPivotX(0); v.setPivotY(big);
                v.setTranslationX(HomeViews.rowX(d, big, small, gap));
                x0 = v.getTranslationX();
            }
            v.setScaleX(k); v.setScaleY(k);
            if (!carousel) v.setAlpha(d < 0 ? Math.max(0f, 1f + d) : 1f);   // Row: the ones before the chosen one fade as they leave at the left
            boolean on = x0 + s > screenLeft - big && x0 < screenRight + big && (carousel || d > -1f);
            v.setVisibility(on ? VISIBLE : INVISIBLE);
        }
        invalidate();
        if (onPlace != null) onPlace.run();
    }

    /** The app's focus frame (PadFocus.watch sets it as the focused view's foreground) is kept, and drawn round the chosen cover instead of the strip */
    @Override public void setForeground(Drawable d) {
        if (frame != null) frame.setCallback(null);
        frame = d;
        if (d != null) d.setCallback(this);
        invalidate();
    }

    @Override public Drawable getForeground() { return frame; }

    @Override protected boolean verifyDrawable(Drawable who) { return who == frame || who == pulse || super.verifyDrawable(who); }

    /** The gliding ring (a theme's parts, FocusGlide) goes round the chosen cover, as the frame below does */
    @Override public boolean focusRect(RectF out) {
        if (covers.isEmpty()) return false;
        View v = covers.get(sel);
        float s = big * v.getScaleX(), x = v.getLeft() + v.getTranslationX() + v.getPivotX() * (1 - v.getScaleX()), y = v.getTop() + v.getTranslationY() + v.getPivotY() * (1 - v.getScaleY());
        out.set(x, y, x + s, y + s);
        return true;
    }

    @Override public float focusRadius() {
        return mode == HomeViews.CONSOLE ? PUi.dp(getContext(), 1) : ThemeParts.radius(getContext(), ThemeParts.Part.COVER, PUi.dp(getContext(), 16));
    }

    /** The frame round the chosen cover, 4 dp outside it (as a grid cover's), while a controller is on the strip */
    @Override protected void dispatchDraw(Canvas c) {
        int save = c.save();
        if (mode == HomeViews.CONSOLE) {   // the frame's 4 dp round the strip; to the right, on to the window's edge, where the empty slots run off it
            int edge = PUi.dp(getContext(), 4);
            restingAt();
            c.clipRect(Math.min(-edge, -at[0]), -edge, Math.max(getWidth() + edge, windowRight()), getHeight() + edge);   // out to both edges of the window: the row runs off them
        }
        drawCovers(c);
        c.restoreToCount(save);
    }

    private android.graphics.Paint slotFill, slotEdge, seamPaint;
    private final android.graphics.RectF seamRect = new android.graphics.RectF();
    private final android.graphics.RectF slot = new android.graphics.RectF();

    /**
     * Console: the empty slots after the last game, as a console's home leaves room for more: tiles of the covers' size, place and corners, a faint fill
     * and a hairline in the theme's text colour (light or dark theme alike), to the strip's edge. Drawn under the covers and the focus frame, part of the
     * strip, so they scroll and come in with it; nothing to choose or focus
     */
    private void drawSlots(Canvas c) {
        int w = getWidth();
        if (w == 0 || big == 0) return;
        if (slotFill == null) {
            int ink = PUi.col(getContext(), dev.nxnative.android.R.color.bn_text) & 0x00FFFFFF;
            slotFill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            slotFill.setColor(ink | 0x0A000000);
            slotEdge = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            slotEdge.setStyle(android.graphics.Paint.Style.STROKE);
            slotEdge.setStrokeWidth(Math.max(1f, PUi.dp(getContext(), 1)));
            slotEdge.setColor(ink | 0x1F000000);
        }
        float scroll = cScroll;
        float r = PUi.dp(getContext(), 3), half = slotEdge.getStrokeWidth() / 2f;
        int right = Math.max(w, windowRight());
        for (int i = covers.size(); ; i++) {
            float x = lead + i * (big + gap) - scroll;
            if (x >= right) break;
            slot.set(x + half, half, x + big - half, big - half);
            c.drawRoundRect(slot, r, r, slotFill);
            c.drawRoundRect(slot, r, r, slotEdge);
        }
    }


    /** No other control has the cursor (a touch screen's round button chosen by its first tap) */
    private boolean noOtherFocus() {
        View f = getRootView().findFocus();
        return f == null || f == this;
    }

    /** The window's right edge in this strip's own coordinates (its width when it is not in a window yet) */
    private int windowRight() {
        View root = getRootView();
        if (root == null || root == this) return getWidth();
        restingAt();
        return root.getWidth() - at[0];
    }

    private void drawCovers(Canvas c) {
        if (mode == HomeViews.CONSOLE) drawSlots(c);
        super.dispatchDraw(c);
        if (covers.isEmpty()) return;
        if (mode == HomeViews.CONSOLE) {
            if (isFocused() || isInTouchMode() && noOtherFocus()) {   // the cursor: on the row, or a touch screen's with nothing else chosen
                float u = ConsoleHome.Grid.u(getContext());   // the console's: a light seam of 2.4 units round the game, then its 4.75-unit ring
                int seam = Math.max(1, Math.round(ConsoleHome.Grid.RING_GAP * u));
                int out = seam + Math.max(2, Math.round(ConsoleHome.Grid.RING * u)) + Math.round(pop * PUi.dp(getContext(), POP_DP));   // swells as it lands (landPop)
                if (pulse == null) {
                    pulse = new ConsoleHome.PulseBorder(getContext(), PUi.dp(getContext(), 3), ConsoleHome.Grid.RING * u);
                    pulse.setCallback(this);
                    seamPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    seamPaint.setStyle(android.graphics.Paint.Style.STROKE);
                    seamPaint.setColor(PUi.col(getContext(), dev.nxnative.android.R.color.bn_card));
                }
                View v = covers.get(sel);
                float s = big * v.getScaleX(), x = v.getLeft() + v.getTranslationX() + v.getPivotX() * (1 - v.getScaleX()),
                        y = v.getTop() + v.getTranslationY() + v.getPivotY() * (1 - v.getScaleY());   // where the cover shows, whatever its pivot (a press shrinks it about its middle)
                float sw = out - pulse.stroke() + 1f;   // the seam fills from the game's edge to the ring (a pixel under each, no hairline of the page between)
                seamPaint.setStrokeWidth(sw);
                seamRect.set(x - sw / 2f + 0.5f, y - sw / 2f + 0.5f, x + s + sw / 2f - 0.5f, y + s + sw / 2f - 0.5f);
                c.drawRoundRect(seamRect, PUi.dp(getContext(), 2), PUi.dp(getContext(), 2), seamPaint);
                pulse.setCorner(PUi.dp(getContext(), 3) + seam);
                pulse.setPulsing(true);   // it breathes where it shows, with a controller or a finger
                fr.set(Math.round(x) - out, Math.round(y) - out, Math.round(x + s) + out, Math.round(y + s) + out);
                pulse.setBounds(fr);
                pulse.draw(c);
            } else if (pulse != null) {
                pulse.setPulsing(false);
            }
            return;
        }
        if (frame == null || !isFocused() || isInTouchMode()) return;
        View v = covers.get(sel);
        float s = big * v.getScaleX(), x = v.getLeft() + v.getTranslationX() + v.getPivotX() * (1 - v.getScaleX()), y = v.getTop() + v.getTranslationY() + v.getPivotY() * (1 - v.getScaleY());
        int out = PUi.dp(getContext(), 4);
        fr.set(Math.round(x) - out, Math.round(y) - out, Math.round(x + s) + out, Math.round(y + s) + out);
        frame.setBounds(fr);
        frame.draw(c);
    }

    @Override protected void onFocusChanged(boolean gained, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(gained, direction, previous);
        if (pulse != null && !gained) invalidate();   // the frame goes, or stays for a touch screen (drawCovers decides)
        if (gained && direction != 0) landPop();   // the cursor comes back up to the row from the buttons: it lands, as from cover to cover
        invalidate();
        if (gained && !covers.isEmpty()) listener.chosen(sel, false);
    }

    // ---- Keys ----

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (sel > 0) {
                    if (e.getRepeatCount() == 0) Haptics.play(this, Haptics.Word.TICK);
                    Motion.held(e.getRepeatCount() > 0);
                    choose(sel - 1, true, true);
                } else if (e.getRepeatCount() == 0) {
                    Haptics.play(this, Haptics.Word.EDGE);
                    edgeBump(-1);
                }
                return true;   // the strip has ends: no wrap, and the focus stays
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (sel < covers.size() - 1) {
                    if (e.getRepeatCount() == 0) Haptics.play(this, Haptics.Word.TICK);
                    Motion.held(e.getRepeatCount() > 0);
                    choose(sel + 1, true, true);
                } else if (e.getRepeatCount() == 0) {
                    Haptics.play(this, Haptics.Word.EDGE);
                    edgeBump(1);
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_BUTTON_A:
                if (e.getRepeatCount() == 0 && !covers.isEmpty()) { pressCover(); listener.tap(sel); }
                return true;
            default:
                return super.onKeyDown(code, e);
        }
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) { Motion.held(false); return true; }
        return super.onKeyUp(code, e);
    }

    private boolean sunk;   // the framed cover is down under a finger (sink), until it rises
    private View pressing;  // the cover whose press plays (sink, rise, pressCover): place() leaves its size alone

    /** Console, a finger down on the framed game: it sinks about its middle and stays down while held, the frame with it */
    private void sink() {
        if (mode != HomeViews.CONSOLE || !Motion.on() || covers.isEmpty()) return;
        View v = covers.get(sel);
        sunk = true;
        pressing = v;
        v.animate().cancel();
        v.setPivotX(big / 2f); v.setPivotY(big / 2f);
        v.animate().scaleX(SINK).scaleY(SINK).setDuration(60).setInterpolator(Motion.OUT).setUpdateListener(x -> invalidate()).withEndAction(null).start();
    }

    /** The finger lifted, moved off or dragged: the sunk cover comes back up (a no-op when it is not down) */
    private void rise() {
        if (!sunk || covers.isEmpty()) return;
        sunk = false;
        View v = covers.get(Math.max(0, Math.min(covers.size() - 1, sel)));
        v.animate().cancel();
        pressing = v;
        v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SNAP).setInterpolator(Motion.OUT).setUpdateListener(x -> invalidate())
                .withEndAction(() -> { v.animate().setUpdateListener(null); if (pressing == v) pressing = null; if (v.isAttachedToWindow()) place(); }).start();
    }

    /** The chosen game's press, as A gives it (Console's + gives it too: its Options belong to this game) */
    void press() { if (!covers.isEmpty()) pressCover(); }

    private void pressCover() {
        View v = covers.get(sel);
        if (mode == HomeViews.CONSOLE) {   // Console: the cover gives a little about its middle and comes back, the frame with it (place() puts it back as laid)
            if (!Motion.on()) return;
            if (sunk) { rise(); return; }   // a touch: it went down under the finger, it comes up as the game opens
            v.animate().cancel();
            pressing = v;
            v.setPivotX(big / 2f); v.setPivotY(big / 2f);
            v.animate().scaleX(SINK).scaleY(SINK).setDuration(60).setInterpolator(Motion.OUT).setUpdateListener(x -> invalidate())
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SNAP).setInterpolator(Motion.OUT).setUpdateListener(x -> invalidate())
                            .withEndAction(() -> { v.animate().setUpdateListener(null); if (pressing == v) pressing = null; if (v.isAttachedToWindow()) place(); })).start();
            return;
        }
        if (Motion.on()) v.animate().scaleX(v.getScaleX() * 0.97f).scaleY(v.getScaleY() * 0.97f).setDuration(Motion.SNAP).withEndAction(() -> { if (v.isAttachedToWindow()) place(); });
    }

    // ---- Touch: a drag follows the finger, a flick carries on, it settles on a game ----

    /** The covers take no touch of their own (not clickable): every touch on the strip comes here, and a vertical drag goes on to the page's scroll */
    @Override public boolean onTouchEvent(MotionEvent e) { return track(e); }

    private float step() {
        return mode == HomeViews.CONSOLE ? big + gap : mode == HomeViews.CAROUSEL ? (big + small) / 2f + gap : small + gap;
    }

    private boolean track(MotionEvent e) {
        if (covers.isEmpty()) return false;
        if (tracker == null) tracker = VelocityTracker.obtain();
        tracker.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY();
                if (settle != null && settle.isRunning()) { settle.cancel(); dragging = true; getParent().requestDisallowInterceptTouchEvent(true); }
                else dragging = false;
                downPos = pos; dragScroll = cScroll;
                detent = Math.round(Math.max(0, Math.min(covers.size() - 1, pos)));
                pressed = under(downX, downY) >= 0;
                if (pressed && !dragging && under(downX, downY) == sel && (isFocused() || noOtherFocus())) sink();   // the framed game, the one this tap opens
                removeCallbacks(longPress);
                if (pressed) postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                    dragging = true;
                    pressed = false;
                    rise();
                    removeCallbacks(longPress);
                    getParent().requestDisallowInterceptTouchEvent(true);
                    downX = e.getX();
                    downPos = pos; dragScroll = cScroll;
                    dx = 0;
                }
                if (!dragging && Math.abs(dy) > slop) { pressed = false; rise(); removeCallbacks(longPress); }
                if (dragging) {
                    float p = downPos - dx / step(), last = covers.size() - 1;
                    if (p < 0) p = p / 3f;   // past an end the strip gives a little, then less
                    else if (p > last) p = last + (p - last) / 3f;
                    pos = p;
                    place();
                    detent();   // a tick each time the finger carries the strip to the next game
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_UP: {
                removeCallbacks(longPress);
                if (dragging) {
                    tracker.computeCurrentVelocity(1000);
                    float vx = tracker.getXVelocity();
                    float v = Math.abs(vx) < minFling ? 0 : -vx / step();
                    finishDrag(HomeViews.settle(pos, v, covers.size()));
                    return true;
                }
                if (pressed && e.getEventTime() - e.getDownTime() < ViewConfiguration.getLongPressTimeout()) {
                    pressed = false;
                    int i = under(e.getX(), e.getY());
                    if (i != sel) rise();   // lifted over another game: the framed one comes back up
                    if (mode == HomeViews.CONSOLE && !isFocused() && !(i == sel && noOtherFocus())) {   // the cursor elsewhere (a round button): this tap brings it to the row, on this game, as the console's first tap (the game already framed, with nothing else chosen, opens at once)
                        requestFocus();
                        if (i >= 0 && i != sel) choose(i, true, true); else landPop();
                        Haptics.play(this, Haptics.Word.CLICK);
                        return true;
                    }
                    if (mode == HomeViews.CONSOLE && !isFocused()) requestFocus();   // the framed game opened by touch: the cursor is on the row when the player comes back
                    if (i == sel) { pressCover(); listener.tap(i); }   // its haptic is the tap's own (Play is the weighty one)
                    else if (i >= 0) { Haptics.play(this, Haptics.Word.CLICK); choose(i, true, true); }
                    return true;
                }
                pressed = false;
                rise();
                return false;
            }
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                pressed = false;
                rise();
                if (dragging) finishDrag(Math.round(Math.max(0, Math.min(covers.size() - 1, pos))));
                return false;
            default:
                return dragging;
        }
    }

    private int detent = -1;   // the game a moving strip is nearest to: each new one is a TICK (a console's carousel clicks into place game by game)

    /** A TICK when the strip, moved by a finger or a flick, comes nearest to another game (Haptics' gap keeps a fast flick from buzzing) */
    private void detent() {
        if (covers.isEmpty()) return;
        int d = Math.round(Math.max(0, Math.min(covers.size() - 1, pos)));
        if (detent >= 0 && d != detent) Haptics.play(this, Haptics.Word.TICK);
        detent = d;
    }

    private void finishDrag(int target) {
        dragging = false;
        if (tracker != null) { tracker.recycle(); tracker = null; }
        boolean changed = target != sel;
        sel = target;
        if (settle != null) settle.cancel();
        float from = pos;
        if (Motion.on() && Math.abs(from - target) > 0.001f) {
            settle = ValueAnimator.ofFloat(from, target);
            settle.setDuration(Math.min(320, 120 + Math.round(Math.abs(from - target) * 90)));
            settle.setInterpolator(Motion.OUT);
            settle.addUpdateListener(x -> { pos = (float) x.getAnimatedValue(); place(); detent(); });   // a flick ticks past each game it passes
            settle.start();
        } else { pos = target; place(); detent(); }
        describe();
        if (changed) { listener.chosen(target, true); landPop(); }   // the swipe settles on a game: the frame lands once, as a press of the stick would
    }

    /** The game whose cover is under a point of the strip, the nearer the chosen one first (they overlap while they move); -1 for none */
    private int under(float x, float y) {
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < covers.size(); i++) {
            View v = covers.get(i);
            if (v.getVisibility() != VISIBLE) continue;
            float s = big * v.getScaleX(), left = v.getLeft() + v.getTranslationX() + v.getPivotX() * (1 - v.getScaleX()), top = v.getTop() + v.getPivotY() * (1 - v.getScaleY());
            if (x >= left && x <= left + s && y >= top && y <= top + s) {
                float d = Math.abs(i - pos);
                if (d < bestD) { bestD = d; best = i; }
            }
        }
        return best;
    }

    // ---- TalkBack ----

    private void describe() {
        if (covers.isEmpty()) return;
        CharSequence d = listener.describe(sel);
        setContentDescription(d + ", " + (sel + 1) + " of " + covers.size());
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClickable(true);
        info.setLongClickable(true);
        if (sel > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        if (sel < covers.size() - 1) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD && sel < covers.size() - 1) { choose(sel + 1, true, true); return true; }
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD && sel > 0) { choose(sel - 1, true, true); return true; }
        if (action == AccessibilityNodeInfo.ACTION_CLICK && !covers.isEmpty()) { listener.tap(sel); return true; }
        if (action == AccessibilityNodeInfo.ACTION_LONG_CLICK && !covers.isEmpty()) { listener.hold(sel); return true; }
        return super.performAccessibilityAction(action, args);
    }

    @Override public CharSequence getAccessibilityClassName() { return android.widget.HorizontalScrollView.class.getName(); }

    @Override protected void onDetachedFromWindow() {
        if (settle != null) settle.cancel();
        if (pulse != null) pulse.stop();
        removeCallbacks(longPress);
        super.onDetachedFromWindow();
    }
}
