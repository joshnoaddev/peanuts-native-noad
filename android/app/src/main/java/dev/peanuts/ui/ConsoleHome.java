package dev.peanuts.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.nxnative.android.R;

/**
 * Switch-inspired Home screen pieces for the Console view (HomeViews.CONSOLE):
 * a pulsing accent border for the focused game tile, a centred row of circular
 * launcher shortcuts with an active-label caption underneath, and the handheld
 * console badge for the bottom-left of the key bar.
 */
final class ConsoleHome {
    private ConsoleHome() {}

    /** Rounded-square focus border around the chosen cover in Console view; pulses smoothly when focused and Motion is on. */
    /**
     * The console's Home as measured from its own screen, 1000 units across and 563 down (Nintendo's HOME Menu overview picture): Console Home sizes and
     * places its parts in these units, so it stands as the console's whatever the screen. A unit is the 16:9 frame that fits the window; on a screen less
     * wide than 16:9 the top bar keeps to the top, the footer to the bottom, and what is between them is centred in the room left
     */
    static final class Grid {
        static final float W = 1000f, H = 563f;
        // where the console's parts stand (units)
        static final float AVATAR = 46f, AVATAR_PITCH = 57f, AVATAR_LEFT = 47f, AVATAR_MID = 50f, TOP_BAR = 100f, TEXT = 21f, RIGHT = 40f;
        static final float TITLE_MID = 122f, TILE_TOP = 151f, TILE = 201f, TILE_GAP = 10f, RING_GAP = 2.4f, RING = 4.75f;
        static final float BUTTON = 57f, BUTTON_PITCH = 70.4f, BUTTON_MID = 424.5f, BUTTON_FOCUS = 1.1f, BUTTON_RING_GAP = 1f, BUTTON_RING = 4f, CAPTION_BELOW = 51.5f;
        static final float FOOTER = 58f, FOOTER_TEXT = 17f, FOOTER_GLYPH = 19f, FOOTER_LEFT = 19f, FOOTER_RIGHT = 29f;

        private Grid() {}

        /** Pixels in a unit for this window (its size in the configuration: the window's own once laid out, Grid.of) */
        static float u(Context c) {
            android.content.res.Configuration cf = c.getResources().getConfiguration();
            float d = c.getResources().getDisplayMetrics().density;
            return Math.min(cf.screenWidthDp * d / W, cf.screenHeightDp * d / H);
        }

        static float u(int wPx, int hPx) { return Math.min(wPx / W, hPx / H); }

        static int px(Context c, float units) { return Math.max(1, Math.round(units * u(c))); }

