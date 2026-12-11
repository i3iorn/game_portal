package com.micro.gameportal

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

/**
 * Connect Four in Compose: tap a column to drop your disc; connect four to win.
 * The [ConnectFourHolder] exposes the mutable game behind Compose state, and the
 * existing [ConnectFourBoardView] canvas is embedded via AndroidView.
 */
class ConnectFourHolder(initial: ConnectFourGame) {
    var version by mutableIntStateOf(0)
        private set
    var game: ConnectFourGame = initial
        private set

    fun drop(col: Int): Boolean {
        val ok = game.drop(col)
        version++
        return ok
    }

    fun newGame() { game.newGame(); version++ }
    fun restore(cells: IntArray, current: Int) { game.restore(cells, current); version++ }
}

class ConnectFourActivity : ComponentActivity() {

    private lateinit var holder: ConnectFourHolder
    private val settings by lazy { GameSettings(this) }
    private var aiEnabled by mutableStateOf(false)
    private var showOverlay by mutableStateOf(false)
    private var overlayTitle by mutableStateOf("")
    private var pendingAi: Runnable? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        holder = ConnectFourHolder(ConnectFourGame())
        restoreOrStart(savedInstanceState)

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                DismissOnBack(showOverlay) { showOverlay = false }
                Surface(modifier = Modifier.fillMaxSize()) {
                    ConnectFourScreen(
                        holder = holder,
                        palette = palette,
                        aiEnabled = aiEnabled,
                        showHint = !settings.hintSeen("connect4"),
                        onColumnTap = ::onColumnTapped,
                        onSwitchOpponent = ::onSwitchOpponent,
                        onNewGame = ::onNewGame,
                        onBack = { Ui.back(this) },
                        onHelp = { GameHelp.show(this, "connect4") },
                    )
                    if (showOverlay) {
                        GameResultOverlay(
                            title = overlayTitle,
                            detail = "Tap New game below for a rematch",
                            palette = palette,
                            onNewGame = {
                                Autosave.clear(this, "connect4")
                                holder.newGame()
                                showOverlay = false
                            },
                            onClose = { showOverlay = false },
                            // Confetti only when the human (RED) won, or any win in 2-player mode.
                            won = holder.game.winner == ConnectFourGame.RED ||
                                (holder.game.winner != ConnectFourGame.EMPTY && !aiEnabled),
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_CELLS, holder.game.cells)
        outState.putInt(STATE_CURRENT, holder.game.current)
    }

    override fun onPause() {
        super.onPause()
        if (holder.game.isOver) {
            Autosave.clear(this, "connect4")
        } else {
            Autosave.prefs(this, "connect4").edit()
                .putString("cells", holder.game.cells.joinToString(","))
                .putInt("current", holder.game.current)
                .apply()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelPendingAi()
    }

    private companion object {
        const val AI_DELAY_MS = 400L
        const val STATE_CELLS = "cells"
        const val STATE_CURRENT = "current"
    }

    private fun restoreOrStart(saved: Bundle?) {
        val cells = saved?.getIntArray(STATE_CELLS)
        if (cells != null) {
            holder.restore(cells, saved.getInt(STATE_CURRENT))
        } else if (saved == null && Autosave.exists(this, "connect4", "cells")) {
            val autosave = Autosave.prefs(this, "connect4")
            holder.restore(
                autosave.getString("cells", "")!!.split(",").map { it.toInt() }.toIntArray(),
                autosave.getInt("current", ConnectFourGame.RED),
            )
        }
    }

    /** Routes a board column tap into the game; mirrors the View version's flow. */
    private fun onColumnTapped(col: Int) {
        settings.markHintSeen("connect4")
        if (!holder.drop(col)) return
        Feedback.play(this, Feedback.Sound.DROP)
        Feedback.haptic(window.decorView, Feedback.HapticStrength.LIGHT)
        if (holder.game.isOver) {
            finishRound()
        } else {
            scheduleAiMove()
        }
    }

    /** Shared end-of-round handling for human and AI moves: feedback, stats,
     *  autosave cleanup and the result overlay. */
    private fun finishRound() {
        Feedback.haptic(window.decorView)
        val humanWon = holder.game.winner == ConnectFourGame.RED
        when {
            holder.game.winner == ConnectFourGame.EMPTY -> Feedback.play(this, Feedback.Sound.TICK)
            !aiEnabled || humanWon -> Feedback.play(this, Feedback.Sound.SUCCESS)
            else -> Feedback.play(this, Feedback.Sound.ERROR) // AI (YELLOW) beat the human
        }
        GameStats.recordEnd(this, "connect4", won = humanWon)
        Autosave.clear(this, "connect4")
        overlayTitle = when {
            holder.game.winner == ConnectFourGame.RED -> "RED wins!"
            holder.game.winner == ConnectFourGame.YELLOW -> "YELLOW wins!"
            else -> "Draw"
        }
        showOverlay = true
    }

    private fun onSwitchOpponent() {
        aiEnabled = !aiEnabled
        cancelPendingAi()
        Autosave.clear(this, "connect4")
        holder.newGame()
        showOverlay = false
    }

    private fun onNewGame() {
        Autosave.clear(this, "connect4")
        cancelPendingAi()
        holder.newGame()
        showOverlay = false
    }

    private fun cancelPendingAi() {
        pendingAi?.let { mainHandler.removeCallbacks(it) }
        pendingAi = null
    }

    /** Queues the AI's reply (YELLOW) when enabled, cancelling any pending one. */
    private fun scheduleAiMove() {
        cancelPendingAi()
        if (!aiEnabled || holder.game.isOver) return
        val runnable = Runnable {
            pendingAi = null
            if (!aiEnabled || holder.game.isOver || holder.game.current != ConnectFourGame.YELLOW) return@Runnable
            val col = ConnectFourAi(holder.game).bestMove()
            if (col >= 0 && holder.drop(col)) {
                Feedback.play(this, Feedback.Sound.DROP)
                if (holder.game.isOver) {
                    finishRound()
                }
            }
        }
        pendingAi = runnable
        mainHandler.postDelayed(runnable, AI_DELAY_MS)
    }
}

@Composable
private fun ConnectFourScreen(
    holder: ConnectFourHolder,
    palette: Palette,
    aiEnabled: Boolean,
    showHint: Boolean,
    onColumnTap: (Int) -> Unit,
    onSwitchOpponent: () -> Unit,
    onNewGame: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    var hintVisible by remember { mutableStateOf(showHint) }
    var showConfirmOpponent by remember { mutableStateOf(false) }
    var showConfirmNewGame by remember { mutableStateOf(false) }
    val version = holder.version // subscribes the screen to game mutations
    val game = holder.game
    val status = when {
        game.winner != ConnectFourGame.EMPTY ->
            if (game.winner == ConnectFourGame.RED) "RED wins!" else "YELLOW wins!"
        game.isFull -> "Draw — board is full."
        aiEnabled && game.current == ConnectFourGame.YELLOW -> "Opponent thinking…"
        else -> if (game.current == ConnectFourGame.RED) "RED to move" else "YELLOW to move"
    }

    fun dropIn(col: Int) {
        if (hintVisible) hintVisible = false
        onColumnTap(col)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        GameTopBar(title = "Connect Four", palette = palette, onBack = onBack, onHelp = onHelp)

        StatusLine(
            status,
            palette,
            modifier = Modifier.align(Alignment.CenterHorizontally),
            swatchColor = when {
                game.winner == ConnectFourGame.RED || game.current == ConnectFourGame.RED ->
                    Color(0xFFE53935)
                game.winner == ConnectFourGame.YELLOW || game.current == ConnectFourGame.YELLOW ->
                    Color(0xFFFFD54F)
                else -> null
            },
        )
        if (hintVisible) {
            HintLine(
                "Tap a column to drop your disc",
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
                    ConnectFourBoardView(context).apply {
                        onColumnTapped = { col -> dropIn(col) }
                    }
                },
                update = {
                    it.game = game
                    it.lastDrop = game.lastDrop
                    it.contentDescription = "Connect Four board. $status. Tap a column to drop a disc."
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(7f / 6f),
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GameButton(
                "Opponent: ${if (aiEnabled) "on" else "off"}",
                palette,
                { showConfirmOpponent = true },
                size = GameButtonSize.WIDE,
                quiet = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
            GameButton("New game", palette, { showConfirmNewGame = true })
            if (showConfirmOpponent) {
                ConfirmDialog(
                    title = "Switch opponent?",
                    detail = if (aiEnabled) "The current game will reset for two players."
                    else "The current game will reset for the AI opponent.",
                    confirmLabel = "Switch",
                    cancelLabel = "Cancel",
                    onConfirm = { onSwitchOpponent(); showConfirmOpponent = false },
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
