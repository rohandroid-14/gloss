package io.github.rohandroid14.gloss.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.ui.add.AddScreen
import io.github.rohandroid14.gloss.ui.card.WordCardScreen
import io.github.rohandroid14.gloss.ui.components.Dock
import io.github.rohandroid14.gloss.ui.components.DockHeight
import io.github.rohandroid14.gloss.ui.components.Tab
import io.github.rohandroid14.gloss.ui.edit.EditWordScreen
import io.github.rohandroid14.gloss.ui.flashcards.BrowseScreen
import io.github.rohandroid14.gloss.ui.flashcards.FlashcardsScreen
import io.github.rohandroid14.gloss.ui.flashcards.ReviewScreen
import io.github.rohandroid14.gloss.ui.library.LibraryScreen
import io.github.rohandroid14.gloss.ui.library.UndoDelete
import io.github.rohandroid14.gloss.ui.quiz.QuizScreen
import io.github.rohandroid14.gloss.ui.quiz.QuizSessionScreen
import io.github.rohandroid14.gloss.ui.settings.SettingsScreen
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.tracker.TrackerScreen

object Routes {
    const val LIBRARY = "library"
    const val CARDS = "cards"
    const val QUIZ = "quiz"
    const val TRACKER = "tracker"
    const val REVIEW = "review"
    const val BROWSE = "browse"
    const val QUIZ_SESSION = "quiz-session"
    const val ADD = "add"
    const val SETTINGS = "settings"

    fun word(id: Long) = "word/$id"

    fun editWord(id: Long) = "word/$id/edit"
}

/** [requested] is a route asked for from outside, such as a tap on the widget. */
@Composable
fun GlossNavigation(app: GlossApp, requested: String?, onRequestHandled: () -> Unit) {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val tab = Tab.entries.find { it.route == route }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val tabPadding = PaddingValues(
        top = insets.calculateTopPadding(),
        bottom = insets.calculateBottomPadding() + DockHeight + 44.dp,
    )
    val go: (String) -> Unit = { target ->
        if (Tab.entries.any { it.route == target }) nav.openTab(target)
        else nav.navigate(target) { launchSingleTop = true }
    }
    val back: () -> Unit = { nav.popBackStack() }

    LaunchedEffect(requested) {
        if (requested != null) {
            nav.popBackStack(Routes.LIBRARY, inclusive = false)
            if (requested != Routes.LIBRARY) go(requested)
            onRequestHandled()
        }
    }

    Box(Modifier.fillMaxSize().background(Gloss.colors.background)) {
        NavHost(nav, startDestination = Routes.LIBRARY) {
            composable(Routes.LIBRARY) { LibraryScreen(app, go, tabPadding) }
            composable(Routes.CARDS) { FlashcardsScreen(app, go, tabPadding) }
            composable(Routes.QUIZ) { QuizScreen(app, go, tabPadding) }
            composable(Routes.TRACKER) { TrackerScreen(app, go, tabPadding) }
            composable(Routes.REVIEW) { ReviewScreen(app, back) }
            composable(Routes.BROWSE) { BrowseScreen(app, go, back) }
            composable(Routes.QUIZ_SESSION) { QuizSessionScreen(app, back) }
            composable(Routes.SETTINGS) { SettingsScreen(app, back) }
            composable(Routes.ADD) {
                AddScreen(
                    app = app,
                    onClose = { nav.popBackStack(Routes.ADD, inclusive = true) },
                    onOpen = { id -> nav.navigate(Routes.word(id)) { popUpTo(Routes.ADD) { inclusive = true } } },
                )
            }
            composable("word/{id}", idArgument) { WordCardScreen(app, it.wordId, go, back) }
            composable("word/{id}/edit", idArgument) {
                EditWordScreen(
                    app = app,
                    id = it.wordId,
                    onBack = back,
                    onOpen = { id -> nav.navigate(Routes.word(id)) { popUpTo("word/{id}/edit") { inclusive = true } } },
                )
            }
        }
        if (tab != null) {
            Dock(
                selected = tab,
                onSelect = { go(it.route) },
                onAdd = { go(Routes.ADD) },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            )
        }
        val undoBottom = if (tab != null) tabPadding.calculateBottomPadding() else insets.calculateBottomPadding() + 16.dp
        UndoDelete(app.trash, Modifier.align(Alignment.BottomCenter).padding(bottom = undoBottom))
    }
}

private val idArgument = listOf(navArgument("id") { type = NavType.LongType })

private val NavBackStackEntry.wordId: Long get() = arguments!!.getLong("id")

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(Routes.LIBRARY) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