        static void text(TextView t, Context c, float units) { t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, units * u(c)); }
    }

    static final class PulseBorder extends Drawable {
        private final int accent, highlight;
        private final float strokePx;
        float stroke() { return strokePx; }
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float cornerPx;
        private float phase;
        private boolean pulsing;
        private ValueAnimator anim;

        PulseBorder(Context c, float cornerPx) {
            this.accent = PUi.col(c, R.color.bn_accent);
            this.highlight = blend(accent, Color.WHITE, 0.42f);
            this.strokePx = Math.max(2f, PUi.dp(c, 3.5f));
            this.cornerPx = cornerPx;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(strokePx);
        }

        /** The console's ring: as thick as its own, in units (Grid) */
        PulseBorder(Context c, float cornerPx, float strokePx) {
            this.accent = PUi.col(c, R.color.bn_accent);
            this.highlight = blend(accent, Color.WHITE, 0.42f);
            this.strokePx = Math.max(2f, strokePx);
            this.cornerPx = cornerPx;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(this.strokePx);
        }

        void setCorner(float radiusPx) {
            if (Math.abs(cornerPx - radiusPx) > 0.5f) {
                cornerPx = radiusPx;
                invalidateSelf();
            }
        }

        void setPulsing(boolean on) {
            boolean want = on && Motion.on();
            if (want == pulsing) return;
            pulsing = want;
            if (want) {
                if (anim == null) {
                    anim = ValueAnimator.ofFloat(0f, 1f);
                    anim.setDuration(1400);
                    anim.setRepeatCount(ValueAnimator.INFINITE);
                    anim.setRepeatMode(ValueAnimator.REVERSE);
                    anim.addUpdateListener(a -> {
                        phase = (float) a.getAnimatedValue();
                        invalidateSelf();
                    });
                }
                if (!anim.isStarted()) anim.start();
            } else {
                stop();
                phase = 0f;
                invalidateSelf();
            }
        }

        void stop() {
            if (anim != null) anim.cancel();
            pulsing = false;
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float half = strokePx / 2f;
            rect.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
            paint.setColor(pulsing ? blend(accent, highlight, phase) : accent);
            float r = Math.max(0f, cornerPx - half);
            c.drawRoundRect(rect, r, r, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        static int blend(int a, int b, float t) {
            int r = Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t);
            int g = Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t);
            int bl = Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
            int al = Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t);
            return Color.argb(al, r, g, bl);
        }
    }

    /** Centred row of circular Peanuts shortcuts underneath the Console tile strip, with a single-line caption under the focused circle. */
    static final class ActionRow extends ViewGroup {
        private int columns, size, gap;
        private final TextView caption;
        private final FrameLayout[] circles;
        private final String[] labels;

        ActionRow(Context c, Runnable onFind, Runnable onBuilds, Runnable onCompanions,
                  Runnable onControllers, Runnable onThemes, Runnable onSettings) {
            super(c);
            setClipChildren(false);
            setClipToPadding(false);

            String[] names = {"Find", "Builds", "Companions", "Controllers", "Themes", "Settings"};
            String[] icons = {"search", "build", "companion", "controller", "contrast", "settings"};
            Runnable[] actions = {onFind, onBuilds, onCompanions, onControllers, onThemes, onSettings};
            boolean light = Themes.light(c, Themes.current(c));
            int textCol = PUi.col(c, R.color.bn_text);
            int[] iconTints = {
                light ? 0xFFE63946 : 0xFFFF6B6B,
                light ? 0xFFE59500 : 0xFFFFB732,
                light ? 0xFF1E88E5 : 0xFF4DA3FF,
                textCol,
                light ? 0xFF00A896 : 0xFF00E5C3,
                textCol
            };
            labels = names;
            circles = new FrameLayout[names.length];

            int card = PUi.col(c, R.color.bn_card);
            int stroke = PUi.col(c, R.color.bn_card_stroke);
            int accent = PUi.col(c, R.color.bn_accent);
            int press = ThemeParts.press(c);

            for (int i = 0; i < names.length; i++) {
                final int idx = i;
                final String label = names[i];
                final Runnable action = actions[i];

                FrameLayout btn = new FrameLayout(c) {
                    @Override public void setForeground(Drawable foreground) {}   // keep Switch circle border crisp without rectangular focus box
                };
                btn.setId(View.generateViewId());
                btn.setFocusable(true);
                btn.setFocusableInTouchMode(true);
                btn.setDefaultFocusHighlightEnabled(false);
                FocusFrame.ownRing(btn);   // the row's own ring round it is the cursor (drawRing), as the console's: no square frame over it. A touch screen as the console's: the first tap chooses, the second opens
                btn.setClickable(true);
                btn.setDefaultFocusHighlightEnabled(false);
                btn.setContentDescription(label);
                btn.setElevation(PUi.dp(c, 1));

                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(card);
                bg.setStroke(Math.max(1, PUi.dp(c, 1)), stroke);
                GradientDrawable mask = new GradientDrawable();
                mask.setShape(GradientDrawable.OVAL);
                mask.setColor(Color.BLACK);
                btn.setBackground(new RippleDrawable(ColorStateList.valueOf(press), bg, mask));

                ImageView iv = new ImageView(c);
                Drawable d = Icons.get(c, icons[i], Icons.Ink.NORMAL);
                if (d != null) {
                    d = d.mutate();
                    d.setTint(iconTints[i]);
                    iv.setImageDrawable(d);
                }
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                btn.addView(iv, new FrameLayout.LayoutParams(0, 0, Gravity.CENTER));

                btn.setOnTouchListener((v, e) -> {   // a finger on it: the button sinks while held and comes back up (to its focused size once chosen)
                    if (!Motion.on()) return false;
                    switch (e.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            v.animate().cancel();
                            v.animate().scaleX(v.getScaleX() * 0.93f).scaleY(v.getScaleY() * 0.93f).setDuration(60).setInterpolator(Motion.OUT).start();
                            break;
                        case android.view.MotionEvent.ACTION_UP:
                        case android.view.MotionEvent.ACTION_CANCEL: {
                            boolean over = e.getX() >= 0 && e.getY() >= 0 && e.getX() <= v.getWidth() && e.getY() <= v.getHeight();
                            float to = v.isFocused() || e.getActionMasked() == android.view.MotionEvent.ACTION_UP && over ? Grid.BUTTON_FOCUS : 1f;   // a tap on it chooses it (its focus comes just after this); slid off, it stays as it was
                            v.animate().cancel();
                            v.animate().scaleX(to).scaleY(to).setDuration(Motion.SNAP).setInterpolator(Motion.OUT).start();
                            break;
                        }
                    }
                    return false;   // the click and the first tap's focus stay the button's own
                });
                btn.setOnClickListener(v -> {
                    Haptics.play(v, Haptics.Word.CLICK);
                    if (action != null) action.run();
                });

                btn.setOnFocusChangeListener((v, hasFocus) -> {
                    if (hasFocus) { v.setAlpha(1f); v.setTranslationY(0f); last = idx; }   // the entrance's grow cut short by the focus: seen and in place at once
                    grow(v, hasFocus);
                    ringMoved();
                    updateCaption();
                    if (onFocus != null) onFocus.run();
                });

                addView(btn, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
                circles[idx] = btn;
            }
            caption = PUi.text(c, "", 14, R.color.bn_accent, 500);
            Grid.text(caption, c, Grid.TEXT);   // the console's caption: as large as its clock
            caption.setSingleLine(true);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setGravity(Gravity.CENTER);
            caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(caption, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        }

        private int last;   // the circle the cursor was on last: down from the games comes back to it, as the console's
        Runnable onFocus;   // the focus came to, moved in or left the row (Library: the footer's words, the title)
        Runnable onHome;    // the controller's Home button on a round button: the cursor back to the first game, as the console's

        View lastButton() { return circles[Math.max(0, Math.min(circles.length - 1, last))]; }

        boolean has(View v) { for (FrameLayout b : circles) if (b == v) return true; return false; }

        /** The chosen circle grows a tenth, as the console's (its ring hugs it); quick, and set at once while a direction is held */
        private static void grow(View v, boolean on) {
            float to = on ? Grid.BUTTON_FOCUS : 1f;
            v.animate().cancel();
            if (!Motion.on() || Motion.isHeld()) { v.setScaleX(to); v.setScaleY(to); return; }
            v.animate().scaleX(to).scaleY(to).setDuration(on ? Motion.FOCUS : Motion.SNAP).setInterpolator(Motion.OUT).start();
        }

        /** Where the circles' middle stands from the row's top (Library sets them where the console's stand) */
        int buttonMid() { return ringPad + size / 2; }

        // ---- The cursor: a ring a little outside the focused circle, as the console's (breathing, a quick swell as it lands) ----

        private PulseBorder ring;
        private float ringPop;   // 0 to 1: the swell as the ring lands on a circle
        private ValueAnimator ringAnim;
        private int ringPad;     // room above the circles for the ring and its swell

        /** The focus moved within, into or out of the row: the ring goes to the focused circle (or away) with its landing swell */
        private void ringMoved() {
            boolean any = false;
            for (FrameLayout b : circles) if (b.isFocused()) { any = true; break; }
            if (ring == null) {
                ring = new PulseBorder(getContext(), 0, Grid.BUTTON_RING * Grid.u(getContext()));
                ring.setCallback(this);
            }
            ring.setPulsing(any);
            if (ringAnim != null) ringAnim.cancel();
            ringPop = 0f;
            if (any && Motion.on() && !Motion.isHeld()) {
                ringAnim = ValueAnimator.ofFloat(0f, 1f);
                ringAnim.setDuration(POP_MS);
                ringAnim.setInterpolator(Motion.LINEAR);
                ringAnim.addUpdateListener(an -> { ringPop = (float) Math.sin(Math.PI * Math.pow((float) an.getAnimatedValue(), 0.5)); invalidate(); });
                ringAnim.start();
            }
            invalidate();
        }

        @Override protected boolean verifyDrawable(Drawable who) { return who == ring || super.verifyDrawable(who); }

        @Override protected void onDetachedFromWindow() {   // Home built again: the ring's breath stops with this row (its animator would run on unseen)
            if (ring != null) ring.stop();
            if (ringAnim != null) ringAnim.cancel();
            super.onDetachedFromWindow();
        }

        @Override protected void dispatchDraw(android.graphics.Canvas cv) {
            super.dispatchDraw(cv);
            if (ring == null) return;
            FrameLayout f = null;
            for (FrameLayout b : circles) if (b.isFocused()) { f = b; break; }
            if (f == null) return;
            float sx = f.getScaleX(), w = f.getWidth() * sx, h = f.getHeight() * f.getScaleY();
            float x = f.getLeft() + f.getTranslationX() + f.getPivotX() * (1 - sx), y = f.getTop() + f.getTranslationY() + f.getPivotY() * (1 - f.getScaleY());
            float out = (Grid.BUTTON_RING_GAP + Grid.BUTTON_RING) * Grid.u(getContext()) + ringPop * PUi.dp(getContext(), POP_DP + 1);   // the console's: a hair of a gap, then the ring; wider as it lands
            ring.setBounds(Math.round(x - out), Math.round(y - out), Math.round(x + w + out), Math.round(y + h + out));
            ring.setCorner(w / 2f + out);
            ring.draw(cv);
        }

        private int captionAt = -1;   // the circle the caption names, under it (-1: none)

        /** The focused circle's name under it, as a console's home names its round buttons; it comes up softly at each new circle */
        private void updateCaption() {
            int at = -1;
            for (int i = 0; i < circles.length; i++) if (circles[i].isFocused()) { at = i; break; }
            if (at == captionAt) return;
            captionAt = at;
            caption.setText(at < 0 ? "" : labels[at]);
            caption.animate().cancel();
            if (at >= 0 && Motion.on()) {
                caption.setAlpha(0f);
                caption.setTranslationY(-PUi.dp(getContext(), 2));
                caption.animate().alpha(1f).translationY(0f).setDuration(110).setInterpolator(Motion.OUT).start();   // quick: it is there as the cursor lands
            } else {
                caption.setAlpha(1f);
                caption.setTranslationY(0f);
            }
            requestLayout();   // under the new circle
        }

        @Override protected void onMeasure(int w, int h) {
            Context c = getContext();
            int width = MeasureSpec.getSize(w);
            int edge = PUi.dp(c, 4);
            int available = Math.max(1, width - 2 * edge);
            float u = Grid.u(c);   // the console's: 57 units across, 70.4 apart (Grid), and never under 44 dp for a finger
            size = Math.max(PUi.dp(c, 44), Math.round(Grid.BUTTON * u));
            gap = Math.max(PUi.dp(c, 8), Math.round(Grid.BUTTON_PITCH * u) - size);
            columns = Math.max(1, Math.min(circles.length, (available + gap) / (size + gap)));
            // If a single row cannot fit, split it evenly so the last button has company.
            if (columns < circles.length && columns > 3) columns = 3;
            int icon = Math.round(size * 0.44f);
            int exact = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
            for (FrameLayout button : circles) {
                LayoutParams lp = button.getChildAt(0).getLayoutParams();
                lp.width = lp.height = icon;
                button.measure(exact, exact);
            }
            caption.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int rows = (circles.length + columns - 1) / columns;
            float grown = size * (Grid.BUTTON_FOCUS - 1f) / 2f;   // the chosen circle's growth, its ring's gap and stroke and its swell
            ringPad = Math.round(grown + (Grid.BUTTON_RING_GAP + Grid.BUTTON_RING) * u) + PUi.dp(c, POP_DP + 1 + 2);
            int ch = caption.getMeasuredHeight();
            int capTop = rows == 1 ? Math.round(ringPad + size / 2f + Grid.CAPTION_BELOW * u - ch / 2f)   // the console's: the caption's middle 51.5 units under the circle's
                    : ringPad + rows * (size + gap) - gap + PUi.dp(c, 6 + 4);
            setMeasuredDimension(width, capTop + ch);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int width = r - l;
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            for (int i = 0; i < circles.length; i++) {
                int row = i / columns;
                int count = Math.min(columns, circles.length - row * columns);
                int x = (width - count * size - (count - 1) * gap) / 2 + (i % columns) * (size + gap);
                if (rtl) x = width - x - size;
                int y = ringPad + row * (size + gap);
                circles[i].layout(x, y, x + size, y + size);
            }
            int cw = caption.getMeasuredWidth(), ch = caption.getMeasuredHeight();
            int x = (width - cw) / 2, y = b - t - ch;
            if (captionAt >= 0) {   // under the circle it names, kept inside the row
                View o = circles[captionAt];
                x = Math.max(0, Math.min(width - cw, (o.getLeft() + o.getRight()) / 2 - cw / 2));
            }
            caption.layout(x, y, x + cw, y + ch);
        }

        View firstButton() { return circles[0]; }

        void wireUp(int shelfId, OnKeyListener shoulders, java.util.function.Consumer<String> flash) {
            for (int i = 0; i < circles.length; i++) {
                FrameLayout btn = circles[i];
                btn.setNextFocusUpId(shelfId);
                int end = i == 0 ? -1 : i == circles.length - 1 ? 1 : 0;   // the row's ends: left on the first, right on the last
                btn.setOnKeyListener((v, code, ev) -> {
                    boolean past = end == -1 && code == android.view.KeyEvent.KEYCODE_DPAD_LEFT || end == 1 && code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT;
                    if (past) {
                        if (ev.getAction() == android.view.KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) { Haptics.play(v, Haptics.Word.EDGE); bump(v, end); }
                        return true;   // the row has ends: the focus stays
                    }
                    if (code == android.view.KeyEvent.KEYCODE_BUTTON_MODE && onHome != null) {
                        if (ev.getAction() == android.view.KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) onHome.run();
                        return true;
                    }
                    if (flash != null && ev.getAction() == android.view.KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0 && (code == android.view.KeyEvent.KEYCODE_BUTTON_A
                            || code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER)) flash.accept("A");   // the footer's A OK answers; the click goes on
                    return shoulders != null && shoulders.onKey(v, code, ev);
                });
            }
        }

        /** A press past an end: the circle nudges toward it and springs back (its own animator: Motion.focus's scale is not cut short) */
        private static void bump(View v, int dir) {
            if (!Motion.on()) return;
            float amp = PUi.dp(v.getContext(), BUMP_DP) * dir;
            ValueAnimator b = ValueAnimator.ofFloat(0f, 1f);
            b.setDuration(BUMP_MS);
            b.setInterpolator(Motion.LINEAR);
            b.addUpdateListener(an -> {
                float t = (float) an.getAnimatedValue();
                v.setTranslationX(amp * (float) (Math.sin(Math.PI * Math.min(1f, t * 1.15f)) * Math.pow(1f - t, 0.6)));
            });
            b.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator an) { v.setTranslationX(0f); }
            });
            b.start();
        }

        private static final int POP_MS = 120, BUMP_MS = 240, POP_DP = 2, BUMP_DP = 6;
    }

    /** Bottom-left of the Console footer: the controller in use, drawn as itself (DualSense, DualShock 4, Xbox, Joy-Con, any other pad, or the device alone), with the player lights beside it */
    static View footerLeft(Context c) {
        PadsBadge b = new PadsBadge(c);
        b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int pad = PUi.dp(c, 6);
        b.setPadding(pad, pad, pad, pad);
        return b;
    }

    /**
     * The controllers' badge: four player lights in a column (one lit in green for each game controller connected; none connected, the first stays lit for
     * the device itself), then the controller in use as a small silhouette in the text colour, its sticks and buttons cut out of it. Drawn again when a
     * controller connects, leaves or changes
     */
    static final class PadsBadge extends View implements android.hardware.input.InputManager.InputDeviceListener {
        static final int NONE = 0, GENERIC = 1, XBOX = 2, DUALSHOCK = 3, DUALSENSE = 4, JOYCON = 5;

        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), cut = new Paint(Paint.ANTI_ALIAS_FLAG), led = new Paint(Paint.ANTI_ALIAS_FLAG),
                quiet = new Paint(Paint.ANTI_ALIAS_FLAG), seam = new Paint(Paint.ANTI_ALIAS_FLAG);   // quiet: the shoulder buttons and the light bar; seam: the gap round the body
        private final RectF r = new RectF();
        private final android.graphics.Path body = new android.graphics.Path(), part = new android.graphics.Path();
        private final int lit, dim;
        private int pads = 1, kind = -1;

        PadsBadge(Context c) {
            super(c);
            int ink = PUi.col(c, R.color.bn_text);
            lit = 0xFF3FC84A;   // the console's player lights
            dim = (ink & 0x00FFFFFF) | 0x40000000;
            int ground = PUi.col(c, R.color.bn_bg);
            fill.setColor(ink);
            cut.setColor(ground);
            quiet.setColor(PulseBorder.blend(ink, ground, 0.42f));
            seam.setColor(ground);
            seam.setStyle(Paint.Style.STROKE);
            seam.setStrokeJoin(Paint.Join.ROUND);
            count();
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(PUi.dp(getContext(), 40) + getPaddingLeft() + getPaddingRight(), PUi.dp(getContext(), 24) + getPaddingTop() + getPaddingBottom());
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            android.hardware.input.InputManager im = getContext().getSystemService(android.hardware.input.InputManager.class);
            if (im != null) im.registerInputDeviceListener(this, null);
            count();
        }

        @Override protected void onDetachedFromWindow() {
            android.hardware.input.InputManager im = getContext().getSystemService(android.hardware.input.InputManager.class);
            if (im != null) im.unregisterInputDeviceListener(this);
            super.onDetachedFromWindow();
        }

        @Override public void onInputDeviceAdded(int id) { count(); }
        @Override public void onInputDeviceRemoved(int id) { count(); }
        @Override public void onInputDeviceChanged(int id) { count(); }

        /** How many pads, and which to draw: an external one before a handheld's own (as Pads.style picks the glyphs) */
        private void count() {
            int n = 0;
            android.view.InputDevice ext = null, built = null;
            for (int id : android.view.InputDevice.getDeviceIds()) {
                android.view.InputDevice d = android.view.InputDevice.getDevice(id);
                if (d == null || d.isVirtual()) continue;
                if (!(d.supportsSource(android.view.InputDevice.SOURCE_GAMEPAD) || d.supportsSource(android.view.InputDevice.SOURCE_JOYSTICK))) continue;
                n++;
                if (d.isExternal()) { if (ext == null) ext = d; }
                else if (built == null) built = d;
            }
            int k = ext != null ? kindOf(ext) : NONE;   // a handheld's own buttons: the device itself
            int p = Math.max(1, Math.min(4, n));
            if (p != pads || k != kind) { pads = p; kind = k; invalidate(); }
        }

        static int kindOf(android.view.InputDevice d) {
            String name = d.getName() == null ? "" : d.getName().toLowerCase(java.util.Locale.ROOT);
            int v = d.getVendorId(), pid = d.getProductId();
            if (v == 0x054c || name.contains("dualsense") || name.contains("dualshock") || name.contains("playstation")) {
                if (name.contains("dualsense") || pid == 0x0ce6 || pid == 0x0df2) return DUALSENSE;
                return DUALSHOCK;
            }
            if (v == 0x045e || name.contains("xbox")) return XBOX;
            if (v == 0x057e || name.contains("joy-con") || name.contains("joycon") || name.contains("pro controller")) return JOYCON;
            return GENERIC;
        }

        @Override protected void onDraw(Canvas cv) {
            float d = getResources().getDisplayMetrics().density;
            float x = getPaddingLeft(), y = getPaddingTop(), h = 24 * d;
            float sq = 3 * d, gapL = 2 * d, col = 4 * sq + 3 * gapL, ly = y + (h - col) / 2f;   // the player lights: four small squares in a column
            for (int i = 0; i < 4; i++) {
                led.setColor(i < pads ? lit : dim);
                r.set(x, ly + i * (sq + gapL), x + sq, ly + i * (sq + gapL) + sq);
                cv.drawRoundRect(r, d * 0.6f, d * 0.6f, led);
            }
            // the controller in a 32 x 20 box of units, centred in its room
            float u = Math.min((40 * d - sq - 5 * d) / 32f, h / 20f);
            float ox = x + sq + 5 * d, oy = y + (h - 20 * u) / 2f;
            cv.save();
            cv.translate(ox, oy);
            switch (kind) {
                case JOYCON: joycon(cv, u); break;
                case XBOX: xbox(cv, u); break;
                case DUALSHOCK: playstation(cv, u, false); break;
                case DUALSENSE: playstation(cv, u, true); break;
                case GENERIC: generic(cv, u); break;
                default: handheld(cv, u);
            }
            cv.restore();
        }

        // ---- The silhouettes (units: the box is 32 wide, 20 high) ----

        private void oval(android.graphics.Path p, float u, float l, float t, float rr, float b) { r.set(l * u, t * u, rr * u, b * u); p.addOval(r, android.graphics.Path.Direction.CW); }
        private void round(android.graphics.Path p, float u, float l, float t, float rr, float b, float rad) { r.set(l * u, t * u, rr * u, b * u); p.addRoundRect(r, rad * u, rad * u, android.graphics.Path.Direction.CW); }

        /**
         * A pad's outline from its right half, mirrored for the left: from the top's middle, segments of {x, y} (a line) or {c1x, c1y, c2x, c2y, x, y} (a
         * curve), ending at the bottom's middle; the left half runs the same segments backwards, mirrored about the middle (x = 16)
         */
        private void outline(float u, float topY, float[][] right) {
            body.reset();
            body.moveTo(16 * u, topY * u);
            float[] at = {16, topY};
            java.util.List<float[]> from = new java.util.ArrayList<>();   // each segment's start, for the way back
            for (float[] sgm : right) {
                from.add(at.clone());
                if (sgm.length == 2) body.lineTo(sgm[0] * u, sgm[1] * u);
                else body.cubicTo(sgm[0] * u, sgm[1] * u, sgm[2] * u, sgm[3] * u, sgm[4] * u, sgm[5] * u);
                at = new float[] {sgm[sgm.length - 2], sgm[sgm.length - 1]};
            }
            for (int k = right.length - 1; k >= 0; k--) {   // the left half: back up the right one, mirrored
                float[] sgm = right[k], start = from.get(k);
                if (sgm.length == 2) body.lineTo((32 - start[0]) * u, start[1] * u);
                else body.cubicTo((32 - sgm[2]) * u, sgm[3] * u, (32 - sgm[0]) * u, sgm[1] * u, (32 - start[0]) * u, start[1] * u);
            }
            body.close();
        }

        /** The shoulder buttons over the top in the quieter ink, then the body with a hair of the page round it, so the two stand apart */
        private void bumpers(Canvas cv, float u, float y) {
            r.set(5.5f * u, (y - 1.7f) * u, 11.5f * u, (y + 0.6f) * u); cv.drawRoundRect(r, u, u, quiet);
            r.set(20.5f * u, (y - 1.7f) * u, 26.5f * u, (y + 0.6f) * u); cv.drawRoundRect(r, u, u, quiet);
            seam.setStrokeWidth(0.9f * u);
            cv.drawPath(body, seam);
        }

        /** A stick: its well, and its cap in the middle of it */
        private void stick(Canvas cv, float u, float cx, float cy, float rad) {
            cv.drawCircle(cx * u, cy * u, rad * u, cut);
            cv.drawCircle(cx * u, cy * u, rad * 0.5f * u, fill);
        }

        private void dots(Canvas cv, float u, float cx, float cy, float o, float rad) {   // four buttons as a cross
            cv.drawCircle(cx * u, (cy - o) * u, rad * u, cut); cv.drawCircle(cx * u, (cy + o) * u, rad * u, cut);
            cv.drawCircle((cx - o) * u, cy * u, rad * u, cut); cv.drawCircle((cx + o) * u, cy * u, rad * u, cut);
        }

        private void cross(Canvas cv, float u, float cx, float cy) {   // the direction pad
            r.set((cx - 2.3f) * u, (cy - 0.85f) * u, (cx + 2.3f) * u, (cy + 0.85f) * u); cv.drawRoundRect(r, 0.35f * u, 0.35f * u, cut);
            r.set((cx - 0.85f) * u, (cy - 2.3f) * u, (cx + 0.85f) * u, (cy + 2.3f) * u); cv.drawRoundRect(r, 0.35f * u, 0.35f * u, cut);
        }

        /** Xbox: the left stick high, the cross low; the buttons high, the right stick low; the guide button at the top */
        private void xbox(Canvas cv, float u) {
            outline(u, 3.2f, new float[][] {{21.5f, 3.2f}, {24.5f, 3.2f, 26.8f, 3.6f, 27.8f, 4.6f}, {29.6f, 6.4f, 30.8f, 10f, 31f, 14f},
                    {31.2f, 17.6f, 30f, 19.6f, 28.2f, 19.6f}, {26.6f, 19.6f, 25.6f, 18.2f, 24.6f, 16.9f}, {23.2f, 15.4f, 19.6f, 14.9f, 16f, 14.9f}});
            bumpers(cv, u, 3.2f);
            cv.drawPath(body, fill);
            stick(cv, u, 9.4f, 7.6f, 2.3f);
            cross(cv, u, 12.4f, 11.6f);
            dots(cv, u, 22.6f, 7.6f, 2.1f, 0.95f);
            stick(cv, u, 19.6f, 11.6f, 2f);
            cv.drawCircle(16 * u, 5f * u, 1.25f * u, cut);   // the guide button, a ring
            cv.drawCircle(16 * u, 5f * u, 0.55f * u, fill);
        }

        /** DualShock 4 and DualSense: the cross and the buttons high, the two sticks low side by side, the touch pad between; the DualSense rounder, its grips longer */
        private void playstation(Canvas cv, float u, boolean sense) {
            if (sense) outline(u, 3f, new float[][] {{21.2f, 3f}, {24.4f, 3f, 26.6f, 3.2f, 27.8f, 4.2f}, {29.8f, 5.8f, 31.2f, 10.2f, 31.6f, 14.4f},
                    {31.9f, 17.8f, 30.8f, 19.9f, 28.8f, 19.9f}, {27f, 19.9f, 26f, 18.4f, 25f, 16.9f}, {23.8f, 15.5f, 19.8f, 15.3f, 16f, 15.3f}});
            else outline(u, 3.2f, new float[][] {{21.6f, 3.2f}, {24.6f, 3.2f, 26.6f, 3.3f, 27.6f, 4.3f}, {29.4f, 6f, 30.6f, 9.8f, 31f, 13.6f},
                    {31.3f, 17f, 30.4f, 19.2f, 28.4f, 19.2f}, {26.8f, 19.2f, 25.9f, 17.8f, 24.9f, 16.5f}, {23.6f, 15.1f, 19.8f, 14.9f, 16f, 14.9f}});
            bumpers(cv, u, 3.1f);
            cv.drawPath(body, fill);
            if (sense) r.set(11.2f * u, 3.6f * u, 20.8f * u, 8.8f * u); else r.set(11.4f * u, 4.2f * u, 20.6f * u, 8.4f * u);   // the touch pad
            cv.drawRoundRect(r, (sense ? 1.6f : 0.8f) * u, (sense ? 1.6f : 0.8f) * u, cut);
            if (!sense) { r.set(12.8f * u, 2.0f * u, 19.2f * u, 2.8f * u); cv.drawRoundRect(r, 0.4f * u, 0.4f * u, quiet); }   // the DS4's light bar along the top
            cross(cv, u, 6.6f, 8.6f);
            dots(cv, u, 25.4f, 8.6f, 2.1f, 0.95f);
            stick(cv, u, 12, 12.6f, 2.1f);
            stick(cv, u, 20, 12.6f, 2.1f);
            cv.drawCircle(16 * u, (sense ? 10.9f : 10.6f) * u, 0.6f * u, cut);   // the PS button between the sticks
        }

        /** Any other pad: the cross and the buttons, and the sticks low between them */
        private void generic(Canvas cv, float u) {
            outline(u, 4f, new float[][] {{22f, 4f}, {25.6f, 4f, 27.8f, 4.4f, 28.9f, 5.6f}, {30.4f, 7.4f, 31f, 10.4f, 30.8f, 13.4f},
                    {30.6f, 16.6f, 29.2f, 18.4f, 27.2f, 18.4f}, {25.6f, 18.4f, 24.6f, 17.2f, 23.6f, 16.2f}, {22.4f, 15.2f, 19.4f, 15f, 16f, 15f}});
            bumpers(cv, u, 4f);
            cv.drawPath(body, fill);
            cross(cv, u, 7.4f, 8.8f);
            dots(cv, u, 24.6f, 8.8f, 2f, 0.9f);
            stick(cv, u, 12.4f, 12.4f, 1.9f);
            stick(cv, u, 19.6f, 12.4f, 1.9f);
            r.set(13.6f * u, 7.6f * u, 15.2f * u, 8.4f * u); cv.drawRoundRect(r, 0.4f * u, 0.4f * u, cut);   // Select and Start
            r.set(16.8f * u, 7.6f * u, 18.4f * u, 8.4f * u); cv.drawRoundRect(r, 0.4f * u, 0.4f * u, cut);
        }

        /** A pair of Joy-Con side by side (a Nintendo pad) */
        private void joycon(Canvas cv, float u) {
            float w = 9.5f, seam = 1f, l = 16 - w - seam / 2f;
            body.reset();
            r.set(l * u, 0.5f * u, (l + w) * u, 19.5f * u);
            body.addRoundRect(r, new float[] {4.5f * u, 4.5f * u, u, u, u, u, 4.5f * u, 4.5f * u}, android.graphics.Path.Direction.CW);
            r.set((16 + seam / 2f) * u, 0.5f * u, (16 + seam / 2f + w) * u, 19.5f * u);
            body.addRoundRect(r, new float[] {u, u, 4.5f * u, 4.5f * u, 4.5f * u, 4.5f * u, u, u}, android.graphics.Path.Direction.CW);
            cv.drawPath(body, fill);
            float c1 = l + w / 2f, c2 = 16 + seam / 2f + w / 2f;
            stick(cv, u, c1, 6.5f, 2f);
            dots(cv, u, c1, 13, 1.9f, 0.85f);
            dots(cv, u, c2, 6.5f, 1.9f, 0.85f);
            stick(cv, u, c2, 13, 2f);
        }

        /** No pad connected: the device held in the hands, its screen between the two grips with their stick and buttons */
        private void handheld(Canvas cv, float u) {
            body.reset();
            r.set(0.5f * u, 3f * u, 7.5f * u, 17f * u);
            body.addRoundRect(r, new float[] {3.5f * u, 3.5f * u, 0, 0, 0, 0, 3.5f * u, 3.5f * u}, android.graphics.Path.Direction.CW);
            r.set(24.5f * u, 3f * u, 31.5f * u, 17f * u);
            body.addRoundRect(r, new float[] {0, 0, 3.5f * u, 3.5f * u, 3.5f * u, 3.5f * u, 0, 0}, android.graphics.Path.Direction.CW);
            r.set(8f * u, 3f * u, 24f * u, 17f * u);
            body.addRect(r, android.graphics.Path.Direction.CW);
            cv.drawPath(body, fill);
            r.set(9.4f * u, 4.4f * u, 22.6f * u, 15.6f * u);
            cv.drawRoundRect(r, 0.8f * u, 0.8f * u, cut);   // the screen
            stick(cv, u, 4f, 7.4f, 1.6f);   // the left stick, the right buttons
            dots(cv, u, 28f, 7.6f, 1.5f, 0.6f);
            stick(cv, u, 28f, 12.6f, 1.4f);
            cross(cv, u, 4f, 12.6f);
        }
    }
}
