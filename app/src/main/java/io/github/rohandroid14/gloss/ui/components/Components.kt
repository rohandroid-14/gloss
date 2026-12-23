package io.github.rohandroid14.gloss.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rohandroid14.gloss.R
import io.github.rohandroid14.gloss.ui.theme.GlossColors
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun Logo(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.logo), null, modifier.size(42.dp).clip(RoundedCornerShape(12.dp)))
}

/** A single-line word that shrinks to fit, so long words are never cut off. */
@Composable
fun FittedWord(text: String, modifier: Modifier = Modifier, style: TextStyle = GlossType.Hero) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = GlossColors.Ink),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = style.fontSize),
    )
}

@Composable
fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick, modifier.size(48.dp)) { Icon(icon, label, Modifier.size(26.dp)) }
}

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Library("library", "Library", GlossIcons.Library),
    Cards("cards", "Flashcards", GlossIcons.Cards),
    Quiz("quiz", "Quiz", GlossIcons.Quiz),
    Tracker("tracker", "Tracker", GlossIcons.Tracker),
}

val DockHeight = 74.dp

/** Floating navigation with the add button raised in the middle, within reach of either thumb. */
@Composable
fun Dock(selected: Tab?, onSelect: (Tab) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(horizontal = 34.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(DockHeight)
                .clip(RoundedCornerShape(40.dp))
                .background(Color.White)
                .border(1.5.dp, GlossColors.Ink, RoundedCornerShape(40.dp))
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEachIndexed { index, tab ->
                if (index == 2) Box(Modifier.size(72.dp))
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .selectable(tab == selected, role = Role.Tab) { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tab.icon,
                        tab.label,
                        Modifier.size(27.dp),
                        tint = if (tab == selected) GlossColors.Ink else GlossColors.Muted,
                    )
                }
            }
        }
        Box(
            Modifier
                .offset(y = (-14).dp)
                .size(78.dp)
                .clip(CircleShape)
                .background(GlossColors.Cream)
                .padding(4.dp)
                .clip(CircleShape)
                .background(GlossColors.Ink)
                .clickable(role = Role.Button, onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(GlossIcons.Mic, "Add a word", Modifier.size(30.dp), tint = Color.White)
        }
    }
}
