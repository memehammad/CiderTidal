package dev.materialtidal.extension.tidal.home;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RecordingCanvas;
import android.graphics.Typeface;

import dev.materialtidal.extension.tidal.theme.ExpressiveBlurKit;
import dev.materialtidal.extension.tidal.theme.ExpressiveBlurKit.MultiTierProgressiveBlurRenderer;
import dev.materialtidal.extension.tidal.theme.MaterialYouColorEngine;
import dev.materialtidal.extension.tidal.theme.MaterialYouConfig;

/**
 * Pure Android-SDK bridge adapter for a Jetpack Compose {@code Function1<ContentDrawScope, Unit>}
 * attached via {@code DrawModifierKt.drawWithContent} to Home's {@code LazyColumn}.
 *
 * <p>At patch time, {@code ExpressiveHomePatch} wires Tidal's exact obfuscated {@code Function1}
 * interface and populates {@link #invoke(Object)} to capture the top strip of the scrolling Home
 * feed (extending underneath the status bar and tracking the collapsing {@code TopAppBar}) into
 * {@link MultiTierProgressiveBlurRenderer} and composite the progressive blur above the feed and
 * behind the transparent {@code TopAppBar}.
 */
@SuppressWarnings("unused")
public final class ExpressiveHomeTopBlurDrawAdapter {

    private static final float[] TIER_RADII_DP = new float[]{4f, 12f, 24f, 42f};
    private static final float[] TIER_STARTS = new float[]{0.00f, 0.24f, 0.50f, 0.74f};

    public final Object lazyListState;

    private final MultiTierProgressiveBlurRenderer renderer =
            new MultiTierProgressiveBlurRenderer("homeTopBlur");
    private int lastBlurHeightPx;
    private float lastBlurFraction;
    private float lastPillFraction;
    private float lastStatusBarPx;
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();

    public ExpressiveHomeTopBlurDrawAdapter(Object lazyListState) {
        this.lazyListState = lazyListState;
    }

    public Object invoke(Object contentDrawScope) {
        return null;
    }

    public RecordingCanvas beginTopBlurCapture(Canvas origCanvas, long sizePacked, float density) {
        // Always read live Compose snapshot states first so the draw scope subscribes to scroll
        // and TopAppBar collapse/expand invalidations even while unscrolled at y = 0.
        int firstIdx = ExpressiveHomeBridge.readLazyListFirstVisibleIndex(lazyListState);
        int firstOffset = ExpressiveHomeBridge.readLazyListFirstVisibleOffset(lazyListState);
        float heightOffset = ExpressiveHomeBridge.readActiveHomeTopBarHeightOffset();
        float heightOffsetLimit = ExpressiveHomeBridge.readActiveHomeTopBarHeightOffsetLimit();

        lastBlurFraction = 0f;
        lastBlurHeightPx = 0;
        lastPillFraction = 0f;

        if (!ExpressiveHomeBridge.isTopBlurActiveForState(lazyListState)
                || ExpressiveBlurKit.CAPTURING_BACKDROP
                || origCanvas == null
                || !origCanvas.isHardwareAccelerated()) {
            return null;
        }

        int w = Math.round(Float.intBitsToFloat((int) (sizePacked >>> 32)));
        int totalH = Math.round(Float.intBitsToFloat((int) (sizePacked & 0xFFFFFFFFL)));
        if (w <= 0 || totalH <= 0) {
            return null;
        }

        float safeDensity = density > 0f ? density : 3f;
        boolean lazyState = lazyListState != null
                && lazyListState.getClass().getName().startsWith("androidx.compose.foundation.lazy");
        float scrollPx = lazyState
                ? (firstIdx > 0 ? 10000f : Math.max(0f, (float) firstOffset))
                : ExpressiveHomeBridge.readComposeScrollStateValue(lazyListState);
        float blurFrac = smoothstep(0f, Math.max(1f, 24f * safeDensity), scrollPx);
        lastBlurFraction = blurFrac;
        if (blurFrac <= 0.01f) {
            return null;
        }

        int statusBarPx = MaterialYouColorEngine.getCurrentStatusBarInsetPx(safeDensity);
        float topBarFullPx;
        float visibleTopBarPx;
        float expandedFrac;
        if (lazyState) {
            topBarFullPx = heightOffsetLimit < -1f ? -heightOffsetLimit : (64f * safeDensity);
            visibleTopBarPx = Math.max(0f, topBarFullPx + heightOffset);
            expandedFrac = clamp01(visibleTopBarPx / Math.max(1f, topBarFullPx));
        } else {
            visibleTopBarPx = 64f * safeDensity;
            expandedFrac = 1f;
        }
        if (lazyState && heightOffsetLimit < -1f && MaterialYouConfig.isCiderLook()) {
            // Appears while the large title leaves
            lastPillFraction = 1f - smoothstep(0.05f, 0.5f, expandedFrac);
            lastStatusBarPx = statusBarPx;
        }
        // Reaches below the title pill, so covers fade out behind it instead of running under it
        visibleTopBarPx = Math.max(visibleTopBarPx, 48f * safeDensity * lastPillFraction);
        float featherPx = (32f - 8f * expandedFrac) * safeDensity;
        int blurH = Math.min(totalH, Math.max(1, Math.round(statusBarPx + visibleTopBarPx + featherPx)));
        lastBlurHeightPx = blurH;

        int surfaceBase = MaterialYouColorEngine.getSurfaceBase();
        boolean lightMode = MaterialYouColorEngine.isLightMode();
        renderer.configure(
                MultiTierProgressiveBlurRenderer.DIR_TOP_DOWN,
                0.02f,
                TIER_RADII_DP,
                TIER_STARTS,
                surfaceBase,
                0.16f,
                (lightMode ? 0.68f : 0.56f) * blurFrac
        );

        float bleedPx = 24f * safeDensity;
        RecordingCanvas rc = renderer.beginBackdropCapture(w, blurH, bleedPx, 0.5f, surfaceBase);
        if (rc == null) {
            return null;
        }
        rc.clipRect(-bleedPx, -bleedPx, w + bleedPx, blurH + bleedPx);
        ExpressiveBlurKit.CAPTURING_BACKDROP = true;
        return rc;
    }

