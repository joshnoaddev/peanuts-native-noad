package dev.peanuts.controllers;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.ingame.Look;
import dev.peanuts.ui.Pads;

/**
 * The Players window: what a game's controller applet shows (JoinState). A card per player the game asks for, in the in-game menus' look: a joined
 * card has its controller's picture (PadKind), name and Ready; an open one shows L and R, breathing, and whether the game needs it. On a device without
 * controls of its own player 1's card offers Play with touch, also over a controller that holds it only as taken over. Cancel and Continue under the cards,
 * with the Switch's B and A; above them, when a game in Handheld asked again, the one-tap switch to Docked (again()). The host takes every controller key while it shows, so nothing here takes the focus: the buttons are for
 * touch. dev.nxnative.android.CtrlScreen shows it and feeds it the host's state.
 */
public final class JoinScreen extends FrameLayout {
    /** Its buttons */
    public interface Actions { void cancel(); void ok(); void touch(); }

    private static final int MAX_DP = 760, CONSOLE_CARD_DP = 136, SCRIM = 0x9E000000, LIGHT_OFF = 0xFF4A4B50;

    private final String game;
    private final Actions actions;
    private boolean touchOffered;
    private final LinearLayout sheet, cards, againRow;
    private final TextView sub, how, cancel, cont, againText;
    private final List<View> breathing = new ArrayList<>();
    private ValueAnimator breathe;
    private String shown = "";
    private int columns;

