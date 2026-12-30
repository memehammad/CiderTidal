package dev.materialtidal.extension.tidal.mediapages;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

import dev.materialtidal.extension.tidal.navbar.ExpressiveCoverPlaybackBus;
import dev.materialtidal.extension.tidal.navbar.ExpressiveCoverShapeViews;
import dev.materialtidal.extension.tidal.playlist.ExpressiveMediaStyleKit;
import dev.materialtidal.extension.tidal.playlist.ExpressiveMediaStyleKit.ExpressivePalette;
import dev.materialtidal.extension.tidal.playlist.ExpressiveMediaStyleKit.PaletteTransitionController;
import dev.materialtidal.extension.tidal.playlist.ExpressivePlaylistBridge;
import dev.materialtidal.extension.tidal.playlist.ExpressivePlaylistFadeOverlay;
import dev.materialtidal.extension.tidal.theme.MaterialYouColorEngine;
import dev.materialtidal.extension.tidal.theme.MaterialYouConfig;

/**
 * Rebuilds TIDAL's Album Header ViewHolder in Material 3 Expressive style:
 * full-bleed downward-fading cover, cover-adaptive + Monet tonal palette, 52dp pill
 * Play/Shuffle buttons, connected 62dp secondary action tiles, and parallax scrolling.
 */
final class ExpressiveAlbumHeaderController implements ExpressivePlaylistBridge.AccentProvider {

    private static final WeakHashMap<View, ExpressiveAlbumHeaderController> CONTROLLERS = new WeakHashMap<>();

    /**
     * Custom {@code dev.materialtidal.*} container so
     * {@link MaterialYouColorEngine}'s legacy XML background pass skips its subtree.
     */
    private static final class ExpressiveAlbumHeaderContainer extends FrameLayout {
        ExpressiveAlbumHeaderContainer(Context context) {
            super(context);
        }
    }

    private final View itemView;
    private final Context context;
    private final float density;

    private final int idTitle;
    private final int idIcon;
    private final int idText;
    private final int idRadialGradient;
    private final int idDlRadialGradient;
    private final int idDlIconState;
    private final int idDlProgressBar;
    private final int idDlText;

    private View artworkBackground;
    private View animatedAlbumCover;
    private View albumArtworkCard;
    private ImageView coverImageView;

    private TextView titleView;
    private TextView artistNamesView;
    private TextView releaseYearView;
    private ViewGroup extraIconContainer;
    private View sendContributionsButton;

    private View firstPlaybackButton;
    private View secondPlaybackButton;
    private View favoriteButton;
    private View infoButton;
    private View downloadButton;
    private View shareButton;

    private ExpressivePlaylistFadeOverlay fadeOverlay;
    private LinearLayout foregroundColumn;
    private LinearLayout metadataRow;
    private LinearLayout primaryActionRow;
    private LinearLayout secondaryActionRow;

    private int heroCoverHeightPx;
    private float statusBarInsetPx;
    private boolean headerRebuilt;
    private boolean destroyed;

    private final PaletteTransitionController paletteCtrl = new PaletteTransitionController(this::syncAllColors);
    private final ExpressivePalette activePalette = paletteCtrl.active;
    private WeakReference<ExpressiveDynamicPageController> pageControllerRef;
    private int lastScrollY;

    static void onHeaderBound(View itemView, ExpressiveDynamicPageController pageController) {
        if (itemView == null || !MaterialYouConfig.isExpressiveAlbumsEnabled()) {
            return;
        }
        ExpressiveAlbumHeaderController controller = CONTROLLERS.get(itemView);
        if (controller == null || controller.destroyed) {
            controller = new ExpressiveAlbumHeaderController(itemView);
            CONTROLLERS.put(itemView, controller);
        }
        if (pageController != null) {
            controller.pageControllerRef = new WeakReference<>(pageController);
            pageController.attachAlbumHeader(controller);
        }
        controller.onBind();
        ExpressivePlaylistBridge.setActiveAccentProvider(controller);
    }

    static ExpressiveAlbumHeaderController findForItemView(View child) {
        return child != null ? CONTROLLERS.get(child) : null;
    }

