# UI Checklist (pre-release)

Run this by hand before every release tag until screenshot tests cover it.
Each screen is checked against every column; note the device/API in the PR.

## Matrix

| Screen                | Dark palette | Light palette | 130% font | Reduce motion |
|-----------------------|--------------|---------------|-----------|---------------|
| Home                  |              |               |           |               |
| Tic-Tac-Toe           |              |               |           |               |
| 15 Puzzle             |              |               |           |               |
| Memory Match          |              |               |           |               |
| 2048                  |              |               |           |               |
| Minesweeper           |              |               |           |               |
| Lights Out            |              |               |           |               |
| Connect Four          |              |               |           |               |
| Reversi               |              |               |           |               |
| Nonogram              |              |               |           |               |
| Settings              |              |               |           |               |
| Result overlay        |              |               |           |               |
| Confirm dialog        |              |               |           |               |
| Help dialog           |              |               |           |               |
| Stats sheet           |              |               |           |               |

## Per-screen checks

- [ ] Status-bar icons contrast with the palette background (dark icons on
      Daylight/Paper, light icons on the dark presets).
- [ ] Top bar: title, Back and Help are the same size on every screen and all
      controls meet the 48dp touch target.
- [ ] No text is clipped at 130% font scale; buttons grow via `heightIn`.
- [ ] Board is capped at 480dp on tablets/foldables.
- [ ] Status line uses the shared `StatusLine` (or `Ui.status`) and announces
      changes to TalkBack (polite live region).
- [ ] Back gesture: dismisses overlay/dialog first, then leaves the screen.
- [ ] Reduce motion ("Remove animations" in developer options): no tile
      slides/pops, no confetti loop, no shake; state changes are instant.
- [ ] Win/lose overlay: scrim + card entrance, confetti only on a win.
- [ ] Resume chip appears on the home card after leaving a game mid-round.
- [ ] Long-press (or the info chip) opens the stats sheet; reset asks for
      confirmation.

## Palette pairs

Minimum ratios: body text on its background ≥ 4.5:1, secondary text ≥ 3:1.
Spot-check Daylight and Paper (the light presets) whenever palette values
change.

## Automation gap

Screenshot tests (Paparazzi/Robolectric `CaptureScreen` per screen × Dark
Brown/Daylight) are not in the build yet. Add them before dropping this
manual pass.
