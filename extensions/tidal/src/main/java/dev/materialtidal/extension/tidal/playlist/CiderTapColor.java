package dev.materialtidal.extension.tidal.playlist;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

import dev.materialtidal.extension.tidal.theme.MaterialYouConfig;

/**
 * An album page opens in its cover's colour right away: the colour is taken from the cover under the
 * finger, or remembered from the last visit, instead of waiting for the page to load its picture.
 */
public final class CiderTapColor {

    private static final long FRESH_MS = 4000L;
    private static final int PATCH = 24;
    /** Reaches over most of a card on Home; the middle half is what counts on a small cover. */
    private static final float REACH_DP = 76f;

    private static int tapAccent;
    private static long tapAt;
    private static int serial;
    /** What the page that is opening started in, for its header, which comes later. */
    private static int pageAccent;
    private static long pageAt;

    private static final Map<String, Integer> BY_PAGE = new LinkedHashMap<String, Integer>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > 200;
        }
    };

    private CiderTapColor() {
    }

    /** A finger came down in the main window. */
    public static void onDown(Window window, float x, float y) {
        if (window == null || !MaterialYouConfig.isCiderLook()) {
            return;
        }
        final int mine = ++serial;
        tapAccent = 0;
        pageAccent = 0;
        View decor = window.peekDecorView();
        if (decor == null) {
            return;
        }
        try {
            float density = decor.getResources().getDisplayMetrics().density;
            ImageView image = imageAt(decor, x, y, 44f * density);
            if (image != null) {
                Bitmap sample = ExpressiveMediaStyleKit.createPaletteSampleBitmap(image.getDrawable());
                if (sample != null) {
                    keep(sample);
                }
                return;
            }
            // Compose draws its covers without views: read what is on the screen around the finger
            int half = Math.round(REACH_DP * density);
            Rect area = new Rect(Math.round(x) - half, Math.round(y) - half,
                    Math.round(x) + half, Math.round(y) + half);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                    || !area.intersect(0, 0, decor.getWidth(), decor.getHeight())) {
                return;
            }
            final float cx = (x - area.left) / area.width();
            final float cy = (y - area.top) / area.height();
            final Bitmap wide = Bitmap.createBitmap(PATCH * 2, PATCH * 2, Bitmap.Config.ARGB_8888);
            PixelCopy.request(window, area, wide, result -> {
                if (result != PixelCopy.SUCCESS || mine != serial) {
                    return;
                }
                int left = Math.max(0, Math.min(PATCH, Math.round(cx * PATCH * 2) - PATCH / 2));
                int top = Math.max(0, Math.min(PATCH, Math.round(cy * PATCH * 2) - PATCH / 2));
                Bitmap near = Bitmap.createBitmap(wide, left, top, PATCH, PATCH);
                if (!looksLikeCover(near)) {
                    return;
                }
                Bitmap all = Bitmap.createScaledBitmap(wide, PATCH, PATCH, true);
                Bitmap best = looksLikeCover(all) ? all : near;
                // Several colours of the same weight: better none, and the page fades in, than a wrong one
                if (ExpressiveMediaStyleKit.hasLeadingHue(pixels(best))) {
                    keep(best);
                }
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable ignored) {
        }
    }

    private static void keep(Bitmap sample) {
        tapAccent = ExpressiveMediaStyleKit.derivePaletteFromSample(sample).primaryAccent;
        tapAt = SystemClock.uptimeMillis();
    }

    private static int[] pixels(Bitmap b) {
        int[] px = new int[PATCH * PATCH];
        b.getPixels(px, 0, PATCH, 0, 0, PATCH, PATCH);
        return px;
    }

    /** Text on a plain background has one colour nearly everywhere; a picture does not. */
    private static boolean looksLikeCover(Bitmap b) {
        int[] px = pixels(b);
        int[] bins = new int[512];
        int most = 0;
        int colourful = 0;
        for (int c : px) {
            int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, bl = c & 0xFF;
            int bin = (r >> 5) << 6 | (g >> 5) << 3 | (bl >> 5);
            most = Math.max(most, ++bins[bin]);
            if (Math.max(r, Math.max(g, bl)) - Math.min(r, Math.min(g, bl)) > 40) {
                colourful++;
            }
        }
        return most < px.length * 0.55f && colourful > px.length * 0.2f;
    }

    private static ImageView imageAt(View v, float x, float y, float minSize) {
        if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.1f) {
            return null;
        }
        int[] at = new int[2];
        v.getLocationInWindow(at);
        if (x < at[0] || y < at[1] || x > at[0] + v.getWidth() || y > at[1] + v.getHeight()) {
            return null;
        }
        if (v instanceof ImageView) {
            Drawable d = ((ImageView) v).getDrawable();
            return d != null && v.getWidth() >= minSize && v.getHeight() >= minSize
                    && ExpressiveMediaStyleKit.unwrapBitmap(d) != null ? (ImageView) v : null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                ImageView hit = imageAt(g.getChildAt(i), x, y, minSize);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    /** The colour a page that opens now should start in, or 0. */
    public static int startAccent(String page) {
        if (!MaterialYouConfig.isCiderLook()) {
            return 0;
        }
        long now = SystemClock.uptimeMillis();
        if (page == null && pageAccent != 0 && now - pageAt < FRESH_MS) {
            return pageAccent;
        }
        Integer known = page != null ? BY_PAGE.get(page) : null;
        int start = known != null ? known : tapAccent != 0 && now - tapAt < FRESH_MS ? tapAccent : 0;
        if (page != null) {
            pageAccent = start;
            pageAt = now;
        }
        return start;
    }

    public static void remember(String page, int accent) {
        if (page != null && accent != 0) {
            BY_PAGE.put(page, accent);
        }
    }

    /** Names a page by what it was opened with. */
    public static String pageKey(Object fragment) {
        try {
            Object args = fragment.getClass().getMethod("getArguments").invoke(fragment);
            if (!(args instanceof Bundle) || ((Bundle) args).isEmpty()) {
                return null;
            }
            Bundle b = (Bundle) args;
            StringBuilder key = new StringBuilder(fragment.getClass().getSimpleName());
            int start = key.length();
            for (String k : new TreeSet<>(b.keySet())) {
                Object v = b.get(k);
                if (v instanceof String || v instanceof Number) {
                    key.append('|').append(k).append('=').append(v);
                }
            }
            return key.length() > start ? key.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
