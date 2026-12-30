<div align="center">

# CiderTidal

**TIDAL for Android with a look and feel modelled on Cider. Installs as its own app.**

<p>
  <a href="https://morphe.software/add-source?github=memehammad/CiderTidal">
    <img src="docs/assets/add-to-morphe.svg" alt="Add to Morphe Manager" />
  </a>
</p>

[![Build](https://github.com/memehammad/CiderTidal/actions/workflows/build.yml/badge.svg)](https://github.com/memehammad/CiderTidal/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/memehammad/CiderTidal?label=release)](https://github.com/memehammad/CiderTidal/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)

</div>

CiderTidal is a set of **23 Morphe patches** for the Android **TIDAL** app. It is a fork of [**MaterialTidal**](https://github.com/ninocss/MaterialTidal) by ninocss, which does the heavy lifting: Material You, lyrics, Jam sessions, scrobbling, transitions and much more. CiderTidal adds a second look on top, modelled on [Cider for Android](https://cider.sh/downloads/android).

You need your own TIDAL subscription and your own copy of the TIDAL app. This repository contains no TIDAL files.

## What CiderTidal adds

- **Player:** the cover fades into its own reflection, with joined buttons, a "Playing from" bar and Up next as a sheet.
- **Navigation bar and mini player:** a pill bar or a floating toolbar. Both fold together with a small bounce while you scroll.
- **Home:** mixes first as tall cards, recently played as covers, titles on the pictures.
- **Album, artist, mix, playlist and library pages:** in the colour of the cover.
- **Page colours:** black, or Material You colours from your wallpaper.
- **Landscape:** the player has its own landscape layout.
- **Its own app:** it installs next to the official TIDAL app and next to MaterialTidal.

## Everything can be switched

Open **Settings → CiderTidal** inside the app. The **Cider** page has 16 settings, and the menu has 113 in total.

- Turn off **Cider pages** to get MaterialTidal's pages back.
- Turn off **Cider player** to get MaterialTidal's player back. This turns the Cider pages off too.
- Leave out any patch you don't want when you patch the app in Morphe.

All settings and their defaults are in the [patch reference](docs/PATCHES.md).

## Installation

You need Android 12L or newer and **TIDAL 2.222.0** as an APK, APKM or XAPK file. Version 2.220.1 is accepted, but the Cider changes are untested on it.

1. Tap **Add to Morphe Manager** above. You can also open **Patch Sources → + → Remote** in Morphe Manager and enter:
   ```text
   https://github.com/memehammad/CiderTidal
   ```
2. Choose your TIDAL 2.222.0 file, change options if you like, and tap **Patch**.
3. Install the app and sign in with your TIDAL account.

To install by hand, download the `.mpp` file from the [latest release](https://github.com/memehammad/CiderTidal/releases/latest) and add it under **Patch Sources → + → Local**.

### Side by side with other versions

| App | Package name |
| :--- | :--- |
| Official TIDAL | `com.aspiro.tidal` |
| MaterialTidal | `com.aspiro.tidal` (replaces the official app) |
| CiderTidal | `dev.memehammad.cider` |

Each app has its own login, downloads and settings. You can change the package name and the app name in the options of the patch **Change package and app name**.

## Included patches

| Patch | Category | Default | Summary |
| :--- | :--- | :---: | :--- |
| [Material You dynamic theme](docs/PATCHES.md#1-material-you-dynamic-theme) | Theme | On | Wallpaper Monet colors, AMOLED black, M3 shapes, frosted-glass blur & morphing loaders |
| [System Light & Dark theme](docs/PATCHES.md#2-system-light--dark-theme) | Theme | On | Monet Light & Dark modes following Android's system theme (or locked) |
| [Custom & system fonts](docs/PATCHES.md#3-custom--system-fonts) | Theme | On | System, Roboto, Serif, Monospace, TIDAL or custom `.ttf`/`.otf` typography |
| [M3 full player](docs/PATCHES.md#4-m3-full-player) | Layout | On | Blurred cover backdrop, wavy seekbar, expressive controls, queue & tablet two-pane layout |
| [M3 homepage](docs/PATCHES.md#9-m3-homepage) | Layout | On | Expressive / Clean M3 presets, ambient glow, organic artist cards, pull-to-refresh & banner hiding |
| [M3 playlist screen](docs/PATCHES.md#10-m3-playlist-screen) | Layout | On | Fading hero cover, adaptive Monet palette, pill controls & polished track rows |
| [M3 albums, artists & library](docs/PATCHES.md#11-m3-albums-artists--library) | Layout | On | Fading covers, pill controls & Bento collection grid |
| [M3 search & explore](docs/PATCHES.md#12-m3-search--explore) | Layout | On | Rounded Monet search bars, frosted headers, filter pills & Expressive browse cards |
| [M3 bottom sheets & menus](docs/PATCHES.md#13-m3-bottom-sheets--menus) | Layout | On | Grouped context-menu cards, crisp vector icons, expressive menus, sheets & dialogs |
| [M3 homescreen widgets](docs/PATCHES.md#14-m3-homescreen-widgets) | Layout | On | Four scalable M3 widgets with cover art, Monet colors & playback controls |
| [M3 navbar & mini-player](docs/PATCHES.md#15-m3-navbar--mini-player) | Navigation | On | Floating split-pill dock, detached Search circle & swipeable mini-player |
| [Song waveform seekbar](docs/PATCHES.md#5-song-waveform-seekbar) | Audio | On | Animated audio waveform seekbar with scrub zoom & live beat pulse |
| [Syllable-synced karaoke lyrics](docs/PATCHES.md#6-syllable-synced-karaoke-lyrics) | Audio | On | Word-by-word karaoke sweep, lift physics, depth blur & community lyric fallback |
| [Seamless track transitions (Crossfade · Legacy)](docs/PATCHES.md#7-seamless-track-transitions-crossfade--legacy) | Audio | On | Classic dual-player Crossfade (`0–12 s`), 4 fade curves & gapless albums |
| [Smart DJ transitions (AutoMix)](docs/PATCHES.md#8-smart-dj-transitions-automix) | Audio | Off | Per-deck EQ Bass-Swap, filter sweeps, Echo-Out, optional BPM/Key sync & stem blending |
| [Track swipe gestures](docs/PATCHES.md#16-track-swipe-gestures) | Gestures | On | Spring-back left & right swipe actions on track rows |
| [Jam session (Shared Queue)](docs/PATCHES.md#17-jam-session-shared-queue) | Integrations | On | QR/browser Jam UI & App-to-App shared queue over LAN or relay |
| [Last.fm & ListenBrainz scrobbling](docs/PATCHES.md#18-lastfm--listenbrainz-scrobbling) | Integrations | On | Direct scrobbling with Now Playing updates & persistent offline queue |
| [Linn Majik DSM Wi-Fi playback](docs/PATCHES.md#19-linn-majik-dsm-wi-fi-playback) | Integrations | Off | OpenHome Wi-Fi discovery & Lossless/Hi-Res FLAC streaming |
| [Dynamic smart caching](docs/PATCHES.md#20-dynamic-smart-caching) | Performance | On | Memory-aware SWR caching, tab preservation, palette cache & lyrics disk cache |
| [In-app patch settings](docs/PATCHES.md#21-in-app-patch-settings) | Settings | On | Live `CiderTidal` menu inside TIDAL Settings with 113 options |
| [Developer flags & telemetry blocker](docs/PATCHES.md#22-developer-flags--telemetry-blocker) | Settings | On | 32-bit float audio, Debug Menu, log export & Datadog telemetry blocking |
| [Change package and app name](docs/PATCHES.md#23-change-package-and-app-name) | Misc | On | Installs as its own app next to TIDAL and MaterialTidal |

## Jam Sessions

Start a Jam from the **Jam button in the full player header**, any track's **`⋮` → Start Jam** menu, or **Settings → CiderTidal → Jam Session**.

- **Browser guests (zero install):** Share the generated QR code or link; friends join on the same Wi-Fi in a Material 3 web app, search TIDAL, add tracks, play next, and follow live Now Playing — no app or TIDAL account needed.
- **App-to-App:** Other CiderTidal devices discover nearby Jams automatically over Wi-Fi, or join via 6-character room code using an optional self-hosted Cloudflare Worker relay.
- **Host controls:** Allow or block guest playback control, queue editing, and Play Next; all Jam API endpoints are protected by a random join token and sliding-window rate limiting.

See the [**Jam Session Guide**](docs/JAM_SESSION.md) for setup, permissions, and relay deployment instructions.

## Documentation

- [**Patches and options**](docs/PATCHES.md): every patch and every setting.
- [**Jam session guide**](docs/JAM_SESSION.md): setup, permissions and the optional relay.
- [**Building and releasing**](docs/BUILDING_AND_RELEASING.md)
- [**TIDAL architecture and patch catalog**](docs/TIDAL_ARCHITECTURE_AND_PATCH_CATALOG.md)
- [**Changelog**](CHANGELOG.md)

## Credits and disclaimer

- [**MaterialTidal**](https://github.com/ninocss/MaterialTidal) by ninocss is the base of this project. If you like the features, give it a star.
- Lyrics come from open community providers: [`lrc.red`](https://lrc.red), [BetterLyrics](https://docs.betterlyrics.org), [LyricsPlus](https://github.com/ibratabian17/LyricsPlus) and [LRCLIB](https://lrclib.net).

CiderTidal is an independent, unofficial project. It is not affiliated with or endorsed by TIDAL, Block, Cider (Cider Collective), MaterialTidal, Linn Products, Last.fm or ListenBrainz. It contains no code or artwork from Cider. All trademarks belong to their owners.

Licensed under the [GNU General Public License v3.0](LICENSE), like MaterialTidal.