    private ExpressiveAlbumHeaderController(View itemView) {
        this.itemView = itemView;
        this.context = itemView.getContext();
        this.density = context.getResources().getDisplayMetrics().density;

        idTitle = ExpressiveMediaStyleKit.getId(context, "title");
        idIcon = ExpressiveMediaStyleKit.getId(context, "icon");
        idText = ExpressiveMediaStyleKit.getId(context, "text");
        idRadialGradient = ExpressiveMediaStyleKit.getId(context, "radialGradient");
        idDlRadialGradient = ExpressiveMediaStyleKit.getId(context, "downloadSecondaryActionButton_radialGradient");
        idDlIconState = ExpressiveMediaStyleKit.getId(context, "downloadSecondaryActionButton_iconDownloadState");
        idDlProgressBar = ExpressiveMediaStyleKit.getId(context, "downloadSecondaryActionButton_progressBar");
        idDlText = ExpressiveMediaStyleKit.getId(context, "downloadSecondaryActionButton_text");

        bindViews();
        statusBarInsetPx = ExpressiveMediaStyleKit.resolveStatusBarInsetPx(itemView, density);
        buildExpressiveHierarchy();
        registerSecondaryButtons();
    }

    private void bindViews() {
        artworkBackground = find("artworkBackground");
        animatedAlbumCover = find("animatedAlbumCover");
        if (animatedAlbumCover != null) {
            albumArtworkCard = ExpressiveMediaStyleKit.findView(
                    animatedAlbumCover, ExpressiveMediaStyleKit.getId(context, "albumArtworkCard"));
            View img = ExpressiveMediaStyleKit.findView(
                    animatedAlbumCover, ExpressiveMediaStyleKit.getId(context, "image"));
            if (img instanceof ImageView) {
                coverImageView = (ImageView) img;
            }
        }
        View t = find("title");
        if (t instanceof TextView) {
            titleView = (TextView) t;
        }
        View a = find("artistNames");
        if (a instanceof TextView) {
            artistNamesView = (TextView) a;
        }
        View y = find("releaseYear");
        if (y instanceof TextView) {
            releaseYearView = (TextView) y;
        }
        View extra = find("extraIcon");
        if (extra instanceof ViewGroup) {
            extraIconContainer = (ViewGroup) extra;
        }
        sendContributionsButton = find("sendContributionsButton");

        firstPlaybackButton = find("playbackControlButtonFirst");
        secondPlaybackButton = find("playbackControlButtonSecond");
        favoriteButton = find("favoriteButton");
        infoButton = find("infoButton");
        downloadButton = find("downloadButton");
        shareButton = find("shareButton");
    }

    private View find(String name) {
        return ExpressiveMediaStyleKit.findView(itemView, ExpressiveMediaStyleKit.getId(context, name));
    }

    private void registerSecondaryButtons() {
        View[] secs = new View[]{favoriteButton, downloadButton, infoButton, shareButton};
        for (View btn : secs) {
            if (btn != null) {
                ExpressivePlaylistBridge.registerExternalButton(btn, this::syncSecondaryButtons);
            }
        }
    }

