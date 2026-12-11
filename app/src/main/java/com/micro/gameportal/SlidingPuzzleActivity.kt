package com.micro.gameportal

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Sliding number puzzle with a move counter, timer and best scores.
 * Board size comes from Settings; state survives rotation.
 * Ported to Compose: the board is a pure-Compose grid of numbered cells.
 */
class SlidingPuzzleHolder(initial: SlidingPuzzleGame) {
    var version by mutableIntStateOf(0)
        private set
    var game: SlidingPuzzleGame = initial
        private set

    /** Applies a legal tap; returns true when the move was legal. */
    fun tap(index: Int): Boolean {
        val moved = game.tap(index)
        if (moved) version++
        return moved
    }

    fun newGame() { game.newGame(); version++ }
    fun restart() { game.restart(); version++ }

    /** Replaces the game with a fresh puzzle of a new size. */
    fun resize(size: Int) {
        game = SlidingPuzzleGame(size = size)
        version++
    }

    fun restore(board: IntArray, moves: Int, initial: IntArray? = null) {
        game.restore(board, moves, initial)
        version++
    }
}

class SlidingPuzzleActivity : ComponentActivity() {

    private companion object {
        const val TICK_MS = 500L
        const val STATE_SIZE = "size"
        const val STATE_BOARD = "board"
        const val STATE_MOVES = "moves"
        const val STATE_ELAPSED = "elapsed"
        const val STATE_SOLVED = "solved"
        const val STATE_INITIAL = "initial"
    }

    private lateinit var holder: SlidingPuzzleHolder
    private var elapsedBaseMs = 0L
    private var startedAtMs = 0L
    private var solvedElapsedMs = -1L
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private val scores by lazy { ScoreStore(this, "sliding_puzzle") }
    private val settings by lazy { GameSettings(this) }

    /** Bumped by the timer tick so Compose recomposes the status line. */
    private var tickVersion by mutableIntStateOf(0)
    private var showOverlay by mutableStateOf(false)

