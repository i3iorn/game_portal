package com.micro.gameportal

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private data class GameSpec(
    val title: String,
    val key: String,
    val target: Class<out Activity>,
    val draw: (android.graphics.Canvas, Float) -> Unit,
)

private val games = listOf(
    GameSpec("Tic-Tac-Toe", "ttt", TicTacToeActivity::class.java, GamePreviewDraw::ticTacToe),
    GameSpec("15 Puzzle", "puzzle", SlidingPuzzleActivity::class.java, GamePreviewDraw::puzzle),
    GameSpec("Memory Match", "memory", MemoryActivity::class.java, GamePreviewDraw::memory),
    GameSpec("2048", "2048", Game2048Activity::class.java, GamePreviewDraw::game2048),
    GameSpec("Minesweeper", "mines", MinefieldActivity::class.java, GamePreviewDraw::minesweeper),
    GameSpec("Lights Out", "lights", LightsOutActivity::class.java, GamePreviewDraw::lightsOut),
    GameSpec("Connect Four", "connect4", ConnectFourActivity::class.java, GamePreviewDraw::connectFour),
    GameSpec("Reversi", "reversi", ReversiActivity::class.java, GamePreviewDraw::reversi),
    GameSpec("Nonogram", "nonogram", NonogramActivity::class.java, GamePreviewDraw::nonogram),
    GameSpec("Tower Defense", "td", TowerDefenseActivity::class.java, GamePreviewDraw::towerDefense),
)

/** Home screen: adaptive 2/3-column grid of game cards with stats and resume. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        setContent {
            MaterialTheme(colorScheme = Palette.current(this).toColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    HomeContent(
                        activity = this,
                        onOpenSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                        onOpen = { startActivity(Intent(this, it)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    activity: Activity,
    onOpenSettings: () -> Unit,
    onOpen: (Class<out Activity>) -> Unit,
) {
    // Re-read stats/autosaves whenever we come back to the foreground.
    var refresh by remember { mutableIntStateOf(0) }
    var statsFor by remember { mutableStateOf<GameSpec?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val palette = Palette.current(activity)
    val columns = if (LocalConfiguration.current.screenWidthDp >= 600) 3 else 2
    val total = remember(refresh) {
        games.mapNotNull { GameStats.totals(activity, it.key) }
            .fold(GameStats.Totals(0, 0)) { acc, t ->
                GameStats.Totals(acc.played + t.played, acc.won + t.won)
            }
    }

    DismissOnBack(enabled = statsFor != null) { statsFor = null }
    Box(modifier = Modifier.fillMaxSize().background(Color(palette.background))) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = GameThemeSpec.spaceLg,
                vertical = GameThemeSpec.spaceLg,
            ),
            horizontalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceMd),
            verticalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceMd),
        ) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Header(total, palette)
            }
            items(games) { spec ->
                val stats = remember(refresh, spec.key) { GameStats.summary(activity, spec.key) }
                val resume = remember(refresh, spec.key) { Autosave.any(activity, spec.key) }
                GameCard(
                    spec = spec,
                    stats = stats,
                    resume = resume,
                    palette = palette,
                    onClick = { onOpen(spec.target) },
                    onLongClick = { statsFor = spec },
                    onInfo = { statsFor = spec },
                )
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = GameThemeSpec.spaceSm),
                    contentAlignment = Alignment.Center,
                ) {
                    GameButton("Settings", palette, onOpenSettings, quiet = true)
                }
            }
        }
        statsFor?.let { spec ->
            GameStatsSheet(
                title = spec.title,
                game = spec.key,
                palette = palette,
                activity = activity,
                onDismiss = { statsFor = null },
            )
        }
    }
}

@Composable
private fun Header(
    total: GameStats.Totals,
    palette: Palette,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = GameThemeSpec.spaceSm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Game Portal",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color(palette.text),
            modifier = Modifier.padding(top = GameThemeSpec.spaceMd),
        )
        Text(
            if (total.played == 0L) "Pick a game to start"
            else "${total.played} games played · ${total.won} won",
            style = MaterialTheme.typography.labelMedium,
            color = Color(palette.textDim),
            modifier = Modifier.padding(top = GameThemeSpec.spaceXs),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameCard(
    spec: GameSpec,
    stats: String?,
    resume: Boolean,
    palette: Palette,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onInfo: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp)
            .background(Color(palette.surface), RoundedCornerShape(GameThemeSpec.radiusCard))
            .semantics {
                contentDescription = buildString {
                    append("${spec.title} card. ")
                    append(stats ?: "Not played yet")
                    if (resume) append(". Game in progress")
                    append(". Tap to open, long press for statistics.")
                }
            }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(GameThemeSpec.spaceMd),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // 48dp target (was a bare "i" glyph with ~24dp of padding).
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .semantics { contentDescription = "${spec.title} statistics" }
                    .combinedClickable(onClick = onInfo, onLongClick = onInfo),
                contentAlignment = Alignment.Center,
            ) {
                // Decorative glyph; the parent box carries the description.
                Text(
                    "i",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(palette.textDim),
                )
            }
        }
        AndroidView(
            factory = { context -> GamePreviewView(context) { canvas, s -> spec.draw(canvas, s) } },
            modifier = Modifier
                .size(88.dp)
                .padding(top = GameThemeSpec.spaceXs)
                // Pure decoration: keep the canvas out of the a11y tree.
                .clearAndSetSemantics {},
        )
        Spacer(modifier = Modifier.height(GameThemeSpec.spaceSm))
        Text(
            spec.title.uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color(palette.text),
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        Text(
            stats ?: "Not played yet",
            style = MaterialTheme.typography.labelSmall,
            color = Color(palette.textDim),
            modifier = Modifier.padding(top = 2.dp),
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        // Reserved slot keeps every card the same height with or without a save.
        Box(
            modifier = Modifier.height(26.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (resume) {
                Text(
                    "RESUME",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    // Contrast-picked: palette.background on accent fails on
                    // light presets (2.5:1 on Daylight).
                    color = contrastingContentColor(Color(palette.accent)),
                    modifier = Modifier
                        .background(Color(palette.accent), RoundedCornerShape(50))
                        .padding(horizontal = GameThemeSpec.spaceSm, vertical = 2.dp),
                )
            }
        }
    }
}
