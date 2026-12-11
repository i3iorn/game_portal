package com.micro.gameportal

import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Memory match in Compose: flip two cards to find pairs.
 * The [MemoryHolder] exposes the mutable game behind Compose state.
 */
class MemoryHolder(initial: MemoryGame) {
    var version by mutableIntStateOf(0)
        private set
    var game: MemoryGame = initial
        private set

    fun flip(index: Int): MemoryGame.FlipResult {
        val result = game.flip(index)
        version++
        return result
    }

    fun hideMismatch(first: Int, second: Int) {
        game.hideMismatch(first, second)
        version++
    }

    fun restoreDeck(faces: List<String>, matched: BooleanArray) {
        game.restoreDeck(faces, matched)
        version++
    }
}

class MemoryActivity : ComponentActivity() {

    private lateinit var holder: MemoryHolder
    private val settings by lazy { GameSettings(this) }
    private var showOverlay by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        holder = MemoryHolder(MemoryGame())
        restoreSavedOrAutosave(savedInstanceState)

        val palette = Palette.current(this)
        val scope = CoroutineScope(Dispatchers.Main)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                DismissOnBack(showOverlay) { showOverlay = false }
                Surface(modifier = Modifier.fillMaxSize()) {
                    MemoryScreen(
                        holder = holder,
                        palette = palette,
                        showHint = !settings.hintSeen("memory"),
                        onFirstFlip = { settings.markHintSeen("memory") },
                        onMoveEnd = {
                            if (holder.game.isCleared) {
                                Autosave.clear(this, "memory")
                            } else {
                                Autosave.prefs(this, "memory").edit()
                                    .putString("faces", holder.game.faces.joinToString("\u0001"))
                                    .putString("matched", holder.game.matchedMask().joinToString("") { if (it) "1" else "0" })
                                    .apply()
                            }
                        },
                        onCleared = {
                            Feedback.play(this, Feedback.Sound.SUCCESS)
                            GameStats.recordEnd(this, "memory", won = true)
                            Autosave.clear(this, "memory")
                            showOverlay = true
                        },
                        onFlipFeedback = { Feedback.play(this, Feedback.Sound.FLIP) },
                        onMismatchFeedback = {
                            Feedback.play(this, Feedback.Sound.MISMATCH)
                            window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        },
                        onMatchFeedback = {
                            Feedback.play(this, Feedback.Sound.MATCH)
                            window.decorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        },
                        onNewGame = {
                            Autosave.clear(this, "memory")
                            holder = MemoryHolder(MemoryGame())
                            showOverlay = false
                        },
                        onBack = { Ui.back(this) },
                        onHelp = { GameHelp.show(this, "memory") },
                        scope = scope,
                    )
                    if (showOverlay) {
                        GameResultOverlay(
                            title = "Cleared!",
                            detail = "All pairs found",
                            palette = palette,
                            onNewGame = {
                                Autosave.clear(this, "memory")
                                holder = MemoryHolder(MemoryGame())
                                showOverlay = false
                            },
                            onClose = { showOverlay = false },
                            won = true,
                        )
                    }
                }
            }
        }
    }

    private fun restoreSavedOrAutosave(saved: Bundle?) {
        val faces = saved?.getStringArray("faces")
        when {
            faces != null -> holder.restoreDeck(
                faces.toList(),
                saved.getBooleanArray("matched") ?: BooleanArray(faces.size),
            )
            Autosave.exists(this, "memory", "faces") -> {
                val autosave = Autosave.prefs(this, "memory")
                val facesAutosave = autosave.getString("faces", "")!!.split("\u0001")
                val matched = autosave.getString("matched", "")!!.map { it == '1' }.toBooleanArray()
                if (facesAutosave.size == matched.size) holder.restoreDeck(facesAutosave, matched)
            }
        }
    }
}

