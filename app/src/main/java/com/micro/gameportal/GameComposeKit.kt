package com.micro.gameportal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Shared Compose components for game screens.

 Button scale mirrors [Ui.ButtonSize] on the View side so every screen in the
 app renders identical buttons: fixed widths, heights, 10dp corners. All
 spacing, radii, type sizes and motion come from [GameThemeSpec] and [Motion]. */

/** Size classes for [GameButton]; values match [Ui.ButtonSize]. */
enum class GameButtonSize(val minWidthDp: Int, val heightDp: Int) {
    COMPACT(112, 44),
    MEDIUM(168, 48),
    WIDE(232, 48),
}

/** The one Compose button style: rounded 10dp, 14sp caps label, press scale. */
@Composable
fun GameButton(
    label: String,
    palette: Palette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: GameButtonSize = GameButtonSize.MEDIUM,
    quiet: Boolean = false,
    colors: ButtonColors? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) GameThemeSpec.PRESS_SCALE else 1f,
        animationSpec = Motion.fast(),
        label = "pressScale",
    )
    Button(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            // Primary actions get a subtle lift; quiet buttons stay flat.
            .then(
                if (quiet || colors != null) Modifier
                else Modifier.shadow(2.dp, RoundedCornerShape(GameThemeSpec.radiusButton))
            )
            .widthIn(min = size.minWidthDp.dp)
            // heightIn (not height) so 130% font scaling never clips the label.
            .heightIn(min = size.heightDp.dp),
        shape = RoundedCornerShape(GameThemeSpec.radiusButton),
        colors = colors
            ?: if (quiet) quietGameButtonColors(palette) else gameButtonColors(palette),
        contentPadding = PaddingValues(horizontal = GameThemeSpec.buttonPaddingHorizontal),
    ) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            fontSize = GameThemeSpec.typeButton,
        )
    }
}

@Composable
fun gameButtonColors(palette: Palette) = ButtonDefaults.buttonColors(
    containerColor = Color(palette.primary),
    contentColor = Color(palette.text),
)

/** Empty board cells: surface lifted toward white so cells read against the card. */
fun Palette.boardEmptyColor(): Color =
    lerp(Color(surface), Color.White, 0.12f)

/** Quiet buttons sitting on the page background: [Palette.surface] separates. */
@Composable
fun quietGameButtonColors(palette: Palette) = ButtonDefaults.buttonColors(
    containerColor = Color(palette.surface),
    contentColor = Color(palette.text),
)

/** Quiet buttons sitting on a [Palette.surface] card (dialogs): dimmer inset. */
@Composable
fun insetGameButtonColors(palette: Palette) = ButtonDefaults.buttonColors(
    containerColor = Color(palette.surfaceDim),
    contentColor = Color(palette.textDim),
)

/**
 * Consumes back while [enabled], so overlays/dialogs dismiss before the
 * activity finishes (the "dismiss overlay → confirm → exit" ladder).
 */
@Composable
fun DismissOnBack(enabled: Boolean, onDismiss: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onDismiss)
}

/** Shared scrim + spring card entrance used by dialogs, overlays and sheets. */
@Composable
fun ModalScrim(visible: Boolean, content: @Composable () -> Unit) {
    // Start hidden so the first composition plays the entrance instead of
    // snapping straight to the visible state.
    val scrimState = remember { MutableTransitionState(false) }
    scrimState.targetState = visible
    val cardState = remember { MutableTransitionState(false) }
    cardState.targetState = visible
    AnimatedVisibility(
        visibleState = scrimState,
        enter = fadeIn(Motion.medium()),
        exit = fadeOut(Motion.fast()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(GameThemeSpec.SCRAMBLE_SCRIM_ALPHA)),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visibleState = cardState,
                enter = if (Motion.reduced) {
                    fadeIn(Motion.medium())
                } else {
                    scaleIn(initialScale = 0.85f, animationSpec = Motion.popSpring()) +
                        fadeIn(Motion.medium())
                },
                exit = scaleOut(targetScale = 0.9f, animationSpec = Motion.fast()),
            ) {
                content()
            }
        }
    }
}

/** Shared dialog card surface: radiusSheet, padded, palette.surface. */
@Composable
fun ModalCard(palette: Palette, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .padding(GameThemeSpec.spaceXl)
            .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusSheet))
            .padding(GameThemeSpec.spaceXl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    detail: String,
    confirmLabel: String = "Reset",
    cancelLabel: String = "Cancel",
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    palette: Palette,
) {
    BackHandler(onBack = onCancel)
    ModalScrim(visible = true) {
        ModalCard(palette) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color(palette.text))
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(palette.textDim),
                modifier = Modifier.padding(vertical = GameThemeSpec.spaceMd),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    GameThemeSpec.spaceMd,
                    Alignment.CenterHorizontally,
                ),
            ) {
                GameButton(
                    cancelLabel,
                    palette,
                    onCancel,
                    size = GameButtonSize.COMPACT,
                    colors = insetGameButtonColors(palette),
                )
                GameButton(confirmLabel, palette, { onConfirm(); onCancel() })
            }
        }
    }
}

@Composable
fun GameTopBar(
    title: String,
    palette: Palette,
    onBack: () -> Unit,
    onHelp: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(GameThemeSpec.spaceSm, GameThemeSpec.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusButton))
                .semantics { contentDescription = "Back" }
                .clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "←",
                color = Color(palette.text),
                fontSize = GameThemeSpec.typeTopBarGlyph,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            title,
            color = Color(palette.text),
            fontSize = GameThemeSpec.typeTopBarTitle,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = GameThemeSpec.spaceMd),
        )
        Spacer(modifier = Modifier.weight(1f))
        if (onHelp != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusButton))
                    .semantics { contentDescription = "How to play" }
                    .clickable { onHelp() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "?",
                    color = Color(palette.text),
                    fontSize = GameThemeSpec.typeTopBarGlyphSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun StatusLine(
    text: String,
    palette: Palette,
    modifier: Modifier = Modifier,
    swatchColor: Color? = null,
) {
    Row(
        modifier = modifier
            .padding(GameThemeSpec.spaceLg)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (swatchColor != null) {
            Box(
                modifier = Modifier
                    .padding(end = GameThemeSpec.spaceSm)
                    .size(10.dp)
                    .background(swatchColor, RoundedCornerShape(50)),
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = GameThemeSpec.typeStatus,
            color = Color(palette.textDim),
        )
    }
}

@Composable
fun HintLine(text: String, palette: Palette, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontSize = GameThemeSpec.typeHint,
        color = Color(palette.textDim),
        modifier = modifier,
    )
}

@Composable
fun GameResultOverlay(
    title: String,
    detail: String,
    palette: Palette,
    onNewGame: () -> Unit,
    onClose: (() -> Unit)? = null,
    won: Boolean = false,
) {
    ModalScrim(visible = true) {
        Box(contentAlignment = Alignment.Center) {
            if (won) {
                Confetti(palette = palette, modifier = Modifier.fillMaxSize())
            }
            ModalCard(palette) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Color(palette.text))
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(palette.textDim),
                    modifier = Modifier.padding(vertical = GameThemeSpec.spaceMd),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceSm)) {
                    GameButton("New game", palette, onNewGame)
                    if (onClose != null) {
                        GameButton("Close", palette, onClose, size = GameButtonSize.COMPACT, quiet = true)
                    }
                }
            }
        }
    }
}
