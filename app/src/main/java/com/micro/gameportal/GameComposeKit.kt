package com.micro.gameportal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared Compose components for migrated game screens.

 Button scale mirrors [Ui.ButtonSize] on the View side so every screen in the
 app renders identical buttons: fixed widths, fixed heights, 10dp corners. */

/** Size classes for [GameButton]; values match [Ui.ButtonSize]. */
enum class GameButtonSize(val minWidthDp: Int, val heightDp: Int) {
    COMPACT(112, 44),
    MEDIUM(168, 48),
    WIDE(232, 48),
}

/** The one Compose button style: rounded 10dp, fixed size, 14sp caps label. */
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
    Button(
        onClick = onClick,
        modifier = modifier
            .widthIn(min = size.minWidthDp.dp)
            .height(size.heightDp.dp),
        shape = RoundedCornerShape(10.dp),
        colors = colors
            ?: if (quiet) quietGameButtonColors(palette) else gameButtonColors(palette),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun gameButtonColors(palette: Palette) = ButtonDefaults.buttonColors(
    containerColor = Color(palette.primary),
    contentColor = Color(palette.text),
)

/** Quiet buttons sitting on the page background: [Palette.surface] separates. */
@Composable
fun quietGameButtonColors(palette: Palette) = ButtonDefaults.buttonColors(
    containerColor = Color(palette.surface),
    contentColor = Color(palette.text),
)

/** Empty board cells: surface lifted toward white so cells read against the card. */
fun Palette.boardEmptyColor(): Color =
    lerp(Color(surface), Color.White, 0.12f)

/** Quiet buttons sitting on a [Palette.surface] card (dialogs): dimmer inset. */
@Composable
fun insetGameButtonColors(palette: Palette) = ButtonDefaults.buttonColors(
    containerColor = Color(palette.surfaceDim),
    contentColor = Color(palette.textDim),
)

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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .background(Color(palette.surface), RoundedCornerShape(18.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color(palette.text))
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(palette.textDim),
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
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
        modifier = Modifier.fillMaxWidth().padding(8.dp, 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(Color(palette.surface), RoundedCornerShape(10.dp))
                .clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Text("←", color = Color(palette.text), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Text(title, color = Color(palette.text), modifier = Modifier.padding(start = 12.dp))
        Spacer(modifier = Modifier.weight(1f))
        if (onHelp != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Color(palette.surface), RoundedCornerShape(10.dp))
                    .clickable { onHelp() },
                contentAlignment = Alignment.Center,
            ) {
                Text("?", color = Color(palette.text), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun StatusLine(text: String, palette: Palette, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Color(palette.textDim),
        modifier = modifier.padding(16.dp),
    )
}

@Composable
fun HintLine(text: String, palette: Palette, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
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
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .background(Color(palette.surface), RoundedCornerShape(18.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color(palette.text))
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(palette.textDim),
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GameButton("New game", palette, onNewGame)
                if (onClose != null) {
                    GameButton("Close", palette, onClose, size = GameButtonSize.COMPACT, quiet = true)
                }
            }
        }
    }
}
