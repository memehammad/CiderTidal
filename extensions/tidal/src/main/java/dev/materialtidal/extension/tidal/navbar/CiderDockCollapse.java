package dev.materialtidal.extension.tidal.navbar;

import android.animation.ValueAnimator;
import android.os.SystemClock;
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
    private static final float STIFFNESS = 420f;
    private static final float DAMPING_RATIO = 0.82f;

    private static float fraction;
    private static float velocity;
    private static float target;
    private static boolean running;
    private static long lastFrameMs;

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

    /** 0 = full dock and mini player, 1 = icons only plus the cover bubble. */
    static float get() {
        return Math.max(0f, Math.min(1f, fraction));
    }

    static boolean isCollapsed() {
        return target > 0.5f;
    }

    public static void setCollapsed(boolean collapsed) {
        float next = collapsed && isEnabled() ? 1f : 0f;
        if (next == target && !running && fraction == next) {
            return;
        }
        target = next;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            fraction = target;
            velocity = 0f;
            notifyViews();
            return;
        }
        if (!running) {
            running = true;
            lastFrameMs = SystemClock.uptimeMillis();
            Choreographer.getInstance().postFrameCallback(FRAME);
        }
    }

    private static void onFrame(long nanos) {
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.032f, Math.max(0.004f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;
        // Two half steps keep the spring stable on slow frames
        for (int i = 0; i < 2; i++) {
            float h = dt * 0.5f;
            float damping = 2f * DAMPING_RATIO * (float) Math.sqrt(STIFFNESS);
            velocity += (-STIFFNESS * (fraction - target) - damping * velocity) * h;
            fraction += velocity * h;
        }
        if (Math.abs(fraction - target) < 0.002f && Math.abs(velocity) < 0.02f) {
            fraction = target;
            velocity = 0f;
            running = false;
        }
        notifyViews();
        if (running) {
            Choreographer.getInstance().postFrameCallback(FRAME);
        }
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
