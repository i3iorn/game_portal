package com.micro.gameportal

import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Minesweeper in Compose: tap to reveal, long-press to flag.
 * The [MineHolder] exposes the mutable field behind Compose state.
 */
class MineHolder(initial: Minefield) {
    var version by mutableIntStateOf(0)
        private set
    var field: Minefield = initial
        private set

    /** Reveals [index]; returns true when it was a mine. */
    fun tap(index: Int): Boolean {
        val wasMine = field.tap(index)
        version++
        return wasMine
    }

    fun toggleFlag(index: Int) {
        field.toggleFlag(index)
        version++
    }

    fun replaceWith(newField: Minefield) {
        field = newField
        version++
    }

    fun restore(mines: BooleanArray, states: IntArray, planted: Boolean, hitMine: Boolean) {
        field.restore(mines, states, planted, hitMine)
        version++
    }
}

class MinefieldActivity : ComponentActivity() {

    private lateinit var holder: MineHolder
    private val scores by lazy { ScoreStore(this, "minefield") }
    private val settings by lazy { GameSettings(this) }
    private var showOverlay by mutableStateOf(false)
    private var overlayTitle by mutableStateOf("")
    private var elapsedBaseMs by mutableLongStateOf(0L)
    private var startedAtMs by mutableLongStateOf(0L)
    private var running by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        val preset = savedPreset(savedInstanceState)
            ?: if (Autosave.exists(this, "mines", "states")) Autosave.prefs(this, "mines").getInt("preset", settings.minesweeperPreset)
            else settings.minesweeperPreset
        val (rows, cols, mines) = presetFields(preset)
        holder = MineHolder(Minefield(rows = rows, cols = cols, mineCount = mines))
        restoreSavedOrAutosave(savedInstanceState)

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                DismissOnBack(showOverlay) { showOverlay = false }
                Surface(modifier = Modifier.fillMaxSize()) {
                    MinesweeperScreen(
                        holder = holder,
                        palette = palette,
                        preset = preset,
                        showHint = !settings.hintSeen("mines") && !hintConsumed,
                        flagMode = flagMode,
                        clockRunning = running,
                        onBack = { Ui.back(this) },
                        onHelp = {
                            pauseClock()
                            GameHelp.show(this, "mines") { resumeClock() }
                        },
                        onTimerPause = { paused -> if (paused) pauseClock() else resumeClock() },
                        elapsedMs = { elapsedMs() },
                        bestText = { bestText() },
                        onCellTap = ::onCellTap,
                        onToggleFlag = ::onToggleFlag,
                        onToggleFlagMode = { flagMode = !flagMode },
                        onNewGame = {
                            newField()
                            showOverlay = false
                        },
                        onChangeField = { newPreset ->
                            settings.minesweeperPreset = newPreset
                            val (r, c, m) = presetFields(newPreset)
                            Autosave.clear(this, "mines")
                            holder.replaceWith(Minefield(rows = r, cols = c, mineCount = m))
                            this@MinefieldActivity.preset = newPreset
                            elapsedBaseMs = 0
                            running = false
                            clockPausedByDialog = false
                            showOverlay = false
                        },
                    )
                    if (showOverlay) {
                        GameResultOverlay(
                            title = overlayTitle,
                            detail = "Finished in ${elapsedMs() / 1000}s",
                            palette = palette,
                            onNewGame = {
                                newField()
                                showOverlay = false
                            },
                            won = holder.field.isWon,
                        )
                    }
                }
            }
        }
    }

    private var preset by mutableIntStateOf(0)
    private var hintConsumed by mutableStateOf(false)
    // Compose state: the flag-mode/field labels are read during composition,
    // so plain vars here would leave the buttons showing stale values.
    private var flagMode by mutableStateOf(false)
    private var clockPausedByDialog = false

    private fun presetFields(preset: Int): Triple<Int, Int, Int> = when (preset) {
        1 -> Triple(10, 10, 20)
        2 -> Triple(12, 12, 30)
        else -> Triple(8, 8, 10)
    }

    private fun savedPreset(saved: Bundle?): Int? =
        saved?.getInt("preset", -1)?.takeIf { it >= 0 }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("preset", preset)
        outState.putBooleanArray("mines", holder.field.mines)
        outState.putIntArray("states", holder.field.states)
        outState.putBoolean("planted", holder.field.planted)
        outState.putBoolean("hit", holder.field.hitMine)
        outState.putLong("elapsed", elapsedMs())
    }

    private fun restoreSavedOrAutosave(saved: Bundle?) {
        val mines = saved?.getBooleanArray("mines")
        when {
            // Size guard: bundle mines must match the field we just created
            // from the current preset; otherwise start fresh.
            mines != null && mines.size == holder.field.cells -> holder.restore(
                mines,
                saved.getIntArray("states")!!,
                saved.getBoolean("planted"),
                saved.getBoolean("hit"),
            )
            Autosave.exists(this, "mines", "states") -> {
                val autosave = Autosave.prefs(this, "mines")
                // Parse safely; any corruption clears the autosave.
                val autosavedMines = autosave.getString("mines", "")
                    ?.map { it == '1' }?.toBooleanArray()
                val states = autosave.getString("states", "")
                    ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toIntArray()
                val expectedCells = holder.field.cells
                if (autosavedMines != null && states != null
                    && autosavedMines.size == expectedCells
                    && states.size == expectedCells
                    && autosave.getInt("rows", 0) == holder.field.rows
                    && autosave.getInt("cols", 0) == holder.field.cols
                    && autosave.getInt("mineCount", 0) == holder.field.mineCount) {
                    holder.restore(
                        autosavedMines,
                        states,
                        planted = true,
                        hitMine = autosave.getBoolean("hit", false),
                    )
                    elapsedBaseMs = autosave.getLong("elapsed", 0L)
                } else {
                    Autosave.clear(this, "mines")
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (holder.field.isOver) {
            Autosave.clear(this, "mines")
        } else {
            Autosave.prefs(this, "mines").edit()
                .putInt("preset", preset)
                .putInt("rows", holder.field.rows)
                .putInt("cols", holder.field.cols)
                .putInt("mineCount", holder.field.mineCount)
                .putString("mines", holder.field.mines.joinToString("") { if (it) "1" else "0" })
                .putString("states", holder.field.states.joinToString(","))
                .putBoolean("planted", holder.field.planted)
                .putBoolean("hit", holder.field.hitMine)
                .putLong("elapsed", elapsedMs())
                .apply()
        }
    }

    private fun elapsedMs(): Long =
        if (running) elapsedBaseMs + (System.currentTimeMillis() - startedAtMs) else elapsedBaseMs

    private fun bestKey(): String = "best_ms_$preset"

    private fun bestText(): String {
        val best = scores.best(bestKey()) ?: return ""
        return "  Best: ${best / 1000}s"
    }

    private fun onCellTap(index: Int) {
        if (holder.field.isOver) return
        if (flagMode) {
            onToggleFlag(index)
            return
        }
        val wasMine = holder.tap(index)
        if (!wasMine && holder.field.lastRevealed.isNotEmpty()) {
            Feedback.play(this, Feedback.Sound.TICK)
        }
        if (holder.field.planted && !running && !holder.field.isOver) {
            startedAtMs = System.currentTimeMillis()
            running = true
        }
        if (holder.field.isOver) {
            running = false
            elapsedBaseMs = elapsedMs()
            Autosave.clear(this, "mines")
            if (wasMine) {
                hapticStrong(this)
                Feedback.play(this, Feedback.Sound.ERROR)
            } else {
                Feedback.play(this, Feedback.Sound.SUCCESS)
                scores.submit(bestKey(), elapsedMs(), lowerIsBetter = true)
            }
            GameStats.recordEnd(this, "mines", won = holder.field.isWon)
            overlayTitle = if (holder.field.isWon) "Cleared!" else "Boom!"
            showOverlay = true
        } else {
            hapticLight(this)
        }
    }

    private fun onToggleFlag(index: Int) {
        holder.toggleFlag(index)
        hintConsumed = true
        settings.markHintSeen("mines")
        Feedback.play(this, Feedback.Sound.TICK)
        hapticMedium(this)
    }

    private fun newField() {
        val (rows, cols, mines) = presetFields(preset)
        holder.replaceWith(Minefield(rows = rows, cols = cols, mineCount = mines))
        elapsedBaseMs = 0
        running = false
        clockPausedByDialog = false
        Autosave.clear(this, "mines")
    }

    /** Freezes the clock while a dialog (help/confirm) covers the board. */
    private fun pauseClock() {
        if (!running) return
        elapsedBaseMs = elapsedMs()
        running = false
        clockPausedByDialog = true
    }

    private fun resumeClock() {
        if (!clockPausedByDialog) return
        clockPausedByDialog = false
        if (isDestroyed || isFinishing || holder.field.isOver || !holder.field.planted) return
        startedAtMs = System.currentTimeMillis()
        running = true
    }
}

private fun hapticStrong(activity: android.app.Activity) {
    if (!Feedback.enabled(activity)) return
    activity.window.decorView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
}

private fun hapticMedium(activity: android.app.Activity) {
    if (!Feedback.enabled(activity)) return
    activity.window.decorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
}

private fun hapticLight(activity: android.app.Activity) {
    if (!Feedback.enabled(activity)) return
    activity.window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}
