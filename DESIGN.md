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
One component: `GameButton(label, palette, onClick, size, quiet)`.
Size scale (mirrors `Ui.ButtonSize` on the dialog side):

| Size    | Width | Height | Use                          |
|---------|-------|--------|------------------------------|
| COMPACT | 112dp | 44dp   | secondary/small actions      |
| MEDIUM  | 168dp | 48dp   | standard primary (New game)  |
| WIDE    | 232dp | 48dp   | long-label toggles           |

- Corners: 10dp everywhere (buttons, cells, cards, top-bar boxes).
- Primary style: `palette.primary` container + `palette.text` content.
- Quiet style: `palette.surfaceDim` container + `palette.textDim` content.
- Per screen: exactly ONE primary action; everything else is quiet.
- Never use raw Material3 `Button` in a screen; wrap in GameButton.

## Destructive actions
New game, board-size change, opponent toggle, and any progress reset MUST open
`ConfirmDialog` first (same wording as the existing screens).

## End of game
`GameResultOverlay(title, detail, onNewGame, onClose, won)` — New game (primary) +
Close (dismiss only, quiet). Pass `won = true` for the confetti burst. Never
reset the game from Close.

## Feedback
Sounds/vibration go through `Feedback` and respect the Settings toggle.
Haptic strengths: LIGHT for moves, default for matches/impacts, strong only for
losses (mine).

## Palette
All colors come from `Palette` (user-selectable). Never hardcode colors; the
one exception is tile colors for 2048/Connect-Four pieces, which are game
art, not UI chrome. Light presets (Daylight, Paper) also drive dark
status-bar icons via `Palette.isLight`.

## Release QA
Run `docs/ui-checklist.md` (every screen × dark/light palette, 130% font and
reduce-motion) before tagging a release.
