package dev.peanuts.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.Gravity;

import dev.nxnative.android.R;

/** A short Peanuts shell-crack reveal on the way into Console mode. */
final class ConsoleIntro extends FrameLayout {
    private final ValueAnimator progress = ValueAnimator.ofFloat(0f, 1f);
    private final PeanutArt peanut = new PeanutArt();
    private final View art;
    private final TextView name;
    private float time;
    private boolean cracked;

    static boolean show(Activity a, Runnable done) {
        FrameLayout root = a.findViewById(android.R.id.content);
        if (root == null || !root.isAttachedToWindow()) return false;
        if (root.findViewWithTag(ConsoleIntro.class) != null) return true;
        ConsoleIntro intro = new ConsoleIntro(a);
        root.addView(intro, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        intro.progress.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animator) {
                if (!intro.isAttachedToWindow() || a.isFinishing() || a.isDestroyed()) return;
                root.removeView(intro);
                done.run();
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
        boolean light = Themes.CONSOLELIGHT.equals(Themes.current(a));
        setBackgroundColor(light ? 0xFFEFF2FC : 0xFF202535);
        LinearLayout stack = new LinearLayout(a);
        stack.setGravity(Gravity.CENTER_HORIZONTAL);
        stack.setOrientation(LinearLayout.VERTICAL);
        addView(stack, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        art = new View(a) {
            @Override protected void onDraw(Canvas canvas) {
                int save = canvas.save();
                canvas.scale(getWidth() / 108f, getHeight() / 108f);
                float open = ease((time - .30f) / .35f);
                peanut.draw(canvas, ease(time / .30f), open, 19f * open, 255);
                canvas.restoreToCount(save);
            }
        };
        int size = PUi.dp(a, 124);
        stack.addView(art, new LinearLayout.LayoutParams(size, size));
        name = PUi.text(a, "Peanuts Native", 24, R.color.bn_text, 750);
        name.setTextColor(light ? 0xFF20283F : 0xFFFFFFFF);
        name.setAlpha(0f);
        name.setGravity(Gravity.CENTER);   // under the peanut: a vertical stack's child is as wide as the stack, so its text centres itself
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.topMargin = PUi.dp(a, 12);
        stack.addView(name, nl);

        progress.setDuration(540);
        progress.setInterpolator(Motion.LINEAR);
        progress.addUpdateListener(anim -> {
            time = (float) anim.getAnimatedValue();
            float enter = ease(time / .18f);
            setAlpha(enter);
            art.setScaleX(.88f + .12f * enter);
            art.setScaleY(.88f + .12f * enter);
            art.invalidate();
            name.setAlpha(ease((time - .36f) / .30f));
            if (!cracked && time >= .30f) {
                cracked = true;
                Haptics.play(this, Haptics.Word.TICK);
            }
        });
    }

    private static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return 1f - (1f - t) * (1f - t);
    }
}
