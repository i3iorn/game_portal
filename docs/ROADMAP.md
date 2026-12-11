# Game Portal — Visual & UX Roadmap (v0.6 → v0.7)

> Written 2026-12-03 against the codebase as of v0.5.8. Every item names the
> files it touches, its size (S/M/L) and a measurable acceptance check. Order
> is deliberate: P0 creates the machinery P1 uses; P2 is independent of P1.

## ✅ Status (v0.7.0)

### P0 — Design tokens & motion foundation — **DONE** (commit 1906d7d)
- [x] 0.1 Token object `GameThemeSpec` (spacing, radii, type scale, durations, springs)
- [x] 0.2 Status-bar icon color per palette (`Palette.isLight` in `Ui.setupEnter`)
- [x] 0.3 Reduce-motion respect (`Motion.reduced` driven by system animator scale)
- [x] 0.4 Typography pass — all top bars identical (tokens in `GameTopBar`, `StatusLine`, `HintLine`, `GameButton`)

### P1 — Visual upgrade — **DONE** (commit a2f7933)
- [x] 1.1 Board animations for all 8 games (2048 merge/bounce/spawn, Connect Four disc fall, Memory flip, Puzzle slide, Minesweeper cascade + blast, Lights Out pulse, Reversi disc flip, Nonogram fill pop)
- [x] 1.2 Overlay/dialog entrances with spring scale + scrim fade; win confetti burst
- [x] 1.3 Home 2-column grid + "Resume" chip when autosave exists
- [x] 1.4 Adaptive launcher icon + Material You dynamic color option in Settings
- [x] 1.5 Palette contrast audit script + theme-picker swatch chips

### P2 — UX improvements — **DONE** (commit b50d7c7)
- [x] 2.1 Predictive back + overlay→dialog→exit ladder; process-death restore audit per game; pause timer while overlay/dialog visible
- [x] 2.2 Per-game stats sheet (played/won/win-rate/best per config) + distinct game-event sounds
- [x] 2.3 Accessibility: TalkBack semantics on top-bar/board cells, live status region, 130% font scaling verified, 480dp board cap
- [x] 2.4 Minesweeper "flags left" badge + persistent flag hint; Nonogram clue cross-out on completed lines
- [x] 2.5 Settings grouped into Appearance / Feedback / Data sections

### P3 — Engine niceties — **DONE** (2026-12-11 polish pass)
- Reversi capture delta + flip highlight; 2048 top-tile display; Memory pairs-left dots.
- Sliding Puzzle Restart now confirms before discarding a board (was instant).
- Full review pass fixes: Tic-Tac-Toe opponent switch asked twice (Compose + View
  dialogs stacked); Connect Four showed no result overlay when the AI made the
  finishing move, and its opponent-switch dialog described the reversed modes;
  Minesweeper flag-mode/field labels never updated (plain vars read in
  composition); Lights Out hint/confirm state was not `remember`ed, so the
  hint never hid and confirms never showed; 2048 "best" and Lights Out best
  were stale during play (values computed once in the activity); the 2048
  undo-limit dialog claimed the board resets when it only trims history;
  end-of-game stats/sounds could re-fire on rotation restore (now recorded
  once, and AI wins over the human no longer play SUCCESS/confetti).
- Kit: `GameButton(enabled)` with a real disabled style (2048 Undo, Sliding
  Restart); primary-button label color is contrast-picked (white/ink) instead
  of `palette.text` (2.8–3.7:1 on preset primaries; home RESUME chip had the
  same flaw on accent) — covered by `ContrastTest`. Dialogs dismiss on scrim
  tap, cap card width, and wrap their buttons (FlowRow) at 130% fonts.
  Springs and the Connect Four disc fall now honour reduce-motion.
- A11y: cell semantics on Sliding/Lights Out/Nonogram/Reversi boards, 2048
  board custom swipe actions, Tic-Tac-Toe/Connect Four board descriptions,
  48dp Settings rows and home info target with spoken state; both timers
  pause under help/confirm dialogs.

