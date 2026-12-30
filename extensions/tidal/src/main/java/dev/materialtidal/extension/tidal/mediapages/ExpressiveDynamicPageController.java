package dev.materialtidal.extension.tidal.mediapages;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

import dev.materialtidal.extension.tidal.playlist.CiderButtons;
import dev.materialtidal.extension.tidal.navbar.ExpressiveCoverPlaybackBus;
import dev.materialtidal.extension.tidal.navbar.ExpressiveCoverShapeViews;
import dev.materialtidal.extension.tidal.playlist.ExpressiveMediaStyleKit;
import dev.materialtidal.extension.tidal.playlist.ExpressiveMediaStyleKit.ExpressivePalette;
import dev.materialtidal.extension.tidal.playlist.ExpressiveMediaStyleKit.PaletteTransitionController;
import dev.materialtidal.extension.tidal.playlist.ExpressiveMediaStyleKit.ToolbarScrimDrawable;
import dev.materialtidal.extension.tidal.playlist.ExpressivePlaylistBridge;
import dev.materialtidal.extension.tidal.playlist.ExpressivePlaylistFadeOverlay;
import dev.materialtidal.extension.tidal.theme.MaterialYouColorEngine;
import dev.materialtidal.extension.tidal.theme.MaterialYouConfig;

/**
 * Coordinates Monet surfaces, FadingToolbar / standard Toolbar morphing, scroll parallax,
 * and safe square-artwork / clean-track-row polish across TIDAL Dynamic Pages
 * (Album, Artist, Contributor, Mix).
 */
final class ExpressiveDynamicPageController {

    private static final WeakHashMap<Object, ExpressiveDynamicPageController> BY_FRAGMENT = new WeakHashMap<>();
    private static final WeakHashMap<View, ExpressiveDynamicPageController> BY_TOOLBAR = new WeakHashMap<>();
    private static final WeakHashMap<View, ExpressiveDynamicPageController> BY_RV = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> STYLED_CHILD_ROWS = new WeakHashMap<>();

    private final Context context;
    private final float density;
    private final View rootView;
    private final ExpressivePalette palette;
    private ExpressivePalette activeHeaderPalette;

    private final int idArtwork;
    private final int idArtistName;
    private final int idOptions;
    private final int idPlaybackFirst;
    private final int idPlaybackSecond;
    private final int idTitle;
    private final int idSubTitle;
    private final int idSecondaryGuide;
    private final int idFavoriteButton;
    private final int idDownloadButton;
    private final int idShareButton;
    private final int idIcon;
    private final int idText;
    private final int idRadialGradient;
    private final int idDlRadialGradient;
    private final int idDlIconState;
    private final int idDlProgressBar;
    private final int idDlText;
    private final int idPlayButton;
    private final int idAppBarLayout;
    private final int idHeaderContainer;
    private final int idRoleFilterRv;

    private RecyclerView recyclerView;
    private RecyclerView roleFilterRecyclerView;
    private ViewGroup toolbar;
    private ProgressBar progressBar;
    private boolean isFadingToolbar;

    private ColorDrawable toolbarBgDrawable;
    private dev.materialtidal.extension.tidal.theme.ExpressiveBlurKit.ExpressiveToolbarBlurView toolbarBlurView;
    private final List<ToolbarScrimDrawable> toolbarScrims = new ArrayList<>();
    private float lastCollapseFraction;
    private boolean destroyed;

    private WeakReference<ExpressiveAlbumHeaderController> albumHeaderRef;
    private WeakReference<ExpressiveArtistHeaderController> artistHeaderRef;
    private WeakReference<MixHeaderController> mixHeaderRef;

    static void onViewCreated(Object fragment, View rootView) {
        if (fragment == null || rootView == null) {
            return;
        }
        if (!MaterialYouConfig.isMaterialYouEnabled()) {
            return;
        }
        ExpressiveDynamicPageController prev = BY_FRAGMENT.remove(fragment);
        if (prev != null) {
            prev.onDestroy();
        }
        ExpressiveDynamicPageController controller = new ExpressiveDynamicPageController(
                rootView, dev.materialtidal.extension.tidal.playlist.CiderTapColor.pageKey(fragment));
        BY_FRAGMENT.put(fragment, controller);
    }

    static void onDestroyView(Object fragment) {
        if (fragment == null) {
            return;
        }
        ExpressiveDynamicPageController controller = BY_FRAGMENT.remove(fragment);
        if (controller != null) {
            controller.onDestroy();
        }
    }

    static ExpressiveDynamicPageController findForDescendant(View view) {
        View cur = view;
        while (cur != null) {
            if (cur instanceof RecyclerView) {
                ExpressiveDynamicPageController c = BY_RV.get(cur);
                if (c != null) {
                    return c;
                }
            }
            if (cur.getParent() instanceof View) {
                cur = (View) cur.getParent();
            } else {
                break;
            }
        }
        return null;
    }

    static void onFadingToolbarInit(View fadingToolbar) {
        if (fadingToolbar == null) {
            return;
        }
        ExpressiveDynamicPageController existing = BY_TOOLBAR.get(fadingToolbar);
        if (existing != null && !existing.destroyed) {
            existing.applyToolbarDefaults();
        }
    }

    static void onFadingToolbarAlphaUpdated(View fadingToolbar, float alphaFraction) {
        if (fadingToolbar == null) {
            return;
        }
        ExpressiveDynamicPageController controller = BY_TOOLBAR.get(fadingToolbar);
        if (controller != null && !controller.destroyed) {
            controller.onToolbarCollapseUpdated(ExpressiveMediaStyleKit.clamp01(alphaFraction));
        }
    }

    private final String pageKey;
    private final dev.materialtidal.extension.tidal.playlist.CiderPageTop pageTop =
            new dev.materialtidal.extension.tidal.playlist.CiderPageTop();

