package dev.materialtidal.extension.tidal.playlist;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * The top bar of a Cider page: clear over the cover, solid once the page's own title reaches it, and
 * only when that title has gone under does the bar show it. A short fade below keeps rows from being
 * cut off by an edge.
 */
public final class CiderPageTop {

    private static final float FADE_DP = 26f;

    private final Strip strip = new Strip();
    private ViewGroup stripHost;
    private final int[] a = new int[2];
    private final int[] b = new int[2];

    /** {@code pageTitle} may be off the page already; {@code scrolled} tells that from "not there yet". */
    public void update(ViewGroup page, ViewGroup toolbar, View barTitle, ColorDrawable bar,
            View pageTitle, boolean scrolled, int color, int textColor, float density) {
        if (page == null || toolbar == null || toolbar.getHeight() <= 0) {
            return;
        }
        toolbar.getLocationInWindow(a);
        float line = a[1] + toolbar.getHeight();
        float solid;
        float title;
        if (pageTitle == null || !pageTitle.isAttachedToWindow() || pageTitle.getHeight() <= 0) {
            solid = scrolled ? 1f : 0f;
            title = solid;
        } else {
            pageTitle.getLocationInWindow(b);
            solid = ramp(line + 34f * density - b[1], 0f, 34f * density);
            title = ramp(line - (b[1] + pageTitle.getHeight()), 0f, 18f * density);
        }
        if (bar != null) {
            bar.setColor(color);
            bar.setAlpha(Math.round(255f * solid));
            if (toolbar.getBackground() != bar) {
                toolbar.setBackground(bar);
            }
        }
        page.getLocationInWindow(b);
        if (stripHost != page) {
            if (stripHost != null) {
                stripHost.getOverlay().remove(strip);
            }
            stripHost = page;
            page.getOverlay().add(strip);
        }
        int top = Math.round(line - b[1]);
        strip.set(color, solid);
        strip.setBounds(0, top, page.getWidth(), top + Math.round(FADE_DP * density));

        if (barTitle != null) {
            show(barTitle, title, textColor, density);
        } else {
            for (int i = 0; i < toolbar.getChildCount(); i++) {
                if (toolbar.getChildAt(i) instanceof TextView) {
                    show(toolbar.getChildAt(i), title, textColor, density);
                }
            }
        }
    }

    private static void show(View v, float amount, int textColor, float density) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setTextColor(textColor);
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f);
            tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        }
        v.setAlpha(amount);
        v.setTranslationY((1f - amount) * 8f * density);
        v.setVisibility(amount <= 0.01f ? View.INVISIBLE : View.VISIBLE);
    }

    private static float ramp(float v, float from, float to) {
        float t = Math.max(0f, Math.min(1f, (v - from) / (to - from)));
        return t * t * (3f - 2f * t);
    }

    private static final class Strip extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        private float amount = -1f;
        private int shaderColor;
        private int shaderTop = Integer.MIN_VALUE;

        void set(int color, float amount) {
            if (this.color != color || this.amount != amount) {
                this.color = color;
                this.amount = amount;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            if (amount <= 0.004f || getBounds().isEmpty()) {
                return;
            }
            if (shaderColor != color || shaderTop != getBounds().top) {
                shaderColor = color;
                shaderTop = getBounds().top;
                int rgb = color & 0xFFFFFF;
                paint.setShader(new LinearGradient(0f, getBounds().top, 0f, getBounds().bottom,
                        new int[]{0xFF000000 | rgb, 0xD8000000 | rgb, 0x80000000 | rgb, 0x28000000 | rgb, rgb},
                        new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}, Shader.TileMode.CLAMP));
            }
            paint.setAlpha(Math.round(255f * amount));
            canvas.drawRect(getBounds(), paint);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