### P4 — Guardrails — **PARTIAL** (ui-checklist.md added; screenshot tests pending)
- `docs/ui-checklist.md` added for manual pre-release QA; Paparazzi/Robolectric golden-image tests not yet implemented.

---

## P0 — Design tokens & motion foundation (enabler, ~1 release)

Everything below animates and styles against shared constants. Doing P0
first means every later item is a one-line change instead of a sweep.

| # | Item | Files | Size | Acceptance |
|---|------|-------|------|-----------|
| 0.1 | **Token object** `GameThemeSpec`: spacing (4/8/12/16/24), radii (cell 6, card 14, button 10), type scale (title 18sp, status 15sp, hint 13sp, button 14sp, board number auto-fit), durations (fast 120ms, medium 220ms, slow 350ms) + spring specs. Replace every hardcoded `20f`, `18f`, `9.sp`, `14.dp` literal in GameComposeKit/Ui.kt/dialogs with tokens. | new `GameThemeSpec.kt`, `GameComposeKit.kt`, `Ui.kt`, `ConfirmDialog.kt`, `ResultOverlay.kt`, `GameHelp.kt` | M | `grep -rn "textSize = \|radiusDp = \|fontSize = "` returns only token references in kit/dialog files |
| 0.2 | **Status-bar icon color per palette** — light palettes (Daylight, Paper) need dark status-bar icons. | `Palette.kt` (add `isLight: Boolean` computed from background luminance), `Ui.setupEnter` / a shared `Effect` in each activity's `setContent` | S | Screenshot Daylight palette: status icons dark; Dark Brown: light |
| 0.3 | **Reduce-motion respect** — read `Settings.Global.ANIMATOR_DURATION_SCALE`; when 0, all animations below jump to end state. Central helper `Motion.fast/slow(...)` returning durations/springs. | `GameThemeSpec.kt` + every animation call site | S | Enable "remove animations" in dev options → app has no motion |
| 0.4 | **Typography pass** — StatusLine/HintLine/GameTopBar title move from MaterialTheme defaults to the token scale so every screen matches (today the title is `Text` default on some screens, custom on others). | `GameComposeKit.kt` | S | Side-by-side screenshot of all 9 top bars: identical title size/weight |

---

## P1 — Visual upgrade ("next level" look)

### 1.1 Board life — per-game animation (the biggest visible win)

All pure Compose, no new dependencies.

| Game | Animation | Implementation sketch | Size |
|------|-----------|----------------------|------|
| 2048 | Tile move + merge bounce; new-tile pop | Each cell draws from a stable `Animatable` keyed by cell index; on move, animate offset from old grid pos to new (150ms, FastOutSlowIn), merged tile scales 1→1.18→1 (spring, 220ms), spawned tile fades 0→1 + scale 0.6→1 | M |
| Connect Four | Disc falls into slot | The board view animates the disc from above the board down to `landingRow` (200ms, accelerating; add a tiny bounce at the bottom via spring damping) — implement inside `ConnectFourBoardView` (invalidate loop) or port the board to Canvas-in-Compose | M |
| Memory | Card flip (3D rotateY 90°→0° with face swap at 90°) | `graphicsLayer { rotationY }` driven by `Animatable`; mismatch flip-back uses the reverse after the existing delay | M |
| Sliding Puzzle | Tile slides into the empty slot | `Animatable` offset on the tapped tile (120ms) — needs the holder to expose "last move from→to" | M |
| Minesweeper | Reveal cascade stagger + mine blast shake | Flood-fill reveals animate opacity/scale with per-cell delay = BFS distance * 15ms; blast shakes the board (translateX oscillation 300ms) | M |
| Lights Out | Toggle pulse | Toggled cross cells scale 1→1.12→1 (120ms), plus a brief glow overlay in `palette.accent` at 20% alpha | S |
| Reversi | Disc flip (rotateY with color swap mid-flip) | `Animatable` 0→180°, swap disc color at 90° | M |
| Nonogram | Fill pop / X stamp | Filled cell scale 0.7→1 spring; X fades in with a slight rotate (-8°→0°) | S |

