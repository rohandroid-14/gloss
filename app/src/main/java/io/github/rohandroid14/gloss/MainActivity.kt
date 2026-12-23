package io.github.rohandroid14.gloss

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.ui.add.AddScreen
import io.github.rohandroid14.gloss.ui.add.AddViewModel
import io.github.rohandroid14.gloss.ui.card.WordCardScreen
import io.github.rohandroid14.gloss.ui.components.Dock
import io.github.rohandroid14.gloss.ui.components.DockHeight
import io.github.rohandroid14.gloss.ui.components.Logo
import io.github.rohandroid14.gloss.ui.components.Tab
import io.github.rohandroid14.gloss.ui.library.LibraryScreen
import io.github.rohandroid14.gloss.ui.theme.GlossColors
import io.github.rohandroid14.gloss.ui.theme.GlossTheme
import io.github.rohandroid14.gloss.ui.theme.GlossType

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent { GlossTheme { GlossNavigation(application as GlossApp) } }
    }
}

@Composable
private fun GlossNavigation(app: GlossApp) {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val tab = Tab.entries.find { it.route == route }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val tabPadding = PaddingValues(
        top = insets.calculateTopPadding(),
        bottom = insets.calculateBottomPadding() + DockHeight + 44.dp,
    )

    Box(Modifier.fillMaxSize().background(GlossColors.Cream)) {
        NavHost(nav, startDestination = Tab.Library.route) {
            composable(Tab.Library.route) {
                val words by app.words.all.collectAsStateWithLifecycle<List<Word>?>(null)
                LibraryScreen(words, onOpen = { nav.navigate("word/$it") }, contentPadding = tabPadding)
            }
            listOf(Tab.Cards, Tab.Quiz, Tab.Tracker).forEach { upcoming ->
                composable(upcoming.route) { Upcoming(upcoming, tabPadding) }
            }
            composable("add") {
                AddScreen(
                    model = viewModel { AddViewModel(app.dictionary, app.words) },
                    onClose = { nav.popBackStack("add", inclusive = true) },
                    onOpen = { id -> nav.navigate("word/$id") { popUpTo("add") { inclusive = true } } },
                )
            }
            composable("word/{id}", listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments!!.getLong("id")
                val word by remember(id) { app.words.observe(id) }.collectAsStateWithLifecycle(null)
                word?.let { WordCardScreen(it, onBack = { nav.popBackStack() }) }
            }
        }
        if (tab != null) {
            Dock(
                selected = tab,
                onSelect = {
                    nav.navigate(it.route) {
                        popUpTo(Tab.Library.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onAdd = { nav.navigate("add") { launchSingleTop = true } },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            )
        }
    }
}

/** Stands in for the sections that arrive in the full build. */
@Composable
private fun Upcoming(tab: Tab, padding: PaddingValues) {
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 26.dp, vertical = 14.dp)) {
        Logo()
        Text(tab.label, Modifier.padding(top = 20.dp, bottom = 10.dp), style = GlossType.Title)
        Text("Not built yet.")
    }
}
