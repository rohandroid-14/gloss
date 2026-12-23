package io.github.rohandroid14.gloss.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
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
import io.github.rohandroid14.gloss.ui.edit.DiscardDialog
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

    /** Whether a widget or another app may open [route]. */
    fun canBeRequested(route: String): Boolean = route in setOf(LIBRARY, CARDS, QUIZ, TRACKER, REVIEW, BROWSE, QUIZ_SESSION, ADD, SETTINGS) ||
        route.removePrefix("word/").toLongOrNull()?.let { word(it) == route } == true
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
    // A screen that is already fading away can still be tapped. It must not close or cover the next one.
    fun go(from: NavBackStackEntry): (String) -> Unit = { if (nav.currentBackStackEntry?.id == from.id) go(it) }
    fun back(from: NavBackStackEntry): () -> Unit = { if (nav.currentBackStackEntry?.id == from.id) nav.popBackStack() }
    fun replace(from: NavBackStackEntry): (Long) -> Unit = { id ->
        if (nav.currentBackStackEntry?.id == from.id) nav.navigate(Routes.word(id)) { popUpTo(from.destination.id) { inclusive = true } }
    }

    // Null while the screen has not said yet, or is not one for writing.
    var unsaved by remember { mutableStateOf<Boolean?>(null) }
    val writing = route == Routes.ADD || route == EDIT_WORD
    val openRequested = {
        nav.popBackStack(Routes.LIBRARY, inclusive = false)
        if (requested != null && requested != Routes.LIBRARY) go(requested)
        onRequestHandled()
    }
    LaunchedEffect(requested, route, unsaved) {
        when {
            requested == null || route == null || (writing && unsaved == null) -> Unit
            !writing || unsaved == false -> openRequested()
            // Asked to add a word while one is being added.
            requested == Routes.ADD && route == Routes.ADD -> onRequestHandled()
        }
    }
    if (requested != null && writing && unsaved == true && !(requested == Routes.ADD && route == Routes.ADD)) {
        DiscardDialog("Leave without saving?", "What you wrote here will be lost.", onKeep = onRequestHandled, onDiscard = openRequested)
    }

    Box(Modifier.fillMaxSize().background(Gloss.colors.background)) {
        NavHost(
            navController = nav,
            startDestination = Routes.LIBRARY,
            enterTransition = { fadeIn(tween(CHANGE_MILLIS)) },
            exitTransition = { fadeOut(tween(CHANGE_MILLIS)) },
        ) {
            composable(Routes.LIBRARY) { LibraryScreen(app, go(it), tabPadding) }
            composable(Routes.CARDS) { FlashcardsScreen(app, go(it), tabPadding) }
            composable(Routes.QUIZ) { QuizScreen(app, go(it), tabPadding) }
            composable(Routes.TRACKER) { TrackerScreen(app, go(it), tabPadding) }
            composable(Routes.REVIEW) { ReviewScreen(app, back(it)) }
            composable(Routes.BROWSE) { BrowseScreen(app, go(it), back(it)) }
            composable(Routes.QUIZ_SESSION) { QuizSessionScreen(app, back(it)) }
            composable(Routes.SETTINGS) { SettingsScreen(app, back(it)) }
            composable(Routes.ADD) {
                AddScreen(app, onClose = back(it), onOpen = replace(it), onUnsaved = { state -> unsaved = state })
            }
            composable("word/{id}", idArgument) { WordCardScreen(app, it.wordId, go(it), back(it)) }
            composable(EDIT_WORD, idArgument) {
                EditWordScreen(app, it.wordId, onBack = back(it), onOpen = replace(it), onUnsaved = { state -> unsaved = state })
            }
        }
        if (tab != null) {
            Dock(
                selected = tab,
                onSelect = { if (nav.settled) go(it.route) },
                onAdd = { if (nav.settled) go(Routes.ADD) },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            )
        }
        val undoBottom = if (tab != null) tabPadding.calculateBottomPadding() else insets.calculateBottomPadding() + 16.dp
        UndoDelete(app.trash, Modifier.align(Alignment.BottomCenter).padding(bottom = undoBottom))
    }
}

private val idArgument = listOf(navArgument("id") { type = NavType.LongType })

private const val EDIT_WORD = "word/{id}/edit"

/** Short, so that the app feels quick. */
private const val CHANGE_MILLIS = 200

/** False while one screen gives way to another. The second tap of a double tap on "Done" would land on the dock. */
private val NavHostController.settled: Boolean
    get() = currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

private val NavBackStackEntry.wordId: Long get() = arguments!!.getLong("id")

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(Routes.LIBRARY) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
