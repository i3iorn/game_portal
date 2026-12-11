package com.micro.gameportal

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/** Settings grouped into Appearance, Feedback and Data sections. */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        val settings = GameSettings(this)
        setContent {
            MaterialTheme(
                colorScheme = Palette.current(this).toColorScheme(),
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SettingsContent(this, settings) { finish() }
                }
            }
        }
    }
}

@Composable
private fun SettingsContent(context: Context, settings: GameSettings, onFinish: () -> Unit) {
    var colorTheme by remember { mutableIntStateOf(settings.colorTheme) }
    var feedback by remember { mutableStateOf(settings.feedbackEnabled) }
    var dynamic by remember { mutableStateOf(settings.dynamicColor) }
    var confirmReset by remember { mutableStateOf(false) }
    var statsCleared by remember { mutableStateOf(false) }

    val palette = if (dynamic) Palette.current(context) else Palette.byIndex(colorTheme)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.background))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(GameThemeSpec.spaceLg),
    ) {
        GameTopBar(title = "Settings", palette = palette, onBack = onFinish)

        SectionHeader("APPEARANCE", palette.textDim)
        ThemeRow(
            swatches = Palette.byIndex(colorTheme),
            dynamic = dynamic,
            value = if (dynamic) "System" else Palette.byIndex(colorTheme).name,
            palette = palette,
        ) {
            if (!dynamic) {
                colorTheme = (colorTheme + 1) % Palette.PRESETS.size
                settings.colorTheme = colorTheme
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            OptionRow(
                "Follow system colors",
                if (dynamic) "On" else "Off",
                palette,
            ) {
                dynamic = !dynamic
                settings.dynamicColor = dynamic
            }
        }

        SectionHeader("FEEDBACK", palette.textDim)
        OptionRow("Sound & vibration", if (feedback) "On" else "Off", palette) {
            feedback = !feedback
            settings.feedbackEnabled = feedback
        }

        SectionHeader("DATA", palette.textDim)
        OptionRow(
            "Stats",
            if (statsCleared) "Cleared" else "Reset stats",
            palette,
        ) { confirmReset = true }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = "Reset all stats?",
            detail = "Played and won counters for every game will be cleared.",
            confirmLabel = "Reset",
            onConfirm = {
                GameStats.resetAll(context)
                statsCleared = true
            },
            onCancel = { confirmReset = false },
            palette = palette,
        )
    }
}

@Composable
private fun SectionHeader(text: String, color: Int) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = Color(color),
        modifier = Modifier.padding(top = GameThemeSpec.spaceXl, bottom = GameThemeSpec.spaceXs),
    )
}

/** Theme picker row with three swatch dots: background, primary, accent. */
@Composable
private fun ThemeRow(
    swatches: Palette,
    dynamic: Boolean,
    value: String,
    palette: Palette,
    onCycle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = GameThemeSpec.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Color theme",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(palette.text),
            modifier = Modifier.weight(1f),
        )
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .background(Color(palette.surfaceDim), RoundedCornerShape(GameThemeSpec.radiusButton))
                .semantics {
                    contentDescription = "Color theme"
                    stateDescription = if (dynamic) "$value, system colors on" else "$value. Tap to change"
                }
                .clickable(enabled = !dynamic) { onCycle() }
                .padding(horizontal = GameThemeSpec.spaceMd, vertical = GameThemeSpec.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Swatch(Color(swatches.background))
                Swatch(Color(swatches.primary))
                Swatch(Color(swatches.accent))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(palette.textDim),
                modifier = Modifier.padding(start = GameThemeSpec.spaceSm),
            )
        }
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(
        modifier = Modifier
            .size(12.dp)
            .background(color, CircleShape),
    )
}

@Composable
private fun OptionRow(label: String, value: String, palette: Palette, onCycle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = GameThemeSpec.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(palette.text),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(palette.textDim),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .background(
                    Color(palette.surfaceDim),
                    RoundedCornerShape(GameThemeSpec.radiusButton),
                )
                .semantics {
                    contentDescription = label
                    stateDescription = value
                }
                .clickable { onCycle() }
                .padding(horizontal = GameThemeSpec.spaceLg, vertical = GameThemeSpec.spaceMd),
        )
    }
}
