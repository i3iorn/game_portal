package com.micro.gameportal

import android.provider.Settings
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Single source of truth for spacing, radii, type scale and motion. Screens
 * must reference these tokens instead of hardcoded literals so every screen
 * stays visually identical and animations change in one place.
 */
object GameThemeSpec {
    // ---- spacing ----
    val spaceXs: Dp = 4.dp
    val spaceSm: Dp = 8.dp
    val spaceMd: Dp = 12.dp
    val spaceLg: Dp = 16.dp
    val spaceXl: Dp = 24.dp

    // ---- radii ----
    val radiusCell: Dp = 6.dp
    val radiusButton: Dp = 10.dp
    val radiusCard: Dp = 14.dp
    val radiusSheet: Dp = 18.dp

    // ---- type scale ----
    val typeTopBarTitle: TextUnit = 18.sp
    val typeTopBarGlyph: TextUnit = 24.sp
    val typeTopBarGlyphSmall: TextUnit = 20.sp
    val typeTitle: TextUnit = 18.sp
    val typeDialogTitle: TextUnit = 22.sp
    val typeDisplayTitle: TextUnit = 26.sp
    val typeCaption: TextUnit = 12.sp
    val typeStatus: TextUnit = 15.sp
    val typeHint: TextUnit = 13.sp
    val typeButton: TextUnit = 14.sp
    val typeCellNumber: TextUnit = 16.sp

    // ---- controls ----
    val buttonPaddingHorizontal: Dp = 20.dp

    /** Boards never stretch past this width (tablets/foldables). */
    val boardMaxWidth: Dp = 480.dp

    // ---- animation constants (Settings.Global.ANIMATOR_DURATION_SCALE) ----
    const val ANIMATOR_SCALE_SETTING = "animator_duration_scale"

    const val DURATION_FAST = 120
    const val DURATION_MEDIUM = 220
    const val DURATION_SLOW = 350
    const val DURATION_TILE_MOVE = 150
    const val DURATION_DISC_FALL = 200

    const val SCRAMBLE_SCRIM_ALPHA: Long = 0x99000000
    const val PRESS_SCALE: Float = 0.97f

    // ---- shared semantic colors (game art only; UI chrome stays palette-driven) ----
    const val CONFETTI_PARTICLES = 40
    const val CONFETTI_DURATION_MS = 800
}

/** Motion durations and springs that respect the system "remove animations" setting. */
object Motion {
    private var reduceMotion: Boolean = false

    /** Called once per activity create; caches the system animator scale. */
    fun init(activity: android.content.Context) {
        val scale = Settings.Global.getFloat(
            activity.contentResolver,
            GameThemeSpec.ANIMATOR_SCALE_SETTING,
            1f,
        )
        reduceMotion = scale == 0f
    }

    val reduced: Boolean get() = reduceMotion

    /** Scales a nominal duration to 0 when the user removed system animations. */
    fun durationMillis(nominal: Int): Int = if (reduceMotion) 0 else nominal

    /** 120ms standard for small state changes. */
    fun fast() = tween<Float>(
        durationMillis = durationMillis(GameThemeSpec.DURATION_FAST),
        easing = FastOutSlowInEasing,
    )

    /** 220ms for overlay/dialog entrances. */
    fun medium() = tween<Float>(
        durationMillis = durationMillis(GameThemeSpec.DURATION_MEDIUM),
        easing = LinearOutSlowInEasing,
    )

    /** 350ms for board-level moves. */
    fun slow() = tween<Float>(
        durationMillis = durationMillis(GameThemeSpec.DURATION_SLOW),
        easing = FastOutSlowInEasing,
    )

    /** Nominal duration with reduce-motion applied (for animateXAsState calls). */
    fun fastMs() = durationMillis(GameThemeSpec.DURATION_FAST)
    fun mediumMs() = durationMillis(GameThemeSpec.DURATION_MEDIUM)
    fun slowMs() = durationMillis(GameThemeSpec.DURATION_SLOW)

    /** Non-bouncy spring when motion is allowed; an instant snap when the user
     *  removed system animations (a spring has no duration to zero out). */
    fun <T> popSpring(): FiniteAnimationSpec<T> =
        if (reduceMotion) tween(durationMillis = 0)
        else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
            visibilityThreshold = null,
        )

    /** Non-bouncy spring for tile settle / disc landing; instant when reduced. */
    fun <T> settleSpring(): FiniteAnimationSpec<T> =
        if (reduceMotion) tween(durationMillis = 0)
        else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow,
            visibilityThreshold = null,
        )

    /** Easing used for disc falls / gravity-like moves. */
    val gravity: Easing = FastOutSlowInEasing
}
