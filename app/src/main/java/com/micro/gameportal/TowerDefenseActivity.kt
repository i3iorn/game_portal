package com.micro.gameportal

import android.app.Activity
import android.graphics.Paint
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** Fixed-step cadence: 1 tick = 100ms of game time at 1x speed. */
private const val TICK_MS = 100L

private val ENEMY_NORMAL_COLOR = Color(0xFFD0604C)
private val ENEMY_FAST_COLOR = Color(0xFF58A05F)
private val ENEMY_TANK_COLOR = Color(0xFF8A6BBE)
private val ENEMY_BOSS_COLOR = Color(0xFF30303A)
private val ENEMY_HEALER_COLOR = Color(0xFF63B8A0)
private val ENEMY_SHIELDER_COLOR = Color(0xFFA9B7C6)
private val TOWER_TESLA_COLOR = Color(0xFFE0B34C)
private val HP_GOOD = Color(0xFF7BC96F)
private val HP_BAD = Color(0xFFD0604C)

/**
 * Compose holder around [TowerDefenseGame]: every mutation bumps [version] so
 * the screen recomposes (same pattern as [LightsOutHolder]).
 */
class TowerDefenseHolder(initial: TowerDefenseGame) {
    var version by mutableIntStateOf(0)
        private set
    var game: TowerDefenseGame = initial
        private set
    var running by mutableStateOf(true)
    var speed by mutableIntStateOf(1)
    var overlayHandled by mutableStateOf(false)

    /**
     * Fraction (0..1) of the way between the last two ticks, updated every
     * frame. The board reads it in the draw phase so enemy positions animate
     * at the display refresh rate instead of jumping once per tick.
     */
    var renderAlpha by mutableFloatStateOf(0f)

    fun tick() {
        if (!running || game.isOver) return
        game.tick()
        version++
    }

    fun build(type: Int, cell: Int): Boolean {
        val ok = game.build(type, cell)
        if (ok) version++
        return ok
    }

    fun sell(cell: Int): Int {
        val refund = game.sell(cell)
        if (refund >= 0) version++
        return refund
    }

    fun upgrade(cell: Int): Boolean {
        val ok = game.upgrade(cell)
        if (ok) version++
        return ok
    }

    fun cycleTargeting(cell: Int): Int {
        val mode = game.cycleTargeting(cell)
        version++
        return mode
    }

    fun startWave(): Boolean {
        val ok = game.startWave()
        if (ok) version++
        return ok
    }

    fun restore(state: String) {
        game.restore(state)
        version++
    }

    fun replaceWith(newGame: TowerDefenseGame) {
        game = newGame
        running = true
        overlayHandled = false
        version++
    }
}

/**
 * Tower Defense: build towers on the grass beside the road and stop the
 * waves before they reach your base. Survive all 20 waves to win.
 */
class TowerDefenseActivity : ComponentActivity() {

    private lateinit var holder: TowerDefenseHolder
    private val scores by lazy { ScoreStore(this, "tower_defense") }
    private val settings by lazy { GameSettings(this) }
    private var showOverlay by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        holder = TowerDefenseHolder(TowerDefenseGame())
        val autosave = Autosave.prefs(this, "td")
        val state = autosave.getString("state", null)
        if (state != null) {
            try {
                holder.restore(state)
            } catch (_: IllegalArgumentException) {
                Autosave.clear(this, "td")
            }
        }

