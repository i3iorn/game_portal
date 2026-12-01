package com.micro.gameportal

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * 2048 in Compose: swipe to slide and merge tiles. Score and best score
 * shown live. The [Game2048Holder] exposes the mutable game behind Compose state.
 */
class Game2048Holder(initial: Game2048) {
    var version by mutableIntStateOf(0)
        private set
    var game: Game2048 = initial
        private set

    var undoLimit: Int = initial.undoDepth
        private set

    /** True when the move changed the board (and a tile spawned). */
    fun move(direction: Game2048.Direction): Boolean {
        val changed = game.move(direction)
        if (changed) version++
        return changed
    }

    fun undo(): Boolean {
        val undone = game.undo()
        if (undone) version++
        return undone
    }

    fun newGame() { game.newGame(); version++ }

    fun setUndoLimit(limit: Int) { game.setUndoLimit(limit); undoLimit = limit; version++ }

    fun restore(board: IntArray, score: Int, status: Int, winAnnounced: Boolean) {
        game.restore(board, score, status, winAnnounced)
        version++
    }
}

/** The View version's fixed tile palette, kept exactly. */
private fun tile2048Color(v: Int): Color = when {
    v >= 1024 -> Color(0xFFFFB300)
    v >= 512 -> Color(0xFFFB8C00)
    v >= 256 -> Color(0xFFF4511E)
    v >= 128 -> Color(0xFFE53935)
    v >= 64 -> Color(0xFF8E24AA)
    v >= 32 -> Color(0xFF3949AB)
    v >= 16 -> Color(0xFF1E88E5)
    v >= 8 -> Color(0xFF00897B)
    v >= 4 -> Color(0xFF7CB342)
    else -> Color(0xFFC0CA33)
}

class Game2048Activity : ComponentActivity() {

    private companion object {
        const val STATE_BOARD = "board"
        const val STATE_SCORE = "score"
        const val STATE_STATUS = "status"
            }