@Composable
private fun MemoryScreen(
    holder: MemoryHolder,
    palette: Palette,
    showHint: Boolean,
    onFirstFlip: () -> Unit,
    onMoveEnd: () -> Unit,
    onCleared: () -> Unit,
    onFlipFeedback: () -> Unit,
    onMismatchFeedback: () -> Unit,
    onMatchFeedback: () -> Unit,
    onNewGame: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit,
    scope: CoroutineScope,
) {
    var hintVisible by remember { mutableStateOf(showHint) }
    var revealed by remember { mutableStateOf(setOf<Int>()) }
    var showConfirmNewGame by remember { mutableStateOf(false) }

    fun onCellTap(index: Int) {
        val result = holder.flip(index)
        if (result != MemoryGame.FlipResult.Ignored) onFlipFeedback()
        when (result) {
            is MemoryGame.FlipResult.First -> {
                revealed = revealed + index
                if (hintVisible) { onFirstFlip(); hintVisible = false }
            }
            is MemoryGame.FlipResult.Matched -> {
                revealed = revealed + result.first + result.second
                onMatchFeedback()
                if (holder.game.isCleared) onCleared()
                onMoveEnd()
            }
            is MemoryGame.FlipResult.Mismatched -> {
                revealed = revealed + result.first + result.second
                onMismatchFeedback()
                scope.launch {
                    delay(700)
                    holder.hideMismatch(result.first, result.second)
                    revealed = revealed - result.first - result.second
                    onMoveEnd()
                }
            }
            MemoryGame.FlipResult.Ignored -> {}
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        GameTopBar(title = "Memory Match", palette = palette, onBack = onBack, onHelp = onHelp)

        StatusLine(
            if (holder.game.isCleared) "Cleared! All pairs found."
            else "${holder.game.matchedPairs} of ${holder.game.faces.size / 2} pairs found",
            palette,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        PairsLeftDots(
            total = holder.game.faces.size / 2,
            remaining = holder.game.faces.size / 2 - holder.game.matchedPairs,
            palette = palette,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (hintVisible) {
            HintLine(
                "Flip two cards to find matching pairs",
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
                repeat(4) { row ->
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        repeat(4) { col ->
                            val index = row * 4 + col
                            val open = holder.game.states[index] == MemoryGame.CardState.MATCHED ||
                                index in revealed
                            key(index) {
                                MemoryCard(
                                    open = open,
                                    face = holder.game.faces[index],
                                    palette = palette,
                                    onClick = { onCellTap(index) },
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

/** A card that flips in 3D; the face swaps at the 90-degree midpoint. */
@Composable
private fun MemoryCard(
    open: Boolean,
    face: String,
    palette: Palette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rotation = remember { Animatable(if (open) 180f else 0f) }
    val density = LocalDensity.current.density
    LaunchedEffect(open) {
        rotation.animateTo(
            targetValue = if (open) 180f else 0f,
            animationSpec = tween(
                durationMillis = Motion.durationMillis(if (open) 220 else 180),
                easing = FastOutSlowInEasing,
            ),
        )
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                rotationY = rotation.value
                cameraDistance = 12f * density
            }
            .background(
                if (rotation.value > 90f) Color(palette.primary) else palette.boardEmptyColor(),
                RoundedCornerShape(GameThemeSpec.radiusButton),
            )
            .semantics {
                contentDescription = if (open) "Card showing $face" else "Face down card"
            }
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (rotation.value > 90f) {
            Text(
                face,
                style = MaterialTheme.typography.headlineSmall,
                color = Color(palette.text),
                modifier = Modifier.graphicsLayer { rotationY = 180f },
            )
        }
    }
}

/** A quiet row of pair dots: found pairs fill with the accent color. */
@Composable
private fun PairsLeftDots(
    total: Int,
    remaining: Int,
    palette: Palette,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .padding(bottom = GameThemeSpec.spaceSm)
            .semantics(mergeDescendants = true) {
                contentDescription = "$remaining of $total pairs left"
            },
        horizontalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceXs),
    ) {
        repeat(total) { i ->
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(
                        if (i < remaining) Color(palette.accent) else Color(palette.textDim).copy(alpha = 0.3f),
                        RoundedCornerShape(50),
                    ),
            )
        }
    }
}
