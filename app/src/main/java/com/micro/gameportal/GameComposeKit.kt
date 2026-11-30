package com.micro.gameportal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Shared Compose components for migrated game screens. */

@Composable
fun gameButtonColors(palette: Palette) = ButtonDefaults.buttonColors(
    containerColor = Color(palette.primary),
    contentColor = Color(palette.text),
)

@Composable
fun quietGameButtonColors(palette: Palette) = ButtonDefaults.buttonColors(
    containerColor = Color(palette.surface),
    contentColor = Color(palette.text),
)

@Composable
fun ConfirmDialog(
    title: String,
    detail: String,
    confirmLabel: String = "Reset",
    cancelLabel: String = "Cancel",
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    palette: Palette,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .background(Color(palette.surface), RoundedCornerShape(18.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color(palette.text))
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(palette.textDim),
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Button(onClick = onCancel, colors = quietGameButtonColors(palette)) {
                    Text(cancelLabel)
                }
                Spacer(modifier = Modifier.padding(start = 8.dp))
                Button(onClick = { onConfirm(); onCancel() }, colors = gameButtonColors(palette)) {
                    Text(confirmLabel)
                }
            }
        }
    }
}

@Composable
fun GameTopBar(
    title: String,
    palette: Palette,
    onBack: () -> Unit,
    onHelp: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp, 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(Color(palette.surfaceDim), RoundedCornerShape(10.dp))
                .clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) { Text("←", color = Color(palette.text)) }
        Text(title, color = Color(palette.text), modifier = Modifier.padding(start = 12.dp))
        Spacer(modifier = Modifier.weight(1f))
        if (onHelp != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Color(palette.surfaceDim), RoundedCornerShape(10.dp))
                    .clickable { onHelp() },
                contentAlignment = Alignment.Center,
            ) { Text("?", color = Color(palette.text)) }
        }
    }
}

@Composable
fun StatusLine(text: String, palette: Palette, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Color(palette.textDim),
        modifier = modifier.padding(16.dp),
    )
}

@Composable
fun HintLine(text: String, palette: Palette, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = Color(palette.textDim),
        modifier = modifier,
    )
}

@Composable
fun GameResultOverlay(
    title: String,
    detail: String,
    palette: Palette,
    onNewGame: () -> Unit,
    onKeepPlaying: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .background(Color(palette.surface), RoundedCornerShape(18.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color(palette.text))
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(palette.textDim),
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onKeepPlaying != null) {
                    Button(onClick = onKeepPlaying, colors = quietGameButtonColors(palette)) {
                        Text("Keep playing")
                    }
                }
                Button(onClick = onNewGame, colors = gameButtonColors(palette)) {
                    Text("New game")
                }
            }
        }
    }
}