    private lateinit var holder: Game2048Holder
    private val scores by lazy { ScoreStore(this, "game2048") }
    private val settings by lazy { GameSettings(this) }
    private var winShown = false
    private var autosaveDisabled = false
    private var showOverlay by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        holder = Game2048Holder(Game2048(size = settings.boardSize2048).also { it.setUndoLimit(settings.undoLimit2048) })

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Game2048Screen(
                        holder = holder,
                        palette = palette,
                        showHint = !settings.hintSeen("2048"),
                        bestScore = bestScore(),
                        onSwipe = ::onSwipe,
                        onUndo = ::onUndo,
                        onNewGame = ::onNewGame,
                        onResizeBoard = ::onChangeBoardSize,
                        onChangeUndoLimit = ::onChangeUndoLimit,
                        undoLimit = holder.undoLimit,
                        onBack = { Ui.back(this) },
                        onHelp = { GameHelp.show(this, "2048") },
                    )
                    if (showOverlay) {
                        when (holder.game.status) {
                            Game2048.WIN -> GameResultOverlay(
                                title = "2048!",
                                detail = "Score ${holder.game.score} \u2014 keep going for more",
                                palette = palette,
                                onNewGame = {
                                    winShown = true
                                    holder.newGame()
                                    showOverlay = false
                                },
                                onClose = { showOverlay = false },
                            )
                            else -> GameResultOverlay(
                                title = "No moves left",
                                detail = "Score ${holder.game.score} \u00b7 best ${bestScore()}",
                                palette = palette,
                                onNewGame = {
                                    winShown = false
                                    holder.newGame()
                                    showOverlay = false
                                },
                            )
                        }
                    }
                }
            }
        }
        restoreOrStart(savedInstanceState)
    }

    override fun onPause() {
        super.onPause()
        if (autosaveDisabled) {
            Autosave.clear(this, "2048")
            autosaveDisabled = false
        } else if (holder.game.isOver) {
            Autosave.clear(this, "2048")
        } else {
            Autosave.prefs(this, "2048").edit()
                .putString("board", holder.game.board.joinToString(","))
                .putInt("score", holder.game.score)
                .putInt("status", holder.game.status)
                .apply()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_BOARD, holder.game.board)
        outState.putInt(STATE_SCORE, holder.game.score)
        outState.putInt(STATE_STATUS, holder.game.status)
        if (holder.game.status == Game2048.WIN) winShown = true
    }

    private fun restoreOrStart(saved: Bundle?) {
        val board = saved?.getIntArray(STATE_BOARD)
        when {
            board != null -> {
                holder.restore(board, saved.getInt(STATE_SCORE), saved.getInt(STATE_STATUS), board.any { it >= Game2048.WIN_TILE })
                if (holder.game.status == Game2048.WIN) winShown = true
            }
            Autosave.exists(this, "2048", "board") -> {
                val autosave = Autosave.prefs(this, "2048")
                val autosavedBoard = autosave.getString("board", "")!!.split(",").map { it.toInt() }.toIntArray()
                holder.restore(
                    autosavedBoard,
                    autosave.getInt("score", 0),
                    autosave.getInt("status", 0),
                    autosavedBoard.any { it >= Game2048.WIN_TILE },
                )
                winShown = holder.game.status == Game2048.WIN
            }
        }
    }

    private fun onSwipe(direction: Game2048.Direction) {
        val previousScore = holder.game.score
        if (!holder.move(direction)) return
        settings.markHintSeen("2048")
        val gained = holder.game.score - previousScore
        if (gained > 0) {
            Feedback.play(this, Feedback.Sound.MATCH)
            window.decorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        } else {
            window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        scores.submit(bestKey(), holder.game.score.toLong(), lowerIsBetter = false)
        showEndOverlayIfNeeded()
    }

    private fun onUndo() {
        if (!holder.undo()) Toast.makeText(this, "Undo unavailable", Toast.LENGTH_SHORT).show()
    }

    private fun onNewGame() {
        Autosave.clear(this, "2048")
        holder.newGame()
        showOverlay = false
    }

    private fun showEndOverlayIfNeeded() {
        when {
            holder.game.status == Game2048.LOST -> {
                GameStats.recordEnd(this, "2048", won = false)
                Autosave.clear(this, "2048")
                showOverlay = true
            }
            holder.game.status == Game2048.WIN && !winShown -> {
                winShown = true
                GameStats.recordEnd(this, "2048", won = true)
                showOverlay = true
            }
        }
    }

    private fun onChangeBoardSize() {
        val options = listOf(4, 5)
        settings.boardSize2048 =
            options[(options.indexOf(settings.boardSize2048).coerceAtLeast(0) + 1) % options.size]
        autosaveDisabled = true
        recreate()
    }

    private fun onChangeUndoLimit() {
        val options = listOf(1, 3, Game2048.UNDO_UNLIMITED)
        settings.undoLimit2048 =
            options[(options.indexOf(settings.undoLimit2048).coerceAtLeast(0) + 1) % options.size]
        holder.setUndoLimit(settings.undoLimit2048)
    }

    private fun undoLabel(limit: Int): String =
        if (limit == Game2048.UNDO_UNLIMITED) "unlimited" else "$limit"

    /** Best score is per board size and undo limit: they change difficulty. */
    private fun bestKey(): String {
        val undo = if (holder.undoLimit == Game2048.UNDO_UNLIMITED) "u" else holder.undoLimit.toString()
        return "best_score_v2_" + holder.game.size + "_" + undo
    }

    private fun bestScore(): Long = scores.best(bestKey()) ?: 0L
}

