package io.github.rohandroid14.gloss

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohandroid14.gloss.data.dictionary.PendingDefinitions
import io.github.rohandroid14.gloss.ui.GlossNavigation
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.theme.GlossTheme

class MainActivity : ComponentActivity() {
    private var requested by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GlossApp
        val initialBars = systemBars(app.theme.darkMode.value)
        enableEdgeToEdge(initialBars, initialBars)
        // After a rotation the back stack is restored, so the original request must not run again.
        // Neither must it when the app is reopened from the list of recent apps, which sends the old request once more.
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) requested = intent.requestedRoute
        PendingDefinitions.appOpened(app)
        setContent {
            val dark by app.theme.darkMode.collectAsStateWithLifecycle()
            LaunchedEffect(dark) {
                val bars = systemBars(dark)
                enableEdgeToEdge(bars, bars)
            }
            GlossTheme(dark = dark) { GlossNavigation(app, requested, onRequestHandled = { requested = null }) }
        }
    }

    private fun systemBars(dark: Boolean): SystemBarStyle =
        if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested = intent.requestedRoute
    }

    companion object {
        private const val ROUTE = "route"

        /** Any app may start this activity, so only screens that can be opened from outside count. */
        private val Intent.requestedRoute: String? get() = getStringExtra(ROUTE)?.takeIf(Routes::canBeRequested)

        /** Opens the app at one of the [io.github.rohandroid14.gloss.ui.Routes]. */
        fun intent(context: Context, route: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(ROUTE, route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
