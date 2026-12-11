package com.micro.gameportal

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Reversi (Othello) in Compose: tap a highlighted square to place your disc;
 * the AI plays Light. The [ReversiHolder] exposes the mutable game behind
 * Compose state; the opponent setting lives in the activity like Connect Four.
 */
class ReversiHolder(initial: ReversiGame) {
    var version by mutableIntStateOf(0)
        private set
    var game: ReversiGame = initial
        private set

    fun play(index: Int): Boolean {
        val ok = game.play(index)
        if (ok) version++
        return ok
    }

    fun passIfNoMove(): Boolean {
        val passed = game.passIfNoMove()
        if (passed) version++
        return passed
    }

    fun newGame() { game.newGame(); version++ }
    fun restore(cells: IntArray, current: Int) { game.restore(cells, current); version++ }
}

class ReversiActivity : ComponentActivity() {

    private lateinit var holder: ReversiHolder
    private val settings by lazy { GameSettings(this) }
    private var aiEnabled by mutableStateOf(false)
    private var showOverlay by mutableStateOf(false)
    private var pendingAi: Runnable? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        holder = ReversiHolder(ReversiGame())
        restoreOrStart(savedInstanceState)
        holder.passIfNoMove()

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                DismissOnBack(showOverlay) { showOverlay = false }
                Surface(modifier = Modifier.fillMaxSize()) {
                    ReversiScreen(
                        holder = holder,
                        palette = palette,
                        aiEnabled = aiEnabled,
                        showHint = !settings.hintSeen("reversi"),
                        onCellTap = ::onCellTapped,
                        onSwitchOpponent = ::onSwitchOpponent,
                        onNewGame = ::onNewGame,
                        onBack = { Ui.back(this) },
                        onHelp = { GameHelp.show(this, "reversi") },
                    )
                    if (showOverlay) {
                        val detail = "Dark ${holder.game.darkCount} \u00b7 Light ${holder.game.lightCount}"
                        GameResultOverlay(
                            title = when (holder.game.winner()) {
                                ReversiGame.DARK -> "Dark wins!"
                                ReversiGame.LIGHT -> "Light wins!"
                                else -> "Draw"
                            },
                            detail = detail,
                            palette = palette,
                            onNewGame = {
                                Autosave.clear(this, "reversi")
                                holder.newGame()
                                showOverlay = false
                            },
                            onClose = { showOverlay = false },
                            // Confetti only when the human (Dark) won, or any win in 2-player mode.
                            won = holder.game.winner() == ReversiGame.DARK ||
                                (holder.game.winner() != ReversiGame.EMPTY && !aiEnabled),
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
            Autosave.clear(this, "reversi")
        } else {
            Autosave.prefs(this, "reversi").edit()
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
        } else if (saved == null && Autosave.exists(this, "reversi", "cells")) {
            val autosave = Autosave.prefs(this, "reversi")
            val savedCells = autosave.getString("cells", "").orEmpty()
                .split(",").mapNotNull { it.toIntOrNull() }.toIntArray()
            if (savedCells.size == 64) {
                holder.restore(savedCells, autosave.getInt("current", ReversiGame.DARK))
            }
        }
    }

    /** Routes a board tap into the game; human acts only on their own turn. */
    private fun onCellTapped(index: Int) {
        if (holder.game.isOver) return
        if (aiEnabled && holder.game.current != ReversiGame.DARK) return
        settings.markHintSeen("reversi")
        if (!holder.play(index)) return
        Feedback.play(this, Feedback.Sound.PLACE)
        Feedback.haptic(window.decorView, Feedback.HapticStrength.LIGHT)
        afterMove()
    }

    /** Checks the round end and queues the AI's reply when it is Light's turn. */
    private fun afterMove() {
        if (holder.game.isOver) {
            finishRound()
            return
        }
        // A mover whose opponent (or themselves) cannot move hands the turn over.
        holder.passIfNoMove()
        scheduleAiMove()
    }

    private fun finishRound() {
        cancelPendingAi()
        Autosave.clear(this, "reversi")
        val darkWins = holder.game.winner() == ReversiGame.DARK
        if (aiEnabled) {
            GameStats.recordEnd(this, "reversi", won = darkWins)
            if (darkWins) {
                Feedback.play(this, Feedback.Sound.SUCCESS)
                Feedback.haptic(window.decorView)
            }
        }
        showOverlay = true
    }

    private fun onSwitchOpponent() {
        aiEnabled = !aiEnabled
        cancelPendingAi()
        Autosave.clear(this, "reversi")
        holder.newGame()
        showOverlay = false
    }

    private fun onNewGame() {
        Autosave.clear(this, "reversi")
        cancelPendingAi()
        holder.newGame()
        showOverlay = false
    }

    private fun cancelPendingAi() {
        pendingAi?.let { mainHandler.removeCallbacks(it) }
        pendingAi = null
    }

    /** Queues the AI's reply (Light) when enabled, cancelling any pending one. */
    private fun scheduleAiMove() {
        cancelPendingAi()
        if (!aiEnabled || holder.game.isOver) return
        if (holder.game.current != ReversiGame.LIGHT) return
        val runnable = Runnable {
            pendingAi = null
            if (!aiEnabled || holder.game.isOver || holder.game.current != ReversiGame.LIGHT) return@Runnable
            val index = reversiBestMove(holder.game)
            if (index >= 0 && holder.play(index)) {
                Feedback.play(this@ReversiActivity, Feedback.Sound.PLACE)
                Feedback.haptic(window.decorView, Feedback.HapticStrength.LIGHT)
                if (holder.game.isOver) {
                    finishRound()
                } else {
                    // The AI's move may hand the turn back via a pass.
                    scheduleAiMove()
                }
            }
        }
        pendingAi = runnable
        mainHandler.postDelayed(runnable, AI_DELAY_MS)
    }
}

@Composable
private fun ReversiScreen(
    holder: ReversiHolder,
    palette: Palette,
    aiEnabled: Boolean,
    showHint: Boolean,
    onCellTap: (Int) -> Unit,
    onSwitchOpponent: () -> Unit,
    onNewGame: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    var hintVisible by remember { mutableStateOf(showHint) }
    var showConfirmOpponent by remember { mutableStateOf(false) }
    var showConfirmNewGame by remember { mutableStateOf(false) }
    var highlightFlips by remember { mutableStateOf(false) }
    val version = holder.version // subscribes the screen to game mutations
    val game = holder.game
    LaunchedEffect(version) {
        if (game.lastFlips.isNotEmpty()) {
            highlightFlips = true
            kotlinx.coroutines.delay(400)
            highlightFlips = false
        }
    }
    val delta = game.lastDarkDelta
    val counts = "Dark ${game.darkCount} \u00b7 Light ${game.lightCount}" +
        if (delta != 0) " (${if (delta > 0) "+" else ""}$delta)" else ""
    val status = when {
        game.isOver -> when (game.winner()) {
            ReversiGame.DARK -> "Dark wins!"
            ReversiGame.LIGHT -> "Light wins!"
            else -> "Draw"
        }
        aiEnabled && game.current == ReversiGame.LIGHT -> "$counts \u2014 opponent thinking"
        game.passed -> "$counts \u2014 ${if (game.current == ReversiGame.DARK) "Light" else "Dark"} passes"
        aiEnabled -> "$counts \u2014 your move"
        else -> "$counts \u2014 ${if (game.current == ReversiGame.DARK) "Dark" else "Light"}'s move"
    }
    val legal = game.legalMoves(game.current)

    fun tap(index: Int) {
        if (hintVisible) hintVisible = false
        onCellTap(index)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        GameTopBar(title = "Reversi", palette = palette, onBack = onBack, onHelp = onHelp)

        StatusLine(status, palette, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (hintVisible) {
            HintLine(
                "Tap a highlighted square to place your disc",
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
                    .aspectRatio(1f)
                    .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusCard))
                    .padding(6.dp)
            ) {
                repeat(8) { row ->
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        repeat(8) { col ->
                            val index = row * 8 + col
                            val value = game.cells[index]
                            val isLegal = index in legal
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(2.dp)
                                    .background(palette.boardEmptyColor(), RoundedCornerShape(6.dp))
                                    .semantics {
                                        contentDescription = when {
                                            value == ReversiGame.DARK -> "Dark disc, row ${row + 1}, column ${col + 1}"
                                            value == ReversiGame.LIGHT -> "Light disc, row ${row + 1}, column ${col + 1}"
                                            isLegal && !game.isOver -> "Empty square, row ${row + 1}, column ${col + 1}. Tap to place a disc"
                                            else -> "Empty square, row ${row + 1}, column ${col + 1}"
                                        }
                                    }
                                    .then(
                                        if (isLegal && !game.isOver) {
                                            Modifier.clickable { tap(index) }
                                        } else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    value == ReversiGame.DARK || value == ReversiGame.LIGHT ->
                                        key(index) {
                                            ReversiDisc(
                                                value = value,
                                                flipped = index in game.lastFlips,
                                                version = version,
                                                highlight = highlightFlips && index in game.lastFlips,
                                                palette = palette,
                                                modifier = Modifier
                                                    .fillMaxSize(0.76f) // ~12% inset on each side
                                                    .then(
                                                        if (highlightFlips && index in game.lastFlips) {
                                                            Modifier.border(
                                                                2.dp,
                                                                Color(palette.accent),
                                                                CircleShape,
                                                            )
                                                        } else {
                                                            Modifier
                                                        },
                                                    ),
                                            )
                                        }
                                    isLegal -> Box(
                                        modifier = Modifier
                                            .fillMaxSize(0.34f)
                                            .background(
                                                Color(palette.text).copy(alpha = 0.8f),
                                                RoundedCornerShape(50),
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
            GameButton(
                "Opponent: ${if (aiEnabled) "AI" else "2 players"}",
                palette,
                { showConfirmOpponent = true },
                size = GameButtonSize.WIDE,
                quiet = true,
            )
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

/** A disc that flips 180° after a capture, swapping colour at the midpoint. */
@Composable
private fun ReversiDisc(
    value: Int,
    flipped: Boolean,
    version: Int,
    highlight: Boolean,
    palette: Palette,
    modifier: Modifier = Modifier,
) {
    val rotation = remember { Animatable(0f) }
    val newColor = if (value == ReversiGame.DARK) {
        lerp(Color(palette.background), Color.Black, 0.55f)
    } else {
        Color(palette.accent)
    }
    val oldColor = if (value == ReversiGame.DARK) {
        Color(palette.accent)
    } else {
        lerp(Color(palette.background), Color.Black, 0.55f)
    }
    LaunchedEffect(version) {
        if (flipped) {
            rotation.snapTo(0f)
            rotation.animateTo(
                targetValue = 180f,
                animationSpec = tween(
                    durationMillis = Motion.durationMillis(260),
                    easing = FastOutSlowInEasing,
                ),
            )
        } else {
            rotation.snapTo(0f)
        }
    }
    val shown = if (flipped && rotation.value < 90f) oldColor else newColor
    Box(
        modifier = modifier
            .graphicsLayer { rotationY = if (flipped) rotation.value else 0f }
            .background(shown, RoundedCornerShape(50))
            .then(
                if (highlight) {
                    Modifier.border(2.dp, Color(palette.accent), CircleShape)
                } else {
                    Modifier
                },
            ),
    )
}