Acceptance: record a short screen-capture of each game on-device; motion at
60fps (use `adb shell dumpsys gfxinfo com.micro.gameportal` — jank frames
< 5% per game interaction).

### 1.2 Overlays & dialogs

- `GameResultOverlay` / `ConfirmDialog` / `GameHelp` entrance: scrim fades
  (120ms) + card scale 0.85→1 with spring; exit reverse (150ms). Animate via
  `AnimatedVisibility` around the Box scrim. Files: `GameComposeKit.kt`,
  `ConfirmDialog.kt`, `ResultOverlay.kt`, `GameHelp.kt`. **S**
- Win confetti: lightweight `Canvas` particle burst (~40 particles, palette
  primary/accent, 800ms) behind the result card when `won == true`. New
  `Confetti.kt` composable used by both overlay implementations. **M**
- Buttons: pressed-state scale 0.97 + ripple already exists; add subtle
  elevation (2dp shadow) to primary buttons only. `GameComposeKit.GameButton`.
  **S**

### 1.3 Home screen

- 2-column grid of game cards on phones (`LazyVerticalGrid`, columns =
  based on `LocalConfiguration.screenWidthDp >= 600 ? 3 : 2`), each card:
  preview icon on top, title below, stats line under title; card height
  uniform. Files: `MainActivity.kt`, `GamePreviewDraw.kt` (icons stay).
  **M**
- "Resume" affordance: when an autosave exists for a game (query
  `Autosave.exists` per spec at composition), the card shows a small accent
  chip "Resume"; tapping opens the game which already restores. **S**
- Header: app title + total stats ("42 games played · 31 won") in textDim.
  `GameStats` already tracks this globally? If per-game only, sum. **S**

### 1.4 App identity

- Adaptive launcher icon: vector foreground (2×2 grid with one accent cell —
  echoes the board language), themed-icon (monochrome) variant.
  `res/mipmap-anydpi-v26/ic_launcher.xml`. **M**
- Material You dynamic-color option in Settings ("Follow system colors")
  mapping the dynamic seed onto the app palette; falls back to presets on
  API < 31. `SettingsActivity.kt`, `Palette.kt`. **M**

### 1.5 Palette quality pass

- Contrast audit: script-check every (text, surface) and (textDim, surface)
  pair per palette ≥ 4.5:1 / 3:1; adjust textDim values that fail
  (Daylight/Paper textDim currently ~2.5:1 on surface). One-off script +
  palette tweaks. **S**
- Settings theme picker: show color swatch chips (background/primary/accent
  dots) instead of the name-only value chip. `SettingsActivity.kt`. **S**

---

## P2 — UX improvements

### 2.1 Navigation & state
- **Predictive back**: opt into `android:enableOnBackInvokedCallback`
  (`AndroidManifest`), handle back inside games as "dismiss overlay →
  confirm dialog → exit" ladder instead of instant finish. All activities.
  **S**
- **State restoration audit**: every game must survive process death
  (`onSaveInstanceState`) AND reopen via autosave from home — currently
  SlidingPuzzle/Memory/LightsOut restore rotation state; verify
  process-death path in each (kill app from recents while mid-game, relaunch).
  Fix gaps (2048 restores; puzzle elapsed timer after process death is
  reconstructed from `elapsedBaseMs` — verify). **M**
- **Timer honesty**: Sliding Puzzle timer keeps running while the overlay is
  open; pause the clock whenever the result overlay or a ConfirmDialog is
  visible. **S**

### 2.2 Feedback & information
- **Per-game stats page**: long-press a home card (or a small "i" on the
  card) opens a stats sheet: played / won / win rate / best per config
  (ScoreStore keys already config-scoped), plus a "reset stats" with
  confirmation. Files: new `GameStatsSheet.kt`, `MainActivity.kt`,
  `GameStats.kt` (add queries). **M**
