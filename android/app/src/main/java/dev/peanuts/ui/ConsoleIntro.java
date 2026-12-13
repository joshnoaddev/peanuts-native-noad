package dev.peanuts.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.nxnative.android.R;

/**
 * The way into Console mode, about a second and a half on one clock, in the colours of the Console theme it leads to:
 * <ol>
 * <li>the ground fades up over the page, a soft glow of the theme's accent gathering in its middle;</li>
 * <li>the app's peanut floats in, a little small and turned, and settles upright at its size;</li>
 * <li>the seam runs down it (a light tick), the shell springs open about its foot (a firmer click), and at that moment a ring of light ripples out
 * from it and the glow swells, then calms;</li>
 * <li>"Peanuts Native" tracks in under it, its letters drawing together as it fades up, and "CONSOLE MODE" follows in the accent, spaced wide;</li>
 * <li>a short hold, and the switch: the intro stays over the old page until the activity is made again, and Console Home comes in under it
 * (ConsoleEntrance), so no bare frame shows between the two.</li>
 * </ol>
 * Only with Motion on (ConsoleMode.set): reduced motion switches at once.
 */
final class ConsoleIntro extends FrameLayout {
    private static final long TOTAL_MS = 1500, OUTRO_MS = 220;
    private static final int STAGE_DP = 300, PEANUT_DP = 132;
    private final ValueAnimator progress = ValueAnimator.ofFloat(0f, 1f);
    private final Stage stage;
    private final TextView name, sub;
    private final LinearLayout stack;
    private boolean ticked, clicked, cracked, sounded;   // sounded: the crack's clip plays (the haptics then only buzz: no tones over it)

