package com.micro.gameportal

import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Lights Out in Compose: tap a light to toggle it and its neighbours.
 * The [LightsOutHolder] exposes the mutable game behind Compose state.
 */
class LightsOutHolder(initial: LightsOut) {
    var version by mutableIntStateOf(0)
        private set
    var game: LightsOut = initial
        private set

    fun tap(index: Int) { game.tap(index); version++ }
    fun newGame() { game.newGame(); version++ }
    fun restore(lights: BooleanArray, moves: Int) { game.restore(lights, moves); version++ }
    fun replaceWith(newGame: LightsOut) { game = newGame; version++ }
}

class LightsOutActivity : ComponentActivity() {

    private lateinit var holder: LightsOutHolder
    private val scores by lazy { ScoreStore(this, "lights_out") }
    private val settings by lazy { GameSettings(this) }
    private var showOverlay by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        val autosave = Autosave.prefs(this, "lights")
        val size = instanceStateSize(savedInstanceState)
            ?: if (autosave.contains("lights")) autosave.getInt("size", settings.lightsOutSize)
            else settings.lightsOutSize
        holder = LightsOutHolder(LightsOut(size = size))
        restoreSavedOrAutosave(savedInstanceState)

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                DismissOnBack(showOverlay) { showOverlay = false }
                Surface(modifier = Modifier.fillMaxSize()) {
                    LightsOutScreen(
                        holder = holder,
                        palette = palette,
                        showHint = !settings.hintSeen("lights"),
                        // Provider: recomputed on recomposition so a new best
                        // shows immediately instead of next launch.
                        bestText = { bestText(holder.game.size, scores) },
                        onBack = { Ui.back(this) },
                        onHelp = { GameHelp.show(this, "lights") },
                        onCellTap = ::onCellTap,
                        onResize = ::onResize,
                        onNewGame = ::onNewGame,
                    )
                    if (showOverlay) {
                        GameResultOverlay(
                            title = "Solved!",
                            detail = "${holder.game.moves} moves",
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

    private fun instanceStateSize(saved: Bundle?): Int? =
        saved?.getInt("size", -1)?.takeIf { it > 0 }

    private fun restoreSavedOrAutosave(saved: Bundle?) {
        val lights = saved?.getBooleanArray("lights")
        when {
            // Size guard: bundle/autosave lights must match current size.
            lights != null && lights.size == holder.game.lights.size ->
                holder.restore(lights, saved.getInt("moves"))
            Autosave.exists(this, "lights", "lights") -> {
                val autosave = Autosave.prefs(this, "lights")
                val autosavedLights = autosave.getString("lights", "")
                    ?.map { it == '1' }?.toBooleanArray()
                if (autosavedLights != null && autosavedLights.size == holder.game.lights.size) {
                    holder.restore(autosavedLights, autosave.getInt("moves", 0))
                } else {
                    Autosave.clear(this, "lights")
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (holder.game.isSolved) {
            Autosave.clear(this, "lights")
        } else {
            Autosave.prefs(this, "lights").edit()
                .putInt("size", holder.game.size)
                .putString("lights", holder.game.lights.joinToString("") { if (it) "1" else "0" })
                .putInt("moves", holder.game.moves)
                .apply()
        }
    }

    private fun onCellTap(index: Int) {
        holder.tap(index)
        Feedback.play(this, Feedback.Sound.TOGGLE)
        settings.markHintSeen("lights")
        window.decorView.performHapticFeedback(
            if (holder.game.isSolved) HapticFeedbackConstants.VIRTUAL_KEY
            else HapticFeedbackConstants.CLOCK_TICK,
        )
        if (holder.game.isSolved && holder.game.moves > 0) {
            Feedback.play(this, Feedback.Sound.SUCCESS)
            scores.submit(bestKeyFor(holder.game.size), holder.game.moves.toLong(), lowerIsBetter = true)
            GameStats.recordEnd(this, "lights", won = true)
            Autosave.clear(this, "lights")
            showOverlay = true
        }
    }

    private fun onResize(newSize: Int) {
        settings.lightsOutSize = newSize
        Autosave.clear(this, "lights")
        holder.replaceWith(LightsOut(size = newSize).also { it.newGame() })
    }

    private fun onNewGame() {
        Autosave.clear(this, "lights")
        holder.newGame()
        showOverlay = false
    }
}

@Composable
private fun LightsOutScreen(
    holder: LightsOutHolder,
    palette: Palette,
    showHint: Boolean,
    bestText: () -> String,
    onBack: () -> Unit,
    onHelp: () -> Unit,
    onCellTap: (Int) -> Unit,
    onResize: (Int) -> Unit,
    onNewGame: () -> Unit,
) {
    // remembered: plain `by mutableStateOf` here recreated the state on every
    // recomposition, so the hint never hid and the confirm dialogs never showed.
    var hintVisible by remember { mutableStateOf(showHint) }
    var showConfirmNewGame by remember { mutableStateOf(false) }
    var showConfirmResize by remember { mutableStateOf(false) }
    // Subscribe this scope to moves so bestText() below is re-read after a
    // tap (the cells subscribe their own scope via the version param).
    @Suppress("UNUSED_EXPRESSION")
    holder.version
    val best = bestText()
    val status = if (holder.game.isSolved) "Solved in ${holder.game.moves} moves!$best"
    else "${holder.game.moves} moves — turn all lights off$best"


    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp),
    ) {
        GameTopBar(title = "Lights Out", palette = palette, onBack = onBack, onHelp = onHelp)

        StatusLine(status, palette, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (hintVisible) {
            HintLine(
                "Tap a light to toggle it and its neighbours",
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
                    .aspectRatio(1f)
                    .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusCard))
                    .padding(6.dp)
            ) {
                repeat(holder.game.size) { row ->
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        repeat(holder.game.size) { col ->
                            val index = row * holder.game.size + col
                            key(index) {
                                LightCell(
                                    lit = holder.game.lights[index],
                                    toggled = index in holder.game.lastToggled,
                                    version = holder.version,
                                    palette = palette,
                                    description = "${if (holder.game.lights[index]) "Light on" else "Light off"}, row ${row + 1}, column ${col + 1}",
                                    onClick = {
                                        hintVisible = false
                                        onCellTap(index)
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

        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GameButton(
                "Size: ${holder.game.size}x${holder.game.size}",
                palette,
                { showConfirmResize = true },
                size = GameButtonSize.WIDE,
                quiet = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
            GameButton("New game", palette, { showConfirmNewGame = true })
            if (showConfirmResize) {
                ConfirmDialog(
                    title = "Change board size?",
                    detail = "The current board and progress will be reset.",
                    confirmLabel = "Change size",
                    cancelLabel = "Keep size",
                    onConfirm = { onResize(nextSize(GameSettings.LIGHTS_OUT_SIZES, holder.game.size)); showConfirmResize = false },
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

/** A light cell that pulses and glows briefly when it is toggled. */
@Composable
private fun LightCell(
    lit: Boolean,
    toggled: Boolean,
    version: Int,
    palette: Palette,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = androidx.compose.runtime.remember { Animatable(1f) }
    val glow = androidx.compose.runtime.remember { Animatable(0f) }
    LaunchedEffect(version) {
        if (toggled) {
            scale.snapTo(1f)
            glow.snapTo(0.35f)
            scale.animateTo(1.12f, tween(50))
            scale.animateTo(1f, tween(Motion.durationMillis(90)))
            glow.animateTo(0f, tween(Motion.durationMillis(160)))
        }
    }
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .background(
                if (lit) Color(palette.accent) else palette.boardEmptyColor(),
                RoundedCornerShape(GameThemeSpec.radiusButton),
            )
            .semantics { contentDescription = description }
            .clickable { onClick() },
    ) {
        if (glow.value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(palette.accent).copy(alpha = glow.value * 0.2f)),
            )
        }
    }
}

private fun bestKeyFor(size: Int) = "best_moves_$size"

private fun nextSize(options: List<Int>, current: Int): Int =
    options[(options.indexOf(current).coerceAtLeast(0) + 1) % options.size]

private fun bestText(size: Int, scores: ScoreStore): String {
    val best = scores.best(bestKeyFor(size))?.toInt() ?: return ""
    return "  Best: $best moves"
}