- **Status line consistency**: every game's status uses the same pattern
  `<primary info> · <secondary>`; Minesweeper timer/remaining already has
  "·" (v0.5.4); audit Reversi pass text and ConnectFour "RED to move" (add a
  colored dot swatch matching the disc color). **S**
- **Sound design**: extend `Feedback` with distinct short tones for: tile
  drop (ConnectFour), card flip (Memory), reveal tick (Minesweeper), toggle
  (LightsOut), disc place (Reversi). All behind the existing sound setting;
  keep tones subtle (SoundPool, 30–60ms). **M**

### 2.3 Accessibility
- `Modifier.semantics` content descriptions on top-bar buttons ("Back",
  "How to play") and board cells where meaningful (Memory card "face down",
  Minesweeper cell state). All screens. **M**
- TalkBack announcement for status changes: `liveRegion` on StatusLine.
  **S**
- Text scaling to 130%: verify no clipped labels (buttons use fixed heights
  — switch to `heightIn(min = …)` instead of `height(...)` in GameButton).
  **S**
- Touch slop on 2048 swipe: raise threshold for TalkBack users (double-tap
  alternative is out of scope). **S**

### 2.4 Board ergonomics
- Cap board width at ~480dp (`widthIn(max = 480.dp)` on the board Box) so
  tablets/foldables don't get a shoulder-wide board. All screens. **S**
- 2048 swipe: animate threshold feedback — brief arrow ghost in the swipe
  direction when a swipe was too short (teaches the gesture). **S**
- Minesweeper: first-tap guarantee is engine-level already; add a "flags
  left" badge next to the mine counter and long-press-vs-tap hint persists
  in the hint line until first flag (not first reveal). **S**
- Nonogram: add a "check" affordance? No — auto-check exists; instead add
  line-completion cross-out: when a row/col's fills match its clues exactly,
  dim that clue line (standard QoL). `NonogramActivity.kt`. **M**

### 2.5 Settings
- Settings screen gains sections: Appearance (theme, dynamic color),
  Feedback (sound/vibration), Data (reset stats). Rows keep the existing
  OptionRow pattern. **S**

---

## P3 — Engine-level UX (worth doing, small)

- Reversi: show captured-disc delta in the status line ("Dark 12 · Light 8
  (+3)") and highlight flipped discs for 400ms after a move. **S**
- Sliding Puzzle: show par/moves-left estimate? Skip — show best per size
  (exists) and add "board restart" (reset same shuffle) as a small quiet
  button. **S**
- 2048: keep-best-tile display on the board card ("Top tile 512") — cheap
  progress indicator. **S**
- Memory: show pairs left as dots row under the status line. **S**

---

## P4 — Engineering guardrails (so quality doesn't regress)

- **Screenshot tests**: Paparazzi or Robolectric `CaptureScreen` per screen ×
  2 palettes (Dark Brown, Daylight) committed as golden images; catches the
  "invisible on hardware" class of bug at PR time. **M**
- **UI checklist in CI**: a `docs/ui-checklist.md` referenced from DESIGN.md —
  every screen × (dark palette, light palette, 130% font, reduce-motion) —
  run manually before each release tag until automation covers it. **S**
- Keep the existing release discipline (tag → CI APK + update.json → curl
  verify) and the on-device QA build trick from the skill.

---

## Suggested cut lines

- **v0.6.0** = P0 (all) + 1.2 (overlays) + 2.1 + 2.5 — foundation + nav/UX
  fixes. Cheap, high perceived quality.
- **v0.6.1** = 1.1 board animations (all 8 games) + 2.2 sounds.
- **v0.6.2** = 1.3 home grid + 2.2 stats sheet + 1.5 palette pass.
- **v0.7.0** = 1.4 identity (icon, dynamic color) + P3 + P4 guardrails.

Each release: bump version, tag, CI build, on-device QA screenshots of every
touched screen before pushing the tag (per game-portal-ui-system skill).
