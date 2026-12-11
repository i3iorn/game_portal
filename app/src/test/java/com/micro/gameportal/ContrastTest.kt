package com.micro.gameportal

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Contrast helpers behind GameButton's label color and the home RESUME chip. */
class ContrastTest {

    @Test
    fun luminanceOfWhiteIsOneAndBlackIsZero() {
        assertEquals(1f, relativeLuminance(Color.White), 0.001f)
        assertEquals(0f, relativeLuminance(Color.Black), 0.001f)
    }

    @Test
    fun contrastRatioIsSymmetricAndOneAgainstItself() {
        val a = Color(0xFF8A7A5E)
        val b = Color(0xFFEDE4D3)
        assertEquals(contrastRatio(a, b), contrastRatio(b, a), 0.001f)
        assertEquals(1f, contrastRatio(a, a), 0.001f)
        assertEquals(21f, contrastRatio(Color.White, Color.Black), 0.05f)
    }

    @Test
    fun contrastingContentPicksWhiteOnDarkAndInkOnLight() {
        assertEquals(Color.White, contrastingContentColor(Color(0xFF1C2024)))
        assertEquals(Color(0xFF1E1710), contrastingContentColor(Color(0xFFF2F4F6)))
    }

    @Test
    fun everyPresetPrimaryGetsReadableButtonText() {
        // Regression: palette.text on palette.primary was only 2.8-3.7:1.
        for (preset in Palette.PRESETS) {
            val primary = Color(preset.primary)
            val content = contrastingContentColor(primary)
            assertTrue(
                "${preset.name} primary contrast ${contrastRatio(content, primary)}",
                contrastRatio(content, primary) >= 4f,
            )
        }
    }

    @Test
    fun everyPresetAccentGetsReadableChipText() {
        // Regression: RESUME chip used palette.background on accent (2.5:1 on Daylight).
        for (preset in Palette.PRESETS) {
            val accent = Color(preset.accent)
            val content = contrastingContentColor(accent)
            assertTrue(
                "${preset.name} accent contrast ${contrastRatio(content, accent)}",
                contrastRatio(content, accent) >= 3.5f,
            )
        }
    }
}
