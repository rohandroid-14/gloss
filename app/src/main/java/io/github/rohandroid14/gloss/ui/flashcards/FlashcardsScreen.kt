package io.github.rohandroid14.gloss.ui.flashcards

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.ui.components.Placeholder

@Composable
fun FlashcardsScreen(app: GlossApp, go: (String) -> Unit, contentPadding: PaddingValues) = Placeholder("Flashcards")

@Composable
fun ReviewScreen(app: GlossApp, onClose: () -> Unit) = Placeholder("Review")

@Composable
fun BrowseScreen(app: GlossApp, go: (String) -> Unit, onClose: () -> Unit) = Placeholder("Browse")
