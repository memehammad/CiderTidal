package dev.materialtidal.extension.tidal.navbar;

import android.animation.ValueAnimator;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import java.lang.ref.WeakReference;

import dev.materialtidal.extension.tidal.theme.MaterialYouConfig;

/**
 * Cider's "collapse on scroll": scrolling a page down shrinks the dock to icons and folds the mini
 * player into a round cover next to it; scrolling up brings both back.
 *
 * <p>Fed with every touch of the main window, so it behaves the same on all pages. A gesture only
 * counts when it starts on something that can scroll vertically and not on the dock itself.
 */
public final class CiderDockCollapse {

    private static final float TRIGGER_DP = 28f;
    /** Critically damped springs, fitted to Cider: sideways in about 220 ms, down in about 150 ms. */
    private static final float FOLD_RATE = 20f;
    private static final float DROP_RATE = 26f;
    private static final float FOLD_READY = 0.93f;
    private static final float DROP_LIFTED = 0.07f;

    private static float fraction;
    private static float velocity;
    private static float drop;
    private static float dropVelocity;
    private static float target;
    private static boolean running;
    private static long lastFrameNanos;

    private static WeakReference<ExpressiveNavbarView> navRef = new WeakReference<>(null);
    private static WeakReference<ExpressiveMiniPlayerView> miniRef = new WeakReference<>(null);

    private static boolean tracking;
    private static boolean decidedHorizontal;
    private static float startX;
    private static float startY;
    private static float anchorY;
    private static float lastY;
    private static int lastDir;

    private static final int[] LOC = new int[2];
    private static final Choreographer.FrameCallback FRAME = CiderDockCollapse::onFrame;

    private CiderDockCollapse() {
    }

    static void registerNavbar(ExpressiveNavbarView view) {
        navRef = new WeakReference<>(view);
    }

    static void registerMiniPlayer(ExpressiveMiniPlayerView view) {
        miniRef = new WeakReference<>(view);
    }

    static boolean isEnabled() {
        return MaterialYouConfig.isCiderPlayerEnabled() && MaterialYouConfig.isCiderScrollCollapseEnabled();
    }

    /** How far the card is down in the dock row, 0..1. */
    static float getDrop() {
        return Math.max(0f, Math.min(1f, drop));
    }

    /** How far everything is folded sideways: 0 = full dock and mini player, 1 = icons and round cover. */
    static float get() {
        return Math.max(0f, Math.min(1f, fraction));
    }

    static boolean isCollapsed() {
        return target > 0.5f;
    }

