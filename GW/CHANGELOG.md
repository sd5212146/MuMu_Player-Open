# Changelog

All notable changes to **MuMuPlayer-GW** — the Game & Watch (Retro-Go SD)
music homebrew in this repository — are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Section headings match the version baked into the GWHB header
(`CORE_VERSION` in the `Makefile`, shown on the in-app About page).

## [v1.0.12] - 2026-12-24

First public release. The interface was rebuilt to match MuMuPlayer on H700;
the app ships as `MuMuPlayer.bin` and coexists with the device's original
`MusicPlayer.bin`.

### Added

- Three-page shell — Library / Player / Settings — with a highlighted bottom tab
  bar; the physical `SELECT` key switches pages.
- Library: nested folder browsing, `★ Favourites` and `≡ All tracks` shortcuts on
  the root page, per-folder track counts, and sorting by name ↑ / name ↓ / size ↓.
- Player: embedded album art (JPEG and PNG) with a procedurally drawn record as the
  fallback, title / artist / album, three lyric lines, a thin seek bar with a round
  knob, and a five-slot transport row (mode / previous / play-pause / next / heart).
- Lyrics: `.lrc` parsing with UTF-8 / GB2312 auto-detection, repeated timestamp
  tags, `[offset:]` support, a 6-line scrolling view and a user ±1 s offset.
- Settings: three-level page (group → item → option) with 8 skins (pink/white
  default), key-hint toggle, repeat / shuffle, resume playback, remember folder,
  small-art mode, lyrics toggle and offset, simplified list, sort, key guide and
  an About page.
- Persistence: favourites in `/music/.favourites`, folder / track / position /
  settings in `/music/.mumu`.
- GB2312 → Unicode lookup table (17.7 KB of `.rodata`) so Chinese lyrics render
  with the device's CJK bitmap font.

### Changed

- Player keys rebound: up / down = volume (tap, or hold for repeat); left / right
  = tap to jump 5 s, double-tap to change track, hold to fast-forward / rewind
  (reaching either end rolls over to the next / previous track).
- Track switching also available from the `PAUSE`/`SET` menu.
- Single-row top bar showing the page name plus clock and battery; when the
  key-hint toggle is on, the hints take that row instead.
- Play/pause button shows the action `A` will perform (❚❚ while playing, ▶ while
  paused).
- The current lyric line is no longer upscaled — the bitmap font got muddy when
  stretched, so it now uses normal size with the accent colour.

### Fixed

- Album art rendered as an unreadable mosaic: the thumbnail path decoded at 1/4
  scale and then took one source pixel per target cell. It now decodes at full
  scale (falling back to 1/2 or 1/4 only when the image does not fit the shared
  scratch buffer) and averages the source pixels covered by each output cell.
- `jpeg_to_box` no longer selects the 1/8 scale, which produces wrong colours on
  4:2:0 JPEGs (measured mean colour 67,63,49 instead of 173,154,112).
- PNG covers are now down-scaled with area averaging instead of nearest sampling,
  and thumbnails are blitted with bilinear filtering when they have to be
  enlarged to fill the frame.

## [v0.1.0] - 2026-12-24

Internal milestone, never published.

- Rebuilt the upstream Music homebrew with the Arm GNU Toolchain 13.3.Rel1
  (newlib) so it links, and aligned the GWHB header with the v2.0.0-rc2 firmware
  (124-byte meta) — the older 96-byte header produced a black Homebrews screen.
- Browsing `/music` with subfolders, `.mp3` / `.wav` playback, ID3 tags and
  embedded covers, `.lrc` lyrics, favourites, seeking, volume, screen-off.
