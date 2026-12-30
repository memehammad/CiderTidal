package dev.materialtidal.extension.tidal.player;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Movements that carry on at the speed the finger had when it let go, and settle like a spring. */
public final class CiderSpring {

    public interface Step {
        void set(float value);
    }

    private static final float RATE = 20f;

    private CiderSpring() {
    }

    /** From 0.7 (swings past the end) to 1 (stops on it). Speed in units per second. Not started yet. */
    static ValueAnimator create(float from, float to, float speed, float damping, Step step) {
        final float x0 = from - to;
        final float decay = damping * RATE;
        final float swing = RATE * (float) Math.sqrt(Math.max(0f, 1f - damping * damping));
        final float reach = Math.abs(x0) + Math.abs(speed) / RATE;
        final float seconds = Math.max(0.12f, Math.min(0.75f, (float) Math.log(Math.max(2f, reach / 0.5f)) / decay));
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(Math.round(seconds * 1000f));
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(v -> {
            float f = v.getAnimatedFraction();
            if (f >= 1f) {
                step.set(to);
                return;
            }
            float t = f * seconds;
            float fall = (float) Math.exp(-decay * t);
            float b = speed + decay * x0;
            float x = swing < 0.5f ? (x0 + b * t) * fall
                    : (x0 * (float) Math.cos(swing * t) + b / swing * (float) Math.sin(swing * t)) * fall;
            step.set(to + x);
        });
        return a;
    }

    /** Displays with a variable rate draw small views at 60 Hz unless they ask for more (Android 15). */
    public static void wantHighFrameRate(View v) {
        if (android.os.Build.VERSION.SDK_INT < 35) {
            return;
        }
        try {
            View.class.getMethod("setRequestedFrameRate", float.class)
                    .invoke(v, View.class.getField("REQUESTED_FRAME_RATE_CATEGORY_HIGH").getFloat(null));
        } catch (Throwable ignored) {
        }
    }
}
