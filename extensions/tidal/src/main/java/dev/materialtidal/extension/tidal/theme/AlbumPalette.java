package dev.materialtidal.extension.tidal.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Builds the Material You palette from the current cover instead of the wallpaper.
 *
 * <p>Every tone keeps the lightness the system gives it, so contrast stays as designed; only hue and
 * strength come from the cover. A new cover fades in over {@link #FADE_MS}.
 */
public final class AlbumPalette {

    /** Stands for a cover without a colour of its own. */
    public static final int GREY = 0xFF808080;

    private static final String PREFS = "cidertidal_album_colour";
    private static final long SETTLE_MS = 250L;
    private static final long FADE_MS = 420L;
    private static final long STEP_MS = 42L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile int seed;
    private static volatile boolean seedLoaded;
    private static volatile int[] from;
    private static volatile float progress = 1f;
    private static int wanted;
    private static long fadeStart;

    private AlbumPalette() {
    }

    /** Changes whenever the palette has to be built again; 0 while the wallpaper is in charge. */
    static int key(Context ctx) {
        if (!MaterialYouConfig.isAlbumColours()) return 0;
        load(ctx);
        return seed == 0 ? 0 : seed * 31 + Math.round(progress * 1000f);
    }

    static boolean isFading() {
        return progress < 1f;
    }

    /** Recolours the system's tones in place. */
    static void apply(int[] tones) {
        int s = seed;
        if (s == 0 || !MaterialYouConfig.isAlbumColours()) return;
        for (int i = 0; i < tones.length; i++) tones[i] = tone(tones[i], group(i), s);
        int[] f = from;
        float t = progress;
        if (f != null && f.length == tones.length && t < 1f) {
            for (int i = 0; i < tones.length; i++) {
                tones[i] = MaterialYouColorEngine.blendRgb(f[i], tones[i], t);
            }
        }
    }

    /** The mini player shows a new cover. Skipping through songs only counts the last one. */
    public static void onCover(int colour) {
        if (colour == 0 || !MaterialYouConfig.isAlbumColours()) return;
        wanted = colour | 0xFF000000;
        MAIN.removeCallbacks(START);
        MAIN.postDelayed(START, SETTLE_MS);
    }

    private static final Runnable START = new Runnable() {
        @Override
        public void run() {
            if (wanted == seed || !MaterialYouConfig.isAlbumColours()) return;
            from = MaterialYouColorEngine.currentTones();
            seed = wanted;
            seedLoaded = true;
            progress = 0f;
            // Behind the open player nobody sees the fade: go straight to the end
            boolean hidden = dev.materialtidal.extension.tidal.player.ExpressivePlayerBridge.isPlayerShowing();
            fadeStart = SystemClock.uptimeMillis() - (hidden ? FADE_MS : 0L);
            save();
            MAIN.removeCallbacks(STEP);
            STEP.run();
        }
    };

    private static final Runnable STEP = new Runnable() {
        @Override
        public void run() {
            float t = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart + STEP_MS) / (float) FADE_MS);
            progress = t >= 1f ? 1f : t * t * (3f - 2f * t);
            if (t >= 1f) from = null;
            MaterialYouColorEngine.onAlbumPaletteStep(t >= 1f);
            if (t < 1f) MAIN.postDelayed(this, STEP_MS);
        }
    };

    private static void load(Context ctx) {
        if (seedLoaded || ctx == null) return;
        try {
            seed = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("seed", 0);
            seedLoaded = true;
        } catch (Throwable ignored) {
        }
    }

    private static void save() {
        try {
            Context ctx = MaterialYouColorEngine.anyContext();
            if (ctx == null) return;
            SharedPreferences.Editor e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
            e.putInt("seed", seed).apply();
        } catch (Throwable ignored) {
        }
    }

    // ---- Colour ----

    private static final int A1 = 0, A2 = 1, A3 = 2, N1 = 3, N2 = 4;
    private static final double[] STRENGTH = {0.095, 0.040, 0.065, 0.009, 0.016};

    /** Same order as the IDX constants of the engine. */
    static int group(int i) {
        if (i <= 9) return A1;
        if (i <= 18) return A2;
        if (i <= 23) return A3;
        if (i <= 29) return N1;
        if (i <= 37) return N2;
        if (i <= 40) return A3;
        return i <= 44 ? N1 : N2;
    }

    static int tone(int system, int group, int seedColour) {
        double[] s = toLch(seedColour);
        double[] c = toLch(system);
        double light = c[0];
        double factor = s[1] < 0.02 ? 0.08 : Math.min(1.1, Math.max(0.65, s[1] / 0.12));
        double ends = Math.min(1.0, Math.min((1.0 - light) * 5.0, light * 2.2));
        double chroma = Math.max(c[1], STRENGTH[group] * ends) * factor;
        double hue = s[2] + (group == A3 ? Math.PI / 3 : 0);
        return fromLch(light, chroma, hue);
    }

    private static double linear(int v) {
        double c = v / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double[] toLch(int argb) {
        double r = linear((argb >> 16) & 0xFF), g = linear((argb >> 8) & 0xFF), b = linear(argb & 0xFF);
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        double a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s;
        double bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s;
        return new double[]{0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
                Math.hypot(a, bb), Math.atan2(bb, a)};
    }

    /** Lowers the strength until the colour exists in sRGB; lightness stays. */
    private static int fromLch(double light, double chroma, double hue) {
        double[] rgb = toRgb(light, chroma, hue);
        if (!fits(rgb)) {
            double lo = 0, hi = chroma;
            for (int i = 0; i < 12; i++) {
                double mid = (lo + hi) / 2;
                if (fits(toRgb(light, mid, hue))) lo = mid; else hi = mid;
            }
            rgb = toRgb(light, lo, hue);
        }
        return 0xFF000000 | (gamma(rgb[0]) << 16) | (gamma(rgb[1]) << 8) | gamma(rgb[2]);
    }

    private static boolean fits(double[] c) {
        for (double v : c) if (v < -0.0005 || v > 1.0005) return false;
        return true;
    }

    private static double[] toRgb(double light, double chroma, double hue) {
        double a = chroma * Math.cos(hue), b = chroma * Math.sin(hue);
        double l = light + 0.3963377774 * a + 0.2158037573 * b;
        double m = light - 0.1055613458 * a - 0.0638541728 * b;
        double s = light - 0.0894841775 * a - 1.2914855480 * b;
        l = l * l * l;
        m = m * m * m;
        s = s * s * s;
        return new double[]{4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
                -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
                -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s};
    }

    private static int gamma(double c) {
        c = Math.max(0, Math.min(1, c));
        return (int) Math.round(255 * (c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - 0.055));
    }
}
