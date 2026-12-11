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
    static final class PulseBorder extends Drawable {
        private final int accent, highlight;
        private final float strokePx;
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

        private static int blend(int a, int b, float t) {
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

                btn.setOnClickListener(v -> {
                    Haptics.play(v, Haptics.Word.CLICK);
                    if (action != null) action.run();
                });

                btn.setOnFocusChangeListener((v, hasFocus) -> {
                    bg.setStroke(hasFocus ? Math.max(3, PUi.dp(c, 3.5f)) : Math.max(1, PUi.dp(c, 1)),
                            hasFocus ? accent : stroke);
                    Motion.focus(v, hasFocus, false);
                    updateCaption();
                });

                addView(btn, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
                circles[idx] = btn;
            }
            caption = PUi.text(c, "", 14, R.color.bn_accent, 600);
            caption.setSingleLine(true);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setGravity(Gravity.CENTER);
            caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(caption, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        }

        private void updateCaption() {
            for (int i = 0; i < circles.length; i++) {
                if (circles[i].isFocused()) {
                    caption.setText(labels[i]);
                    return;
                }
            }
            caption.setText("");
        }

        @Override protected void onMeasure(int w, int h) {
            Context c = getContext();
            int width = MeasureSpec.getSize(w);
            int edge = PUi.dp(c, 4);
            int available = Math.max(1, width - 2 * edge);
            size = PUi.dp(c, 52);
            gap = PUi.dp(c, 8);
            columns = Math.max(1, Math.min(circles.length, (available + gap) / (size + gap)));
            // If a single row cannot fit, split it evenly so the last button has company.
            if (columns < circles.length && columns > 3) columns = 3;
            int icon = PUi.dp(c, 24);
            int exact = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
            for (FrameLayout button : circles) {
                LayoutParams lp = button.getChildAt(0).getLayoutParams();
                lp.width = lp.height = icon;
                button.measure(exact, exact);
            }
            caption.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int rows = (circles.length + columns - 1) / columns;
            setMeasuredDimension(width, rows * (size + gap) - gap + PUi.dp(c, 6) + caption.getMeasuredHeight());
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int width = r - l;
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            for (int i = 0; i < circles.length; i++) {
                int row = i / columns;
                int count = Math.min(columns, circles.length - row * columns);
                int x = (width - count * size - (count - 1) * gap) / 2 + (i % columns) * (size + gap);
                if (rtl) x = width - x - size;
                int y = row * (size + gap);
                circles[i].layout(x, y, x + size, y + size);
            }
            int cw = caption.getMeasuredWidth(), ch = caption.getMeasuredHeight();
            int x = (width - cw) / 2, y = b - t - ch;
            caption.layout(x, y, x + cw, y + ch);
        }

        View firstButton() { return circles[0]; }

        void wireUp(int shelfId, OnKeyListener shoulders) {
            for (FrameLayout btn : circles) {
                btn.setNextFocusUpId(shelfId);
                if (shoulders != null) btn.setOnKeyListener(shoulders);
            }
        }
    }

    /** Bottom-left handheld badge for the Console footer bar. */
    static View footerLeft(Context c) {
        LinearLayout h = PUi.row(c);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(PUi.dp(c, 6), PUi.dp(c, 6), PUi.dp(c, 6), PUi.dp(c, 6));
        h.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ImageView icon = new ImageView(c);
        Drawable d = Icons.get(c, "console", Icons.Ink.NORMAL);
        if (d != null) icon.setImageDrawable(d);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        h.addView(icon, new LinearLayout.LayoutParams(PUi.dp(c, 22), PUi.dp(c, 22)));
        return h;
    }
}