    public void finishAndDrawTopBlur(Canvas origCanvas, long sizePacked, float density) {
        try {
            renderer.endBackdropCapture(density > 0f ? density : 3f);
        } finally {
            ExpressiveBlurKit.CAPTURING_BACKDROP = false;
        }
        int w = Math.round(Float.intBitsToFloat((int) (sizePacked >>> 32)));
        int blurH = lastBlurHeightPx;
        float blurFrac = lastBlurFraction;
        if (origCanvas != null && w > 0 && blurH > 0 && blurFrac > 0.01f) {
            float safeDensity = density > 0f ? density : 3f;
            float bleedPx = 24f * safeDensity;
            int layerAlpha = Math.max(0, Math.min(255, Math.round(255f * blurFrac)));
            int sc = origCanvas.saveLayerAlpha(0f, 0f, w, blurH, layerAlpha);
            try {
                renderer.draw(origCanvas, w, blurH, bleedPx);
            } finally {
                origCanvas.restoreToCount(sc);
            }
            drawTitlePill(origCanvas, safeDensity);
        }
    }

    /** Cider: once the page is scrolled, the large title becomes a small floating pill. */
    private void drawTitlePill(Canvas canvas, float d) {
        String title = ExpressiveHomeBridge.getHomeTitle();
        float a = lastPillFraction;
        if (a <= 0.01f || title.isEmpty()) {
            return;
        }
        pillText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pillText.setTextSize(15f * d);
        boolean light = MaterialYouColorEngine.isLightMode();
        float h = 36f * d;
        float top = lastStatusBarPx + 6f * d - (1f - a) * 8f * d;
        pillRect.set(16f * d, top, 16f * d + pillText.measureText(title) + 32f * d, top + h);
        boolean tinted = !light && ExpressiveHomeBridge.isHomeTitleTinted();
        int pillBg = tinted ? MaterialYouColorEngine.getSurfaceContainerHigh() : light ? 0xFFF4F4F4 : 0xFF1E1E1E;
        int pillFg = tinted ? ExpressiveHomeBridge.getHomeTitleArgb() : light ? 0xFF111111 : 0xFFFFFFFF;
        pillPaint.setColor(MaterialYouColorEngine.withAlpha(pillBg, Math.round(0xEB * a)));
        canvas.drawRoundRect(pillRect, h * 0.5f, h * 0.5f, pillPaint);
        pillText.setColor(MaterialYouColorEngine.withAlpha(pillFg, Math.round(255f * a)));
        Paint.FontMetrics fm = pillText.getFontMetrics();
        canvas.drawText(title, pillRect.left + 16f * d, pillRect.centerY() - (fm.ascent + fm.descent) * 0.5f, pillText);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = clamp01((x - edge0) / (edge1 - edge0));
        return t * t * (3f - 2f * t);
    }
}
