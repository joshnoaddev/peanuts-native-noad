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
        if (enable && Motion.on() && ConsoleIntro.show(a, () -> apply(a, true))) return;
        apply(a, enable);
    }

    private static void apply(Activity a, boolean enable) {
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
            Sounds.play(a, UiTones.OPEN);
        } else {
            PeanutsPrefs.consoleUi(a, false);
            String prevView = PeanutsPrefs.consolePrevView(a);
            if (prevView != null && !prevView.isEmpty()) PeanutsPrefs.homeView(a, prevView);
            PeanutsPrefs.glassPanels(a, PeanutsPrefs.consolePrevGlass(a));
            Sounds.on(a, PeanutsPrefs.consolePrevSounds(a));
            String prevTheme = PeanutsPrefs.consolePrevTheme(a);
            if (prevTheme != null && !prevTheme.isEmpty()) {
                Themes.choose(a, prevTheme);
            } else {
                ThemeParts.changed();
                PeanutsPrefs.syncConsolePanel(a);
            }
            Sounds.play(a, UiTones.BACK);
        }
        BottomScreen.restyle();
        a.recreate();
    }

    // ---- Focus & Switch Horizon OS styling primitives ----

    /** Switch-style rectangular cyan/blue focus border with faint accent wash */
    public static Drawable focusFrame(Context c) {
        int accent = PUi.col(c, R.color.bn_accent);
        GradientDrawable d = new GradientDrawable();
        d.setColor((accent & 0x00FFFFFF) | 0x1C000000);
        d.setStroke(PUi.dp(c, 3), accent);
        d.setCornerRadius(PUi.dp(c, 4));
        return d;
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

    /** Console Home status bar: user profile on left; active Console mode button, live clock, and battery on right */
    public static LinearLayout topStatusBar(Activity a, Runnable onExit) {
        LinearLayout bar = PUi.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setMinimumHeight(PUi.dp(a, 54));
        bar.setPadding(PUi.dp(a, 2), PUi.dp(a, 6), PUi.dp(a, 2), PUi.dp(a, 2));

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
        avatarWrap.setBackground(PUi.round(PUi.col(a, R.color.bn_card), PUi.dp(a, 22), PUi.col(a, R.color.bn_card_stroke), Math.max(2, PUi.dp(a, 2))));
        bar.addView(avatarWrap, new LinearLayout.LayoutParams(av, av));

        TextView uname = PUi.text(a, userName, 14, R.color.bn_text_2, 600);
        uname.setSingleLine(true);
        uname.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        np.setMarginStart(PUi.dp(a, 10));
        np.setMarginEnd(PUi.dp(a, 10));
        bar.addView(uname, np);

        // Right cluster: active "Console mode" toggle pill + clock + battery
        LinearLayout pill = PUi.row(a);
        pill.setGravity(Gravity.CENTER);
        pill.setMinimumHeight(PUi.dp(a, 44));
        pill.setMinimumWidth(PUi.dp(a, 44));
        pill.setPadding(PUi.dp(a, 10), 0, PUi.dp(a, 12), 0);
        pill.setBackground(PUi.ripple(a, PUi.round(PUi.col(a, R.color.bn_card), PUi.dp(a, 17), PUi.col(a, R.color.bn_accent), Math.max(2, PUi.dp(a, 1.5f)))));
        if (compact) {
            ImageView mode = new ImageView(a);
            mode.setImageDrawable(Icons.get(a, "view_console", Icons.Ink.NORMAL));
            mode.setImageTintList(ColorStateList.valueOf(PUi.col(a, R.color.bn_accent)));
            pill.addView(mode, new LinearLayout.LayoutParams(PUi.dp(a, 20), PUi.dp(a, 20)));
        } else {
            TextView pillText = PUi.text(a, "Console mode", 13, R.color.bn_accent, 700);
            pillText.setSingleLine(true);
            pill.addView(pillText);
        }
        pill.setFocusable(true);
        pill.setClickable(true);
        pill.setContentDescription("Console mode on. Tap to exit");
        pill.setOnClickListener(v -> {
            Haptics.play(v, Haptics.Word.CLICK);
            if (onExit != null) animatePress(v, onExit);
        });
        bar.addView(pill, PUi.wrap());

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
                if (bar.getParent() == frame) frame.removeView(bar);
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