    private void buildExpressiveHierarchy() {
        if (headerRebuilt || !(itemView instanceof ViewGroup)) {
            return;
        }
        headerRebuilt = true;

        ViewGroup rootGroup = (ViewGroup) itemView;
        rootGroup.setBackgroundColor(activePalette.surfaceBase);
        rootGroup.setClipChildren(false);
        rootGroup.setClipToPadding(false);

        boolean heroFade = useHeroFade();
        heroCoverHeightPx = cider()
                ? ciderCoverTopPx() + ciderCoverSizePx() + dp(20f)
                : ExpressiveMediaStyleKit.computeHeroCoverHeightPx(context, density, statusBarInsetPx, heroFade);

        detachFromParent(artworkBackground);
        detachFromParent(animatedAlbumCover);
        detachFromParent(titleView);
        detachFromParent(artistNamesView);
        detachFromParent(releaseYearView);
        detachFromParent(extraIconContainer);
        detachFromParent(sendContributionsButton);
        detachFromParent(firstPlaybackButton);
        detachFromParent(secondPlaybackButton);
        detachFromParent(favoriteButton);
        detachFromParent(infoButton);
        detachFromParent(downloadButton);
        detachFromParent(shareButton);

        rootGroup.removeAllViews();

        ExpressiveAlbumHeaderContainer container = new ExpressiveAlbumHeaderContainer(context);
        container.setClipChildren(false);
        container.setClipToPadding(false);
        container.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getInsets(WindowInsets.Type.statusBars()).top;
            if (top > 0 && Math.abs(top - statusBarInsetPx) > 1f) {
                statusBarInsetPx = top;
                updateTopSpacingForInsets();
            }
            return insets;
        });

        fadeOverlay = new ExpressivePlaylistFadeOverlay(context);
        fadeOverlay.setHeroFadeEnabled(heroFade);
        fadeOverlay.setHeroCoverHeightPx(heroCoverHeightPx);
        fadeOverlay.setStatusBarInsetPx(statusBarInsetPx);
        fadeOverlay.setColors(activePalette.surfaceBase, activePalette.atmosphericTint);

        if (artworkBackground != null) {
            artworkBackground.setVisibility(View.GONE);
        }

        if (animatedAlbumCover != null) {
            // Neutralize TIDAL's Lgtj;.b status-bar padding listener so full-bleed reaches y=0
            ViewCompat.setOnApplyWindowInsetsListener(animatedAlbumCover, null);
            animatedAlbumCover.setOnApplyWindowInsetsListener(null);

            // Prevent AnimatedAlbumCoverView from forcing square height when stretched full-bleed
            try {
                java.lang.reflect.Field f = animatedAlbumCover.getClass().getDeclaredField("a");
                if (f.getType() == int.class) {
                    f.setAccessible(true);
                    f.setInt(animatedAlbumCover, -1);
                }
            } catch (Throwable ignored) {
            }

            enforceCoverPresentation(heroFade);

            if (heroFade) {
                FrameLayout.LayoutParams coverLp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        heroCoverHeightPx,
                        Gravity.TOP
                );
                container.addView(animatedAlbumCover, coverLp);
                container.addView(fadeOverlay, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                ));
            } else {
                container.addView(fadeOverlay, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                ));
                int size = cider() ? ciderCoverSizePx() : dp(220f);
                FrameLayout.LayoutParams coverLp = new FrameLayout.LayoutParams(size, size, squareCoverGravity());
                coverLp.topMargin = squareCoverTopPx();
                coverLp.setMarginStart(ciderSideBySide() ? dp(CIDER_LAND_MARGIN_DP) : 0);
                container.addView(animatedAlbumCover, coverLp);
            }
        } else {
            container.addView(fadeOverlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
        }

        // Foreground editorial column
        foregroundColumn = new LinearLayout(context);
        foregroundColumn.setOrientation(LinearLayout.VERTICAL);
        foregroundColumn.setClipChildren(false);
        foregroundColumn.setClipToPadding(false);
        updateForegroundColumnPadding(heroFade);

        if (titleView != null) {
            ExpressiveMediaStyleKit.disableSlidingTextMarquee(titleView);
            titleView.setGravity(cider() ? Gravity.CENTER_HORIZONTAL : Gravity.START);
            titleView.setTextAlignment(cider() ? View.TEXT_ALIGNMENT_CENTER : View.TEXT_ALIGNMENT_VIEW_START);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, cider() ? 22f : 28f);
            titleView.setTypeface(titleView.getTypeface(), Typeface.BOLD);
            titleView.setLetterSpacing(-0.02f);
            titleView.setLineSpacing(dpf(2f), 1f);
            if (MaterialYouColorEngine.isLightMode(context)) {
                titleView.setShadowLayer(0f, 0f, 0f, 0);
            } else {
                titleView.setShadowLayer(dpf(4f), 0f, dpf(1f), 0x48000000);
            }
            titleView.setPadding(0, 0, 0, 0);
            foregroundColumn.addView(titleView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
        }

        if (artistNamesView != null) {
            ExpressiveMediaStyleKit.disableSlidingTextMarquee(artistNamesView);
            artistNamesView.setMaxLines(1);
            artistNamesView.setGravity((cider() ? Gravity.CENTER_HORIZONTAL : Gravity.START) | Gravity.CENTER_VERTICAL);
            artistNamesView.setTextAlignment(cider() ? View.TEXT_ALIGNMENT_CENTER : View.TEXT_ALIGNMENT_VIEW_START);
            artistNamesView.setTextSize(TypedValue.COMPLEX_UNIT_SP, cider() ? 19f : 15f);
            if (cider()) {
                artistNamesView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                artistNamesView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
            } else {
                artistNamesView.setTypeface(artistNamesView.getTypeface(), Typeface.BOLD);
            }
            artistNamesView.setCompoundDrawablePadding(dp(4f));
            artistNamesView.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    cider() ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.topMargin = dp(6f);
            foregroundColumn.addView(artistNamesView, lp);
        }

        // Metadata row: extraIcon (HiRes/Dolby badge) + releaseYear + sendContributions
        metadataRow = new LinearLayout(context);
        metadataRow.setOrientation(LinearLayout.HORIZONTAL);
        metadataRow.setGravity(Gravity.CENTER_VERTICAL | (cider() ? Gravity.CENTER_HORIZONTAL : Gravity.START));
        if (extraIconContainer != null) {
            extraIconContainer.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMarginEnd(dp(8f));
            metadataRow.addView(extraIconContainer, lp);
        }
        if (releaseYearView != null) {
            releaseYearView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            releaseYearView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            releaseYearView.setLetterSpacing(0.04f);
            releaseYearView.setPadding(0, 0, 0, 0);
            metadataRow.addView(releaseYearView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
        }
        if (sendContributionsButton != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMarginStart(dp(12f));
            metadataRow.addView(sendContributionsButton, lp);
        }
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        metaLp.topMargin = dp(8f);
        foregroundColumn.addView(metadataRow, metaLp);

        // Primary Action Row (Play + Shuffle pills)
        primaryActionRow = new LinearLayout(context);
        primaryActionRow.setOrientation(LinearLayout.HORIZONTAL);
        primaryActionRow.setGravity(Gravity.CENTER_VERTICAL);
        primaryActionRow.setClipChildren(false);
        primaryActionRow.setClipToPadding(false);

        if (cider()) {
            primaryActionRow.setGravity(Gravity.CENTER);
            if (secondPlaybackButton != null) {
                attachSourceHintOnTap(secondPlaybackButton);
                primaryActionRow.addView(secondPlaybackButton, new LinearLayout.LayoutParams(dp(60f), dp(52f)));
            }
            if (firstPlaybackButton != null) {
                attachSourceHintOnTap(firstPlaybackButton);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(123f), dp(52f));
                lp.setMarginStart(dp(2f));
                primaryActionRow.addView(firstPlaybackButton, lp);
            }
            if (favoriteButton != null) {
                detachFromParent(favoriteButton);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(60f), dp(52f));
                lp.setMarginStart(dp(2f));
                primaryActionRow.addView(favoriteButton, lp);
            }
        } else {
        if (firstPlaybackButton != null) {
            attachSourceHintOnTap(firstPlaybackButton);
            primaryActionRow.addView(firstPlaybackButton, new LinearLayout.LayoutParams(0, dp(52f), 1f));
        }
        if (secondPlaybackButton != null) {
            attachSourceHintOnTap(secondPlaybackButton);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52f), 1f);
            lp.setMarginStart(dp(10f));
            primaryActionRow.addView(secondPlaybackButton, lp);
        }
        }

        LinearLayout.LayoutParams primaryLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        primaryLp.topMargin = dp(18f);
        foregroundColumn.addView(primaryActionRow, primaryLp);

        // Connected Secondary Action Row (Favorite, Download, Info, Share)
        secondaryActionRow = new LinearLayout(context);
        secondaryActionRow.setOrientation(LinearLayout.HORIZONTAL);
        secondaryActionRow.setGravity(Gravity.CENTER_VERTICAL);
        secondaryActionRow.setClipChildren(false);
        secondaryActionRow.setClipToPadding(false);

        View[] secBtns = new View[]{favoriteButton, downloadButton, infoButton, shareButton};
        for (View btn : secBtns) {
            if (btn == null || (cider() && btn == favoriteButton)) {
                continue;
            }
            btn.setMinimumWidth(0);
            btn.setPadding(dp(4f), dp(9f), dp(4f), dp(8f));
            ExpressiveMediaStyleKit.attachConnectedExpressivePressEffect(secondaryActionRow, btn);
            secondaryActionRow.addView(btn, new LinearLayout.LayoutParams(0, dp(56f), 1f));
        }

        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        secLp.topMargin = dp(10f);
        foregroundColumn.addView(secondaryActionRow, secLp);
        if (MaterialYouConfig.isHidePlaylistActionButtonsEnabled() || (cider() && !MaterialYouConfig.isCiderAlbumActionsEnabled())) {
            secondaryActionRow.setVisibility(View.GONE);
        }

        container.addView(foregroundColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        rootGroup.addView(container, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        if (fadeOverlay != null && coverImageView != null) {
            if (primaryActionRow != null
                    && MaterialYouConfig.getPlaylistAccentMode() != MaterialYouConfig.PLAYLIST_ACCENT_MONET) {
                // Match Playlist: keep Play/Shuffle hidden until cover palette resolves to avoid Monet flash.
                primaryActionRow.setAlpha(0f);
                paletteCtrl.setOnFirstApplied(this::revealPrimaryActions);
                primaryActionRow.postDelayed(this::revealPrimaryActions, 900L);
            }
            fadeOverlay.attachArtworkObserver(coverImageView, paletteCtrl::extractFromDrawable);
        }
    }

    private void revealPrimaryActions() {
        if (destroyed || primaryActionRow == null || primaryActionRow.getAlpha() >= 1f) {
            return;
        }
        primaryActionRow.animate().alpha(1f).setDuration(160L).start();
    }

    private void attachSourceHintOnTap(View button) {
        if (button == null) {
            return;
        }
        ExpressiveMediaStyleKit.attachSpringPressEffect(button, () -> {
            if (titleView != null) {
                CharSequence t = titleView.getText();
                if (t != null && t.length() > 0) {
                    ExpressiveCoverPlaybackBus.setActiveSourceHint(t.toString());
                }
            }
        });
    }

    private void clearCoverInsetsAndForceLayout(boolean heroFade) {
        itemView.setPadding(0, 0, 0, 0);
        if (animatedAlbumCover == null) {
            return;
        }
        // Lfr;.c calls Lx2k;.b(animatedAlbumCover) on every bind, re-attaching status-bar padding listener.
        ViewCompat.setOnApplyWindowInsetsListener(animatedAlbumCover, null);
        animatedAlbumCover.setOnApplyWindowInsetsListener(null);
        animatedAlbumCover.setPadding(0, 0, 0, 0);
        animatedAlbumCover.setElevation(0f);
        animatedAlbumCover.setForeground(null);

        try {
            java.lang.reflect.Field f = animatedAlbumCover.getClass().getDeclaredField("a");
            if (f.getType() == int.class) {
                f.setAccessible(true);
                f.setInt(animatedAlbumCover, -1);
            }
        } catch (Throwable ignored) {
        }

        ViewGroup.LayoutParams rawLp = animatedAlbumCover.getLayoutParams();
        if (rawLp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rawLp;
            if (heroFade) {
                if (lp.width != ViewGroup.LayoutParams.MATCH_PARENT
                        || lp.height != heroCoverHeightPx
                        || lp.topMargin != 0
                        || lp.gravity != Gravity.TOP) {
                    lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    lp.height = heroCoverHeightPx;
                    lp.topMargin = 0;
                    lp.gravity = Gravity.TOP;
                    animatedAlbumCover.setLayoutParams(lp);
                }
            } else {
                int size = cider() ? ciderCoverSizePx() : dp(220f);
                int topM = squareCoverTopPx();
                int startM = ciderSideBySide() ? dp(CIDER_LAND_MARGIN_DP) : 0;
                if (lp.width != size
                        || lp.height != size
                        || lp.topMargin != topM
                        || lp.getMarginStart() != startM
                        || lp.gravity != squareCoverGravity()) {
                    lp.setMarginStart(startM);
                    lp.width = size;
                    lp.height = size;
                    lp.topMargin = topM;
                    lp.gravity = squareCoverGravity();
                    animatedAlbumCover.setLayoutParams(lp);
                }
            }
        }
        if (coverImageView != null) {
            ViewGroup.LayoutParams clp = coverImageView.getLayoutParams();
            if (clp != null && (clp.width != ViewGroup.LayoutParams.MATCH_PARENT
                    || clp.height != ViewGroup.LayoutParams.MATCH_PARENT)) {
                clp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                clp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                coverImageView.setLayoutParams(clp);
            }
            coverImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            coverImageView.setAdjustViewBounds(false);
        }
    }

    private void onBind() {
        boolean heroFade = useHeroFade();
        heroCoverHeightPx = cider()
                ? ciderCoverTopPx() + ciderCoverSizePx() + dp(20f)
                : ExpressiveMediaStyleKit.computeHeroCoverHeightPx(context, density, statusBarInsetPx, heroFade);

        // Override fixed height set by Lfr;.c so rebuilt header wraps cleanly
        itemView.setMinimumHeight(0);
        ViewGroup.LayoutParams rootLp = itemView.getLayoutParams();
        if (rootLp != null && (rootLp.width != ViewGroup.LayoutParams.MATCH_PARENT
                || rootLp.height != ViewGroup.LayoutParams.WRAP_CONTENT)) {
            rootLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            rootLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            itemView.setLayoutParams(rootLp);
            itemView.requestLayout();
        }

        if (titleView != null) {
            ExpressiveMediaStyleKit.disableSlidingTextMarquee(titleView);
        }
        if (artistNamesView != null) {
            ExpressiveMediaStyleKit.disableSlidingTextMarquee(artistNamesView);
        }
        if (cider()) {
            cleanCiderArtistLine();
        }
        if (artworkBackground != null) {
            artworkBackground.setVisibility(View.GONE);
        }

        enforceCoverPresentation(heroFade);
        if (fadeOverlay != null) {
            fadeOverlay.setHeroFadeEnabled(heroFade);
            fadeOverlay.setHeroCoverHeightPx(heroCoverHeightPx);
            fadeOverlay.setStatusBarInsetPx(statusBarInsetPx);
        }
        updateForegroundColumnPadding(heroFade);

        if (animatedAlbumCover != null) {
            // Post 1-frame guard in case Lx2k;.b triggered an async inset dispatch during bind.
            final boolean hf = heroFade;
            animatedAlbumCover.post(() -> {
                if (!destroyed) {
                    clearCoverInsetsAndForceLayout(hf);
                }
            });
        }

        if (metadataRow != null) {
            boolean hasYear = releaseYearView != null && releaseYearView.getVisibility() == View.VISIBLE
                    && !TextUtils.isEmpty(releaseYearView.getText());
            boolean hasExtra = extraIconContainer != null && extraIconContainer.getVisibility() == View.VISIBLE
                    && extraIconContainer.getChildCount() > 0;
            boolean hasContrib = sendContributionsButton != null && sendContributionsButton.getVisibility() == View.VISIBLE;
            metadataRow.setVisibility((hasYear || hasExtra || hasContrib) ? View.VISIBLE : View.GONE);
        }

        syncAllColors();
        ExpressiveDynamicPageController pageCtrl = pageControllerRef != null ? pageControllerRef.get() : null;
        if (pageCtrl != null) {
            pageCtrl.syncHeaderAndToolbarState(activePalette, heroCoverHeightPx);
        }
        if (fadeOverlay != null) {
            fadeOverlay.checkArtworkDrawableChanged();
        }
    }

    void onScrollUpdated(int totalScrollY) {
        onScrollUpdated(totalScrollY, 0);
    }

    void onScrollUpdated(int totalScrollY, int toolbarHeightPx) {
        this.lastScrollY = Math.max(0, totalScrollY);
        if (destroyed) {
            return;
        }
        float collapse = ExpressiveMediaStyleKit.computeHeaderCollapseFraction(
                lastScrollY, heroCoverHeightPx, toolbarHeightPx, density);
        if (animatedAlbumCover != null && useHeroFade()) {
            animatedAlbumCover.setTranslationY(lastScrollY * 0.35f);
        }
        if (fadeOverlay != null) {
            fadeOverlay.setCollapseFraction(collapse);
        }
    }

    void onDestroy() {
        destroyed = true;
        paletteCtrl.destroy();
        if (fadeOverlay != null) {
            fadeOverlay.attachArtworkObserver(null, null);
        }
        ExpressivePlaylistBridge.clearActiveAccentProvider(this);
        CONTROLLERS.remove(itemView);
    }

    int getHeroCoverHeightPx() {
        return heroCoverHeightPx;
    }

    ExpressivePalette getActivePalette() {
        return activePalette;
    }

    @Override
    public int getPrimaryAccent() {
        return activePalette.primaryAccent;
    }

    private void syncAllColors() {
        if (cider()) {
            // Cider: one flat page colour taken from the artwork, white type on top
            int flat = ciderFlatTone(activePalette.primaryAccent);
            activePalette.surfaceBase = flat;
            activePalette.atmosphericTint = flat;
            activePalette.onSurface = 0xFFFFFFFF;
            activePalette.onSurfaceVariant = 0xB3FFFFFF;
        }
        itemView.setBackgroundColor(activePalette.surfaceBase);
        if (fadeOverlay != null) {
            fadeOverlay.setColors(activePalette.surfaceBase, activePalette.atmosphericTint);
        }
        if (titleView != null) {
            titleView.setTextColor(activePalette.onSurface);
        }
        if (artistNamesView != null) {
            int artistColor = MaterialYouColorEngine.blendRgb(
                    activePalette.onSurface, activePalette.onSurfaceVariant, 0.25f);
            artistNamesView.setTextColor(cider() ? 0xE6FFFFFF : artistColor);
        }
        if (releaseYearView != null) {
            releaseYearView.setTextColor(MaterialYouColorEngine.withAlpha(activePalette.onSurfaceVariant, 0xCC));
        }
        syncPrimaryButtons();
        syncSecondaryButtons();
        ExpressiveDynamicPageController pageCtrl = pageControllerRef != null ? pageControllerRef.get() : null;
        if (pageCtrl != null) {
            pageCtrl.onHeaderPaletteUpdated(activePalette);
        }
    }

    private void syncPrimaryButtons() {
        if (primaryActionRow == null) {
            return;
        }
        boolean firstVisible = firstPlaybackButton != null && firstPlaybackButton.getVisibility() == View.VISIBLE;
        boolean secondVisible = secondPlaybackButton != null && secondPlaybackButton.getVisibility() == View.VISIBLE;
        primaryActionRow.setVisibility((firstVisible || secondVisible) ? View.VISIBLE : View.GONE);

        if (secondPlaybackButton != null && secondPlaybackButton.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) secondPlaybackButton.getLayoutParams();
            int targetMargin = firstVisible && !cider() ? dp(10f) : 0;
            if (lp.getMarginStart() != targetMargin) {
                lp.setMarginStart(targetMargin);
                secondPlaybackButton.setLayoutParams(lp);
            }
        }

        ExpressiveMediaStyleKit.stylePrimaryPillButton(
                firstPlaybackButton, true, activePalette, density, idIcon, idText);
        ExpressiveMediaStyleKit.stylePrimaryPillButton(
                secondPlaybackButton, !firstVisible, activePalette, density, idIcon, idText);
        if (cider()) {
            styleCiderButtons();
        }
    }

    static int ciderFlatTone(int accent) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(accent, hsv);
        // Clearly coloured but dark enough for white type; grey covers stay grey
        hsv[1] = hsv[1] < 0.12f ? hsv[1] : Math.min(0.88f, 0.25f + hsv[1] * 0.75f);
        hsv[2] = 0.31f;
        return android.graphics.Color.HSVToColor(hsv);
    }

    String getArtistText() {
        return artistNamesView != null && artistNamesView.getText() != null
                ? artistNamesView.getText().toString().trim() : "";
    }

    boolean isCiderStyle() {
        return cider();
    }

    private boolean cider() {
        return MaterialYouConfig.isCiderPlayerEnabled() && MaterialYouConfig.isCiderPagesEnabled();
    }

    private static final float CIDER_LAND_MARGIN_DP = 72f;

    private boolean ciderSideBySide() {
        android.util.DisplayMetrics m = context.getResources().getDisplayMetrics();
        return cider() && m.widthPixels > m.heightPixels;
    }

    /** Cider: 283dp on a 411dp wide phone; landscape has to fit the height instead. */
    private int ciderCoverSizePx() {
        android.util.DisplayMetrics m = context.getResources().getDisplayMetrics();
        if (ciderSideBySide()) {
            return Math.min(dp(300f), Math.max(dp(140f), m.heightPixels - ciderCoverTopPx() - dp(96f)));
        }
        return Math.min(dp(340f), Math.round(Math.min(m.widthPixels, m.heightPixels * 0.62f) * 0.69f));
    }

    private int ciderCoverTopPx() {
        return Math.round(statusBarInsetPx + dp(ciderSideBySide() ? 12f : 54f));
    }

    private int squareCoverTopPx() {
        return cider() ? ciderCoverTopPx() : Math.round(statusBarInsetPx + dp(66f));
    }

    private int squareCoverGravity() {
        return Gravity.TOP | (ciderSideBySide() ? Gravity.START : Gravity.CENTER_HORIZONTAL);
    }

    /** "Album by Name >" becomes just "Name", as in Cider. */
    private void cleanCiderArtistLine() {
        if (artistNamesView == null) return;
        artistNamesView.setCompoundDrawablesRelative(null, null, null, null);
        artistNamesView.setCompoundDrawables(null, null, null, null);
        try {
            int rid = ExpressiveMediaStyleKit.getStringId(context, "album_by");
            CharSequence cur = artistNamesView.getText();
            if (rid == 0 || cur == null) return;
            String mark = "\u0001";
            String[] around = context.getString(rid, mark).split(mark, -1);
            String t = cur.toString();
            if (around.length == 2 && t.length() > around[0].length() + around[1].length()
                    && t.startsWith(around[0]) && t.endsWith(around[1])
                    && !(around[0].isEmpty() && around[1].isEmpty())) {
                artistNamesView.setText(t.substring(around[0].length(), t.length() - around[1].length()));
            }
        } catch (Throwable ignored) {
        }
    }

    private boolean useHeroFade() {
        return !cider() && MaterialYouConfig.isPlaylistHeroCoverFadeEnabled();
    }

    /** Cider look: [shuffle | Play | +] joined, outer ends fully round, inner corners 8dp. */
    private void styleCiderButtons() {
        try {
            float outer = dpf(26f);
            float inner = dpf(8f);
            int dark = 0xFF1D120C;
            styleCiderButton(secondPlaybackButton, new float[]{outer, outer, inner, inner, inner, inner, outer, outer},
                    0x2BFFFFFF, 0xFFFFFFFF, true);
            styleCiderButton(firstPlaybackButton, new float[]{inner, inner, inner, inner, inner, inner, inner, inner},
                    0xFFFFFFFF, dark, false);
            styleCiderButton(favoriteButton, new float[]{inner, inner, outer, outer, outer, outer, inner, inner},
                    0x2BFFFFFF, 0xFFFFFFFF, true);
            if (secondPlaybackButton != null && secondPlaybackButton.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) secondPlaybackButton.getLayoutParams();
                if (lp.getMarginStart() != 0) {
                    lp.setMarginStart(0);
                    secondPlaybackButton.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void styleCiderButton(View btn, float[] radii, int bg, int fg, boolean iconOnly) {
        if (btn == null) return;
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setCornerRadii(radii);
        gd.setColor(bg);
        btn.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF), gd, null));
        btn.setMinimumWidth(0);
        btn.setMinimumHeight(0);
        btn.setPadding(dp(8f), 0, dp(8f), 0);
        tintCiderContent(btn, fg, iconOnly);
        if (iconOnly) {
            centerCiderContent(btn);
            keepIconCentred(btn);
        }
    }

    private final java.util.Set<View> centredButtons =
            java.util.Collections.newSetFromMap(new WeakHashMap<>());

    /** TIDAL pins this icon to the top because a label normally sits below it. */
    private void keepIconCentred(View btn) {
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

    private void centerCiderContent(View v) {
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

    private void tintCiderContent(View v, int fg, boolean iconOnly) {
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
                    tintCiderContent(c, fg, iconOnly);
                }
            }
        }
    }

    private void syncSecondaryButtons() {
        if (destroyed || secondaryActionRow == null) {
            return;
        }
        if (MaterialYouConfig.isHidePlaylistActionButtonsEnabled()
                || (cider() && !MaterialYouConfig.isCiderAlbumActionsEnabled())) {
            secondaryActionRow.setVisibility(View.GONE);
            return;
        }
        View[] all = cider()
                ? new View[]{downloadButton, infoButton, shareButton}
                : new View[]{favoriteButton, downloadButton, infoButton, shareButton};
        ExpressiveMediaStyleKit.styleConnectedSecondaryBar(
                secondaryActionRow,
                all,
                downloadButton,
                activePalette,
                density,
                idIcon,
                idText,
                idRadialGradient,
                idDlRadialGradient,
                idDlIconState,
                idDlProgressBar,
                idDlText
        );
        if (cider()) {
            styleCiderButtons();
        }
    }

    private void updateForegroundColumnPadding(boolean heroFade) {
        if (foregroundColumn == null) {
            return;
        }
        int hPad = dp(20f);
        if (ciderSideBySide()) {
            // Landscape: cover on the left, title and buttons beside it
            foregroundColumn.setPaddingRelative(
                    dp(CIDER_LAND_MARGIN_DP) + ciderCoverSizePx() + dp(24f),
                    ciderCoverTopPx() + dp(4f), dp(CIDER_LAND_MARGIN_DP), dp(16f));
            foregroundColumn.setMinimumHeight(ciderCoverTopPx() + ciderCoverSizePx() + dp(20f));
            return;
        }
        int topPad = cider()
                ? ciderCoverTopPx() + ciderCoverSizePx() + dp(18f)
                : ExpressiveMediaStyleKit.computeHeaderForegroundTopPadPx(
                        density, statusBarInsetPx, heroCoverHeightPx, heroFade);
        foregroundColumn.setPaddingRelative(hPad, topPad, hPad, dp(cider() ? 18f : 10f));
    }

    private void updateTopSpacingForInsets() {
        boolean heroFade = useHeroFade();
        if (!heroFade) {
            heroCoverHeightPx = cider()
                    ? ciderCoverTopPx() + ciderCoverSizePx() + dp(20f)
                    : ExpressiveMediaStyleKit.computeHeroCoverHeightPx(context, density, statusBarInsetPx, false);
            if (animatedAlbumCover != null && animatedAlbumCover.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) animatedAlbumCover.getLayoutParams();
                lp.topMargin = squareCoverTopPx();
                animatedAlbumCover.setLayoutParams(lp);
            }
        }
        if (fadeOverlay != null) {
            fadeOverlay.setHeroCoverHeightPx(heroCoverHeightPx);
            fadeOverlay.setStatusBarInsetPx(statusBarInsetPx);
        }
        updateForegroundColumnPadding(heroFade);
    }

    private void enforceCoverPresentation(boolean heroFade) {
        clearCoverInsetsAndForceLayout(heroFade);
        if (albumArtworkCard != null) {
            if (cider()) {
                ExpressiveMediaStyleKit.configureCardViewFlat(albumArtworkCard, dpf(8f), dpf(8f));
                albumArtworkCard.setElevation(dpf(8f));
            } else if (!heroFade && MaterialYouConfig.isExpressiveCoverShapesEnabled() && coverImageView != null) {
                ExpressiveMediaStyleKit.configureCardViewFlat(albumArtworkCard, 0f, 0f);
                albumArtworkCard.setElevation(0f);
                ExpressiveCoverShapeViews.attachCollectionCover(coverImageView, itemView, idTitle, density);
            } else {
                float radius = heroFade ? 0f : dpf(24f);
                float elevation = heroFade ? 0f : dpf(10f);
                ExpressiveMediaStyleKit.configureCardViewFlat(albumArtworkCard, radius, elevation);
                albumArtworkCard.setElevation(elevation);
            }
        }
    }

    private static void detachFromParent(View v) {
        if (v != null && v.getParent() instanceof ViewGroup) {
            ((ViewGroup) v.getParent()).removeView(v);
        }
    }

    private int dp(float val) {
        return ExpressiveMediaStyleKit.dp(density, val);
    }

    private float dpf(float val) {
        return ExpressiveMediaStyleKit.dpf(density, val);
    }
}