    private ExpressiveDynamicPageController(View rootView, String pageKey) {
        this.rootView = rootView;
        this.pageKey = pageKey;
        this.context = rootView.getContext();
        this.density = context.getResources().getDisplayMetrics().density;
        int start = dev.materialtidal.extension.tidal.playlist.CiderTapColor.startAccent(pageKey);
        this.palette = start != 0
                ? ExpressiveMediaStyleKit.ciderPageOf(start)
                : ExpressiveMediaStyleKit.buildMonetPalette();
        this.activeHeaderPalette = this.palette;

        idArtwork = ExpressiveMediaStyleKit.getId(context, "artwork");
        idArtistName = ExpressiveMediaStyleKit.getId(context, "artistName");
        idOptions = ExpressiveMediaStyleKit.getId(context, "options");
        idPlaybackFirst = ExpressiveMediaStyleKit.getId(context, "playbackControlButtonFirst");
        idPlaybackSecond = ExpressiveMediaStyleKit.getId(context, "playbackControlButtonSecond");
        idTitle = ExpressiveMediaStyleKit.getId(context, "title");
        idSubTitle = ExpressiveMediaStyleKit.getId(context, "subTitle");
        idSecondaryGuide = ExpressiveMediaStyleKit.getId(context, "secondaryButtonsGuide");
        idFavoriteButton = ExpressiveMediaStyleKit.getId(context, "favoriteButton");
        idDownloadButton = ExpressiveMediaStyleKit.getId(context, "downloadButton");
        idShareButton = ExpressiveMediaStyleKit.getId(context, "shareButton");
        idIcon = ExpressiveMediaStyleKit.getId(context, "icon");
        idText = ExpressiveMediaStyleKit.getId(context, "text");
        idRadialGradient = ExpressiveMediaStyleKit.getId(context, "radialGradient");
        idDlRadialGradient = ExpressiveMediaStyleKit.getId(context, "downloadSecondaryActionButton_radialGradient");
        idDlIconState = ExpressiveMediaStyleKit.getId(context, "downloadSecondaryActionButton_iconDownloadState");
        idDlProgressBar = ExpressiveMediaStyleKit.getId(context, "downloadSecondaryActionButton_progressBar");
        idDlText = ExpressiveMediaStyleKit.getId(context, "downloadSecondaryActionButton_text");
        idPlayButton = ExpressiveMediaStyleKit.getId(context, "playButton");
        idAppBarLayout = ExpressiveMediaStyleKit.getId(context, "appBarLayout");
        idHeaderContainer = ExpressiveMediaStyleKit.getId(context, "headerContainer");
        idRoleFilterRv = ExpressiveMediaStyleKit.getId(context, "roleCategoryFilterRecyclerView");

        bindViews();
        applyExpressivePageStyle();
    }

    private void bindViews() {
        View rv = ExpressiveMediaStyleKit.findView(rootView, ExpressiveMediaStyleKit.getId(context, "recyclerView"));
        if (rv instanceof RecyclerView) {
            recyclerView = (RecyclerView) rv;
            BY_RV.put(recyclerView, this);
        }
        View roleRv = idRoleFilterRv != 0 ? ExpressiveMediaStyleKit.findView(rootView, idRoleFilterRv) : null;
        if (roleRv instanceof RecyclerView) {
            roleFilterRecyclerView = (RecyclerView) roleRv;
        }
        View tb = ExpressiveMediaStyleKit.findView(rootView, ExpressiveMediaStyleKit.getId(context, "toolbar"));
        if (tb instanceof ViewGroup) {
            toolbar = (ViewGroup) tb;
            isFadingToolbar = toolbar.getClass().getName().endsWith(".FadingToolbar");
            BY_TOOLBAR.put(toolbar, this);
        }
        View pb = ExpressiveMediaStyleKit.findView(rootView, ExpressiveMediaStyleKit.getId(context, "progressBar"));
        if (pb instanceof ProgressBar) {
            progressBar = (ProgressBar) pb;
        }
    }

    private void applyExpressivePageStyle() {
        rootView.setBackgroundColor(palette.surfaceBase);
        if (progressBar != null) {
            progressBar.setIndeterminateTintList(ColorStateList.valueOf(palette.primaryAccent));
        }

        styleContributorHeaderIfPresent();

        if (recyclerView != null) {
            recyclerView.setBackgroundColor(palette.surfaceBase);
            recyclerView.setClipToPadding(false);
            recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(RecyclerView rv, int dx, int dy) {
                    if (destroyed) {
                        return;
                    }
                    int scrollY = computeHeaderScrollY(rv);
                    int toolbarH = toolbar != null ? toolbar.getHeight() : 0;
                    ExpressiveAlbumHeaderController album = albumHeaderRef != null ? albumHeaderRef.get() : null;
                    if (album != null) {
                        album.onScrollUpdated(scrollY, toolbarH);
                    }
                    ExpressiveArtistHeaderController artist = artistHeaderRef != null ? artistHeaderRef.get() : null;
                    if (artist != null) {
                        artist.onScrollUpdated(scrollY);
                    }
                    MixHeaderController mix = mixHeaderRef != null ? mixHeaderRef.get() : null;
                    if (mix != null) {
                        mix.onScrollUpdated(scrollY);
                    }
                    int heroH = resolveActiveHeaderHeroHeightPx();
                    if (isFadingToolbar && heroH > 0) {
                        float collapse = ExpressiveMediaStyleKit.computeHeaderCollapseFraction(
                                scrollY, heroH, toolbarH, density);
                        onToolbarCollapseUpdated(collapse);
                    }
                }
            });
            recyclerView.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
                @Override
                public void onChildViewAttachedToWindow(View child) {
                    if (!destroyed && child != null) {
                        styleRecyclerChild(child);
                        MaterialYouColorEngine.adaptSubtreeForLightMode(child);
                    }
                }