    private val tick = object : Runnable {
        override fun run() {
            tickVersion++
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        val autosave = Autosave.prefs(this, "puzzle")
        val size = savedSize(savedInstanceState)
            ?: if (autosave.contains("board")) autosave.getInt("size", settings.puzzleSize)
            else settings.puzzleSize
        holder = SlidingPuzzleHolder(SlidingPuzzleGame(size = size))
        restoreOrStart(savedInstanceState)

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                DismissOnBack(showOverlay) { showOverlay = false }
                Surface(modifier = Modifier.fillMaxSize()) {
                    SlidingPuzzleScreen(
                        holder = holder,
                        palette = palette,
                        tickVersion = tickVersion,
                        showHint = !settings.hintSeen("puzzle"),
                        statusText = ::statusText,
                        onBack = { Ui.back(this) },
                        onHelp = {
                            pauseTimer()
                            GameHelp.show(this, "puzzle") {
                                if (!isFinishing && !isDestroyed && !showOverlay) resumeTimer()
                            }
                        },
                        onCellTap = ::onCellTap,
                        onResize = ::onResize,
                        onNewGame = ::onNewGame,
                        onRestart = ::onRestartBoard,
                        onTimerPause = { paused ->
                            if (paused) pauseTimer() else resumeTimer()
                        },
                        onHintSeen = { settings.markHintSeen("puzzle") },
                    )
                    if (showOverlay) {
                        GameResultOverlay(
                            title = "Solved!",
                            detail = "${holder.game.moves} moves in ${solvedElapsedMs / 1000}s",
                            palette = palette,
                            onNewGame = ::onNewGame,
                            onClose = { showOverlay = false },
                            won = true,
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SIZE, holder.game.size)
        outState.putIntArray(STATE_BOARD, holder.game.board)
        outState.putInt(STATE_MOVES, holder.game.moves)
        outState.putLong(STATE_ELAPSED, elapsedMs())
        outState.putBoolean(STATE_SOLVED, holder.game.isSolved)
        outState.putIntArray(STATE_INITIAL, holder.game.initialSnapshot())
    }

    override fun onResume() {
        super.onResume()
        if (solvedElapsedMs < 0) {
            startedAtMs = System.currentTimeMillis()
            running = true
            handler.postDelayed(tick, TICK_MS)
        }
    }

    override fun onPause() {
        super.onPause()
        elapsedBaseMs = elapsedMs()
        running = false
        handler.removeCallbacks(tick)
        if (!holder.game.isSolved) {
            Autosave.prefs(this, "puzzle").edit()
                .putInt("size", holder.game.size)
                .putString("board", holder.game.board.joinToString(","))
                .putInt("moves", holder.game.moves)
                .putLong("elapsed", elapsedBaseMs)
                .putString("initial", holder.game.initialSnapshot().joinToString(","))
                .apply()
        }
    }

    private fun savedSize(saved: Bundle?): Int? = saved?.getInt(STATE_SIZE, -1)?.takeIf { it > 0 }

    private fun restoreOrStart(saved: Bundle?) {
        val board = saved?.getIntArray(STATE_BOARD)
        // Size guards: a board saved under a different size setting must start
        // fresh instead of crashing in SlidingPuzzleGame.restore's require;
        // autosave parsing must also survive corrupt/empty strings.
        if (board != null && board.size == holder.game.board.size && !saved.getBoolean(STATE_SOLVED)) {
            holder.restore(board, saved.getInt(STATE_MOVES), saved.getIntArray(STATE_INITIAL))
            elapsedBaseMs = saved.getLong(STATE_ELAPSED)
            solvedElapsedMs = -1L
        } else if (board == null && Autosave.exists(this, "puzzle", "board")) {
            val autosave = Autosave.prefs(this, "puzzle")
            val initial = autosave.getString("initial", null)
                ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toIntArray()
            val autosavedBoard = autosave.getString("board", "")
                ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toIntArray()
            if (autosavedBoard != null && autosavedBoard.size == holder.game.board.size) {
                holder.restore(autosavedBoard, autosave.getInt("moves", 0), initial)
                elapsedBaseMs = autosave.getLong("elapsed", 0L)
                solvedElapsedMs = -1L
            } else {
                Autosave.clear(this, "puzzle")
            }
        }
    }

    private fun onCellTap(index: Int): Boolean {
        val moved = holder.tap(index)
        if (moved) {
            window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        if (holder.game.isSolved && solvedElapsedMs < 0) {
            solvedElapsedMs = elapsedMs()
            running = false
            handler.removeCallbacks(tick)
            Feedback.play(this, Feedback.Sound.SUCCESS)
            scores.submit(bestKey("moves"), holder.game.moves.toLong(), lowerIsBetter = true)
            scores.submit(bestKey("ms"), solvedElapsedMs, lowerIsBetter = true)
            GameStats.recordEnd(this, "puzzle", won = true)
            Autosave.clear(this, "puzzle")
            showOverlay = true
        }
        return moved
    }

    /** Resizes in place: recreate() restored the old size from the
     *  saved-instance-state bundle, so the change never took effect. */
    private fun onResize() {
        val next = nextSize(GameSettings.PUZZLE_SIZES, holder.game.size)
        settings.puzzleSize = next
        Autosave.clear(this, "puzzle")
        running = false
        handler.removeCallbacks(tick)
        elapsedBaseMs = 0
        solvedElapsedMs = -1L
        holder.resize(next)
        showOverlay = false
    }

    /** Freezes the clock while a dialog covers the board. */
    private fun pauseTimer() {
        if (!running) return
        elapsedBaseMs = elapsedMs()
        running = false
        handler.removeCallbacks(tick)
    }

    private fun resumeTimer() {
        if (running || solvedElapsedMs >= 0) return
        startedAtMs = System.currentTimeMillis()
        running = true
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, TICK_MS)
    }

    private fun onRestartBoard() {
        if (holder.game.moves == 0) return
        Autosave.clear(this, "puzzle")
        holder.restart()
        elapsedBaseMs = 0L
        solvedElapsedMs = -1L
        startedAtMs = System.currentTimeMillis()
        running = true
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, TICK_MS)
        showOverlay = false
    }

    private fun onNewGame() {
        Autosave.clear(this, "puzzle")
        holder.newGame()
        elapsedBaseMs = 0L
        solvedElapsedMs = -1L
        startedAtMs = System.currentTimeMillis()
        running = true
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, TICK_MS)
        showOverlay = false
    }

    private fun nextSize(options: List<Int>, current: Int): Int =
        options[(options.indexOf(current).coerceAtLeast(0) + 1) % options.size]

    private fun elapsedMs(): Long = when {
        solvedElapsedMs >= 0 -> solvedElapsedMs
        running -> elapsedBaseMs + (System.currentTimeMillis() - startedAtMs)
        else -> elapsedBaseMs
    }

    private fun bestKey(suffix: String): String = "best_" + suffix + "_" + holder.game.size

    private fun bestText(): String {
        val moves = scores.best(bestKey("moves")) ?: return ""
        val ms = scores.best(bestKey("ms")) ?: 0L
        return " Best: ${moves.toInt()} moves in ${ms / 1000}s"
    }

    private fun statusText(): String = when {
        holder.game.isSolved -> "Solved in ${holder.game.moves} moves, ${elapsedMs() / 1000}s!${bestText()}"
        else -> "${holder.game.moves} moves, ${elapsedMs() / 1000}s${bestText()}"
    }
}

@Composable
private fun SlidingPuzzleScreen(
    holder: SlidingPuzzleHolder,
    palette: Palette,
    tickVersion: Int,
    showHint: Boolean,
    statusText: () -> String,
    onBack: () -> Unit,
    onHelp: () -> Unit,
    onCellTap: (Int) -> Boolean,
    onResize: () -> Unit,
    onNewGame: () -> Unit,
    onRestart: () -> Unit,
    onTimerPause: (Boolean) -> Unit,
    onHintSeen: () -> Unit,
) {
    // Read the holder/timer version states so this scope recomposes on moves and ticks.
    @Suppress("UNUSED_EXPRESSION")
    holder.version
    @Suppress("UNUSED_EXPRESSION")
    tickVersion

    var hintVisible by remember { mutableStateOf(showHint) }
    var showConfirmNewGame by remember { mutableStateOf(false) }
    var showConfirmResize by remember { mutableStateOf(false) }
    var showConfirmRestart by remember { mutableStateOf(false) }
    LaunchedEffect(showConfirmNewGame, showConfirmResize, showConfirmRestart) {
        onTimerPause(showConfirmNewGame || showConfirmResize || showConfirmRestart)
    }

    val game = holder.game
    val size = game.size
    val emptyValue = SlidingPuzzleGame.emptyValue(size)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp),
    ) {
        GameTopBar(title = "15 Puzzle", palette = palette, onBack = onBack, onHelp = onHelp)

        StatusLine(statusText(), palette, modifier = Modifier.align(Alignment.CenterHorizontally))

        if (hintVisible) {
            HintLine(
                "Slide the tiles into order",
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
            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = GameThemeSpec.boardMaxWidth)
                    .aspectRatio(1f)
                    .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusCard))
                    .padding(6.dp),
            ) {
                val pitchPx = with(LocalDensity.current) { (maxWidth / size).toPx() }
                Column(modifier = Modifier.fillMaxWidth()) {
                    repeat(size) { row ->
                        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            repeat(size) { col ->
                                val index = row * size + col
                                val value = game.board[index]
                                val isTile = value != emptyValue
                                key(index) {
                                    SlidingTile(
                                        value = value,
                                        isTile = isTile,
                                        from = if (game.lastTo == index) game.lastFrom else -1,
                                        to = index,
                                        size = size,
                                        version = holder.version,
                                        pitchPx = pitchPx,
                                        palette = palette,
                                        onClick = {
                                            val moved = onCellTap(index)
                                            if (moved && hintVisible) {
                                                onHintSeen()
                                                hintVisible = false
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .padding(2.dp),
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
        ) {
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(GameThemeSpec.spaceMd)) {
                GameButton(
                    "Board: ${size}x${size}",
                    palette,
                    { showConfirmResize = true },
                    size = GameButtonSize.COMPACT,
                    quiet = true,
                )
                GameButton(
                    "Restart",
                    palette,
                    { showConfirmRestart = true },
                    size = GameButtonSize.COMPACT,
                    quiet = true,
                    // Nothing to restart before the first move.
                    enabled = game.moves > 0,
                )
            }
            Spacer(modifier = Modifier.height(GameThemeSpec.spaceMd))
            GameButton("New game", palette, { showConfirmNewGame = true })
            if (showConfirmResize) {
                ConfirmDialog(
                    title = "Change board size?",
                    detail = "The current board and progress will be reset.",
                    confirmLabel = "Change size",
                    cancelLabel = "Keep size",
                    onConfirm = { onResize() },
                    onCancel = { showConfirmResize = false },
                    palette = palette,
                )
            }
            if (showConfirmRestart) {
                ConfirmDialog(
                    title = "Restart board?",
                    detail = "The current board returns to its starting shuffle. A new game shuffles fresh.",
                    confirmLabel = "Restart",
                    cancelLabel = "Keep playing",
                    onConfirm = { onRestart(); showConfirmRestart = false },
                    onCancel = { showConfirmRestart = false },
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

/** A numbered tile that slides from its previous cell when tapped. */
@Composable
private fun SlidingTile(
    value: Int,
    isTile: Boolean,
    from: Int,
    to: Int,
    size: Int,
    version: Int,
    pitchPx: Float,
    palette: Palette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    LaunchedEffect(version) {
        if (from >= 0 && from != to) {
            offsetX.snapTo(((from % size) - (to % size)).toFloat())
            offsetY.snapTo(((from / size) - (to / size)).toFloat())
            offsetX.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = Motion.durationMillis(GameThemeSpec.DURATION_FAST),
                    easing = FastOutSlowInEasing,
                ),
            )
            offsetY.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = Motion.durationMillis(GameThemeSpec.DURATION_FAST),
                    easing = FastOutSlowInEasing,
                ),
            )
        } else {
            offsetX.snapTo(0f)
            offsetY.snapTo(0f)
        }
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = offsetX.value * pitchPx
                translationY = offsetY.value * pitchPx
            }
            .background(
                if (isTile) Color(palette.primary) else palette.boardEmptyColor(),
                RoundedCornerShape(GameThemeSpec.radiusButton),
            )
            .semantics {
                contentDescription = if (isTile) "Tile $value" else "Empty slot"
            }
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (isTile) {
            Text(
                value.toString(),
                style = MaterialTheme.typography.headlineSmall,
                color = Color(palette.text),
            )
        }
    }
}
