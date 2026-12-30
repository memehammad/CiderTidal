# CiderTidal changelog

## v0.8.1

- **App follows the album** (new setting, off by default): the whole app takes its Material You colours from the current cover instead of the wallpaper, and fades to the next one when the album changes.
- **Mini player in app colours** (new setting, on by default): with Material You pages, the mini player uses the app's colours and fades into the cover's colour as it opens.
- **Blur around the cover** (new setting, 75%): the reflection above and below the cover in the player is blurred much sooner, so it no longer looks like a mirror. 0 brings the mirror back.

## v0.8.0

First CiderTidal release. It is based on [MaterialTidal](https://github.com/ninocss/MaterialTidal) v0.7.0 by ninocss and adds a look and feel modelled on Cider for Android.

### New look
- **Player:** the cover fades into its own reflection, the controls are joined, "Playing from" sits in a bar at the bottom and Up next opens as a sheet. Swiping changes the whole song page.
- **Navigation bar and mini player:** a pill bar or a floating toolbar. Both fold together with a small bounce while you scroll down.
- **Home:** mixes first as tall cards, recently played as covers, titles on the pictures.
- **Album, artist, mix, playlist and library pages:** in the colour of the cover, from the first moment they open.
- **Landscape:** the player has its own landscape layout.

### Your choice
- A **Cider** page in **Settings → CiderTidal** with 16 settings. The Cider player and the Cider pages can be switched off separately, which brings MaterialTidal's versions back.
- Pages in black or in Material You colours.

### Own app
- Installs as its own app, next to the official TIDAL app and next to MaterialTidal. Package name and app name are options in Morphe.

### Fixed
- Rows on Home and on album and artist pages no longer grab the finger while you scroll down. The new setting is called **Steady rows**.

### Good to know
- Built and tested with TIDAL 2.222.0. Version 2.220.1 is accepted but untested with the Cider changes.

## MaterialTidal history

### MaterialTidal v0.7.0

A huge update adding **Jam Sessions**, **Last.fm & ListenBrainz scrobbling**, **Smart DJ (AutoMix)**, **custom fonts**, and a major polish pass across the UI.

---

#### ✨ What's New

##### 🎉 Jam Sessions (Shared Queue)
Listen together in real time without handing your phone around:
- **Zero-install browser guests:** Start a Jam, share the QR code or link, and friends join via a dark Material 3 web app right in their browser — no app or TIDAL account needed. They can search TIDAL, add tracks, play next, and see live cover/progress.
- **App-to-App Jams:** MaterialTidal devices discover nearby sessions automatically over Wi-Fi, or connect over the internet using 6-character room codes (optional self-hosted Cloudflare Worker relay included in `docs/jam-relay/worker.js`).
- **Host controls:** Manage whether guests can control playback, edit the queue, or remove tracks. Active sessions stay alive in the background.

##### 📊 Last.fm & ListenBrainz Scrobbling
- Built-in scrobbling with Now Playing updates and configurable scrobble thresholds (`50%` / `75%` / `90%`).
- Supports Last.fm login (password is used once to fetch a session key and never stored) and ListenBrainz tokens, including custom/self-hosted servers.
- Includes a reliable offline queue (up to 500 tracks) with automatic retry and manual sync.

##### 🎧 Smart DJ Transitions (AutoMix) *(opt-in)*
An optional dual-player transition engine that replaces classic Crossfade:
- Mix styles: **Auto**, **Club Bass-Swap**, **Filter Sweep**, and **Echo-Out & Cut**, with silence trimming and gapless album preservation.
- Optional **on-device BPM & Camelot key analysis** with ±6% pitch-preserving tempo sync.
- Optional **vocal/stem isolation** (Mid/Side DSP or your own local HTDemucs server).

##### 🔤 Custom & System Fonts
Replace TIDAL's bundled font with your Android system font, Roboto, Serif, Monospace, or any custom `.ttf`/`.otf` file — while optionally keeping monospace for timers and technical labels.

##### 🛠️ Developer Flags & Telemetry Blocker
- Unlock TIDAL's **32-bit float audio output**, hidden **Debug Menu**, and log export.
- Blocks Datadog telemetry out of the box.

##### 🎨 Splash Screen, Loading & Settings Polish
- **Theme-aware splash screen:** Cold starts now match your Light / Dark / System / AMOLED theme using Monet colors.
- **Morphing loading indicators:** Extended across pull-to-refresh and progress indicators with reduced-motion support.
- **Expanded settings:** `Settings → MaterialTidal` now has **96 live options** (up from 67) with dedicated sub-pages for Jam, Scrobbling, Smart DJ, Typography, and Developer & Privacy.
- **Better organization:** All 22 patches are now grouped into clean Morphe Manager categories (`Theme`, `Layout`, `Navigation`, `Audio`, `Gestures`, `Integrations`, `Performance`, `Settings`).

---

#### 🔧 Improvements & Fixes
- **Play Queue:** Smoother drag-and-drop (no more bouncing near the top), lifted card animation, better light/dark contrast, and rounded swipe-to-remove slots.
- **Swipe gestures & covers:** Swiped rows now morph into rounded cards over full-row action slots, and `Liked Songs` / `Favorite Tracks` / `Downloaded Tracks` covers now get rounded corners like playlists.
- **Menus & Search:** Sort & Show dialogs now appear as anchored M3 Expressive dropdowns instead of centered popups; search bar padding and centering fixed.
- **Compatibility:** Classic Crossfade is now labeled `Crossfade (classic)` / `Crossfade (Legacy)` and defers to Smart DJ when enabled.
