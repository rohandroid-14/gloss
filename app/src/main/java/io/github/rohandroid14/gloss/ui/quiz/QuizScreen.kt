package io.github.rohandroid14.gloss.ui.quiz

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.ui.components.Placeholder

@Composable
fun QuizScreen(app: GlossApp, go: (String) -> Unit, contentPadding: PaddingValues) = Placeholder("Quiz")

@Composable
fun QuizSessionScreen(app: GlossApp, onClose: () -> Unit) = Placeholder("Quiz")