    /** game: its name for the title line */
    public JoinScreen(Context c, String game, Actions actions) {
        super(c);
        this.game = game;
        this.actions = actions;
        setBackgroundColor(SCRIM);
        setClickable(true);   // touches stop here: the game's controls are held while it shows
        setFocusable(false);

        sheet = new LinearLayout(c);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(Look.round(Look.sheet(c), Look.dp(c, Look.console(c) ? 14 : 22)));
        sheet.setPadding(Look.dp(c, 18), Look.dp(c, 16), Look.dp(c, 18), Look.dp(c, 14));
        int m = Look.dp(c, phone() ? 12 : 24);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        lp.setMargins(m, m, m, m);
        addView(sheet, lp);

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(c, "Players", 20, Look.text(c), true);
        head.addView(title);
        sub = text(c, "", 12, Look.quiet(c), false);
        head.addView(sub);
        sheet.addView(head);

        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        scroll.setVerticalScrollBarEnabled(false);
        cards = new LinearLayout(c);
        cards.setOrientation(LinearLayout.VERTICAL);
        cards.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(cards, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        sp.topMargin = sp.bottomMargin = Look.dp(c, 10);
        sheet.addView(scroll, sp);

        againRow = new LinearLayout(c);
        againRow.setGravity(Gravity.CENTER_VERTICAL);
        againRow.setVisibility(GONE);
        againText = text(c, "Asked again: in Handheld this game may take only one player.", 12, Look.text(c), false);
        againText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        againRow.addView(againText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.bottomMargin = Look.dp(c, 10);
        sheet.addView(againRow, ap);

        how = text(c, "", 12, Look.quiet(c), false);
        sheet.addView(how);
        LinearLayout foot = new LinearLayout(c);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(0, Look.dp(c, 8), 0, 0);
        cancel = pill(c, "B", "Cancel", false, v -> actions.cancel());
        foot.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        cont = pill(c, "A", "Continue", true, v -> actions.ok());
        cont.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        cp.setMarginStart(Look.dp(c, 10));
        foot.addView(cont, cp);
        sheet.addView(foot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Pads.follow(this, () -> {
            cancel.setCompoundDrawablesRelative(glyph(c, "B", false), null, null, null);
            if (state != null) render(state, Math.max(1, columns));
        });
    }

    /** The game asked for players again right after two or more joined, in Handheld: the line above the buttons and Switch to Docked, which runs docked */
    public void again(Runnable docked) {
        Context c = getContext();
        if (againRow.getChildCount() > 1) againRow.removeViewAt(1);
        againRow.addView(pill(c, null, "Switch to Docked", true, v -> {
            docked.run();
            againText.setText("Docked now.");
            againRow.removeView(v);
        }));
        againRow.setVisibility(VISIBLE);
    }

    /** The host's state (raw: its text) and whether the on-screen controls may take player 1 (the device has no controls of its own); nothing when neither changed */
    public void update(JoinState s, String raw, boolean touchOffered) {
        if (s == null || (raw + touchOffered).equals(shown)) return;
        shown = raw + touchOffered;
        this.touchOffered = touchOffered;
        state = s;
        render(s, columnsForWidth(getResources().getConfiguration().screenWidthDp));
    }

    private JoinState state;

    private void render(JoinState s, int capacity) {
        Context c = getContext();
        sub.setText(s.wants(game));
        String shoulders = Pads.keyName(c, "L") + " and " + Pads.keyName(c, "R");
        how.setText(s.how().replace("L and R", shoulders));
        boolean can = s.canEnd;
        String missing = s.missing();
        cont.setEnabled(can);
        cont.setText(can || missing == null ? "Continue" : missing);
        cont.setBackground(Look.round(can ? Look.accent(c) : Look.chip(c), Look.dp(c, 999)));
        cont.setTextColor(can ? Look.onAccent(c) : Look.quiet(c));
        cont.setCompoundDrawablesRelative(can ? glyph(c, "A", true) : null, null, null, null);

        int cols = Math.min(s.slots.size(), capacity);
        if (cols != columns || cards.getChildCount() == 0 || count() != s.slots.size()) build(c, s.slots.size(), cols);
        breathing.clear();
        for (int i = 0; i < s.slots.size(); i++) fill(c, (LinearLayout) card(i), s, i);
        animate(c);
    }

    @Override protected void onMeasure(int w, int h) {
        int max = Look.dp(getContext(), MAX_DP), avail = MeasureSpec.getSize(w);
        LayoutParams lp = (LayoutParams) sheet.getLayoutParams();
        int side = Math.max(lp.topMargin, (avail - max) / 2);   // no wider than MAX_DP on a tablet
        lp.leftMargin = lp.rightMargin = side;
        int width = Math.max(0, avail - 2 * side);
        int capacity = columnsForWidth(width / getResources().getDisplayMetrics().density);
        if (state != null && Math.min(state.slots.size(), capacity) != columns) render(state, capacity);
        super.onMeasure(w, h);
    }

    @Override protected void onDetachedFromWindow() {
        if (breathe != null) breathe.cancel();
        super.onDetachedFromWindow();
    }

    private boolean phone() { return getResources().getConfiguration().smallestScreenWidthDp < 600; }
    private int columnsForWidth(float widthDp) {
        int step = Look.console(getContext()) ? CONSOLE_CARD_DP + 10 : 132;
        return Math.max(1, Math.min(4, (int) ((widthDp - 36) / step)));
    }

    private int count() { int n = 0; for (int r = 0; r < cards.getChildCount(); r++) n += ((ViewGroup) cards.getChildAt(r)).getChildCount(); return n; }

    private View card(int i) { return ((ViewGroup) cards.getChildAt(i / columns)).getChildAt(i % columns); }

    private void build(Context c, int n, int cols) {
        columns = cols;
        cards.removeAllViews();
        if (cols == 0) return;
        boolean console = Look.console(c);
        for (int i = 0; i < n; i += cols) {
            LinearLayout row = new LinearLayout(c);
            if (console) row.setGravity(Gravity.CENTER_HORIZONTAL);
            for (int j = i; j < Math.min(n, i + cols); j++) {
                LinearLayout card = new LinearLayout(c);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER_HORIZONTAL);
                card.setPadding(Look.dp(c, 10), Look.dp(c, 10), Look.dp(c, 10), Look.dp(c, 10));
                card.setFocusable(false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(console ? Look.dp(c, CONSOLE_CARD_DP) : 0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, console ? 0 : 1);
                lp.setMargins(Look.dp(c, 5), Look.dp(c, 5), Look.dp(c, 5), Look.dp(c, 5));
                row.addView(card, lp);
            }
            if (!console) {
                for (int j = n; j < i + cols; j++) row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
            }
            cards.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void fill(Context c, LinearLayout card, JoinState s, int i) {
        JoinState.Slot slot = s.slots.get(i);
        card.removeAllViews();
        boolean joined = slot.joined();
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Look.dp(c, 16));
        int line = slot.colour != 0 ? slot.colour : joined ? (Look.console(c) ? Look.accent(c) : Look.TAN) : Look.hairline(c);
        bg.setColor(joined ? Look.row(c) : 0);
        if (joined) bg.setStroke(Look.dp(c, 2), line);
        else bg.setStroke(Look.dp(c, 2), line, Look.dp(c, 6), Look.dp(c, 4));
        card.setBackground(bg);

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(c, "Player " + slot.player, 13, joined ? Look.text(c) : Look.quiet(c), true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        boolean[] on = JoinState.lights(slot.player);
        for (int k = 0; k < 4; k++) {
            View l = new View(c);
            l.setBackground(Look.round(joined && on[k] ? Look.accent(c) : LIGHT_OFF, Look.dp(c, 2)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Look.dp(c, 9), Look.dp(c, 4));
            lp.leftMargin = Look.dp(c, 3);
            top.addView(l, lp);
        }
        card.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String name;
        boolean touch = slot.player == 1 && s.touchFree && touchOffered;   // Play with touch: player 1 open, or held by a taken-over controller
        if (joined) {
            PadKind k = slot.onScreen() ? PadKind.TOUCH : kind(slot.device, slot.name);
            card.addView(picture(c, k.art, Look.text(c)), pictureParams(c));
            name = slot.onScreen() ? "On-screen controls" : k == PadKind.HANDHELD ? deviceName() : slot.name.isEmpty() ? "Controller" : slot.name;
        } else if (touch) {
            card.addView(picture(c, PadKind.TOUCH.art, Look.quiet(c)), pictureParams(c));
            name = "On-screen controls";
        } else {
            LinearLayout keys = new LinearLayout(c);
            keys.setGravity(Gravity.CENTER);
            for (String key : new String[] {"L", "R"}) {
                ImageView button = new ImageView(c);
                button.setImageDrawable(Pads.glyph(c, key, Look.accent(c), Look.onAccent(c), 34));
                button.setScaleType(ImageView.ScaleType.CENTER);
                keys.addView(button, new LinearLayout.LayoutParams(Look.dp(c, 42), Look.dp(c, 42)));
            }
            card.addView(keys, pictureParams(c));
            breathing.add(keys);
            name = "Press " + Pads.keyName(c, "L") + " + " + Pads.keyName(c, "R");
        }
        TextView n = text(c, name, 13, Look.text(c), joined);
        n.setGravity(Gravity.CENTER);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(n, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String tag = s.tag(i);
        if (joined) {
            TextView ready = text(c, JoinState.status(slot), 12, (Look.console(c) ? Look.accent(c) : Look.TAN), false);
            ready.setCompoundDrawablesRelative(check(c), null, null, null);
            ready.setCompoundDrawablePadding(Look.dp(c, 6));
            card.addView(ready);
        }
        if (touch) {
            TextView t = pill(c, null, "Play with touch", !joined, v -> actions.touch());
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Look.dp(c, 4);
            card.addView(t, lp);
        } else if (tag != null) {
            card.addView(text(c, tag, 12, tag.equals("Needed") ? Look.accent(c) : Look.quiet(c), false));
        }
        if (!slot.text.isEmpty()) {
            TextView g = text(c, slot.text, 12, Look.quiet(c), false);
            g.setGravity(Gravity.CENTER);
            card.addView(g);
        }
        card.setContentDescription("Player " + slot.player + ", " + (joined ? name + ", ready" : (tag == null ? "" : tag.toLowerCase(java.util.Locale.ROOT) + ", ")
                + "open. Press " + Pads.keyName(c, "L") + " and " + Pads.keyName(c, "R") + " together to join")
                + (touch ? ", or play with touch" : "") + (slot.text.isEmpty() ? "" : ", " + slot.text));
    }

    private LinearLayout.LayoutParams pictureParams(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Look.dp(c, phone() ? 64 : 72));
        lp.topMargin = lp.bottomMargin = Look.dp(c, 4);
        return lp;
    }

    /** The calm breathing of the open places' L and R; still with Motion: Reduced */
    private void animate(Context c) {
        boolean move = !breathing.isEmpty() && !PeanutsPrefs.motionReduced(c);
        if (!move) {
            if (breathe != null) breathe.cancel();
            for (View v : breathing) v.setAlpha(1f);
            return;
        }
        if (breathe != null && breathe.isRunning()) return;
        breathe = ValueAnimator.ofFloat(0.5f, 1f);
        breathe.setDuration(1200);
        breathe.setRepeatMode(ValueAnimator.REVERSE);
        breathe.setRepeatCount(ValueAnimator.INFINITE);
        breathe.addUpdateListener(a -> { float f = (float) a.getAnimatedValue(); for (View v : breathing) v.setAlpha(f); });
        breathe.start();
    }

    private static PadKind kind(int device, String name) {
        InputDevice d = device >= 0 ? InputDevice.getDevice(device) : null;
        return d == null ? PadKind.GENERIC : PadKind.of(d.getVendorId(), d.getProductId(), d.getName(), d.isExternal());
    }

    /** This handheld's name for its own controls ("AYN Thor") */
    private static String deviceName() {
        String maker = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim(), model = Build.MODEL == null ? "" : Build.MODEL.trim();
        if (model.isEmpty()) return "This device";
        return maker.isEmpty() || model.toLowerCase(java.util.Locale.ROOT).startsWith(maker.toLowerCase(java.util.Locale.ROOT)) ? model : maker + " " + model;
    }

    private static ImageView picture(Context c, String art, int tint) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int id = c.getResources().getIdentifier("pad_" + art, "drawable", c.getPackageName());
        if (id != 0) {
            Drawable d = c.getDrawable(id).mutate();
            d.setTint(tint);
            v.setImageDrawable(d);
        }
        return v;
    }

    private static TextView text(Context c, String s, float sp, int colour, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(colour);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** A pill button for touch (the controller's keys belong to the host while the window shows); glyph: the Switch button it stands for, or none */
    private static TextView pill(Context c, String glyph, String label, boolean primary, View.OnClickListener l) {
        TextView b = text(c, label, 13, primary ? Look.onAccent(c) : Look.text(c), primary);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(Look.dp(c, 44));
        b.setPadding(Look.dp(c, glyph == null ? 16 : 8), 0, Look.dp(c, 16), 0);
        b.setBackground(Look.round(primary ? Look.accent(c) : Look.chip(c), Look.dp(c, 999)));
        if (glyph != null) {
            b.setCompoundDrawablesRelative(glyph(c, glyph, primary), null, null, null);
            b.setCompoundDrawablePadding(Look.dp(c, 8));
        }
        b.setFocusable(false);
        b.setClickable(true);
        b.setOnClickListener(l);
        return b;
    }

    /** A round key mark with the Switch button's letter */
    private static Drawable glyph(Context c, String key, boolean primary) {
        return Pads.glyph(c, key, primary ? Look.onAccent(c) : Look.text(c),
                primary ? Look.accent(c) : Look.sheet(c), 22);
    }

    /** The app's ready mark: a check in a round circle */
    private static Drawable check(Context c) {
        int size = Look.dp(c, 16);
        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(bm);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor((Look.console(c) ? Look.accent(c) : Look.TAN));
        cv.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setColor(Look.onAccent(c));
        p.setStyle(android.graphics.Paint.Style.STROKE);
        p.setStrokeWidth(size * 0.12f);
        p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(size * 0.30f, size * 0.52f);
        path.lineTo(size * 0.44f, size * 0.66f);
        path.lineTo(size * 0.71f, size * 0.38f);
        cv.drawPath(path, p);
        Drawable d = new android.graphics.drawable.BitmapDrawable(c.getResources(), bm);
        d.setBounds(0, 0, size, size);
        return d;
    }
}
