package com.micro.gameportal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * Per-game stats sheet opened from a long-press (or the info chip) on a home
 * card: played / won / win rate with a confirmed reset.
 */
@Composable
fun GameStatsSheet(
    title: String,
    game: String,
    palette: Palette,
    activity: android.app.Activity,
    onDismiss: () -> Unit,
) {
    var refresh by remember { mutableStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    val totals = remember(refresh) { GameStats.totals(activity, game) }
    val accent = Color(palette.accent)

    DismissOnBack(enabled = true) {
        if (confirmReset) confirmReset = false else onDismiss()
    }
    ModalScrim(visible = true, onDismiss = onDismiss) {
        ModalCard(palette) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color(palette.text),
            )
            if (totals == null) {
                Text(
                    "No games finished yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(palette.textDim),
                    modifier = Modifier.padding(vertical = GameThemeSpec.spaceMd),
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = GameThemeSpec.spaceMd)
                        .background(
                            Color(palette.surfaceDim),
                            RoundedCornerShape(GameThemeSpec.radiusCard),
                        )
                        .padding(GameThemeSpec.spaceMd),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    StatCell("Played", totals.played.toString(), accent, palette)
                    StatCell("Won", totals.won.toString(), accent, palette)
                    StatCell("Win rate", "${totals.winRate}%", accent, palette)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceSm)) {
                if (totals != null) {
                    GameButton(
                        "Reset stats",
                        palette,
                        { confirmReset = true },
                        size = GameButtonSize.COMPACT,
                        quiet = true,
                    )
                }
                GameButton(
                    "Close",
                    palette,
                    onDismiss,
                    size = GameButtonSize.COMPACT,
                    quiet = true,
                )
            }
        }
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Reset stats?",
            detail = "All recorded results for $title will be cleared.",
            confirmLabel = "Reset",
            onConfirm = {
                GameStats.reset(activity, game)
                refresh++
            },
            onCancel = { confirmReset = false },
            palette = palette,
        )
    }
}

@Composable
private fun StatCell(label: String, value: String, accent: Color, palette: Palette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = Color(palette.text))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(palette.textDim))
    }
}
