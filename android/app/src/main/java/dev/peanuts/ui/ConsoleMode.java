package dev.peanuts.ui;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.res.ColorStateList;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.BatteryManager;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import dev.nxnative.android.R;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.users.UserFace;
import dev.peanuts.users.UserPictures;
import dev.peanuts.users.UsersPort;

import java.util.List;

/**
 * Console mode: a one-tap toggle that switches the whole launcher and in-game UI
 * (Home status bar, tile strip, System Settings, Game page, dialogs, focus ring,
 * quick/game menus, and UI sounds) into the Peanuts Console theme,
 * and restores the user's previous Peanuts look when turned off.
 */
public final class ConsoleMode {
    private ConsoleMode() {}

    /** Whether Console mode is currently active */
    public static boolean on(Context c) { return c != null && PeanutsPrefs.consoleUi(c); }

    /** Toggles Console mode and recreates the activity in the new look */
    public static void toggle(Activity a) { set(a, !on(a)); }

    static void animatePress(View button, Runnable change) {
        if (!Motion.on()) {
            change.run();
            return;
        }
        button.animate().cancel();
        button.animate().scaleX(0.96f).scaleY(0.96f).setStartDelay(0).setDuration(60)
                .setInterpolator(Motion.OUT).withEndAction(() ->
                        button.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SNAP)
                                .withEndAction(() -> {
                                    if (button.isAttachedToWindow()) change.run();
                                }).start()).start();
    }

    /** Enables or disables Console mode, saving or restoring prior Peanuts preferences */
    public static void set(Activity a, boolean enable) {
        if (a == null || enable == on(a)) return;
        if (switching == a) return;   // a second press while the way in or out plays: once only (twice would switch twice and save Console's theme as the player's)
        boolean moves = Motion.consoleMoves(a);
        if (enable && moves && ConsoleIntro.show(a, () -> apply(a, true))) { switching = a; return; }
        if (!enable && moves) { switching = a; ConsoleEntrance.leave(a, () -> apply(a, false)); return; }   // the way out: Console's parts step away, then the classic look comes in
        apply(a, enable);
    }

    /**
     * ThemeStart, the launcher's process starting (the app opened): Console mode as Settings › App › Look › Start in Console mode says, before any screen
     * is made: off (the default), the app always opens in Peanuts Native's classic look, whatever it was left in; on, it opens on Console Home
     */
    static void atStart(Context c) {
        boolean want = PeanutsPrefs.consoleStart(c);
        if (want != on(c)) switchPrefs(c, want);
    }

    /** The activity whose way in or out plays now (set), null otherwise; made again after it, so the next activity starts free */
    private static Activity switching;

    private static void apply(Activity a, boolean enable) {
        switching = null;
        if (enable == on(a)) return;   // already switched (a late second call): nothing twice
        switchPrefs(a, enable);
        Sounds.play(a, enable ? UiTones.OPEN : UiTones.BACK);
        BottomScreen.restyle();
        if (Motion.consoleMoves(a)) easeInNext(a, enable);
        a.recreate();
    }

    /** Console mode's preferences in or out: the player's own view, theme, sounds and glass kept on the way in and given back on the way out */
    private static void switchPrefs(Context a, boolean enable) {
        if (enable) {
            PeanutsPrefs.consolePrevView(a, PeanutsPrefs.homeView(a));
            PeanutsPrefs.consolePrevTheme(a, Themes.current(a));
            PeanutsPrefs.consolePrevSounds(a, Sounds.on(a));
            PeanutsPrefs.consolePrevGlass(a, PeanutsPrefs.glassPanels(a));
            PeanutsPrefs.consoleUi(a, true);
            PeanutsPrefs.homeView(a, HomeViews.KEYS[HomeViews.CONSOLE]);
            PeanutsPrefs.glassPanels(a, false);
            Sounds.on(a, true);
            String cur = Themes.current(a);
            if (!Themes.CONSOLEDARK.equals(cur) && !Themes.CONSOLELIGHT.equals(cur)) {
                Themes.choose(a, Themes.CONSOLEDARK);
            } else {
                ThemeParts.changed();
                PeanutsPrefs.syncConsolePanel(a);
            }
        } else {
            PeanutsPrefs.consoleUi(a, false);
            String prevView = PeanutsPrefs.consolePrevView(a);
            if (prevView != null && !prevView.isEmpty()) PeanutsPrefs.homeView(a, prevView);
            PeanutsPrefs.glassPanels(a, PeanutsPrefs.consolePrevGlass(a));
            Sounds.on(a, PeanutsPrefs.consolePrevSounds(a));
            String prevTheme = PeanutsPrefs.consolePrevTheme(a), cur = Themes.current(a);
            boolean consoleTheme = Themes.CONSOLEDARK.equals(cur) || Themes.CONSOLELIGHT.equals(cur);
            if (consoleTheme && prevTheme != null && !prevTheme.isEmpty()) {   // a theme the player chose while in Console mode (Aurora, Paper...) stays theirs
                Themes.choose(a, prevTheme);
            } else {
                ThemeParts.changed();
                PeanutsPrefs.syncConsolePanel(a);
            }
        }
    }

    /**
     * Console Home comes in once the activity is made again in the new look (ConsoleEntrance), instead of appearing at once. The watch ends with the
     * first new activity, or after a few seconds if none comes
     */
    private static void easeInNext(Activity old, boolean console) {
        android.app.Application app = old.getApplication();
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        android.app.Application.ActivityLifecycleCallbacks[] watch = new android.app.Application.ActivityLifecycleCallbacks[1];
        Runnable stop = () -> { if (watch[0] != null) { app.unregisterActivityLifecycleCallbacks(watch[0]); watch[0] = null; } };
        watch[0] = new android.app.Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityPostCreated(Activity a, android.os.Bundle saved) {
                if (a == old || a.getClass() != old.getClass()) return;
                stop.run();
                if (console) easeIn(a); else ConsoleEntrance.fadeIn(a);   // Console Home's parts one after another; the classic look comes up whole
            }
            @Override public void onActivityCreated(Activity a, android.os.Bundle saved) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, android.os.Bundle out) {}
            @Override public void onActivityDestroyed(Activity a) {}
        };
        app.registerActivityLifecycleCallbacks(watch[0]);
        ui.postDelayed(stop, 4000);
    }

    private static void easeIn(Activity a) { ConsoleEntrance.play(a); }   // the page fades up and its parts slide in one after another

    // ---- Focus & Switch Horizon OS styling primitives ----

    /** The console's focus frame on any control (PadFocus): the accent's 3 dp edge over a faint wash, 4 dp corners, breathing while it shows (Breathing) */
    public static Drawable focusFrame(Context c) { return new Breathing(c); }

    /**
     * The frame that breathes, as a console's cursor: its edge eases between the theme's accent and a lighter tint of it, 1.4 s each way. Driven by its own
     * drawing (it asks for the next frame while it is drawn), so it moves only while it shows on a control and stops with nothing to stop when that control
     * loses the focus; still under reduced motion
     */
    static final class Breathing extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int accent, light;
        private final float corner, stroke;
        private final android.graphics.RectF r = new android.graphics.RectF();

        Breathing(Context c) {
            accent = PUi.col(c, R.color.bn_accent);
            light = blend(accent, Color.WHITE, 0.45f);
            corner = PUi.dp(c, 4);
            stroke = PUi.dp(c, 3);
            fill.setColor((accent & 0x00FFFFFF) | 0x1C000000);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(stroke);
        }

        private static int blend(int a, int b, float t) {
            return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t), Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                    Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
        }

        @Override public void draw(android.graphics.Canvas c) {
            boolean moves = Motion.on();
            float t = 0f;
            if (moves) {
                long ms = android.os.SystemClock.uptimeMillis() % 2800;
                float u = ms < 1400 ? ms / 1400f : (2800 - ms) / 1400f;
                t = (float) (0.5 - 0.5 * Math.cos(Math.PI * u));   // eases at both ends
            }
            r.set(getBounds());
            r.inset(stroke / 2f, stroke / 2f);
            c.drawRoundRect(r, corner, corner, fill);
            edge.setColor(blend(accent, light, t));
            c.drawRoundRect(r, corner, corner, edge);
            if (moves) invalidateSelf();   // the next frame, while this one is drawn
        }

        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha * 0x1C / 255); edge.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { edge.setColorFilter(cf); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Switch System Settings left-edge accent indicator bar for the selected sidebar item */
    public static Drawable leftBar(Context c, boolean selected) {
        int r = PUi.dp(c, 4);
        if (!selected) return PUi.ripple(c, PUi.round(Color.TRANSPARENT, r, 0, 0));
        GradientDrawable bg = PUi.round(PUi.col(c, R.color.bn_tint), r, 0, 0);
        GradientDrawable bar = PUi.round(PUi.col(c, R.color.bn_accent), PUi.dp(c, 2), 0, 0);
        LayerDrawable ld = new LayerDrawable(new Drawable[] {bg, bar});
        int vInset = PUi.dp(c, 4);
        ld.setLayerWidth(1, PUi.dp(c, 4));
        ld.setLayerGravity(1, Gravity.START | Gravity.FILL_VERTICAL);
        ld.setLayerInset(1, 0, vInset, 0, vInset);
        return ld;
    }

    /** Full-width 1 px horizontal Switch hairline divider */
    public static View hairline(Context c) {
        View v = new View(c);
        v.setBackgroundColor(PUi.col(c, R.color.bn_card_stroke));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, PUi.dp(c, 1))));
        return v;
    }

    /** Full-height 1 px vertical Switch hairline divider */
    public static View verticalHairline(Context c) {
        View v = new View(c);
        v.setBackgroundColor(PUi.col(c, R.color.bn_card_stroke));
        v.setLayoutParams(new LinearLayout.LayoutParams(Math.max(1, PUi.dp(c, 1)), ViewGroup.LayoutParams.MATCH_PARENT));
        return v;
    }

    /** 1 px hairline Drawable for LinearLayout row dividers */
    public static Drawable hairlineDrawable(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(PUi.col(c, R.color.bn_card_stroke));
        d.setSize(-1, Math.max(1, PUi.dp(c, 1)));
        return d;
    }

    /** Top + bottom 1 px hairline background for a flat Switch section list */
    private static Drawable bandBackground(Context c, int fill) {
        int linePx = Math.max(1, PUi.dp(c, 1));
        int stroke = PUi.col(c, R.color.bn_card_stroke);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        GradientDrawable top = new GradientDrawable();
        top.setColor(stroke);
        GradientDrawable bottom = new GradientDrawable();
        bottom.setColor(stroke);
        LayerDrawable ld = new LayerDrawable(new Drawable[] {bg, top, bottom});
        ld.setLayerGravity(1, Gravity.TOP | Gravity.FILL_HORIZONTAL);
        ld.setLayerHeight(1, linePx);
        ld.setLayerGravity(2, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
        ld.setLayerHeight(2, linePx);
        return ld;
    }

    /** Bottom-only 1 px hairline border over a transparent or existing background */
    public static Drawable bottomHairline(Context c, int fill) {
        int linePx = Math.max(1, PUi.dp(c, 1));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        GradientDrawable line = new GradientDrawable();
        line.setColor(PUi.col(c, R.color.bn_card_stroke));
        LayerDrawable ld = new LayerDrawable(new Drawable[] {bg, line});
        ld.setLayerGravity(1, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
        ld.setLayerHeight(1, linePx);
        return ld;
    }

    /** Top-only 1 px hairline border */
    public static Drawable topHairline(Context c, int fill) {
        int linePx = Math.max(1, PUi.dp(c, 1));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        GradientDrawable line = new GradientDrawable();
        line.setColor(PUi.col(c, R.color.bn_card_stroke));
        LayerDrawable ld = new LayerDrawable(new Drawable[] {bg, line});
        ld.setLayerGravity(1, Gravity.TOP | Gravity.FILL_HORIZONTAL);
        ld.setLayerHeight(1, linePx);
        return ld;
    }

    /** Flat Switch card: crisp 4 dp corners and 1 px stroke */
    public static void styleCard(LinearLayout l) {
        Context c = l.getContext();
        if (!on(c)) return;
        l.setBackground(PUi.round(PUi.col(c, R.color.bn_card), PUi.dp(c, 4), PUi.col(c, R.color.bn_card_stroke), Math.max(1, PUi.dp(c, 1))));
    }

    /** Flat Switch list group: hairline-bordered band with 1 px row dividers instead of a rounded bubble card */
    public static void styleListCard(LinearLayout l) {
        Context c = l.getContext();
        if (!on(c)) return;
        l.setBackground(bandBackground(c, PUi.col(c, R.color.bn_card)));
        l.setPadding(0, Math.max(1, PUi.dp(c, 1)), 0, Math.max(1, PUi.dp(c, 1)));
        l.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        l.setDividerDrawable(hairlineDrawable(c));
    }

    /** Flat Switch list row: crisp 4 dp pressable background and clean icon without a rounded pill box */
    public static void styleRow(LinearLayout row, View tile) {
        Context c = row.getContext();
        if (!on(c)) return;
        row.setBackground(PUi.ripple(c, PUi.round(Color.TRANSPARENT, PUi.dp(c, 4), 0, 0)));
        if (tile != null) tile.setBackground(null);
    }

    /** Crisp 4 dp Switch button corners */
    public static void styleButton(View b, PUi.Kind k) {
        Context c = b.getContext();
        if (!on(c)) return;
        int fill, stroke = 0;
        switch (k) {
            case PRIMARY: fill = PUi.col(c, R.color.bn_banana); break;
            case TONAL: fill = PUi.col(c, R.color.bn_tint); stroke = PUi.col(c, R.color.bn_card_stroke); break;
            case SOFT: fill = Color.TRANSPARENT; stroke = PUi.col(c, R.color.bn_card_stroke); break;
            case DANGER: fill = PUi.col(c, R.color.bn_danger_tint); break;
            default: fill = Color.TRANSPARENT; break;
        }
        b.setBackground(PUi.ripple(c, PUi.round(fill, PUi.dp(c, 4), stroke, stroke != 0 ? Math.max(1, PUi.dp(c, 1)) : 0)));
    }

    /** Flat 4 dp Switch chip/badge */
    public static void styleChip(TextView t) {
        Context c = t.getContext();
        if (!on(c)) return;
        t.setBackground(PUi.round(PUi.col(c, R.color.bn_tint), PUi.dp(c, 4), PUi.col(c, R.color.bn_card_stroke), Math.max(1, PUi.dp(c, 1))));
    }

    /** Bottom 1 px hairline under a section/page header */
    public static void styleHeader(LinearLayout h) {
        Context c = h.getContext();
        if (!on(c)) return;
        h.setPadding(h.getPaddingLeft(), h.getPaddingTop(), h.getPaddingRight(), Math.max(h.getPaddingBottom(), PUi.dp(c, 8)));
        h.setBackground(bottomHairline(c, Color.TRANSPARENT));
    }

    /** Restyles harvested upstream rows inside Settings and GamePage cards when Console mode is active */
    public static void restyleTree(View root) {
        if (root == null || !on(root.getContext())) return;
        if (!(root instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) root;
        for (int i = 0; i < g.getChildCount(); i++) {
            View child = g.getChildAt(i);
            if (child instanceof LinearLayout && ((LinearLayout) child).getOrientation() == LinearLayout.HORIZONTAL) {
                LinearLayout row = (LinearLayout) child;
                if (row.getMinimumHeight() >= PUi.dp(row.getContext(), 44) && row.getChildCount() >= 2 && row.getChildAt(0) instanceof TextView) {
                    styleRow(row, row.getChildAt(0));
                    continue;
                }
            }
            if (child instanceof ViewGroup) restyleTree(child);
        }
    }

    // ---- Home buttons & Switch top status bar ----

    /** Compact "Console mode" button shown on normal Home so players can open the Console theme */
    public static View modeButton(Activity a) {
        LinearLayout b = PUi.row(a);
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(PUi.dp(a, 44));
        b.setPadding(PUi.dp(a, 12), 0, PUi.dp(a, 12), 0);
        b.setBackground(ThemeParts.pressable(a, ThemeParts.Part.BUTTON, PUi.col(a, R.color.bn_tint), PUi.dp(a, 14), PUi.col(a, R.color.bn_card_stroke), Math.max(1, PUi.dp(a, 1))));
        ImageView ic = new ImageView(a);
        Drawable d = Icons.get(a, "view_console", Icons.Ink.NORMAL);
        if (d != null) {
            ic.setImageDrawable(d);
            b.addView(ic, new LinearLayout.LayoutParams(PUi.dp(a, 18), PUi.dp(a, 18)));
        }
        TextView t = PUi.text(a, "Console mode", 13, R.color.bn_text, 700);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lp = PUi.wrap();
        if (d != null) lp.setMarginStart(PUi.dp(a, 6));
        b.addView(t, lp);
        b.setFocusable(true);
        b.setClickable(true);
        b.setContentDescription("Console mode");
        b.setOnClickListener(v -> {
            Haptics.play(v, Haptics.Word.HEAVY);
            boolean enable = !on(a);
            animatePress(v, () -> set(a, enable));
        });
        return b;
    }

    /**
     * A round control of the top bar as the console's (and as Console Home's round buttons, ConsoleHome.ActionRow): the cursor lights its ring in the
     * accent with a quick swell and the tile's focus size; a finger sinks it while held; a touch screen's first tap chooses it, the second (or A) runs
     * run. ring is its circle, drawn with rest (its quiet edge) when the cursor is elsewhere
     */
    static void switchFeel(View v, android.graphics.drawable.GradientDrawable ring, int rest, int restColor, Runnable run) {
        Context c = v.getContext();
        int accent = PUi.col(c, R.color.bn_accent), lit = Math.max(3, PUi.dp(c, 3));
        ring.setStroke(rest, restColor);
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.setClickable(true);
        v.setDefaultFocusHighlightEnabled(false);
        FocusFrame.ownRing(v);
        final android.animation.ValueAnimator[] pop = new android.animation.ValueAnimator[1];
        v.setOnFocusChangeListener((x, has) -> {
            if (pop[0] != null) pop[0].cancel();
            ring.setStroke(has ? lit : rest, has ? accent : restColor);
            if (has && Motion.on()) {
                pop[0] = android.animation.ValueAnimator.ofFloat(0f, 1f);
                pop[0].setDuration(120);
                pop[0].setInterpolator(Motion.LINEAR);
                pop[0].addUpdateListener(an -> ring.setStroke(lit + Math.round(PUi.dp(c, 2) * (float) Math.sin(Math.PI * Math.pow((float) an.getAnimatedValue(), 0.5))), accent));
                pop[0].start();
            }
            Motion.focus(x, has, false);
        });
        v.setOnTouchListener((x, e) -> {
            if (!Motion.on()) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x.animate().cancel();
                    x.animate().scaleX(x.getScaleX() * 0.92f).scaleY(x.getScaleY() * 0.92f).setDuration(60).setInterpolator(Motion.OUT).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean over = e.getX() >= 0 && e.getY() >= 0 && e.getX() <= x.getWidth() && e.getY() <= x.getHeight();
                    float to = x.isFocused() || e.getActionMasked() == MotionEvent.ACTION_UP && over ? Motion.FOCUSED_SCALE : 1f;
                    x.animate().cancel();
                    x.animate().scaleX(to).scaleY(to).setDuration(Motion.SNAP).setInterpolator(Motion.OUT).start();
                    break;
                }
            }
            return false;
        });
        v.setOnClickListener(x -> {
            Haptics.play(x, Haptics.Word.CLICK);
            if (run != null) animatePress(x, run);
        });
    }

    /** Console Home status bar: user profile on left; active Console mode button, live clock, and battery on right */
    public static LinearLayout topStatusBar(Activity a, Runnable onExit) {
        LinearLayout bar = PUi.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setMinimumHeight(PUi.dp(a, 54));
        int sw = a.getResources().getConfiguration().screenWidthDp;   // the console's: the pictures in a little more than the footer's line, the clock a little less
        bar.setPadding(PUi.dp(a, Math.max(2, Math.round(sw * 0.024f))), PUi.dp(a, 6), PUi.dp(a, Math.max(2, Math.round(sw * 0.014f))), PUi.dp(a, 2));

        boolean compact = a.getResources().getConfiguration().screenWidthDp
                < 440 * a.getResources().getConfiguration().fontScale;
        // Left: user avatar and profile name
        FrameLayout avatarWrap = new FrameLayout(a);
        int av = PUi.dp(a, 44);
        String userName = "Player";
        View avatarContent = null;
        try {
            List<UsersPort.User> users = UsersPort.list(a);
            if (users != null && !users.isEmpty()) {
                String def = UsersPort.defaultUid(a);
                UsersPort.User active = users.get(0);
                int idx = 0;
                for (int i = 0; i < users.size(); i++) {
                    if (users.get(i).uid.equals(def)) { active = users.get(i); idx = i; break; }
                }
                userName = active.name;
                avatarContent = UserFace.box(a, active.name, UserPictures.of(a.getFilesDir(), active.uid, idx), 40, 20, false);
            }
        } catch (RuntimeException ignored) { /* fallback monogram circle below */ }
        if (avatarContent == null) {
            TextView mono = PUi.text(a, "P", 16, R.color.bn_text, 800);
            mono.setGravity(Gravity.CENTER);
            mono.setBackground(PUi.round(PUi.col(a, R.color.bn_card), PUi.dp(a, 20), 0, 0));
            avatarContent = mono;
        }
        avatarWrap.addView(avatarContent, new FrameLayout.LayoutParams(PUi.dp(a, 40), PUi.dp(a, 40), Gravity.CENTER));
        android.graphics.drawable.GradientDrawable face = new android.graphics.drawable.GradientDrawable();
        face.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        face.setColor(PUi.col(a, R.color.bn_card));
        avatarWrap.setBackground(face);
        avatarWrap.setContentDescription(userName + ", users");
        avatarWrap.setTooltipText("Users");
        // the console's own: the player's picture opens who plays (Settings, Users)
        switchFeel(avatarWrap, face, Math.max(2, PUi.dp(a, 2)), PUi.col(a, R.color.bn_card_stroke), () -> {
            if (BottomScreen.toSettings()) SettingsPage.go(a, "Users");
        });
        bar.addView(avatarWrap, new LinearLayout.LayoutParams(av, av));

        TextView uname = PUi.text(a, userName, 14, R.color.bn_text_2, 600);
        uname.setSingleLine(true);
        uname.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        np.setMarginStart(PUi.dp(a, 10));
        np.setMarginEnd(PUi.dp(a, 10));
        bar.addView(uname, np);

        // Right: the way back to the classic look, a quiet round button as the avatar's (the library's covers icon in it: where it leads), then the clock and
        // the battery. A 44 dp place to tap round a 34 dp circle, so it sits as small as the bar's other marks
        FrameLayout pill = new FrameLayout(a);
        int ring = PUi.dp(a, 34), place = PUi.dp(a, 44), inset = (place - ring) / 2;
        android.graphics.drawable.GradientDrawable disc = new android.graphics.drawable.GradientDrawable();
        disc.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        disc.setColor(PUi.col(a, R.color.bn_card));
        disc.setStroke(Math.max(1, PUi.dp(a, 1)), PUi.col(a, R.color.bn_card_stroke));
        pill.setBackground(new android.graphics.drawable.InsetDrawable(disc, inset));
        ImageView mode = new ImageView(a);
        mode.setImageDrawable(Icons.get(a, "view_covers", Icons.Ink.NORMAL));
        mode.setImageTintList(ColorStateList.valueOf(PUi.col(a, R.color.bn_text_2)));
        mode.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        pill.addView(mode, new FrameLayout.LayoutParams(PUi.dp(a, 16), PUi.dp(a, 16), Gravity.CENTER));
        pill.setContentDescription("Leave Console mode");
        pill.setTooltipText("Leave Console mode");
        switchFeel(pill, disc, Math.max(1, PUi.dp(a, 1)), PUi.col(a, R.color.bn_card_stroke), onExit);
        bar.addView(pill, new LinearLayout.LayoutParams(place, place));

        TextClock clock = new TextClock(a);
        clock.setFormat12Hour("h:mm a");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(16);
        clock.setTypeface(PUi.face(700));
        clock.setTextColor(PUi.col(a, R.color.bn_text));
        clock.setSingleLine(true);
        clock.setFontFeatureSettings("tnum");
        clock.setIncludeFontPadding(false);
        LinearLayout.LayoutParams cp = PUi.wrap();
        cp.setMarginStart(PUi.dp(a, 14));
        bar.addView(clock, cp);

        BatteryBadge bat = new BatteryBadge(a);
        LinearLayout.LayoutParams bp = PUi.wrap();
        bp.setMarginStart(PUi.dp(a, 10));
        bar.addView(bat, bp);

        return bar;
    }

    /** Switch-style bottom hairline bar with face-button hints (for System Settings, Game Page, Theme Page) */
    public static LinearLayout footerBar(Activity a, String[][] hints) {
        LinearLayout bar = PUi.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setMinimumHeight(PUi.dp(a, 42));
        int hPad = PUi.dp(a, 20), vPad = PUi.dp(a, 8);
        bar.setPadding(hPad, vPad, hPad, vPad);
        bar.setBackground(topHairline(a, PUi.col(a, R.color.bn_bg)));
        bar.setClickable(true);   // absorbs touches below it rather than scrolling items behind

        ImageView left = new ImageView(a);
        Drawable ic = Icons.get(a, "view_console", Icons.Ink.QUIET);
        if (ic != null) left.setImageDrawable(ic);
        left.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (ic != null) bar.addView(left, new LinearLayout.LayoutParams(PUi.dp(a, 20), PUi.dp(a, 20)));
        bar.addView(PUi.spacer(a));

        if (hints != null) {
            for (int i = 0; i < hints.length; i++) {
                if (hints[i] == null || hints[i].length < 2) continue;
                LinearLayout item = PUi.row(a);
                item.setGravity(Gravity.CENTER_VERTICAL);
                String key = hints[i][0];
                ImageView badge = new ImageView(a);
                badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                Runnable glyph = () -> badge.setImageDrawable(Pads.glyph(a, key, PUi.col(a, R.color.bn_text), PUi.col(a, R.color.bn_bg), 20));
                glyph.run();
                Pads.follow(badge, glyph);
                item.addView(badge, new LinearLayout.LayoutParams(PUi.dp(a, 20), PUi.dp(a, 20)));
                TextView label = PUi.text(a, hints[i][1], 13, R.color.bn_text, 600);
                label.setSingleLine(true);
                LinearLayout.LayoutParams lp = PUi.wrap();
                lp.setMarginStart(PUi.dp(a, 6));
                item.addView(label, lp);
                if ("B".equals(hints[i][0])) {
                    item.setClickable(true);
                    item.setFocusable(false);
                    item.setBackground(PUi.ripple(a, PUi.round(Color.TRANSPARENT, PUi.dp(a, 4), 0, 0)));
                    item.setPadding(PUi.dp(a, 6), PUi.dp(a, 4), PUi.dp(a, 6), PUi.dp(a, 4));
                    item.setOnClickListener(Feel.button(v -> backPress(a)));
                }
                LinearLayout.LayoutParams ip = PUi.wrap();
                if (i > 0) ip.setMarginStart(PUi.dp(a, 18));
                bar.addView(item, ip);
            }
        }
        bar.setOnApplyWindowInsetsListener((v, in) -> {
            Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(hPad + i.left, vPad, hPad + i.right, vPad + i.bottom);
            return in;
        });
        return bar;
    }

    @SuppressWarnings("deprecation")
    private static void backPress(Activity a) { a.onBackPressed(); }

    /** Attaches a Switch footerBar to the page frame and detaches it automatically when anchor detaches */
    public static void attachFooter(Activity a, FrameLayout frame, View anchor, String[][] hints) {
        if (!on(a) || frame == null || anchor == null) return;
        LinearLayout bar = footerBar(a, hints);
        frame.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        anchor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) {
                v.removeOnAttachStateChangeListener(this);
                // after this pass, never in it: a page closing detaches the whole window, and the frame is walking its children then; taking one out of
                // that walk left a null where it was (the crash on choosing a theme, ViewGroup.dispatchDetachedFromWindow)
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> { if (bar.getParent() == frame) frame.removeView(bar); });
            }
        });
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int need = (b - t) + PUi.dp(a, 12);
            if (need <= PUi.dp(a, 12)) return;
            for (int i = 0; i < frame.getChildCount(); i++) {
                View child = frame.getChildAt(i);
                if (child != bar && child instanceof ViewGroup && child.getPaddingBottom() < need) {
                    child.setPadding(child.getPaddingLeft(), child.getPaddingTop(), child.getPaddingRight(), need);
                }
            }
        });
        frame.requestApplyInsets();
    }

    /** Switch-style horizontal battery percentage + gauge for the Home top status bar */
    private static final class BatteryBadge extends LinearLayout {
        private final TextView pct;
        private final Gauge gauge;
        private int level = 100;
        private boolean charging;
        private BroadcastReceiver rx;

        BatteryBadge(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            pct = PUi.text(c, "100%", 13, R.color.bn_text, 700);
            pct.setSingleLine(true);
            pct.setFontFeatureSettings("tnum");
            pct.setIncludeFontPadding(false);
            addView(pct);
            gauge = new Gauge(c);
            LayoutParams gp = new LayoutParams(PUi.dp(c, 26), PUi.dp(c, 13));
            gp.setMarginStart(PUi.dp(c, 5));
            addView(gauge, gp);
            update(c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        }

        private void update(Intent i) {
            if (i == null) return;
            int raw = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            if (raw >= 0 && scale > 0) level = Math.max(0, Math.min(100, Math.round(raw * 100f / scale)));
            charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            pct.setText(level + "%");
            gauge.invalidate();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (rx == null) {
                rx = new BroadcastReceiver() {
                    @Override public void onReceive(Context context, Intent intent) { update(intent); }
                };
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    getContext().registerReceiver(rx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED);
                } else {
                    getContext().registerReceiver(rx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                }
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (rx != null) {
                try { getContext().unregisterReceiver(rx); } catch (RuntimeException ignored) {}
                rx = null;
            }
            super.onDetachedFromWindow();
        }

        private final class Gauge extends View {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF r = new RectF();
            Gauge(Context c) { super(c); }

            @Override protected void onDraw(Canvas cv) {
                Context c = getContext();
                float w = getWidth(), h = getHeight();
                float stroke = Math.max(1.5f, PUi.dp(c, 1.5f));
                float nubW = PUi.dp(c, 2.5f);
                float bodyW = w - nubW - PUi.dp(c, 1);
                float rad = PUi.dp(c, 2);
                int ink = PUi.col(c, R.color.bn_text);
                int fillCol = charging ? PUi.col(c, R.color.bn_leaf) : level <= 20 ? PUi.col(c, R.color.bn_danger) : ink;

                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(stroke);
                p.setColor(ink);
                r.set(stroke / 2f, stroke / 2f, bodyW - stroke / 2f, h - stroke / 2f);
                cv.drawRoundRect(r, rad, rad, p);

                p.setStyle(Paint.Style.FILL);
                r.set(bodyW + PUi.dp(c, 1), h * 0.28f, w, h * 0.72f);
                cv.drawRoundRect(r, rad / 2f, rad / 2f, p);

                float pad = stroke + PUi.dp(c, 1.5f);
                float fillW = Math.max(0f, (bodyW - pad * 2f) * (level / 100f));
                if (fillW > 0.5f) {
                    p.setColor(fillCol);
                    r.set(pad, pad, pad + fillW, h - pad);
                    cv.drawRoundRect(r, PUi.dp(c, 1), PUi.dp(c, 1), p);
                }
            }
        }
    }
}
