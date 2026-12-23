package io.github.rohandroid14.gloss.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.ui.theme.GlossType

/** Stands in for a screen that is still being built. */
@Composable
fun Placeholder(title: String) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(26.dp)) {
        Text(title, style = GlossType.Title)
        Text("Not built yet.")
    }
}
