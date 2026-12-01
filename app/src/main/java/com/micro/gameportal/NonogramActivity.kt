package com.micro.gameportal

import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Nonogram (Picross) in Compose: fill cells so every row and column matches
 * its clue numbers. Tap fills, long-press marks X. The [NonogramHolder]
 * exposes the mutable game behind Compose state.
 */
class NonogramHolder(initial: NonogramGame) {
    var version by mutableIntStateOf(0)
        private set
    var game: NonogramGame = initial
        private set

    /** Toggle fill at [index]; true when state changed. */
    fun tap(index: Int): Boolean {
        val changed = game.tap(index)
        if (changed) version++
        return changed
    }

    /** Toggle X mark at [index]; true when state changed. */
    fun mark(index: Int): Boolean {
        val changed = game.mark(index)
        if (changed) version++
        return changed
    }

    fun newGame() {
        game.newGame()
        version++
    }

    fun restore(solution: BooleanArray, filled: BooleanArray, marked: BooleanArray) {
        game.restore(solution, filled, marked)
        version++
    }
}

class NonogramActivity : ComponentActivity() {

    private lateinit var holder: NonogramHolder
    private val settings by lazy { GameSettings(this) }
    private var autosaveDisabled = false
    private var showOverlay by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        holder = NonogramHolder(NonogramGame(size = settings.nonogramSize))
        restoreSavedOrAutosave(savedInstanceState)

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    NonogramScreen(
                        holder = holder,
                        palette = palette,
                        size = settings.nonogramSize,
                        showHint = !settings.hintSeen("nonogram"),
                        onInput = {
                            settings.markHintSeen("nonogram")
                            window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        },
                        onSolved = {
                            Feedback.play(this, Feedback.Sound.SUCCESS)
                            GameStats.recordEnd(this, "nonogram", won = true)
                            Autosave.clear(this, "nonogram")
                            showOverlay = true
                        },
                        onNewGame = {
                            Autosave.clear(this, "nonogram")
                            holder.newGame()
                            showOverlay = false
                        },
                        onChangeSize = ::onChangeSize,
                        onBack = { Ui.back(this) },
                        onHelp = { GameHelp.show(this, "nonogram") },
                    )
                    if (showOverlay) {
                        GameResultOverlay(
                            title = "Solved!",
                            detail = "Puzzle completed",
                            palette = palette,
                            onNewGame = {
                                Autosave.clear(this, "nonogram")
                                holder.newGame()
                                showOverlay = false
                            },
                            onClose = { showOverlay = false },
                        )
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (autosaveDisabled) {
            Autosave.clear(this, "nonogram")
            autosaveDisabled = false
        } else if (holder.game.isSolved) {
            Autosave.clear(this, "nonogram")
        } else {
            Autosave.prefs(this, "nonogram").edit()
                .putInt("size", holder.game.size)
                .putString("solution", NonogramGame.encode(holder.game.solution))
                .putString("filled", NonogramGame.encode(holder.game.filled))
                .putString("marked", NonogramGame.encode(holder.game.marked))
                .apply()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("size", holder.game.size)
        outState.putString("solution", NonogramGame.encode(holder.game.solution))
        outState.putString("filled", NonogramGame.encode(holder.game.filled))
        outState.putString("marked", NonogramGame.encode(holder.game.marked))
        outState.putBoolean("solved", holder.game.isSolved)
    }

    private fun restoreSavedOrAutosave(saved: Bundle?) {
        val savedSolution = saved?.getString("solution")
        when {
            savedSolution != null -> {
                val size = saved.getInt("size", settings.nonogramSize)
                restoreFor(size, savedSolution, saved.getString("filled", "")!!, saved.getString("marked", "")!!)
            }
            Autosave.exists(this, "nonogram", "solution") -> {
                val autosave = Autosave.prefs(this, "nonogram")
                val size = autosave.getInt("size", settings.nonogramSize)
                if (size != settings.nonogramSize) return
                restoreFor(
                    size,
                    autosave.getString("solution", "")!!,
                    autosave.getString("filled", "")!!,
                    autosave.getString("marked", "")!!,
                )
            }
        }
    }

    private fun restoreFor(size: Int, solution: String, filled: String, marked: String) {
        if (solution.length != size * size) return
        holder.restore(
            NonogramGame.decode(solution),
            NonogramGame.decode(filled.padEnd(size * size, '0')),
            NonogramGame.decode(marked.padEnd(size * size, '0')),
        )
    }

    private fun onChangeSize() {
        val sizes = GameSettings.NONOGRAM_SIZES
        settings.nonogramSize =
            sizes[(sizes.indexOf(settings.nonogramSize).coerceAtLeast(0) + 1) % sizes.size]
        autosaveDisabled = true
        recreate()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NonogramScreen(
    holder: NonogramHolder,
    palette: Palette,
    size: Int,
    showHint: Boolean,
    onInput: () -> Unit,
    onSolved: () -> Unit,
    onNewGame: () -> Unit,
    onChangeSize: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    var hintVisible by remember { mutableStateOf(showHint) }
    var showConfirmNewGame by remember { mutableStateOf(false) }
    var showConfirmResize by remember { mutableStateOf(false) }
    // Subscribe to holder mutations so taps recompose.
    val version = holder.version
    val game = holder.game

    fun firstInput() {
        if (hintVisible) {
            hintVisible = false
            onInput()
        }
    }

    fun onCellTap(index: Int) {
        firstInput()
        if (!holder.tap(index)) return
        if (holder.game.isSolved) onSolved()
    }

    fun onCellMark(index: Int) {
        firstInput()
        holder.mark(index)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        GameTopBar(title = "Nonogram", palette = palette, onBack = onBack, onHelp = onHelp)

        StatusLine(
            "${game.filledCount} / ${game.targetCount} filled \u00b7 ${size}x${size}",
            palette,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (hintVisible) {
            HintLine(
                "Tap to fill, long-press to mark X",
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
            NonogramBoard(
                game = game,
                version = version,
                palette = palette,
                onCellTap = ::onCellTap,
                onCellMark = ::onCellMark,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        ) {
            GameButton(
                "Size: ${size}x${size}",
                palette,
                { showConfirmResize = true },
                size = GameButtonSize.WIDE,
                quiet = true,
            )
            GameButton("New game", palette, { showConfirmNewGame = true })
            if (showConfirmResize) {
                ConfirmDialog(
                    title = "Change grid size?",
                    detail = "The current puzzle and progress will be reset.",
                    confirmLabel = "Change size",
                    cancelLabel = "Keep size",
                    onConfirm = { showConfirmResize = false; onChangeSize() },
                    onCancel = { showConfirmResize = false },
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

/** Flush clue gutters + playable grid: column clues above, row clues left. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NonogramBoard(
    game: NonogramGame,
    version: Int,
    palette: Palette,
    onCellTap: (Int) -> Unit,
    onCellMark: (Int) -> Unit,
) {
    val size = game.size
    val rowClues = remember(game, version) { game.rowClues() }
    val colClues = remember(game, version) { game.colClues() }

    Column(
        modifier = Modifier
            .aspectRatio(1f)
            .background(Color(palette.surface), RoundedCornerShape(14.dp))
            .padding(6.dp),
    ) {
        // Column clues: leading spacer matches the row-clue gutter width.
        Row(
            modifier = Modifier.fillMaxWidth().height(46.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Spacer(modifier = Modifier.width(40.dp))
            repeat(size) { col ->
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().padding(1.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        colClues[col].forEach { n ->
                            Text(
                                if (n == 0) "" else "$n",
                                color = Color(palette.textDim),
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                            )
                        }
                    }
                }
            }
        }
        // Row clues gutter + grid. The grid Column is square and takes the
        // remaining width; the gutter Column matches its height.
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .width(40.dp)
                    .fillMaxHeight(),
            ) {
                repeat(size) { row ->
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(1.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Text(
                            rowClues[row].joinToString("  "),
                            color = Color(palette.textDim),
                            fontSize = 12.sp,
                            lineHeight = 10.sp,
                            textAlign = TextAlign.End,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f),
            ) {
                repeat(size) { row ->
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        repeat(size) { col ->
                            val index = row * size + col
                            val filled = game.filled[index]
                            val marked = game.marked[index]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(1.dp)
                                    .background(
                                        if (filled) Color(palette.primary) else palette.boardEmptyColor(),
                                        RoundedCornerShape(4.dp),
                                    )
                                    .combinedClickable(
                                        onClick = { onCellTap(index) },
                                        onLongClick = { onCellMark(index) },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (marked) {
                                    Text("\u2715", color = Color(palette.textDim), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