        val palette = Palette.current(this)
        setContent {
            MaterialTheme(colorScheme = palette.toColorScheme()) {
                DismissOnBack(enabled = showOverlay) { showOverlay = false }
                Surface(modifier = Modifier.fillMaxSize()) {
                    TowerDefenseScreen(
                        holder = holder,
                        palette = palette,
                        settings = settings,
                        showHint = !settings.hintSeen("td"),
                        bestText = {
                            val bestWave = scores.best("best_wave")?.toInt()
                            if (bestWave == null) ""
                            else "  Best wave: $bestWave" +
                                (scores.best("best_score")?.toInt()?.let { " · Best score: $it" } ?: "")
                        },
                        onGameOver = ::onGameOver,
                        onBack = { Ui.back(this) },
                        onHelp = { GameHelp.show(this, "td") },
                        onHintConsumed = { settings.markHintSeen("td") },
                        onNewGame = ::onNewGame,
                    )
                    if (showOverlay) {
                        val won = holder.game.status == TowerDefenseGame.STATUS_WON
                        GameResultOverlay(
                            title = if (won) "Victory!" else "Base destroyed",
                            detail = if (won) {
                                "All ${TowerDefenseGame.FINAL_WAVE} waves survived · Score ${holder.game.score}"
                            } else {
                                "You survived ${holder.game.wave} waves · Score ${holder.game.score}"
                            },
                            palette = palette,
                            onNewGame = ::onNewGame,
                            onClose = { showOverlay = false },
                            won = won,
                        )
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (holder.game.isOver) {
            Autosave.clear(this, "td")
        } else {
            Autosave.prefs(this, "td").edit().putString("state", holder.game.save()).apply()
        }
    }

    private fun onGameOver() {
        if (holder.overlayHandled) return
        holder.overlayHandled = true
        val won = holder.game.status == TowerDefenseGame.STATUS_WON
        Feedback.play(this, if (won) Feedback.Sound.SUCCESS else Feedback.Sound.ERROR)
        scores.submit("best_wave", holder.game.wave.toLong(), lowerIsBetter = false)
        scores.submit("best_score", holder.game.score.toLong(), lowerIsBetter = false)
        GameStats.recordEnd(this, "td", won = won)
        Autosave.clear(this, "td")
        showOverlay = true
    }

    private fun onNewGame() {
        Autosave.clear(this, "td")
        holder.replaceWith(TowerDefenseGame())
        showOverlay = false
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TowerDefenseScreen(
    holder: TowerDefenseHolder,
    palette: Palette,
    settings: GameSettings,
    showHint: Boolean,
    bestText: () -> String,
    onGameOver: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit,
    onHintConsumed: () -> Unit,
    onNewGame: () -> Unit,
) {
    var hintVisible by remember { mutableStateOf(showHint) }
    var selectedType by remember { mutableStateOf<Int?>(null) }
    var sellCell by remember { mutableStateOf<Int?>(null) }
    var showConfirmNewGame by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var boardSize by remember { mutableStateOf(IntSize.Zero) }
    // Game settings are read once here; the dialog toggles update them live
    // (and persist via GameSettings for the next session).
    var autoStart by remember { mutableStateOf(settings.tdAutoStart) }
    var showEffects by remember { mutableStateOf(settings.tdEffects) }
    var showDamageNumbers by remember { mutableStateOf(settings.tdDamageNumbers) }
    val context = LocalContext.current
    // Subscribe this scope to game mutations so the HUD/board re-read below.
    @Suppress("UNUSED_EXPRESSION")
    holder.version

    // Fixed-step game loop: accumulate frame time, run whole ticks, scaled
    // by the speed toggle. Ticks early-return once the game is over.
    LaunchedEffect(holder) {
        var last = -1L
        var acc = 0L
        var clearFrames = 0
        while (true) {
            withFrameMillis { now ->
                if (last < 0) last = now
                acc += (now - last) * holder.speed
                last = now
            }
            if (holder.running && !holder.game.isOver) {
                var steps = 0
                while (acc >= TICK_MS && steps < 8) {
                    holder.tick()
                    acc -= TICK_MS
                    steps++
                }
                if (acc > 2000L) acc = 0L
                // Publish the leftover time so the board interpolates enemy
                // positions every frame instead of stepping once per tick.
                holder.renderAlpha = (acc.toFloat() / TICK_MS).coerceIn(0f, 1f)
            }
            // Optional auto-start: fire the next wave ~2s after a clear so
            // there is still time to build between waves. Wave 1 stays manual
            // so a fresh game waits for the player.
            if (autoStart && holder.running && !holder.game.isOver &&
                !holder.game.waveInProgress &&
                holder.game.wave in 1 until TowerDefenseGame.FINAL_WAVE
            ) {
                if (++clearFrames >= 120) holder.startWave()
            } else {
                clearFrames = 0
            }
            if (holder.game.isOver && !holder.overlayHandled) onGameOver()
        }
    }

    val game = holder.game
    val best = bestText()
    val status = when {
        game.isOver && game.status == TowerDefenseGame.STATUS_WON ->
            "Victory — all ${TowerDefenseGame.FINAL_WAVE} waves survived!$best"
        game.isOver -> "Base destroyed on wave ${game.wave}$best"
        game.waveInProgress -> "Wave ${game.wave} in progress — ${game.enemies.size} enemies"
        game.wave > 0 -> "Wave ${game.wave} cleared · ${game.waveKills} kills · " +
            "+${game.waveBounty} coins · next: ${game.nextWaveEnemyCount}"
        else -> "Build towers, then send wave 1$best"
    }

    val onCellTap: (Int) -> Unit = { cell ->
        hintVisible = false
        if (!TowerDefenseGame.isPath(cell)) {
            val tower = holder.game.towers
                .firstOrNull { TowerDefenseGame.footprintsOverlap(it.cell, cell) }
            if (tower != null) {
                sellCell = cell
            } else if (selectedType != null) {
                if (holder.build(selectedType!!, cell)) {
                    onHintConsumed()
                    Feedback.play(context, Feedback.Sound.PLACE)
                    (context as? Activity)?.window?.decorView
                        ?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                } else {
                    Feedback.play(context, Feedback.Sound.ERROR)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp),
    ) {
        GameTopBar(title = "Tower Defense", palette = palette, onBack = onBack, onHelp = onHelp)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GameThemeSpec.spaceLg),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatText("${game.money}", Color(palette.text), "Coins: ${game.money}")
            StatText("♥${game.lives}", HP_BAD, "Lives remaining: ${game.lives}")
            StatText(
                "Wave ${game.wave}/${TowerDefenseGame.FINAL_WAVE}",
                Color(palette.text),
                "Waves survived: ${game.wave} of ${TowerDefenseGame.FINAL_WAVE}",
            )
        }
        StatusLine(status, palette, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (hintVisible) {
            HintLine(
                "Pick a tower below, then tap a grass tile to build. Tap a tower to upgrade or sell it.",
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
            BoxWithConstraints(contentAlignment = Alignment.Center) {
                val boardHeight = minOf(maxHeight, maxWidth * (TowerDefenseGame.ROWS.toFloat() / TowerDefenseGame.COLS))
                val boardWidth = boardHeight * (TowerDefenseGame.COLS.toFloat() / TowerDefenseGame.ROWS)
                Canvas(
                    modifier = Modifier
                        .width(boardWidth)
                        .height(boardHeight)
                        .onSizeChanged { boardSize = it }
                        .semantics {
                            contentDescription =
                                "Tower defence board, ${TowerDefenseGame.COLS} by ${TowerDefenseGame.ROWS} grid"
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                if (boardSize == IntSize.Zero) return@detectTapGestures
                                val col = (offset.x / boardSize.width * TowerDefenseGame.COLS).toInt()
                                    .coerceIn(0, TowerDefenseGame.COLS - 1)
                                val row = (offset.y / boardSize.height * TowerDefenseGame.ROWS).toInt()
                                    .coerceIn(0, TowerDefenseGame.ROWS - 1)
                                onCellTap(row * TowerDefenseGame.COLS + col)
                            }
                        },
                ) {
                    // Draw-phase state reads: subscribes this Canvas directly
                    // to game ticks (version) and per-frame render time
                    // (renderAlpha), so enemies and shots animate smoothly
                    // instead of stepping once per 100ms tick.
                    @Suppress("UNUSED_EXPRESSION") holder.version
                    @Suppress("UNUSED_EXPRESSION") holder.renderAlpha
                    drawBoard(holder, palette, sellCell, showEffects, showDamageNumbers)
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameButton(
                    when {
                        game.waveInProgress && game.wave < TowerDefenseGame.FINAL_WAVE ->
                            "Send wave ${game.wave + 1} +${TowerDefenseGame.earlySendBonus(game.wave + 1)}"
                        game.waveInProgress -> "Wave ${game.wave}…"
                        else -> "Send wave ${game.wave + 1}"
                    },
                    palette,
                    {
                        holder.startWave()
                        Feedback.play(context, Feedback.Sound.TICK)
                    },
                    size = GameButtonSize.MEDIUM,
                    quiet = true,
                    enabled = !game.isOver && game.wave < TowerDefenseGame.FINAL_WAVE,
                )
                GameButton(
                    if (holder.running) "Pause" else "Resume",
                    palette,
                    { holder.running = !holder.running },
                    size = GameButtonSize.COMPACT,
                    quiet = true,
                    enabled = !game.isOver,
                )
                GameButton(
                    "Speed ${holder.speed}×",
                    palette,
                    { holder.speed = if (holder.speed == 1) 2 else 1 },
                    size = GameButtonSize.COMPACT,
                    quiet = true,
                )
            }
            Spacer(modifier = Modifier.height(GameThemeSpec.spaceSm))
            // FlowRow: four tower buttons stack on narrow screens instead of
            // overflowing the row.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    GameThemeSpec.spaceSm,
                    Alignment.CenterHorizontally,
                ),
                verticalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceSm),
            ) {
                TowerDefenseGame.TOWERS.forEach { spec ->
                    GameButton(
                        "${spec.label} ${spec.cost}",
                        palette,
                        { selectedType = if (selectedType == spec.id) null else spec.id },
                        size = GameButtonSize.COMPACT,
                        quiet = selectedType != spec.id,
                        enabled = !game.isOver && game.money >= spec.cost,
                    )
                }
            }
            Spacer(modifier = Modifier.height(GameThemeSpec.spaceSm))
            Row(
                horizontalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameButton(
                    "Settings",
                    palette,
                    { showSettings = true },
                    quiet = true,
                    size = GameButtonSize.COMPACT,
                )
                GameButton(
                    "New game",
                    palette,
                    { showConfirmNewGame = true },
                    quiet = true,
                    size = GameButtonSize.COMPACT,
                )
            }
        }

        sellCell?.let { cellIndex ->
            val tower = holder.game.towers.firstOrNull { it.cell == cellIndex }
            if (tower != null) {
                val spec = TowerDefenseGame.towerType(tower.type)
                val maxed = tower.level >= TowerDefenseGame.MAX_TOWER_LEVEL
                val upgradeCost = if (maxed) 0 else TowerDefenseGame.upgradeCost(tower.type, tower.level)
                val refund = TowerDefenseGame.investedOf(tower.type, tower.level) * 7 / 10
                val closeMenu = { sellCell = null }
                BackHandler(onBack = closeMenu)
                ModalScrim(visible = true, onDismiss = closeMenu) {
                    ModalCard(palette) {
                        Text(
                            "${spec.label} · Level ${tower.level}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color(palette.text),
                        )
                        Text(
                            "Damage ${TowerDefenseGame.damageOf(tower.type, tower.level)} · " +
                                "Range ${TowerDefenseGame.rangeOf(tower.type, tower.level)} · " +
                                "Kills ${tower.kills} · Sell refunds $refund coins.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(palette.textDim),
                            modifier = Modifier.padding(vertical = GameThemeSpec.spaceMd),
                        )
                        Text(
                            if (maxed) "Fully upgraded."
                            else "Upgrade for $upgradeCost coins → damage " +
                                "${TowerDefenseGame.damageOf(tower.type, tower.level + 1)}, " +
                                "range ${TowerDefenseGame.rangeOf(tower.type, tower.level + 1)}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(palette.textDim),
                            modifier = Modifier.padding(bottom = GameThemeSpec.spaceMd),
                        )
                        // FlowRow: on narrow screens / 130% fonts the actions
                        // stack vertically instead of overflowing the card.
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(
                                GameThemeSpec.spaceMd,
                                Alignment.CenterHorizontally,
                            ),
                            verticalArrangement = Arrangement.spacedBy(GameThemeSpec.spaceSm),
                        ) {
                            GameButton(
                                if (maxed) "Max level" else "Upgrade $upgradeCost",
                                palette,
                                {
                                    if (holder.upgrade(cellIndex)) {
                                        Feedback.play(context, Feedback.Sound.PLACE)
                                        (context as? Activity)?.window?.decorView
                                            ?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    }
                                    closeMenu()
                                },
                                size = GameButtonSize.COMPACT,
                                enabled = !maxed && game.money >= upgradeCost,
                            )
                            GameButton(
                                "Target: ${targetingLabel(tower.targeting)}",
                                palette,
                                { holder.cycleTargeting(cellIndex) },
                                size = GameButtonSize.COMPACT,
                                quiet = true,
                                colors = insetGameButtonColors(palette),
                            )
                            GameButton(
                                "Sell +$refund",
                                palette,
                                {
                                    holder.sell(cellIndex)
                                    Feedback.play(context, Feedback.Sound.UNDO)
                                    closeMenu()
                                },
                                size = GameButtonSize.COMPACT,
                                colors = insetGameButtonColors(palette),
                            )
                            GameButton(
                                "Close",
                                palette,
                                closeMenu,
                                size = GameButtonSize.COMPACT,
                                quiet = true,
                                colors = insetGameButtonColors(palette),
                            )
                        }
                    }
                }
            }
        }
        if (showConfirmNewGame) {
            ConfirmDialog(
                title = "New game?",
                detail = "Your current base and progress will be lost.",
                confirmLabel = "New game",
                cancelLabel = "Cancel",
                onConfirm = {
                    showConfirmNewGame = false
                    onNewGame()
                },
                onCancel = { showConfirmNewGame = false },
                palette = palette,
            )
        }
        if (showSettings) {
            val closeSettings = { showSettings = false }
            BackHandler(onBack = closeSettings)
            ModalScrim(visible = true, onDismiss = closeSettings) {
                ModalCard(palette) {
                    Text(
                        "Tower Defense settings",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color(palette.text),
                    )
                    ToggleRow(palette, "Auto-start waves", autoStart) { on ->
                        autoStart = on
                        settings.tdAutoStart = on
                    }
                    ToggleRow(palette, "Visual effects", showEffects) { on ->
                        showEffects = on
                        settings.tdEffects = on
                    }
                    ToggleRow(palette, "Damage numbers", showDamageNumbers) { on ->
                        showDamageNumbers = on
                        settings.tdDamageNumbers = on
                    }
                    Text(
                        "Auto-start sends each wave as soon as the board clears " +
                            "(wave 1 stays manual). Visual effects can be turned " +
                            "off on slower devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(palette.textDim),
                        modifier = Modifier.padding(top = GameThemeSpec.spaceMd),
                    )
                    GameButton(
                        "Close",
                        palette,
                        closeSettings,
                        modifier = Modifier.padding(top = GameThemeSpec.spaceMd),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(palette: Palette, label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = GameThemeSpec.spaceMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(palette.text),
            modifier = Modifier.weight(1f),
        )
        GameButton(
            if (value) "On" else "Off",
            palette,
            { onChange(!value) },
            size = GameButtonSize.COMPACT,
            quiet = !value,
        )
    }
}

private fun targetingLabel(mode: Int): String = when (mode) {
    TowerDefenseGame.TARGET_STRONG -> "Strongest"
    TowerDefenseGame.TARGET_LAST -> "Last"
    else -> "First"
}

@Composable
private fun StatText(text: String, color: Color, description: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.semantics { contentDescription = description },
    )
}

/** Canvas rendering of the road, towers, enemies, shots and range previews. */
private fun DrawScope.drawBoard(
    holder: TowerDefenseHolder,
    palette: Palette,
    sellCell: Int?,
    showEffects: Boolean,
    showDamageNumbers: Boolean,
) {
    val game = holder.game
    val cs = size.width / TowerDefenseGame.COLS
    val rs = size.height / TowerDefenseGame.ROWS
    // Fine-grid centre-coord (x, y) → pixel centre of that cell.
    fun pointAt(x: Float, y: Float): Offset = Offset((x + 0.5f) * cs, (y + 0.5f) * rs)
    // Centre of a tower's 2x2 footprint anchored at [cell].
    fun towerCenterPx(anchor: Int): Offset =
        Offset((anchor % TowerDefenseGame.COLS + 1.5f) * cs, (anchor / TowerDefenseGame.COLS + 1.5f) * rs)

    drawRect(Color(palette.surface))
    val grid = Color(palette.textDim).copy(alpha = 0.15f)
    for (c in 1 until TowerDefenseGame.COLS) {
        drawLine(grid, Offset(c * cs, 0f), Offset(c * cs, size.height), 1f)
    }
    for (r in 1 until TowerDefenseGame.ROWS) {
        drawLine(grid, Offset(0f, r * rs), Offset(size.width, r * rs), 1f)
    }

    // Road: one 2-cell-wide rounded stroke along the corridor spine.
    val road = Path()
    TowerDefenseGame.PATH.forEachIndexed { index, p ->
        val point = pointAt(p.x, p.y)
        if (index == 0) road.moveTo(point.x, point.y) else road.lineTo(point.x, point.y)
    }
    drawPath(
        road,
        Color(palette.surfaceDim),
        style = Stroke(width = cs * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        road,
        Color(palette.textDim).copy(alpha = 0.25f),
        style = Stroke(
            width = 1.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(cs * 0.25f, cs * 0.25f)),
        ),
    )

    // Entry (green dot) and exit (red ring) markers.
    drawCircle(
        HP_GOOD.copy(alpha = 0.85f),
        radius = cs * 0.3f,
        center = pointAt(TowerDefenseGame.ENTRY.x, TowerDefenseGame.ENTRY.y),
    )
    drawCircle(
        HP_BAD.copy(alpha = 0.9f),
        radius = cs * 0.4f,
        center = pointAt(TowerDefenseGame.EXIT.x, TowerDefenseGame.EXIT.y),
        style = Stroke(width = 3f),
    )

    // Range ring around a selected tower.
    val highlighted = sellCell
    val highlightedTower = highlighted?.let { cell ->
        game.towers.firstOrNull { TowerDefenseGame.footprintsOverlap(it.cell, cell) }
    }
    if (highlightedTower != null) {
        drawCircle(
            Color(palette.accent).copy(alpha = 0.4f),
            radius = TowerDefenseGame.rangeOf(highlightedTower.type, highlightedTower.level) * cs,
            center = towerCenterPx(highlightedTower.cell),
            style = Stroke(width = 1.5f),
        )
    }

    // Towers with a contrasting core dot; upgrade levels draw as extra rings.
    game.towers.forEach { tower ->
        val c = towerCenterPx(tower.cell)
        val color = when (tower.type) {
            TowerDefenseGame.GUN -> Color(palette.primary)
            TowerDefenseGame.FROST -> Color(palette.accent)
            TowerDefenseGame.TESLA -> TOWER_TESLA_COLOR
            else -> Color(palette.textDim)
        }
        drawCircle(color, radius = cs * 0.55f, center = c)
        drawCircle(Color(palette.text), radius = cs * 0.16f, center = c)
        if (highlighted != null && TowerDefenseGame.footprintsOverlap(tower.cell, highlighted)) {
            drawCircle(
                Color(palette.text),
                radius = cs * 0.68f,
                center = c,
                style = Stroke(width = 1.5f),
            )
        }
        repeat(tower.level - 1) { ring ->
            drawCircle(
                Color(palette.text).copy(alpha = 0.85f),
                radius = cs * (0.76f + 0.1f * ring),
                center = c,
                style = Stroke(width = 1.5f),
            )
        }
    }

    // Tracers from the most recent shots, with an impact dot on the target
    // and a brief muzzle flash at the tower.
    game.shots.forEach { shot ->
        val tint = Color(palette.accent)
        val from = pointAt(shot.fromX, shot.fromY)
        val to = pointAt(shot.toX, shot.toY)
        drawLine(
            tint.copy(alpha = shot.life / 2f * 0.9f),
            from,
            to,
            strokeWidth = 3f,
            cap = StrokeCap.Round,
        )
        drawCircle(tint.copy(alpha = shot.life / 2f), radius = cs * 0.18f, center = to)
        if (shot.life == 2 && showEffects) {
            drawCircle(Color.White.copy(alpha = 0.7f), radius = cs * 0.3f, center = from)
        }
    }

    // Transient effects under the enemies: death poofs, heal pulses and
    // floating damage numbers. One Paint per frame at most for text.
    val numberPaint = if (showDamageNumbers) {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = cs * 0.68f
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
            isFakeBoldText = true
        }
    } else {
        null
    }
    game.effects.forEach { fx ->
        val c = pointAt(fx.x, fx.y)
        when (fx.kind) {
            TowerDefenseGame.EFFECT_DEATH -> if (showEffects) {
                val t = 1f - fx.life / 3f
                drawCircle(
                    Color.White.copy(alpha = fx.life / 3f * 0.6f),
                    radius = cs * (0.56f + 0.8f * t),
                    center = c,
                    style = Stroke(width = 2f),
                )
            }
            TowerDefenseGame.EFFECT_HEAL -> if (showEffects) {
                drawCircle(
                    HP_GOOD.copy(alpha = fx.life / 2f * 0.6f),
                    radius = cs * (1f + 0.5f * (1f - fx.life / 2f)),
                    center = c,
                    style = Stroke(width = 2.5f),
                )
            }
            else -> numberPaint?.let { paint ->
                paint.alpha = (fx.life * 255 / 3).coerceIn(0, 255)
                drawContext.canvas.nativeCanvas.drawText(
                    fx.text,
                    c.x,
                    c.y - (3 - fx.life) * cs * 0.2f,
                    paint,
                )
            }
        }
    }

    // Enemies with an hp ring; bosses draw larger. Positions interpolate
    // between the last two ticks so movement is smooth at the frame rate.
    game.enemies.forEach { enemy ->
        val (col, row) = game.enemyRenderPosition(enemy, holder.renderAlpha)
        val c = pointAt(col, row)
        val color = when (enemy.kind) {
            TowerDefenseGame.ENEMY_FAST -> ENEMY_FAST_COLOR
            TowerDefenseGame.ENEMY_TANK -> ENEMY_TANK_COLOR
            TowerDefenseGame.ENEMY_BOSS -> ENEMY_BOSS_COLOR
            TowerDefenseGame.ENEMY_HEALER -> ENEMY_HEALER_COLOR
            TowerDefenseGame.ENEMY_SHIELDER -> ENEMY_SHIELDER_COLOR
            else -> ENEMY_NORMAL_COLOR
        }
        val radius = cs * 0.52f * if (enemy.kind == TowerDefenseGame.ENEMY_BOSS) 1.35f else 1f
        drawCircle(color, radius = radius, center = c)
        drawCircle(
            Color.Black.copy(alpha = 0.55f),
            radius = radius,
            center = c,
            style = Stroke(width = 1.5f),
        )
        // Shielders show a pale ring while shield absorption remains.
        if (enemy.shield > 0) {
            drawCircle(
                Color(0xFFBFD4E6).copy(alpha = 0.85f),
                radius = radius + 3f,
                center = c,
                style = Stroke(width = 2f),
            )
        }
        // White hit flash right after taking damage.
        if (enemy.flash > 0 && showEffects) {
            drawCircle(
                Color.White.copy(alpha = enemy.flash / 3f * 0.5f),
                radius = radius,
                center = c,
            )
        }
        val fraction = (enemy.hp.toFloat() / enemy.maxHp).coerceIn(0f, 1f)
        if (fraction > 0f) {
            drawArc(
                lerp(HP_BAD, HP_GOOD, fraction),
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = false,
                topLeft = Offset(c.x - cs * 0.6f, c.y - cs * 0.6f),
                size = Size(cs * 1.2f, cs * 1.2f),
                style = Stroke(width = 2f),
            )
        }
    }
}