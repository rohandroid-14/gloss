package io.github.rohandroid14.gloss

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.rohandroid14.gloss.ui.GlossNavigation
import io.github.rohandroid14.gloss.ui.theme.GlossTheme

class MainActivity : ComponentActivity() {
    private var requested by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        // After a rotation the back stack is restored, so the original request must not run again.
        if (savedInstanceState == null) requested = intent.getStringExtra(ROUTE)
        setContent {
            GlossTheme { GlossNavigation(application as GlossApp, requested, onRequestHandled = { requested = null }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested = intent.getStringExtra(ROUTE)
    }

    companion object {
        private const val ROUTE = "route"

        /** Opens the app at one of the [io.github.rohandroid14.gloss.ui.Routes]. */
        fun intent(context: Context, route: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(ROUTE, route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