    public static void setCollapsed(boolean collapsed) {
        float next = collapsed && isEnabled() ? 1f : 0f;
        if (next == target && !running && fraction == next && drop == next) {
            return;
        }
        target = next;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            fraction = target;
            drop = target;
            velocity = 0f;
            dropVelocity = 0f;
            notifyViews();
            return;
        }
        if (!running) {
            running = true;
            lastFrameNanos = 0L;
            Choreographer.getInstance().postFrameCallback(FRAME);
        }
    }

    private static void onFrame(long nanos) {
        // The display's own frame time: the time of the callback jitters and makes even steps uneven
        float dt = lastFrameNanos == 0L ? 1f / 120f : (nanos - lastFrameNanos) / 1e9f;
        lastFrameNanos = nanos;
        step(Math.min(0.05f, Math.max(0.001f, dt)));
        notifyViews();
        if (running) {
            Choreographer.getInstance().postFrameCallback(FRAME);
        }
    }

    /**
     * Cider's order, measured in its video: folding goes sideways at full height first, then the
     * cover drops into the dock; unfolding lifts the cover first, then opens it sideways.
     */
    private static void step(float dt) {
        boolean down = target > 0.5f;
        float foldGoal = down || drop > DROP_LIFTED ? 1f : 0f;
        float dropGoal = down && fraction > FOLD_READY ? 1f : 0f;
        // Turned round half way: nothing moves sideways while the cover is still in the dock row
        if (!down && drop > DROP_LIFTED && fraction < 1f) {
            foldGoal = fraction;
        }

        float y = fraction - foldGoal;
        float c = velocity + FOLD_RATE * y;
        float e = (float) Math.exp(-FOLD_RATE * dt);
        fraction = foldGoal + (y + c * dt) * e;
        velocity = (velocity - c * FOLD_RATE * dt) * e;

        y = drop - dropGoal;
        c = dropVelocity + DROP_RATE * y;
        e = (float) Math.exp(-DROP_RATE * dt);
        drop = dropGoal + (y + c * dt) * e;
        dropVelocity = (dropVelocity - c * DROP_RATE * dt) * e;

        if (Math.abs(fraction - target) < 0.0015f && Math.abs(drop - target) < 0.0015f
                && Math.abs(velocity) < 0.03f && Math.abs(dropVelocity) < 0.03f) {
            fraction = target;
            drop = target;
            velocity = 0f;
            dropVelocity = 0f;
            running = false;
        }
    }

    /** Test captures: 0..0.5 is the way sideways, 0.5..1 the way down. */
    static void freeze(float timeline) {
        fraction = Math.max(0f, Math.min(1f, timeline * 2f));
        drop = Math.max(0f, Math.min(1f, timeline * 2f - 1f));
        notifyViews();
    }

    private static void notifyViews() {
        ExpressiveNavbarView nav = navRef.get();
        if (nav != null) {
            nav.onCollapseChanged();
        }
        ExpressiveMiniPlayerView mini = miniRef.get();
        if (mini != null) {
            mini.invalidate();
        }
    }

    public static void onWindowTouch(View decor, MotionEvent event) {
        if (decor == null || event == null) {
            return;
        }
        if (!isEnabled()) {
            if (target != 0f) {
                setCollapsed(false);
            }
            return;
        }
        float density = decor.getResources().getDisplayMetrics().density;
        float x = event.getRawX();
        float y = event.getRawY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                ExpressiveNavbarView nav = navRef.get();
                tracking = nav != null && nav.isAttachedToWindow() && nav.isShown()
                        && nav.getRootView() == decor.getRootView()
                        && !isOverDock(x, y);
                decidedHorizontal = false;
                startX = x;
                startY = y;
                anchorY = y;
                lastY = y;
                lastDir = 0;
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                tracking = false;
                break;
            case MotionEvent.ACTION_MOVE: {
                if (!tracking || decidedHorizontal) {
                    break;
                }
                float dx = Math.abs(x - startX);
                float dy = Math.abs(y - startY);
                int slop = ViewConfiguration.get(decor.getContext()).getScaledTouchSlop();
                if (lastDir == 0 && dx > slop && dx > dy) {
                    decidedHorizontal = true;
                    break;
                }
                int dir = y < lastY ? -1 : (y > lastY ? 1 : lastDir);
                if (dir != lastDir) {
                    anchorY = lastY;
                    lastDir = dir;
                }
                lastY = y;
                float moved = y - anchorY;
                float trigger = TRIGGER_DP * density;
                if (moved < -trigger && !isCollapsed()) {
                    if (canScrollAt(decor, startX, startY)) {
                        setCollapsed(true);
                    } else {
                        tracking = false;
                    }
                } else if (moved > trigger && isCollapsed()) {
                    setCollapsed(false);
                }
                break;
            }
            default:
                tracking = false;
                break;
        }
    }

    private static boolean isOverDock(float rawX, float rawY) {
        return contains(navRef.get(), rawX, rawY)
                || (get() < 0.5f && contains(miniRef.get(), rawX, rawY));
    }

    private static boolean contains(View v, float rawX, float rawY) {
        if (v == null || !v.isShown() || v.getHeight() <= 0) {
            return false;
        }
        v.getLocationOnScreen(LOC);
        return rawX >= LOC[0] && rawX <= LOC[0] + v.getWidth()
                && rawY >= LOC[1] && rawY <= LOC[1] + v.getHeight();
    }

    /** True when any view under the point can scroll vertically (Compose lists report this too). */
    private static boolean canScrollAt(View v, float rawX, float rawY) {
        if (v.getVisibility() != View.VISIBLE || !contains(v, rawX, rawY)) {
            return false;
        }
        if (v.canScrollVertically(1) || v.canScrollVertically(-1)) {
            return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                if (canScrollAt(g.getChildAt(i), rawX, rawY)) {
                    return true;
                }
            }
        }
        return false;
    }
}
