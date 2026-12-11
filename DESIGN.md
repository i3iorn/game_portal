# Game Portal — UI Design System

The app has ONE visual system. Every screen is Compose and uses the shared
components in `GameComposeKit.kt`. The View-based `Ui.kt` kit survives only
inside the shared dialogs (`ConfirmDialog`, `ResultOverlay`, `GameHelp`), which
are styled to match the Compose components.

## Sources
The rules follow Material 3 guidance (m3.material.io): one top-app-bar pattern,
a single primary action per screen, 48dp touch targets, >=8dp spacing between
targets, and a small fixed set of components reused everywhere.

## Screens
Every screen has the same skeleton, top to bottom:

1. **GameTopBar** — back arrow (48dp box), title, optional help ("?") box.
2. **StatusLine** — the live game status, centered, `textDim`.
3. **HintLine** (first play only) — one-time hint, hidden after first input.
4. **Board** — fills remaining space, centered.
5. **Controls** — bottom column, 12dp spacing, GameButton only.

## Buttons
One component: `GameButton(label, palette, onClick, size, quiet, enabled)`.
Size scale (mirrors `Ui.ButtonSize` on the dialog side):

| Size    | Width | Height | Use                          |
|---------|-------|--------|------------------------------|
| COMPACT | 112dp | 44dp   | secondary/small actions      |
| MEDIUM  | 168dp | 48dp   | standard primary (New game)  |
| WIDE    | 232dp | 48dp   | long-label toggles           |

- Corners: 10dp everywhere (buttons, cells, cards, top-bar boxes).
- Primary style: `palette.primary` container; label color is contrast-picked
  (white vs ink, whichever ratios higher on the primary — see
  `contrastingContentColor()`). `palette.text` only reaches 2.8–3.7:1 on the
  preset primaries, so it is not used for button labels. The same pick colors
  the home RESUME chip on `accent`.
- Quiet style: `palette.surfaceDim` container + `palette.textDim` content.
- Disabled (`enabled = false`): flat surfaceDim pair, no press scale/shadow.
  Use it when an action is temporarily impossible (e.g. 2048 Undo with an
  empty history) instead of a button that only toasts.
- Per screen: exactly ONE primary action; everything else is quiet.
- Never use raw Material3 `Button` in a screen; wrap in GameButton.

## Destructive actions
New game, board-size change, opponent toggle, Sliding Puzzle restart, and any
progress reset MUST open `ConfirmDialog` first (same wording as the existing
screens). Confirm-dialog buttons lay out in a wrapping FlowRow so narrow
screens and 130% fonts stack them instead of overflowing.

## End of game
`GameResultOverlay(title, detail, onNewGame, onClose, won)` — New game (primary) +
Close (dismiss only, quiet). Pass `won = true` for the confetti burst — meaning
"the human won" (or any win in a 2-player game), never an AI win over the
human. Never reset the game from Close. Human and AI finishing moves must run
the same finish path (feedback, stats, overlay); tapping the scrim outside
the card dismisses when a Close action exists.

## Feedback
Sounds/vibration go through `Feedback` and respect the Settings toggle.
Haptic strengths: LIGHT for moves, default for matches/impacts, strong only for
losses (mine).

## Palette
All colors come from `Palette` (user-selectable). Never hardcode colors; the
exception is game art that must read identically on every preset: 2048 tile
colors, Connect Four discs/holes, Minesweeper cell browns/count colors, and
Tic-Tac-Toe X/O paints. Light presets (Daylight, Paper) also drive dark
status-bar icons via `Palette.isLight` (applied through the WindowInsets
controller in `Ui.setupEnter`, not the legacy visibility flags).

## Accessibility
- Every board cell carries a semantics description (tile value, light on/off,
  disc color, filled/marked/empty, row/column) placed before its clickable so
  TalkBack merges it into the actionable node.
- 2048 is swipe-only: the board exposes up/down/left/right custom actions.
- The canvas boards (Tic-Tac-Toe, Connect Four) set a live contentDescription
  summarizing the position on the AndroidView.
- Settings value chips and the home card "i" affordance are full 48dp targets
  with spoken state (`stateDescription`), not bare glyphs.
- Timers pause while the help or a confirm dialog covers a timed board
  (Sliding Puzzle, Minesweeper).
- Springs (`Motion.popSpring/settleSpring`) and the Connect Four disc fall
  must honour reduce-motion, same as tweens.

## Release QA
Run `docs/ui-checklist.md` (every screen × dark/light palette, 130% font and
reduce-motion) before tagging a release.
