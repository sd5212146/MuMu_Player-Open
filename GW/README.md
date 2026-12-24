# MuMuPlayer — Game & Watch music player

MP3/WAV music homebrew for [Game & Watch Retro-Go SD](https://github.com/sylverb/game-and-watch-retro-go-sd)
(STM32H7B0, 320×240). Forked from [`sylverb/music-retro-go-sd`](https://github.com/sylverb/music-retro-go-sd)
and rebuilt so the interface and habits match **MuMuPlayer** on the other devices
(H700 / MIYOO Flip 355 / Android).

Ships as `MuMuPlayer.bin` and coexists with the device's original `MusicPlayer.bin`.

## Features

- Three-page shell: **Library / Player / Settings**, switched with `SELECT`.
- Library: nested folders, `★ Favourites` and `≡ All tracks` shortcuts, per-folder
  track counts, sort by name ↑ / name ↓ / size ↓.
- Player: embedded album art (JPEG / PNG) with a drawn record as fallback,
  title / artist / album, three lyric lines, thin seek bar, transport row.
- Lyrics: `.lrc` with UTF-8 / GB2312 auto-detection (built-in GB2312 table),
  repeated timestamps, `[offset:]`, 6-line scrolling view, ±1 s user offset.
- Settings: 8 skins (pink/white default), key-hint toggle, repeat / shuffle,
  resume playback, remember folder, small-art mode, lyrics toggle/offset, sort,
  key guide, About.
- Persistence: `/music/.favourites` and `/music/.mumu`.
- Single-row top bar with page name, clock and battery.

## Controls (physical keys)

The firmware remaps some shell keys, so these are the physical labels on the unit:

| Key | Library | Player |
|-----|---------|--------|
| Up / Down | select | volume (hold for repeat) |
| Left / Right | page | tap = ±5 s, double-tap = prev/next, hold = rewind / fast-forward |
| A | enter / play | play / pause |
| B | back (quits at root) | back to library |
| PAUSE / SET | menu | menu (volume, brightness, track actions) |
| TIME | — | cycle play mode |
| START | favourite | favourite |
| SELECT | switch page | switch page |

## Build

Requires the **Arm GNU Toolchain 13.3.Rel1** (newlib, hard-float fpv5-d16). Kali's
`gcc-arm-none-eabi` ships picolibc and devkitARM links a host-mode libgcc — both
fail against the SDK's logging bridge.

```bash
# from the repository root, inside WSL/Linux
export PATH=/opt/arm-gnu-toolchain-13.3.rel1-x86_64-arm-none-eabi/bin:$PATH
make PROJECT_KIND=homebrew CORE_VERSION=1.0.12
```

Or use the wrapper used by the release scripts (it also stages the ELF/map for
`addr2line`):

```bash
bash Dev/tools/build_music.sh v1.0.12 /tmp/gwout
```

`make docker PROJECT_KIND=homebrew` works too (`sylverb/retro-go-sd-builder`).

Output: `MuMuPlayer.bin` (GWHB package, ABI v2 / `required_abi_min_size` 888).

## Install

Copy from the release archive to the **root of the SD card**:

- `homebrews/MuMuPlayer.bin` — the app
- `covers/homebrew/MuMuPlayer.img` — optional launcher artwork (JPEG ≤186×100, ≤10 KiB)
- `Readme.txt`, `Updata.txt`, `LICENSE`, `THIRD_PARTY.md`

Put music under `music/` (`.mp3` / `.wav`, optional matching `.lrc`).

## Repository layout

| Path | Role |
|------|------|
| `src/main.c` | entry → `app_main_music` |
| `src/music/` | player UI, audio, ID3, covers, lyrics + vendored minimp3 / tjpgd / lupng / miniz |
| `src/include/` | MuMuPlayer headers (`gw_shell`, `gw_theme`, `gw_settings`, `gw_text`, …) |
| `sdk/` | Retro-Go SD SDK glue: ABI bridge, linker scripts, `pack_core.py` / `pack_homebrew.py` |
| `scripts/` | cover generator, release staging, SDK sync |
| `Makefile` | `CORE_VERSION`, `PROJECT_KIND`, packaging |

Budget: everything must fit the `RAM_EMU` window (~724 KiB for code + data + bss);
the current build sits around 680 KiB.

## Notes

- The device has no network, so lyrics and covers always come from the card.
- TJpgDec's 1/8 scale renders wrong colours on 4:2:0 JPEGs; the cover path sticks
  to full / 1/2 / 1/4 and averages pixels when down-scaling.

## Credits and licence

- Upstream player: [sylverb/music-retro-go-sd](https://github.com/sylverb/music-retro-go-sd)
- SDK templates: [sylverb/retro-go-sd-templates](https://github.com/sylverb/retro-go-sd-templates) (MIT)
- Original Music overlay: jshsakura
- This repository: **GPL-3.0** (see `LICENSE` at the repo root); vendored
  third-party components are listed in `THIRD_PARTY.md`, and the firmware itself
  remains GPLv2.
