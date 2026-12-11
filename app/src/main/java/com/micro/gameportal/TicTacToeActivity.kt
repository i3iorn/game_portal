package com.micro.gameportal

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** Tic-tac-toe: two players locally, or a built-in opponent at three strengths. */
class TicTacToeHolder(initial: TicTacToeGame) {
    var version by mutableIntStateOf(0)
        private set
    var game: TicTacToeGame = initial
        private set

    fun play(index: Int): Boolean {
        val played = game.play(index)
        if (played) version++
        return played
    }

    fun restore(cells: IntArray, current: Int) {
        game.restore(cells, current)
        version++
    }

    fun reset() {
        game.reset()
        version++
    }
}

class TicTacToeActivity : ComponentActivity() {

    private companion object {
        const val AI_DELAY_MS = 350L
        const val STATE_CELLS = "cells"
        const val STATE_CURRENT = "current"
        const val STATE_MODE = "mode"
    }

    private lateinit var holder: TicTacToeHolder
    private val settings by lazy { GameSettings(this) }
    private var showOverlay by mutableStateOf(false)
    private var mode by mutableStateOf(TicTacToeAi.Difficulty.HUMAN)

    private val aiHandler = Handler(Looper.getMainLooper())
    private var pendingAi: Runnable? = null
    private var endRecorded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        holder = TicTacToeHolder(TicTacToeGame())
        restoreOrStart(savedInstanceState)
        if (savedInstanceState == null && Autosave.exists(this, "ttt", "cells")) {
            val autosave = Autosave.prefs(this, "ttt")
            val cells = autosave.getString("cells", "")!!.split(",").map { it.toInt() }.toIntArray()
            holder.restore(cells, autosave.getInt("current", TicTacToeGame.X))
            scheduleAiMove()
            checkGameEnd()
        }

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                DismissOnBack(showOverlay) { showOverlay = false }
                Surface(modifier = Modifier.fillMaxSize()) {
                    TicTacToeScreen(
                        holder = holder,
                        palette = palette,
                        mode = mode,
                        showHint = !settings.hintSeen("ttt"),
                        onCellTapped = ::onCellTapped,
                        onCycleOpponent = ::cycleOpponent,
                        onNewGame = ::onNewGame,
                        onBack = { Ui.back(this) },
                        onHelp = { GameHelp.show(this, "ttt") },
                    )
                    if (showOverlay) {
                        GameResultOverlay(
                            title = when {
                                holder.game.winner == TicTacToeGame.X -> "X wins!"
                                holder.game.winner == TicTacToeGame.O -> "O wins!"
                                else -> "Draw"
                            },
                            detail = "Tap New game below for a rematch",
                            palette = palette,
                            onNewGame = ::onNewGame,
                            onClose = { showOverlay = false },
                            // Confetti only when the human (X) won, or any win in 2-player mode.
                            won = holder.game.winner == TicTacToeGame.X ||
                                (holder.game.winner != TicTacToeGame.EMPTY &&
                                    mode == TicTacToeAi.Difficulty.HUMAN),
                        )
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (holder.game.winner != TicTacToeGame.EMPTY || holder.game.isFull) {
            Autosave.clear(this, "ttt")
        } else {
            Autosave.prefs(this, "ttt").edit()
                .putString("cells", holder.game.cells.joinToString(","))
                .putInt("current", holder.game.current)
                .putInt("mode", mode.ordinal)
                .apply()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_CELLS, holder.game.cells)
        outState.putInt(STATE_CURRENT, holder.game.current)
        outState.putInt(STATE_MODE, mode.ordinal)
    }

    private fun restoreOrStart(saved: Bundle?) {
        val savedOrdinal = saved?.getInt(STATE_MODE, -1) ?: -1
        mode = TicTacToeAi.Difficulty.entries.getOrElse(
            if (savedOrdinal >= 0) savedOrdinal else settings.ticTacToeOpponent,
        ) { TicTacToeAi.Difficulty.HUMAN }
        val cells = saved?.getIntArray(STATE_CELLS)
        if (cells != null) {
            holder.restore(cells, saved.getInt(STATE_CURRENT))
            // A finished board restored from instance state was already
            // recorded by the previous instance; don't count it again.
            if (holder.game.winner != TicTacToeGame.EMPTY || holder.game.isFull) endRecorded = true
        }
        scheduleAiMove()
        checkGameEnd()
    }

    /** Applies the opponent switch. The screen already asked for confirmation
     *  via its Compose dialog, so this must not show a second dialog. */
    private fun cycleOpponent() {
        val next = TicTacToeAi.Difficulty.entries[(mode.ordinal + 1) % TicTacToeAi.Difficulty.entries.size]
        mode = next
        settings.ticTacToeOpponent = next.ordinal
        endRecorded = false
        holder.reset()
        scheduleAiMove()
    }

    private fun modeLabel(): String = when (mode) {
        TicTacToeAi.Difficulty.HUMAN -> "2 players"
        TicTacToeAi.Difficulty.EASY -> "Easy"
        TicTacToeAi.Difficulty.MEDIUM -> "Medium"
        TicTacToeAi.Difficulty.HARD -> "Hard"
    }

    private fun onCellTapped(index: Int) {
        if (mode != TicTacToeAi.Difficulty.HUMAN && holder.game.current == TicTacToeGame.O) return
        if (!holder.play(index)) return
        settings.markHintSeen("ttt")
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        scheduleAiMove()
        checkGameEnd()
    }

    private fun onNewGame() {
        endRecorded = false
        holder.reset()
        scheduleAiMove()
        showOverlay = false
    }

    /** Queues the AI's move (non-HUMAN modes play O), cancelling any pending one. */
    private fun scheduleAiMove() {
        pendingAi?.let { aiHandler.removeCallbacks(it) }
        pendingAi = null
        if (mode == TicTacToeAi.Difficulty.HUMAN || holder.game.winner != TicTacToeGame.EMPTY || holder.game.isFull) return
        val runnable = Runnable {
            pendingAi = null
            // Only ever move as O, and only if the position is still live (guards
            // against stale callbacks firing after a reset or a human move).
            if (mode == TicTacToeAi.Difficulty.HUMAN || holder.game.current != TicTacToeGame.O) return@Runnable
            if (holder.game.winner != TicTacToeGame.EMPTY || holder.game.isFull) return@Runnable
            val move = TicTacToeAi(holder.game, mode).bestMove()
            if (move >= 0 && holder.play(move)) {
                window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                checkGameEnd()
            }
        }
        pendingAi = runnable
        aiHandler.postDelayed(runnable, AI_DELAY_MS)
    }

    /** Fires end-of-game feedback, stats and the result overlay once per finished
     *  game. Restoring a finished board (rotation/process death) re-shows the
     *  overlay without recording the result or replaying the sound again. */
    private fun checkGameEnd() {
        if (holder.game.winner == TicTacToeGame.EMPTY && !holder.game.isFull) return
        if (!endRecorded) {
            endRecorded = true
            when {
                holder.game.winner == TicTacToeGame.EMPTY ->
                    Feedback.play(this, Feedback.Sound.TICK) // draw: no fanfare
                mode == TicTacToeAi.Difficulty.HUMAN || holder.game.winner == TicTacToeGame.X ->
                    Feedback.play(this, Feedback.Sound.SUCCESS)
                else -> Feedback.play(this, Feedback.Sound.ERROR) // AI (O) beat the human
            }
            GameStats.recordEnd(this, "ttt", won = holder.game.winner == TicTacToeGame.X)
        }
        showOverlay = true
    }
}

@Composable
private fun TicTacToeScreen(
    holder: TicTacToeHolder,
    palette: Palette,
    mode: TicTacToeAi.Difficulty,
    showHint: Boolean,
    onCellTapped: (Int) -> Unit,
    onCycleOpponent: () -> Unit,
    onNewGame: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    // Read the version so mutations of the same game instance trigger recomposition.
    holder.version
    var hintVisible by remember { mutableStateOf(showHint) }
    var showConfirmOpponent by remember { mutableStateOf(false) }
    var showConfirmNewGame by remember { mutableStateOf(false) }

    val status = when {
        holder.game.winner != TicTacToeGame.EMPTY ->
            if (holder.game.winner == TicTacToeGame.X) "X wins!" else "O wins!"
        holder.game.isFull -> "Draw — board is full."
        else -> if (holder.game.current == TicTacToeGame.X) "X to move" else "O to move"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        GameTopBar(title = "Tic Tac Toe", palette = palette, onBack = onBack, onHelp = onHelp)

        StatusLine(status, palette, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (hintVisible) {
            HintLine(
                "Get three in a row before your opponent",
                palette,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = GameThemeSpec.boardMaxWidth)
                    .fillMaxWidth()
                    .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusCard))
                    .padding(GameThemeSpec.spaceSm)
            ) {
                AndroidView(
                factory = { context ->
                    val view = TicTacToeBoardView(context)
                    view.onCellTapped = { index ->
                        onCellTapped(index)
                        hintVisible = false
                    }
                    view
                },
                update = { board ->
                    board.game = holder.game
                    board.contentDescription = "Tic-tac-toe board. $status"
                    board.invalidate()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GameButton(
                "Opponent: ${modeLabel(mode)}",
                palette,
                { showConfirmOpponent = true },
                size = GameButtonSize.WIDE,
                quiet = true,
            )
            GameButton("New game", palette, { showConfirmNewGame = true })
            if (showConfirmOpponent) {
                ConfirmDialog(
                    title = "Switch opponent?",
                    detail = "The current game will reset to ${
                        TicTacToeAi.Difficulty.entries[(mode.ordinal + 1) % TicTacToeAi.Difficulty.entries.size].name.lowercase()
                    }.",
                    confirmLabel = "Switch",
                    cancelLabel = "Cancel",
                    onConfirm = { onCycleOpponent(); showConfirmOpponent = false },
                    onCancel = { showConfirmOpponent = false },
                    palette = palette,
                )
            }
            if (showConfirmNewGame) {
                ConfirmDialog(
                    title = "New game?",
                    detail = "Your current progress will be lost.",
                    confirmLabel = "New game",
                    cancelLabel = "Cancel",
                    onConfirm = { onNewGame(); showConfirmNewGame = false },
                    onCancel = { showConfirmNewGame = false },
                    palette = palette,
                )
            }
        }
    }
}

private fun modeLabel(mode: TicTacToeAi.Difficulty): String = when (mode) {
    TicTacToeAi.Difficulty.HUMAN -> "2 players"
    TicTacToeAi.Difficulty.EASY -> "Easy"
    TicTacToeAi.Difficulty.MEDIUM -> "Medium"
    TicTacToeAi.Difficulty.HARD -> "Hard"
}