    static boolean show(Activity a, Runnable done) {
        FrameLayout root = a.findViewById(android.R.id.content);
        if (root == null || !root.isAttachedToWindow()) return false;
        if (root.findViewWithTag(ConsoleIntro.class) != null) return true;
        ConsoleIntro intro = new ConsoleIntro(a);
        root.addView(intro, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        intro.progress.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animator) {
                if (!intro.isAttachedToWindow() || a.isFinishing() || a.isDestroyed()) return;
                boolean[] once = {false};   // the hand-over's end and its fallback: the switch once only (twice would save Console's own theme as the player's)
                Runnable go = () -> {
                    if (once[0] || !intro.isAttachedToWindow() || a.isFinishing() || a.isDestroyed()) return;
                    once[0] = true;
                    done.run();   // the switch makes the activity again: the intro's ground stays over the old page until then, so no bare frame shows between the two
                    intro.postDelayed(() -> { if (intro.getParent() == root) root.removeView(intro); }, 1500);   // in case the activity stays
                };
                // the hand-over: the peanut and its words lift a hair and fade on the ground, and Console Home comes up on that same ground (ConsoleEntrance)
                intro.stack.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).translationY(-PUi.dp(a, 6)).setDuration(OUTRO_MS)
                        .setInterpolator(Motion.IN).withLayer().withEndAction(go).start();
                intro.postDelayed(go, OUTRO_MS + 400);   // the hand-over cut short: the switch all the same (done once: the activity is made again)
            }
        });
        intro.progress.start();
        return true;
    }

    private ConsoleIntro(Activity a) {
        super(a);
        setTag(ConsoleIntro.class);
        setClickable(true);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        boolean light = Themes.CONSOLELIGHT.equals(Themes.current(a));   // the Console theme it leads to: Console Light kept, else Console Dark
        int ground = light ? 0xFFEFF2FC : 0xFF202535, accent = light ? 0xFF364FA3 : 0xFFBAC8FF, ink = light ? 0xFF20283F : 0xFFFFFFFF;
        setBackgroundColor(ground);
        setAlpha(0f);

        stack = new LinearLayout(a);
        stack.setGravity(Gravity.CENTER_HORIZONTAL);
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setClipChildren(false);
        setClipChildren(false);
        addView(stack, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        stage = new Stage(a, accent, light);
        stack.addView(stage, new LinearLayout.LayoutParams(PUi.dp(a, STAGE_DP), PUi.dp(a, STAGE_DP)));

        name = PUi.text(a, "Peanuts Native", 30, R.color.bn_text, 800);
        name.setTextColor(ink);
        android.graphics.Typeface type = ConsoleFont.peek(a, 700);   // the console's own type, before Console mode turns it on everywhere
        if (type != null) name.setTypeface(type);
        name.setGravity(Gravity.CENTER);
        name.setAlpha(0f);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.topMargin = -PUi.dp(a, (STAGE_DP - PEANUT_DP) / 2 - 18);   // close under the peanut: the stage's room around it is for the glow and the ring
        stack.addView(name, nl);

        sub = PUi.text(a, "CONSOLE MODE", 12, R.color.bn_text, 700);
        sub.setTextColor(accent);
        if (type != null) sub.setTypeface(ConsoleFont.peek(a, 600));
        sub.setGravity(Gravity.CENTER);
        sub.setLetterSpacing(0.32f);
        sub.setAlpha(0f);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = PUi.dp(a, 8);
        stack.addView(sub, sl);

        int rise = PUi.dp(a, 14);
        boolean sound = CrackSound.prepare(a);
        float crackAt = 0.36f - CrackSound.FIRST_MS / (float) TOTAL_MS;   // the clip's first crack on the shell's
        progress.setDuration(TOTAL_MS);
        progress.setInterpolator(Motion.LINEAR);
        progress.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            setAlpha(outCubic(seg(t, 0f, 0.14f)));                       // 1. the ground over the page
            stage.at(t);                                                  // 2.–3. the peanut, the crack, the ring and the glow
            if (sound && !cracked && t >= crackAt) { cracked = true; sounded = CrackSound.play(); }
            if (!ticked && t >= 0.36f) { ticked = true; if (sounded) Haptics.buzz(this, Haptics.Word.TICK); else Haptics.play(this, Haptics.Word.TICK); }
            if (!clicked && t >= 0.52f) { clicked = true; if (sounded) Haptics.buzz(this, Haptics.Word.CLICK); else Haptics.play(this, Haptics.Word.CLICK); }
            float n = outCubic(seg(t, 0.54f, 0.80f));                     // 4. the name tracks in
            name.setAlpha(n);
            name.setTranslationY(rise * (1f - n));
            name.setLetterSpacing(0.30f - 0.28f * n);
            float s = outCubic(seg(t, 0.66f, 0.88f));
            sub.setAlpha(s);
            sub.setTranslationY(rise * 0.6f * (1f - s));
        });
    }

    /** The glow, the ring and the peanut, drawn on one clock */
    private static final class Stage extends View {
        private final PeanutArt peanut = new PeanutArt();
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int accent;
        private final boolean light;
        private final float glowMax;
        private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG), mote = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF oval = new android.graphics.RectF();
        private static final int MOTES = 12;
        private float t;

        Stage(Context c, int accent, boolean light) {
            super(c);
            this.accent = accent;
            this.light = light;
            glowMax = light ? 0.22f : 0.30f;   // the glow is lighter on a light ground, where the accent is dark
            ring.setStyle(Paint.Style.STROKE);
            setLayerType(LAYER_TYPE_SOFTWARE, null);   // the halves' clipPath, on every device (as CrackingPeanut's)
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void at(float v) { t = v; invalidate(); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float r = Math.min(w, h) / 2f;
            glow.setShader(new RadialGradient(w / 2f, h / 2f, r, new int[] {accent, accent & 0x00FFFFFF}, new float[] {0f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            float peanutPx = PUi.dp(getContext(), PEANUT_DP);

            // the glow: gathers as the ground comes, swells at the opening, calms to a soft rest
            float gather = outCubic(seg(t, 0.04f, 0.40f)), swell = bell(seg(t, 0.48f, 0.86f));
            glow.setAlpha(Math.round(255 * glowMax * (0.55f * gather + 0.45f * swell + 0.25f * gather * seg(t, 0.70f, 1f))));
            c.drawCircle(cx, cy, Math.min(w, h) / 2f, glow);

            // the ring: ripples out from the peanut as the shell springs open, thinning and fading as it goes
            float rp = seg(t, 0.50f, 0.90f);
            if (rp > 0f && rp < 1f) {
                float e = outCubic(rp);
                ring.setColor(accent);
                ring.setAlpha(Math.round(150 * (1f - e)));
                ring.setStrokeWidth(PUi.dp(getContext(), 2.5f) * (1f - e) + 1f);
                c.drawCircle(cx, cy, peanutPx * (0.42f + 0.62f * e), ring);
            }

            // the peanut: floats in small and turned, settles upright, cracks, springs open
            float enter = seg(t, 0.06f, 0.42f);

            // its shadow on the ground: wide and faint while it floats, gathering under it as it settles
            float land = outCubic(enter);
            shade.setColor(light ? 0xFF1E2B5A : 0xFF000000);
            shade.setAlpha(Math.round((light ? 26 : 70) * land));
            float sw = peanutPx * (0.62f - 0.18f * land), sh = peanutPx * 0.07f, sy = cy + peanutPx * 0.52f;
            oval.set(cx - sw / 2f, sy - sh / 2f, cx + sw / 2f, sy + sh / 2f);
            c.drawOval(oval, shade);

            // light from the open shell: a few motes thrown out round it as it springs, slowing and fading
            float mp = seg(t, 0.52f, 0.92f);
            if (mp > 0f && mp < 1f) {
                float e = outCubic(mp), d = PUi.dp(getContext(), 1);
                mote.setColor(accent);
                for (int i = 0; i < MOTES; i++) {
                    double ang = Math.PI * 2 * i / MOTES + (i % 2 == 0 ? 0.18 : -0.12);
                    float reach = peanutPx * (0.40f + (0.55f + 0.18f * (i % 3)) * e);
                    mote.setAlpha(Math.round(210 * (1f - mp) * (i % 3 == 1 ? 0.7f : 1f)));
                    c.drawCircle(cx + (float) Math.cos(ang) * reach, cy + (float) Math.sin(ang) * reach * 0.9f, d * (2.6f - 1.4f * e) * (i % 3 == 2 ? 0.75f : 1f), mote);
                }
            }
            float k = 0.74f + 0.26f * outBack(enter, 1.3f), rot = -8f * (1f - outCubic(enter));
            int alpha = Math.round(255 * outCubic(seg(t, 0.06f, 0.26f)));
            float crack = inOutCubic(seg(t, 0.36f, 0.54f));
            float open = outBack(seg(t, 0.52f, 0.76f), 1.6f);
            float s = peanutPx / 108f * k;
            int save = c.save();
            c.rotate(rot, cx, cy);
            c.translate(cx - 54f * s, cy - 56f * s);
            c.scale(s, s);
            peanut.draw(c, crack, Math.max(0f, Math.min(1f, open)), 22f * open, alpha);
            c.restoreToCount(save);
        }
    }

    /** t's place between a and b, 0 to 1 */
    private static float seg(float t, float a, float b) { return Math.max(0f, Math.min(1f, (t - a) / (b - a))); }

    private static float outCubic(float t) { float u = 1f - t; return 1f - u * u * u; }

    private static float inOutCubic(float t) { return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f; }

    /** Out with a little overshoot past 1 before it settles (s: how far) */
    private static float outBack(float t, float s) { float u = t - 1f; return 1f + (s + 1f) * u * u * u + s * u * u; }

    /** 0 up to 1 at the middle and back to 0, smoothly */
    private static float bell(float t) { return (float) Math.sin(Math.PI * t); }
}
