package dev.materialtidal.extension.tidal.playlist;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.WeakHashMap;

/** Cider's joined [shuffle | Play | +] row, applied to TIDAL's own buttons on album and playlist pages. */
public final class CiderButtons {
    public static final int SIDE_BG = 0x2BFFFFFF;

    private CiderButtons() {
    }

    /** Corner radii for a button at the start, in the middle or at the end of the joined row. */
    public static float[] radii(float density, boolean first, boolean last) {
        float outer = 26f * density;
        float inner = 8f * density;
        float l = first ? outer : inner;
        float r = last ? outer : inner;
        return new float[]{l, l, r, r, r, r, l, l};
    }

    public static void style(float density, int idIcon, int idText, View btn, float[] radii, int bg, int fg, boolean iconOnly) {
        if (btn == null) return;
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setCornerRadii(radii);
        gd.setColor(bg);
        btn.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF), gd, null));
        btn.setMinimumWidth(0);
        btn.setMinimumHeight(0);
        btn.setPadding(Math.round(8f * density), 0, Math.round(8f * density), 0);
        tint(btn, fg, iconOnly, idText);
        if (iconOnly) {
            centre(btn);
            keepIconCentred(btn, idIcon);
        }
    }

    private static final java.util.Set<View> centredButtons =
            java.util.Collections.newSetFromMap(new WeakHashMap<>());

    /** TIDAL pins this icon to the top because a label normally sits below it. */
    private static void keepIconCentred(View btn, int idIcon) {
        View icon = ExpressiveMediaStyleKit.findView(btn, idIcon);
        if (icon == null || icon == btn || !centredButtons.add(btn)) return;
        btn.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            float x = 0f, y = 0f;
            View c = icon;
            while (c != btn && c.getParent() instanceof View) {
                x += c.getLeft();
                y += c.getTop();
                c = (View) c.getParent();
            }
            icon.setTranslationX((btn.getWidth() - icon.getWidth()) * 0.5f - x);
            icon.setTranslationY((btn.getHeight() - icon.getHeight()) * 0.5f - y);
        });
        btn.requestLayout();
    }

    private static void centre(View v) {
        if (v instanceof LinearLayout) {
            ((LinearLayout) v).setGravity(Gravity.CENTER);
        } else if (v instanceof android.widget.FrameLayout) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View c = ((ViewGroup) v).getChildAt(i);
                if (c.getLayoutParams() instanceof android.widget.FrameLayout.LayoutParams) {
                    ((android.widget.FrameLayout.LayoutParams) c.getLayoutParams()).gravity = Gravity.CENTER;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() == View.GONE) continue;
                ViewGroup.LayoutParams lp = c.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).setMargins(0, 0, 0, 0);
                }
                if (lp instanceof LinearLayout.LayoutParams) {
                    ((LinearLayout.LayoutParams) lp).gravity = Gravity.CENTER;
                }
                c.setLayoutParams(lp);
            }
        }
        if (v instanceof TextView) {
            ((TextView) v).setGravity(Gravity.CENTER);
        }
    }

    private static void tint(View v, int fg, boolean iconOnly, int idText) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setTextColor(fg);
            tv.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(fg));
            if (iconOnly && tv.getId() == idText) tv.setVisibility(View.GONE);
        } else if (v instanceof ImageView) {
            ((ImageView) v).setImageTintList(android.content.res.ColorStateList.valueOf(fg));
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (g instanceof android.view.ViewGroup && g.getBackground() != null && g.getId() != View.NO_ID && g.getChildCount() > 0
                    && g != v) {
                g.setBackground(null);
            }
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof ViewGroup || c instanceof TextView || c instanceof ImageView) {
                    if (c.getBackground() != null && !(c instanceof TextView && ((TextView) c).getText().length() > 0)) {
                        c.setBackground(null);
                    }
                    tint(c, fg, iconOnly, idText);
                }
            }
        }
    }
}
