package com.micro.gameportal

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 2048 tile palette (game art, not UI chrome). */
internal fun tile2048Color(v: Int): Color = when {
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

/**
 * The 2048 grid: slides tiles from their previous cell, pops merges and fades
 * in the spawned tile. Swipes shorter than the threshold show a brief arrow
 * ghost so the gesture is discoverable.
 */
@Composable
fun Game2048Board(
    game: Game2048,
    version: Int,
    palette: Palette,
    onSwipe: (Game2048.Direction) -> Unit,
) {
    val context = LocalContext.current
    val touchExploration = remember(context) {
        (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)
            ?.isTouchExplorationEnabled == true
    }
    var ghost by remember { mutableStateOf<Game2048.Direction?>(null) }
    val ghostAlpha by animateFloatAsState(
        targetValue = if (ghost != null) 1f else 0f,
        animationSpec = Motion.fast(),
        label = "swipeGhost",
    )
    LaunchedEffect(ghost) {
        if (ghost != null) {
            delay(280)
            ghost = null
        }
    }
    val thresholdDp = if (touchExploration) 96.dp else 60.dp

    BoxWithConstraints(
        modifier = Modifier
            .widthInMax()
            .aspectRatio(1f)
            .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusCard))
            .padding(6.dp)
            // TalkBack users can't swipe reliably; offer the four moves as
            // custom accessibility actions on the board instead.
            .semantics {
                contentDescription = "2048 board. Swipe, or use the move actions, to slide tiles."
                customActions = listOf(
                    CustomAccessibilityAction("Swipe up") { onSwipe(Game2048.Direction.UP); true },
                    CustomAccessibilityAction("Swipe down") { onSwipe(Game2048.Direction.DOWN); true },
                    CustomAccessibilityAction("Swipe left") { onSwipe(Game2048.Direction.LEFT); true },
                    CustomAccessibilityAction("Swipe right") { onSwipe(Game2048.Direction.RIGHT); true },
                )
            }
            .pointerInput(game.size, thresholdDp) {
                val thresholdPx = thresholdDp.toPx()
                var startX = 0f
                var startY = 0f
                var lastX = 0f
                var lastY = 0f
                detectDragGestures(
                    onDragStart = {
                        startX = it.x
                        startY = it.y
                        lastX = it.x
                        lastY = it.y
                    },
                    onDragEnd = {
                        val dx = lastX - startX
                        val dy = lastY - startY
                        if (maxOf(abs(dx), abs(dy)) < thresholdPx) {
                            if (abs(dx) > 24f || abs(dy) > 24f) {
                                ghost = if (abs(dx) > abs(dy)) {
                                    if (dx > 0) Game2048.Direction.RIGHT else Game2048.Direction.LEFT
                                } else {
                                    if (dy > 0) Game2048.Direction.DOWN else Game2048.Direction.UP
                                }
                            }
                        } else if (abs(dx) > abs(dy)) {
                            onSwipe(if (dx > 0) Game2048.Direction.RIGHT else Game2048.Direction.LEFT)
                        } else {
                            onSwipe(if (dy > 0) Game2048.Direction.DOWN else Game2048.Direction.UP)
                        }
                    },
                ) { change, _ ->
                    lastX = change.position.x
                    lastY = change.position.y
                }
            },
    ) {
        val pitch = maxWidth / game.size
        val pitchPx = with(LocalDensity.current) { pitch.toPx() }
        Column(modifier = Modifier.fillMaxWidth()) {
            repeat(game.size) { row ->
                Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    repeat(game.size) { col ->
                        val index = row * game.size + col
                        key(index) {
                            Game2048Tile(
                                cellIndex = index,
                                value = game.board[index],
                                game = game,
                                version = version,
                                palette = palette,
                                pitchPx = pitchPx,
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
        if (ghost != null) {
            Text(
                text = when (ghost) {
                    Game2048.Direction.LEFT -> "←"
                    Game2048.Direction.RIGHT -> "→"
                    Game2048.Direction.UP -> "↑"
                    else -> "↓"
                },
                color = Color(palette.accent).copy(alpha = 0.8f * ghostAlpha),
                fontSize = 56.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/** One board coordinate with move/merge/spawn animation driven by engine metadata. */
@Composable
private fun Game2048Tile(
    cellIndex: Int,
    value: Int,
    game: Game2048,
    version: Int,
    palette: Palette,
    pitchPx: Float,
    modifier: Modifier = Modifier,
) {
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(version) {
        val move = game.lastMoves.firstOrNull { it.to == cellIndex }
        if (move != null && move.from != move.to) {
            val fromRow = move.from / game.size
            val fromCol = move.from % game.size
            val toRow = cellIndex / game.size
            val toCol = cellIndex % game.size
            offsetX.snapTo((fromCol - toCol).toFloat())
            offsetY.snapTo((fromRow - toRow).toFloat())
            launch { offsetX.animateTo(0f, tween(Motion.durationMillis(150), easing = FastOutSlowInEasing)) }
            launch { offsetY.animateTo(0f, tween(Motion.durationMillis(150), easing = FastOutSlowInEasing)) }
        } else {
            offsetX.snapTo(0f)
            offsetY.snapTo(0f)
        }
        when {
            game.lastSpawn == cellIndex -> {
                scale.snapTo(0.6f)
                alpha.snapTo(0f)
                launch { alpha.animateTo(1f, Motion.fast()) }
                scale.animateTo(1f, Motion.popSpring())
            }
            cellIndex in game.lastMergedTargets -> {
                scale.snapTo(1f)
                scale.animateTo(1.18f, tween(90))
                scale.animateTo(1f, Motion.popSpring())
            }
            else -> scale.snapTo(1f)
        }
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = offsetX.value * pitchPx
                translationY = offsetY.value * pitchPx
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            }
            .background(
                if (value == 0) palette.boardEmptyColor() else tile2048Color(value),
                RoundedCornerShape(GameThemeSpec.radiusButton),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (value != 0) {
            Text(
                value.toString(),
                fontSize = when {
                    value >= 1000 -> 17.sp
                    value >= 100 -> 19.sp
                    else -> 22.sp
                },
                fontWeight = FontWeight.Bold,
                color = if (value >= 8) Color.White else Color(0xFF444444),
            )
        }
    }
}

private fun Modifier.widthInMax(): Modifier =
    this.then(Modifier.widthIn(max = GameThemeSpec.boardMaxWidth)).fillMaxWidth()