                @Override
                public void onChildViewDetachedFromWindow(View child) {
                }
            });
        }

        if (recyclerView != null && MaterialYouConfig.isCiderLook()) {
            // TIDAL fills a row again when its song starts or stops; put our look back before it is seen
            final RecyclerView rows = recyclerView;
            rows.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    if (destroyed) {
                        if (rows.getViewTreeObserver().isAlive()) {
                            rows.getViewTreeObserver().removeOnPreDrawListener(this);
                        }
                        return true;
                    }
                    if (ciderAlbum()) {
                        keepCiderRows(rows);
                    }
                    return true;
                }
            });
        }

        applyToolbarDefaults();
        if (toolbar != null) {
            if (isFadingToolbar) {
                ExpressiveMediaStyleKit.attachToolbarChromeAutoRefresh(toolbar, () -> {
                    if (!destroyed) {
                        refreshToolbarStyling();
                    }
                });
            }
            toolbar.post(() -> {
                if (!destroyed) {
                    refreshToolbarStyling();
                }
            });
        }
    }

    private void applyToolbarDefaults() {
        if (toolbar == null || destroyed) {
            return;
        }
        toolbar.setElevation(0f);
        if (isFadingToolbar) {
            toolbarBgDrawable = new ColorDrawable(palette.surfaceBase);
            toolbarBgDrawable.setAlpha(0);
            toolbar.setBackground(toolbarBgDrawable);
            attachToolbarBlurView();
        } else {
            toolbar.setBackgroundColor(palette.surfaceBase);
        }
        refreshToolbarStyling();
    }

    private void attachToolbarBlurView() {
        if (toolbar == null || !(toolbar.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup parent = (ViewGroup) toolbar.getParent();
        if (toolbarBlurView == null) {
            toolbarBlurView = new dev.materialtidal.extension.tidal.theme.ExpressiveBlurKit
                    .ExpressiveToolbarBlurView(toolbar.getContext());
            int insertIdx = Math.max(0, parent.indexOfChild(toolbar));
            parent.addView(toolbarBlurView, insertIdx,
                    ExpressiveMediaStyleKit.createToolbarBlurLayoutParams(parent, toolbar));
        }
        toolbarBlurView.attach(parent, toolbar, recyclerView);
        ExpressivePalette cur = currentPalette();
        float bgFrac = ExpressiveMediaStyleKit.smoothstep(0.52f, 0.94f, lastCollapseFraction);
        boolean useBlur = ExpressiveMediaStyleKit.isToolbarBlurActive();
        toolbarBlurView.updateAppearance(useBlur ? bgFrac : 0f, cur.surfaceBase);
    }

    private ExpressivePalette currentPalette() {
        return activeHeaderPalette != null ? activeHeaderPalette : palette;
    }

    private int resolveActiveHeaderHeroHeightPx() {
        ExpressiveAlbumHeaderController album = albumHeaderRef != null ? albumHeaderRef.get() : null;
        if (album != null && album.getHeroCoverHeightPx() > 0) {
            return album.getHeroCoverHeightPx();
        }
        ExpressiveArtistHeaderController artist = artistHeaderRef != null ? artistHeaderRef.get() : null;
        if (artist != null && artist.getHeroCoverHeightPx() > 0) {
            return artist.getHeroCoverHeightPx();
        }
        return 0;
    }

    private void refreshToolbarStyling() {
        if (toolbar == null || destroyed) {
            return;
        }
        ExpressivePalette cur = currentPalette();
        if (isFadingToolbar) {
            ExpressiveMediaStyleKit.styleToolbarChrome(toolbar, toolbarScrims, lastCollapseFraction, cur, density);
            applyToolbarVisuals(lastCollapseFraction, cur);
        } else {
            ExpressiveMediaStyleKit.tintToolbarMenuAndNav(toolbar, cur.onSurface);
            for (int i = 0; i < toolbar.getChildCount(); i++) {
                View child = toolbar.getChildAt(i);
                if (child instanceof TextView) {
                    TextView tv = (TextView) child;
                    tv.setTextColor(cur.onSurface);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
                    tv.setTypeface(tv.getTypeface(), Typeface.BOLD);
                }
            }
        }
    }

    private void applyToolbarVisuals(float collapse, ExpressivePalette cur) {
        ExpressiveMediaStyleKit.applyCollapsingToolbarVisuals(
                toolbar, toolbarBgDrawable, toolbarBlurView, toolbarScrims,
                null, collapse, cur, density);
        if (!MaterialYouConfig.isCiderLook() || !(rootView instanceof ViewGroup)) {
            return;
        }
        ExpressiveAlbumHeaderController album = albumHeaderRef != null ? albumHeaderRef.get() : null;
        ExpressiveArtistHeaderController artist = artistHeaderRef != null ? artistHeaderRef.get() : null;
        View title = album != null ? album.getTitleView() : (artist != null ? artist.getTitleView() : null);
        if (title == null) {
            return;
        }
        if (toolbarBlurView != null) {
            toolbarBlurView.updateAppearance(0f, cur.surfaceBase);
        }
        View first = recyclerView != null && recyclerView.getChildCount() > 0 ? recyclerView.getChildAt(0) : null;
        boolean scrolled = first != null && recyclerView.getChildAdapterPosition(first) > 0;
        pageTop.update((ViewGroup) rootView, toolbar, null, toolbarBgDrawable, title, scrolled,
                cur.surfaceBase, cur.onSurface, density);
    }

    private void onToolbarCollapseUpdated(float incomingAlphaFraction) {
        if (toolbar == null) {
            return;
        }
        int heroH = resolveActiveHeaderHeroHeightPx();
        float collapse;
        if (heroH > 0 && recyclerView != null) {
            // Ignore Lo6g$a's fixed 200px ramp (~66dp) when an expressive hero header is active.
            int scrollY = computeHeaderScrollY(recyclerView);
            collapse = ExpressiveMediaStyleKit.computeHeaderCollapseFraction(
                    scrollY, heroH, toolbar.getHeight(), density);
        } else {
            collapse = ExpressiveMediaStyleKit.clamp01(incomingAlphaFraction);
        }
        this.lastCollapseFraction = collapse;
        ExpressivePalette cur = currentPalette();
        applyToolbarVisuals(collapse, cur);
        if (toolbarScrims.isEmpty()) {
            ExpressiveMediaStyleKit.styleToolbarChrome(toolbar, toolbarScrims, collapse, cur, density);
        }
    }

    void syncHeaderAndToolbarState(ExpressivePalette headerPalette, int heroCoverHeightPx) {
        if (destroyed) {
            return;
        }
        if (recyclerView != null && recyclerView.getPaddingTop() != 0) {
            recyclerView.setPadding(
                    recyclerView.getPaddingLeft(),
                    0,
                    recyclerView.getPaddingRight(),
                    recyclerView.getPaddingBottom());
        }
        if (headerPalette != null) {
            onHeaderPaletteUpdated(headerPalette);
        } else if (isFadingToolbar && heroCoverHeightPx > 0 && recyclerView != null) {
            float collapse = ExpressiveMediaStyleKit.computeHeaderCollapseFraction(
                    computeHeaderScrollY(recyclerView), heroCoverHeightPx,
                    toolbar != null ? toolbar.getHeight() : 0, density);
            onToolbarCollapseUpdated(collapse);
        }
    }

    void onHeaderPaletteUpdated(ExpressivePalette headerPalette) {
        if (destroyed || headerPalette == null) {
            return;
        }
        this.activeHeaderPalette = headerPalette;
        ExpressiveAlbumHeaderController colored = albumHeaderRef != null ? albumHeaderRef.get() : null;
        if (colored != null) {
            dev.materialtidal.extension.tidal.playlist.CiderTapColor.remember(pageKey, colored.getCiderAccent());
        }
        rootView.setBackgroundColor(headerPalette.surfaceBase);
        if (recyclerView != null) {
            recyclerView.setBackgroundColor(headerPalette.surfaceBase);
        }
        if (progressBar != null) {
            progressBar.setIndeterminateTintList(ColorStateList.valueOf(headerPalette.primaryAccent));
        }
        int heroH = resolveActiveHeaderHeroHeightPx();
        if (isFadingToolbar && heroH > 0 && recyclerView != null) {
            lastCollapseFraction = ExpressiveMediaStyleKit.computeHeaderCollapseFraction(
                    computeHeaderScrollY(recyclerView), heroH,
                    toolbar != null ? toolbar.getHeight() : 0, density);
        }
        refreshToolbarStyling();
        if (recyclerView != null && ciderAlbum()) {
            for (int i = 0; i < recyclerView.getChildCount(); i++) {
                View child = recyclerView.getChildAt(i);
                if (ExpressiveMediaStyleKit.findView(child, idOptions) != null) styleCiderTrackRow(child);
            }
        } else if (recyclerView != null && MaterialYouConfig.isPlaylistTrackRowPolishEnabled()) {
            for (int i = 0; i < recyclerView.getChildCount(); i++) {
                View child = recyclerView.getChildAt(i);
                View opts = ExpressiveMediaStyleKit.findView(child, idOptions);
                if (opts != null) {
                    ExpressiveMediaStyleKit.styleCleanTrackRow(
                            child, headerPalette, density, idArtwork, idArtistName, idOptions);
                }
            }
        }
    }

    private int computeHeaderScrollY(RecyclerView rv) {
        if (rv == null || rv.getChildCount() == 0) {
            return 0;
        }
        View first = rv.getChildAt(0);
        int pos = rv.getChildAdapterPosition(first);
        // No position yet (row just being attached): the first row can only be the header
        if (pos <= 0) {
            return Math.max(0, -first.getTop() + rv.getPaddingTop());
        }
        int offset = rv.computeVerticalScrollOffset();
        return Math.max(1000, offset);
    }

    private void styleRecyclerChild(View child) {
        ExpressiveAlbumHeaderController album = ExpressiveAlbumHeaderController.findForItemView(child);
        if (album != null) {
            attachAlbumHeader(album);
            int toolbarH = toolbar != null ? toolbar.getHeight() : 0;
            album.onScrollUpdated(computeHeaderScrollY(recyclerView), toolbarH);
            syncHeaderAndToolbarState(album.getActivePalette(), album.getHeroCoverHeightPx());
            return;
        }
        ExpressiveArtistHeaderController artist = ExpressiveArtistHeaderController.findForItemView(child);
        if (artist != null) {
            attachArtistHeader(artist);
            artist.onScrollUpdated(computeHeaderScrollY(recyclerView));
            return;
        }

        if (isMixHeaderChild(child)) {
            styleMixHeader(child);
            return;
        }

        if (isGenreHeaderChild(child)) {
            styleGenreHeader(child);
            return;
        }

        View opts = ExpressiveMediaStyleKit.findView(child, idOptions);
        View art = ExpressiveMediaStyleKit.findView(child, idArtwork);
        if (art != null) {
            if (MaterialYouConfig.isExpressiveCoverShapesEnabled()) {
                if (opts != null) {
                    ExpressiveCoverShapeViews.attachTrackCover(art, child, idTitle, idArtistName, density);
                } else {
                    ExpressiveCoverShapeViews.attachCollectionCover(art, child, idTitle, density);
                }
            } else {
                ExpressiveMediaStyleKit.setShapeableImageCornerRadiusIfSquare(
                        art, ExpressiveMediaStyleKit.dpf(density, 12f), density);
            }
        }

        // Apply clean row polish (rounded ripple, subtle metadata tint) only to media track rows;
        // leave title text colors untouched so TIDAL's default active-track highlight remains native.
        ExpressivePalette cur = currentPalette();
        if (opts != null && ciderAlbum()) {
            styleCiderTrackRow(child);
        } else if (opts != null && MaterialYouConfig.isPlaylistTrackRowPolishEnabled()) {
            ExpressiveMediaStyleKit.styleCleanTrackRow(
                    child,
                    cur,
                    density,
                    idArtwork,
                    idArtistName,
                    idOptions
            );
        } else if (!Boolean.TRUE.equals(STYLED_CHILD_ROWS.get(child)) && child.isClickable()) {
            STYLED_CHILD_ROWS.put(child, Boolean.TRUE);
            if (child.getForeground() == null && child.getBackground() == null) {
                GradientDrawable mask = new GradientDrawable();
                mask.setShape(GradientDrawable.RECTANGLE);
                mask.setCornerRadius(ExpressiveMediaStyleKit.dpf(density, 16f));
                mask.setColor(0xFFFFFFFF);
                child.setForeground(new android.graphics.drawable.RippleDrawable(
                        ColorStateList.valueOf(MaterialYouColorEngine.withAlpha(cur.primaryAccent, 0x26)),
                        null,
                        mask
                ));
            }
        }
    }

    private boolean ciderAlbum() {
        ExpressiveAlbumHeaderController a = albumHeaderRef != null ? albumHeaderRef.get() : null;
        return a != null && a.isCiderStyle();
    }

    private final WeakHashMap<View, android.graphics.drawable.Drawable> ciderCards = new WeakHashMap<>();
    private final WeakHashMap<View, Integer> ciderRowPos = new WeakHashMap<>();

    private void keepCiderRows(RecyclerView rows) {
        int tone = ExpressiveMediaStyleKit.ciderPlayingTone(currentPalette().surfaceBase);
        for (int i = 0; i < rows.getChildCount(); i++) {
            View row = rows.getChildAt(i);
            android.graphics.drawable.Drawable card = ciderCards.get(row);
            if (card == null && ExpressiveMediaStyleKit.findView(row, idOptions) == null) {
                continue;
            }
            Integer was = ciderRowPos.get(row);
            int pos = rows.getChildAdapterPosition(row);
            View title = ExpressiveMediaStyleKit.findView(row, idTitle);
            int c = title instanceof TextView ? ((TextView) title).getCurrentTextColor() : 0xFFFFFFFF;
            if (card == null || row.getBackground() != card || (pos >= 0 && (was == null || was != pos))
                    || (c != 0xFFFFFFFF && c != tone)) {
                styleCiderTrackRow(row);
            }
        }
    }

    /** Cider album rows: no card, number dimmed, title white, artist only when it differs. */
    private void styleCiderTrackRow(View row) {
        ExpressiveAlbumHeaderController a = albumHeaderRef != null ? albumHeaderRef.get() : null;
        String albumArtist = a != null ? a.getArtistText() : "";
        STYLED_CHILD_ROWS.put(row, Boolean.TRUE);
        // One rounded card around the whole list: only its first and last row have round corners
        int pos = recyclerView != null ? recyclerView.getChildAdapterPosition(row) : -1;
        boolean first = !isSameRowType(pos, pos - 1);
        boolean last = !isSameRowType(pos, pos + 1);
        float r = ExpressiveMediaStyleKit.dpf(density, 20f);
        float t = first ? r : 0f;
        float b = last ? r : 0f;
        float[] radii = {t, t, t, t, b, b, b, b};
        int side = ExpressiveMediaStyleKit.dp(density, 12f);
        GradientDrawable card = new GradientDrawable();
        card.setCornerRadii(radii);
        card.setColor(0x14FFFFFF);
        android.graphics.drawable.Drawable shown = new android.graphics.drawable.InsetDrawable(card, side, 0, side, 0);
        row.setBackground(shown);
        ciderCards.put(row, shown);
        ciderRowPos.put(row, pos);
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadii(radii);
        mask.setColor(0xFFFFFFFF);
        row.setForeground(new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), null,
                new android.graphics.drawable.InsetDrawable(mask, side, 0, side, 0)));
        // The background's insets become padding, which keeps number and menu inside the card
        row.setPadding(side, 0, side, 0);
        tintCiderRow(row, albumArtist);
        layoutCiderTrackRow(row);
        CiderRowDuration.apply(row, idOptions, CiderRowDuration.read(recyclerView, pos), density);
    }

    /** Cider's row: 52dp tall, number centred at 34dp, title from 57dp, everything on one line. */
    private void layoutCiderTrackRow(View row) {
        View artist = ExpressiveMediaStyleKit.findView(row, idArtistName);
        boolean oneLine = artist == null || artist.getVisibility() == View.GONE;
        View gap = ExpressiveMediaStyleKit.findView(row, ExpressiveMediaStyleKit.getId(context, "textSpace"));
        if (gap != null) gap.setVisibility(oneLine ? View.GONE : View.INVISIBLE);
        View title = ExpressiveMediaStyleKit.findView(row, idTitle);
        if (title != null && title.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) title.getLayoutParams();
            int bottom = oneLine ? 0 : ExpressiveMediaStyleKit.dp(density, 2f);
            if (lp.bottomMargin != bottom) {
                lp.bottomMargin = bottom;
                title.setLayoutParams(lp);
            }
        }
        View number = ExpressiveMediaStyleKit.findView(row, ExpressiveMediaStyleKit.getId(context, "number"));
        if (number != null && number.getVisibility() == View.VISIBLE) {
            int w = ExpressiveMediaStyleKit.dp(density, 45f);
            setWidth(number, w);
            View art = ExpressiveMediaStyleKit.findView(row, idArtwork);
            if (art != null && art.getVisibility() != View.VISIBLE) setWidth(art, w);
        }
        ViewGroup.LayoutParams lp = row.getLayoutParams();
        int h = ExpressiveMediaStyleKit.dp(density, oneLine ? 52f : 60f);
        row.setMinimumHeight(0);
        if (lp != null && lp.height != h) {
            lp.height = h;
            row.setLayoutParams(lp);
        }
    }

    private static void setWidth(View v, int w) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null && lp.width != w) {
            lp.width = w;
            v.setLayoutParams(lp);
        }
    }

    private boolean isSameRowType(int pos, int other) {
        RecyclerView.Adapter<?> a = recyclerView != null ? recyclerView.getAdapter() : null;
        if (a == null || pos < 0 || other < 0 || other >= a.getItemCount()) return false;
        return a.getItemViewType(pos) == a.getItemViewType(other);
    }

    private void tintCiderRow(View v, String albumArtist) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            int id = tv.getId();
            if (id == idTitle) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
                int c = tv.getCurrentTextColor();
                // keep TIDAL's highlight for the playing track, otherwise white
                float[] hsv = new float[3];
                android.graphics.Color.colorToHSV(c, hsv);
                tv.setTextColor(hsv[1] < 0.25f ? 0xFFFFFFFF
                        : ExpressiveMediaStyleKit.ciderPlayingTone(currentPalette().surfaceBase));
            } else if (id == idArtistName) {
                String t = tv.getText() != null ? tv.getText().toString().trim() : "";
                boolean same = !albumArtist.isEmpty() && t.equalsIgnoreCase(albumArtist);
                tv.setVisibility(same ? View.GONE : View.VISIBLE);
                tv.setTextColor(0x99FFFFFF);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            } else {
                tv.setTextColor(0x80FFFFFF);
            }
            return;
        }
        if (v instanceof ImageView && v.getId() == idOptions) {
            ((ImageView) v).setImageTintList(ColorStateList.valueOf(0xB3FFFFFF));
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (g.getBackground() instanceof GradientDrawable || g.getBackground() instanceof ColorDrawable) {
                g.setBackground(null);
            }
            for (int i = 0; i < g.getChildCount(); i++) tintCiderRow(g.getChildAt(i), albumArtist);
        }
    }

    void attachAlbumHeader(ExpressiveAlbumHeaderController header) {
        this.albumHeaderRef = new WeakReference<>(header);
        // The header is bound before it is in the page, so it learns about the page here
        header.setPageController(this);
    }

    void attachArtistHeader(ExpressiveArtistHeaderController header) {
        this.artistHeaderRef = new WeakReference<>(header);
        header.setPageController(this);
    }

    private boolean isMixHeaderChild(View child) {
        if (child == null || idPlaybackFirst == 0 || idSubTitle == 0) {
            return false;
        }
        return ExpressiveMediaStyleKit.findView(child, idPlaybackFirst) != null
                && ExpressiveMediaStyleKit.findView(child, idSubTitle) != null
                && (idSecondaryGuide == 0 || ExpressiveMediaStyleKit.findView(child, idSecondaryGuide) != null);
    }

    private void styleMixHeader(View header) {
        MixHeaderController mix = mixHeaderRef != null ? mixHeaderRef.get() : null;
        if (mix == null || mix.header != header || mix.mixDestroyed) {
            if (mix != null) {
                mix.onDestroy();
            }
            mix = new MixHeaderController(header);
            mixHeaderRef = new WeakReference<>(mix);
        }
        mix.onBind();
        mix.onScrollUpdated(computeHeaderScrollY(recyclerView));
    }

    private boolean isGenreHeaderChild(View child) {
        if (child == null || idPlayButton == 0) {
            return false;
        }
        View playBtn = ExpressiveMediaStyleKit.findView(child, idPlayButton);
        return playBtn != null && playBtn.getClass().getName().endsWith(".IconAndTextButton");
    }

    private void styleGenreHeader(View header) {
        header.setBackgroundColor(palette.surfaceBase);
        View playBtn = ExpressiveMediaStyleKit.findView(header, idPlayButton);
        if (playBtn != null) {
            ExpressiveMediaStyleKit.stylePrimaryPillButton(playBtn, true, palette, density, idIcon, idText);
            ExpressiveMediaStyleKit.attachSpringPressEffect(playBtn);
            playBtn.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
        }
        if (header instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) header;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c instanceof TextView && c != playBtn) {
                    TextView tv = (TextView) c;
                    boolean isSub = tv.getId() == idSubTitle;
                    tv.setTextColor(isSub ? palette.onSurfaceVariant : palette.onSurface);
                    tv.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
                }
            }
        }
    }

    private void styleContributorHeaderIfPresent() {
        View appBar = idAppBarLayout != 0 ? ExpressiveMediaStyleKit.findView(rootView, idAppBarLayout) : null;
        if (appBar != null) {
            appBar.setBackgroundColor(palette.surfaceBase);
            appBar.setElevation(0f);
        }
        View headerContainer = idHeaderContainer != 0
                ? ExpressiveMediaStyleKit.findView(rootView, idHeaderContainer)
                : null;
        if (headerContainer != null) {
            headerContainer.setBackgroundColor(palette.surfaceBase);
            View art = idArtwork != 0 ? ExpressiveMediaStyleKit.findView(headerContainer, idArtwork) : null;
            if (art instanceof ImageView) {
                boolean light = MaterialYouColorEngine.isLightMode(context);
                GradientDrawable overlay = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{
                                MaterialYouColorEngine.withAlpha(palette.surfaceBase, light ? 0x60 : 0x45),
                                MaterialYouColorEngine.withAlpha(palette.surfaceBase, light ? 0x30 : 0x20),
                                MaterialYouColorEngine.withAlpha(palette.surfaceBase, light ? 0xD8 : 0xC8),
                                palette.surfaceBase
                        });
                art.setBackgroundColor(palette.surfaceBase);
                art.setForeground(overlay);
                art.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
            }
            if (headerContainer instanceof ViewGroup) {
                tintNonToolbarTextViews((ViewGroup) headerContainer);
            }
        }
        if (roleFilterRecyclerView != null) {
            roleFilterRecyclerView.setBackgroundColor(palette.surfaceBase);
            roleFilterRecyclerView.setClipToPadding(false);
            roleFilterRecyclerView.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
                @Override
                public void onChildViewAttachedToWindow(View child) {
                    if (!destroyed && child != null) {
                        styleRoleFilterChip(child);
                    }
                }

                @Override
                public void onChildViewDetachedFromWindow(View child) {
                }
            });
            for (int i = 0; i < roleFilterRecyclerView.getChildCount(); i++) {
                styleRoleFilterChip(roleFilterRecyclerView.getChildAt(i));
            }
        }
    }

    private void tintNonToolbarTextViews(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c == null || c == toolbar) {
                continue;
            }
            if (c instanceof TextView) {
                TextView tv = (TextView) c;
                tv.setTextColor(tv.getId() == idSubTitle ? palette.onSurfaceVariant : palette.onSurface);
                tv.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
            } else if (c instanceof ViewGroup) {
                tintNonToolbarTextViews((ViewGroup) c);
            }
        }
    }

    private void styleRoleFilterChip(final View chip) {
        if (chip == null) {
            return;
        }
        applyRoleFilterChipState(chip);
        ExpressiveMediaStyleKit.attachSpringPressEffect(chip);
        if (!Boolean.TRUE.equals(STYLED_CHILD_ROWS.get(chip))) {
            STYLED_CHILD_ROWS.put(chip, Boolean.TRUE);
            chip.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (!destroyed) {
                    applyRoleFilterChipState(chip);
                }
            });
        }
    }

    private void applyRoleFilterChipState(View chip) {
        boolean selected = chip.isSelected() || chip.isActivated();
        float radius = ExpressiveMediaStyleKit.dpf(density, 1000f);
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.RECTANGLE);
        fill.setCornerRadius(radius);
        if (selected) {
            fill.setColor(palette.primaryAccent);
        } else {
            fill.setColor(palette.surfaceContainer);
            fill.setStroke(
                    Math.max(1, ExpressiveMediaStyleKit.dp(density, 1f)),
                    MaterialYouColorEngine.withAlpha(palette.outlineVariant, 0x80));
        }
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(radius);
        mask.setColor(0xFFFFFFFF);
        int rippleColor = selected
                ? MaterialYouColorEngine.withAlpha(palette.onPrimary, 0x26)
                : MaterialYouColorEngine.withAlpha(palette.primaryAccent, 0x2E);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), fill, mask));
        chip.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);

        int fg = selected ? palette.onPrimary : palette.onSurfaceVariant;
        if (chip instanceof TextView) {
            TextView tv = (TextView) chip;
            tv.setTextColor(fg);
            tv.setTypeface(tv.getTypeface(), selected ? Typeface.BOLD : Typeface.NORMAL);
            tv.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
        } else if (chip instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) chip;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c instanceof TextView) {
                    TextView tv = (TextView) c;
                    tv.setTextColor(fg);
                    tv.setTypeface(tv.getTypeface(), selected ? Typeface.BOLD : Typeface.NORMAL);
                    tv.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
                }
            }
        }
    }

    private final class MixHeaderController implements ExpressivePlaylistBridge.AccentProvider {
        final View header;
        final PaletteTransitionController paletteCtrl = new PaletteTransitionController(this::syncColors);
        final ExpressivePalette activePalette = paletteCtrl.active;
        final WeakHashMap<View, Integer> secondaryStates = new WeakHashMap<>();

        ImageView artView;
        TextView titleView;
        TextView subTitleView;
        View playBtn;
        View shuffleBtn;
        View dlBtn;
        View favBtn;
        View shareBtn;
        final List<View> extraSecondaryBtns = new ArrayList<>();
        ExpressivePlaylistFadeOverlay fadeOverlay;
        int heroCoverHeightPx;
        boolean overlayAdded;
        boolean mixDestroyed;

        MixHeaderController(View header) {
            if (MaterialYouConfig.isCiderLook()) paletteCtrl.startCiderPage(
                    dev.materialtidal.extension.tidal.playlist.CiderTapColor.startAccent(pageKey));
            this.header = header;
            bind();
            setupOverlay();
            registerSecondaryCallbacks();
        }

        private void bind() {
            View art = ExpressiveMediaStyleKit.findView(header, idArtwork);
            if (art instanceof ImageView) {
                artView = (ImageView) art;
            }
            View title = ExpressiveMediaStyleKit.findView(header, idTitle);
            if (title instanceof TextView) {
                titleView = (TextView) title;
            }
            View sub = ExpressiveMediaStyleKit.findView(header, idSubTitle);
            if (sub instanceof TextView) {
                subTitleView = (TextView) sub;
            }
            playBtn = ExpressiveMediaStyleKit.findView(header, idPlaybackFirst);
            shuffleBtn = ExpressiveMediaStyleKit.findView(header, idPlaybackSecond);
            dlBtn = ExpressiveMediaStyleKit.findView(header, idDownloadButton);
            favBtn = ExpressiveMediaStyleKit.findView(header, idFavoriteButton);
            shareBtn = ExpressiveMediaStyleKit.findView(header, idShareButton);

            if (header instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) header;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View c = vg.getChildAt(i);
                    if (c != null && c != favBtn && c != dlBtn && c != shareBtn) {
                        String n = c.getClass().getName();
                        if (n.endsWith(".DownloadSecondaryActionButton") || n.endsWith(".SecondaryActionButton")) {
                            extraSecondaryBtns.add(c);
                        }
                    }
                }
            }
        }

        private void setupOverlay() {
            if (overlayAdded || artView == null || !(artView.getParent() instanceof ViewGroup)) {
                return;
            }
            overlayAdded = true;
            ViewGroup parent = (ViewGroup) artView.getParent();
            boolean heroFade = MaterialYouConfig.isCiderLook() || MaterialYouConfig.isPlaylistHeroCoverFadeEnabled();
            float statusInset = ExpressiveMediaStyleKit.resolveStatusBarInsetPx(header, density);
            heroCoverHeightPx = Math.max(ExpressiveMediaStyleKit.dp(density, 280f), artView.getHeight());

            fadeOverlay = new ExpressivePlaylistFadeOverlay(context);
            fadeOverlay.setHeroFadeEnabled(heroFade);
            fadeOverlay.setHeroCoverHeightPx(heroCoverHeightPx);
            fadeOverlay.setStatusBarInsetPx(statusInset);
            fadeOverlay.setColors(activePalette.surfaceBase, activePalette.atmosphericTint);

            int artIdx = parent.indexOfChild(artView);
            int initW = artView.getWidth() > 0 ? artView.getWidth() : ViewGroup.LayoutParams.MATCH_PARENT;
            int initH = artView.getHeight() > 0 ? artView.getHeight() : heroCoverHeightPx;
            parent.addView(fadeOverlay, Math.max(0, artIdx + 1), new ViewGroup.LayoutParams(initW, initH));

            artView.setForeground(null);
            artView.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
            artView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (mixDestroyed || destroyed || fadeOverlay == null) {
                    return;
                }
                int w = r - l;
                int h = b - t;
                if (w > 0 && h > 0) {
                    heroCoverHeightPx = h;
                    ViewGroup.LayoutParams lp = fadeOverlay.getLayoutParams();
                    if (lp != null && (lp.width != w || lp.height != h)) {
                        lp.width = w;
                        lp.height = h;
                        fadeOverlay.setLayoutParams(lp);
                    }
                    fadeOverlay.setTranslationX(l);
                    fadeOverlay.setTranslationY(t);
                    fadeOverlay.setHeroCoverHeightPx(h);
                }
            });

            fadeOverlay.attachArtworkObserver(artView, paletteCtrl::extractFromDrawable);
        }

        private void registerSecondaryCallbacks() {
            Runnable refreshSec = this::syncSecondaryButtons;
            ExpressivePlaylistBridge.registerExternalButton(favBtn, refreshSec);
            ExpressivePlaylistBridge.registerExternalButton(dlBtn, refreshSec);
            ExpressivePlaylistBridge.registerExternalButton(shareBtn, refreshSec);
            for (View extra : extraSecondaryBtns) {
                ExpressivePlaylistBridge.registerExternalButton(extra, refreshSec);
            }
        }

        void onBind() {
            boolean heroFade = MaterialYouConfig.isCiderLook() || MaterialYouConfig.isPlaylistHeroCoverFadeEnabled();
            if (fadeOverlay != null) {
                fadeOverlay.setHeroFadeEnabled(heroFade);
                fadeOverlay.setStatusBarInsetPx(ExpressiveMediaStyleKit.resolveStatusBarInsetPx(header, density));
                fadeOverlay.checkArtworkDrawableChanged();
            }
            Runnable hintAction = () -> {
                if (titleView != null) {
                    CharSequence t = titleView.getText();
                    if (t != null && t.length() > 0) {
                        ExpressiveCoverPlaybackBus.setActiveSourceHint(t.toString());
                    }
                }
            };
            if (playBtn != null) {
                ExpressiveMediaStyleKit.attachSpringPressEffect(playBtn, hintAction);
            }
            if (shuffleBtn != null) {
                ExpressiveMediaStyleKit.attachSpringPressEffect(shuffleBtn, hintAction);
            }
            ExpressivePlaylistBridge.setActiveAccentProvider(this);
            syncColors();
        }

        void onScrollUpdated(int totalScrollY) {
            if (mixDestroyed || destroyed) {
                return;
            }
            int scrollY = Math.max(0, totalScrollY);
            int range = Math.max(1, heroCoverHeightPx - ExpressiveMediaStyleKit.dp(density, 84f));
            float collapse = ExpressiveMediaStyleKit.clamp01(scrollY / (float) range);
            if (artView != null && (MaterialYouConfig.isCiderLook() || MaterialYouConfig.isPlaylistHeroCoverFadeEnabled())) {
                artView.setTranslationY(scrollY * 0.35f);
            }
            if (fadeOverlay != null) {
                fadeOverlay.setCollapseFraction(collapse);
            }
        }

        @Override
        public int getPrimaryAccent() {
            return activePalette.primaryAccent;
        }

        private void syncColors() {
            if (mixDestroyed || destroyed) {
                return;
            }
            header.setBackgroundColor(activePalette.surfaceBase);
            rootView.setBackgroundColor(activePalette.surfaceBase);
            if (recyclerView != null) {
                recyclerView.setBackgroundColor(activePalette.surfaceBase);
            }
            if (fadeOverlay != null) {
                fadeOverlay.setColors(activePalette.surfaceBase, activePalette.atmosphericTint);
            }
            if (titleView != null) {
                titleView.setTextColor(activePalette.onSurface);
                titleView.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
            }
            if (subTitleView != null) {
                subTitleView.setTextColor(activePalette.onSurfaceVariant);
                subTitleView.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
            }
            if (playBtn != null) {
                ExpressiveMediaStyleKit.stylePrimaryPillButton(playBtn, true, activePalette, density, idIcon, idText);
            }
            if (shuffleBtn != null) {
                boolean shufflePrimary = playBtn == null || playBtn.getVisibility() != View.VISIBLE;
                ExpressiveMediaStyleKit.stylePrimaryPillButton(
                        shuffleBtn, shufflePrimary, activePalette, density, idIcon, idText);
            }
            joinCiderButtons();
            syncSecondaryButtons();
            if (toolbarBlurView != null && toolbarBlurView.getVisibility() == View.VISIBLE) {
                float bgFrac = ExpressiveMediaStyleKit.smoothstep(0.52f, 0.94f, lastCollapseFraction);
                toolbarBlurView.updateAppearance(bgFrac, activePalette.surfaceBase);
            }
        }

        private void syncSecondaryButtons() {
            if (mixDestroyed || destroyed) {
                return;
            }
            styleSecondaryView(favBtn, false);
            styleSecondaryView(dlBtn, true);
            styleSecondaryView(shareBtn, false);
            for (View c : extraSecondaryBtns) {
                styleSecondaryView(c, c.getClass().getName().endsWith(".DownloadSecondaryActionButton"));
            }
        }

        /** Cider look: Play and Shuffle meet as one joined control. */
        private void joinCiderButtons() {
            if (!MaterialYouConfig.isCiderLook() || playBtn == null || shuffleBtn == null) return;
            boolean play = playBtn.getVisibility() == View.VISIBLE;
            boolean shuffle = shuffleBtn.getVisibility() == View.VISIBLE;
            if (shuffleBtn.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) shuffleBtn.getLayoutParams();
                int gap = play ? ExpressiveMediaStyleKit.dp(density, 2f) : 0;
                if (lp.getMarginStart() != gap) {
                    lp.setMarginStart(gap);
                    shuffleBtn.setLayoutParams(lp);
                }
            }
            CiderButtons.style(density, idIcon, idText, playBtn,
                    CiderButtons.radii(density, true, !shuffle), 0xFFFFFFFF, 0xFF1D120C, false);
            CiderButtons.style(density, idIcon, idText, shuffleBtn,
                    CiderButtons.radii(density, !play, true), 0x2BFFFFFF, 0xFFFFFFFF, false);
        }

        private void styleSecondaryView(final View btn, final boolean isDownload) {
            if (btn == null) {
                return;
            }
            btn.setTag(MaterialYouColorEngine.TAG_EXPRESSIVE_STYLED, Boolean.TRUE);
            boolean alreadyTracked = secondaryStates.containsKey(btn);
            applySecondaryIfChanged(btn, isDownload);
            if (!alreadyTracked) {
                btn.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                    if (!mixDestroyed && !destroyed) {
                        applySecondaryIfChanged(btn, isDownload);
                    }
                });
            }
        }

        private void applySecondaryIfChanged(View btn, boolean isDownload) {
            Integer pct = isDownload ? ExpressiveMediaStyleKit.getDownloadVisiblePercentage(btn) : null;
            int stateKey = (isDownload
                    ? ((pct != null ? pct : -1) | (btn.isEnabled() ? 0 : 0x400))
                    : ((btn.isSelected() ? 1 : 0) | (btn.isEnabled() ? 0 : 0x400)))
                    ^ (activePalette.primaryAccent & 0xFFFF00);
            Integer prevKey = secondaryStates.get(btn);
            if (prevKey != null && prevKey == stateKey) {
                return;
            }
            secondaryStates.put(btn, stateKey);
            if (isDownload) {
                ExpressiveMediaStyleKit.styleDownloadActionButton(
                        btn, pct, activePalette,
                        idDlRadialGradient, idDlIconState, idDlProgressBar, idDlText);
            } else {
                ExpressiveMediaStyleKit.styleStandardSecondaryButton(
                        btn, btn.isSelected(), btn.isEnabled(), activePalette,
                        idIcon, idText, idRadialGradient);
            }
        }

        void onDestroy() {
            mixDestroyed = true;
            paletteCtrl.destroy();
            if (fadeOverlay != null) {
                fadeOverlay.attachArtworkObserver(null, null);
            }
            ExpressivePlaylistBridge.clearActiveAccentProvider(this);
        }
    }

    private void onDestroy() {
        destroyed = true;
        if (toolbar != null) {
            BY_TOOLBAR.remove(toolbar);
        }
        if (recyclerView != null) {
            BY_RV.remove(recyclerView);
        }
        if (toolbarBlurView != null) {
            toolbarBlurView.release();
            if (toolbarBlurView.getParent() instanceof ViewGroup) {
                ((ViewGroup) toolbarBlurView.getParent()).removeView(toolbarBlurView);
            }
            toolbarBlurView = null;
        }
        toolbarScrims.clear();
        ExpressiveAlbumHeaderController album = albumHeaderRef != null ? albumHeaderRef.get() : null;
        if (album != null) {
            album.onDestroy();
        }
        ExpressiveArtistHeaderController artist = artistHeaderRef != null ? artistHeaderRef.get() : null;
        if (artist != null) {
            artist.onDestroy();
        }
        MixHeaderController mix = mixHeaderRef != null ? mixHeaderRef.get() : null;
        if (mix != null) {
            mix.onDestroy();
        }
    }
}