@Composable
private fun Game2048Screen(
    holder: Game2048Holder,
    palette: Palette,
    showHint: Boolean,
    bestScore: Long,
    onSwipe: (Game2048.Direction) -> Unit,
    onUndo: () -> Unit,
    onNewGame: () -> Unit,
    onResizeBoard: () -> Unit,
    onChangeUndoLimit: () -> Unit,
    undoLimit: Int,
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    var hintVisible by remember { mutableStateOf(showHint) }
    var showConfirmNewGame by remember { mutableStateOf(false) }
    var showConfirmResize by remember { mutableStateOf(false) }
    var showConfirmUndoLimit by remember { mutableStateOf(false) }
    // Subscribe to holder mutations so board moves recompose.
    val version = holder.version
    val game = holder.game

    fun swipe(direction: Game2048.Direction) {
        if (hintVisible) hintVisible = false
        onSwipe(direction)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        GameTopBar(title = "2048", palette = palette, onBack = onBack, onHelp = onHelp)

        StatusLine(
            when {
                game.status == Game2048.LOST -> "No moves left! Score: ${game.score}  (best $bestScore)"
                else -> "Score: ${game.score}  (best $bestScore)" +
                    if (game.status == Game2048.WIN) "  \u2014 2048! Keep going" else ""
            },
            palette,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (hintVisible) {
            HintLine(
                "Swipe to slide and merge tiles",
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
            val swipeThresholdPx = with(LocalDensity.current) { 60.dp.toPx() }
            Column(
                modifier = Modifier
                    .aspectRatio(1f)
                    .background(Color(palette.surface), RoundedCornerShape(14.dp))
                    .padding(6.dp)
                    .pointerInput(Unit) {
                        var startX = 0f
                        var startY = 0f
                        var lastX = 0f
                        var lastY = 0f
                        detectDragGestures(
                            onDragStart = { startX = it.x; startY = it.y; lastX = it.x; lastY = it.y },
                            onDragEnd = {
                                val dx = lastX - startX
                                val dy = lastY - startY
                                when {
                                    maxOf(abs(dx), abs(dy)) < swipeThresholdPx -> {}
                                    abs(dx) > abs(dy) ->
                                        swipe(if (dx > 0) Game2048.Direction.RIGHT else Game2048.Direction.LEFT)
                                    else ->
                                        swipe(if (dy > 0) Game2048.Direction.DOWN else Game2048.Direction.UP)
                                }
                            },
                        ) { change, _ ->
                            lastX = change.position.x
                            lastY = change.position.y
                        }
                    },
            ) {
                repeat(game.size) { row ->
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        repeat(game.size) { col ->
                            val index = row * game.size + col
                            val v = game.board[index]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(2.dp)
                                    .background(
                                        if (v == 0) palette.boardEmptyColor() else tile2048Color(v),
                                        RoundedCornerShape(10.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (v != 0) {
                                    Text(
                                        v.toString(),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (v >= 8) Color.White else Color(0xFF444444),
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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GameButton("Undo", palette, onUndo, size = GameButtonSize.COMPACT, quiet = true)
                GameButton("New game", palette, { showConfirmNewGame = true })
            }
            GameButton(
                "Board: ${game.size}x${game.size}",
                palette,
                { showConfirmResize = true },
                size = GameButtonSize.WIDE,
                quiet = true,
            )
            GameButton(
                "Undo limit: ${if (undoLimit == Game2048.UNDO_UNLIMITED) "unlimited" else "$undoLimit"}",
                palette,
                { showConfirmUndoLimit = true },
                size = GameButtonSize.WIDE,
                quiet = true,
            )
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
            if (showConfirmResize) {
                ConfirmDialog(
                    title = "Change board size?",
                    detail = "The current board and progress will be reset.",
                    confirmLabel = "Change size",
                    cancelLabel = "Keep size",
                    onConfirm = { showConfirmResize = false; onResizeBoard() },
                    onCancel = { showConfirmResize = false },
                    palette = palette,
                )
            }
            if (showConfirmUndoLimit) {
                ConfirmDialog(
                    title = "Change undo limit?",
                    detail = "The current board and progress will be reset.",
                    confirmLabel = "Change limit",
                    cancelLabel = "Keep limit",
                    onConfirm = { showConfirmUndoLimit = false; onChangeUndoLimit() },
                    onCancel = { showConfirmUndoLimit = false },
                    palette = palette,
                )
            }
        }
    }
}
