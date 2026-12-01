package com.micro.gameportal

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MinesweeperScreen(
    holder: MineHolder,
    palette: Palette,
    preset: Int,
    showHint: Boolean,
    flagMode: Boolean,
    clockRunning: Boolean,
    onBack: () -> Unit,
    onHelp: () -> Unit,
    elapsedMs: () -> Long,
    bestText: () -> String,
    onCellTap: (Int) -> Unit,
    onToggleFlag: (Int) -> Unit,
    onToggleFlagMode: () -> Unit,
    onNewGame: () -> Unit,
    onChangeField: (Int) -> Unit,
) {
    val field = holder.field
    val buttonColors = gameButtonColors(palette)

    // Confirmation state for destructive resets.
    var showConfirmField by remember { mutableStateOf(false) }
    var showConfirmNewGame by remember { mutableStateOf(false) }

    // Ticks the status line while the clock runs.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(clockRunning) {
        while (clockRunning) {
            delay(500)
            tick++
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        GameTopBar(
            title = "Minesweeper",
            palette = palette,
            onBack = onBack,
            onHelp = { onHelp() },
        )

        StatusLine(
            when {
                field.hitMine -> "Boom! ${field.flagsUsed} flags  ${elapsedMs() / 1000}s"
                field.isWon -> "Cleared in ${elapsedMs() / 1000}s!${bestText()}"
                else -> "Mines: ${field.mineCount - field.flagsUsed} left ·  ${elapsedMs() / 1000}s${bestText()}"
            },
            palette,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (showHint) {
            HintLine(
                "Tap to reveal · long-press to flag",
                palette,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .aspectRatio(field.cols.toFloat() / field.rows)
                    .background(Color(palette.surface), RoundedCornerShape(14.dp))
                    .padding(4.dp)
            ) {
                repeat(field.rows) { row ->
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        repeat(field.cols) { col ->
                            val index = row * field.cols + col
                            val state = field.states[index]
                            val revealed = state == Minefield.REVEALED
                            val flagged = state == Minefield.FLAGGED
                            val blast = state == Minefield.BLAST
                            val shownMine = field.isOver && field.mines[index]
                            val background = when {
                                blast -> 0xFFE53935.toInt()
                                revealed -> 0xFF5A4E3A.toInt()
                                flagged -> 0xFF6D5C43.toInt()
                                else -> if (shownMine) 0xFFE53935.toInt() else 0xFF8A7A5E.toInt()
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(2.dp)
                                    .background(Color(background), RoundedCornerShape(6.dp))
                                    .combinedClickable(
                                        onClick = { onCellTap(index) },
                                        onLongClick = { onToggleFlag(index) },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                val text = when {
                                    revealed -> field.adjacentMines(index).takeIf { it > 0 }?.toString()
                                    flagged -> "⚑"
                                    blast -> "✸"
                                    shownMine -> "✸"
                                    else -> null
                                }
                                if (text != null) {
                                    Text(
                                        text,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(
                                            if (blast || shownMine) 0xFFFFFFFF.toInt()
                                            else countColor(field.adjacentMines(index)),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GameButton("Flag mode: ${if (flagMode) "on" else "off"}", palette, onToggleFlagMode, size = GameButtonSize.WIDE)
            GameButton(
                "Field: ${GameSettings.MINESWEEPER_PRESETS[preset]}",
                palette,
                { showConfirmField = true },
                size = GameButtonSize.WIDE,
                quiet = true,
            )
            // Field change resets the whole board.
            if (showConfirmField) {
                ConfirmDialog(
                    title = "Change field?",
                    detail = "The current board and progress will be reset.",
                    confirmLabel = "Change field",
                    cancelLabel = "Keep field",
                    onConfirm = { onChangeField((preset + 1) % GameSettings.MINESWEEPER_PRESETS.size); showConfirmField = false },
                    onCancel = { showConfirmField = false },
                    palette = palette,
                )
            }
            GameButton("New game", palette, { showConfirmNewGame = true })
            if (showConfirmNewGame) {
                ConfirmDialog(
                    title = "New game?",
                    detail = "Your current progress will be lost.",
                    onConfirm = { onNewGame(); showConfirmNewGame = false },
                    onCancel = { showConfirmNewGame = false },
                    palette = palette,
                )
            }
        }
    }
}

private fun countColor(count: Int): Int = when (count) {
    1 -> 0xFF00E5FF.toInt()
    2 -> 0xFF00C853.toInt()
    3 -> 0xFFFF4081.toInt()
    else -> 0xFFF5F5F5.toInt()
}
