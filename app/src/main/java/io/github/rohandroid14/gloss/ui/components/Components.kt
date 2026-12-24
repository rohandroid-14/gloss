package io.github.rohandroid14.gloss.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rohandroid14.gloss.R
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun Logo(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.logo), null, modifier.size(42.dp).clip(RoundedCornerShape(12.dp)))
}

/** The black pill used for the most important small fact on a screen. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(Gloss.colors.ink)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Gloss.colors.onInk, style = GlossType.Small)
        if (onClick != null) Icon(GlossIcons.Forward, null, Modifier.size(16.dp), tint = Gloss.colors.onInk)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier.heightIn(min = 64.dp), enabled) {
        Text(text, style = GlossType.Body.copy(fontSize = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The 1.5 dp line that separates rows and sections. */
@Composable
fun Rule(modifier: Modifier = Modifier) = HorizontalDivider(modifier, thickness = 1.5.dp, color = Gloss.colors.ink)

/** Top row of a main section: logo on the left, [end] on the right. */
@Composable
fun SectionHeader(modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 14.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Logo()
        Spacer(Modifier.weight(1f))
        end()
    }
}

/** A single-line word that shrinks to fit, so long words are never cut off. */
@Composable
fun FittedWord(text: String, modifier: Modifier = Modifier, style: TextStyle = GlossType.Hero) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = Gloss.colors.ink),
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
    Library(Routes.LIBRARY, "Library", GlossIcons.Library),
    Cards(Routes.CARDS, "Flashcards", GlossIcons.Cards),
    Quiz(Routes.QUIZ, "Quiz", GlossIcons.Quiz),
    Tracker(Routes.TRACKER, "Tracker", GlossIcons.Tracker),
}

val DockHeight = 74.dp

/** Floating navigation with the add button raised in the middle, within reach of either thumb. */
@Composable
fun Dock(selected: Tab?, onSelect: (Tab) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    // Narrow screens and large display sizes leave less room; every tab stays easy to tap.
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = ((maxWidth - 308.dp) / 2).coerceIn(12.dp, 34.dp)
        Row(
            Modifier
                .padding(horizontal = side)
                .fillMaxWidth()
                .height(DockHeight)
                .clip(RoundedCornerShape(40.dp))
                .background(Gloss.colors.surface)
                .border(1.5.dp, Gloss.colors.ink, RoundedCornerShape(40.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEachIndexed { index, tab ->
                if (index == 2) Box(Modifier.size(72.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(CircleShape)
                        .selectable(tab == selected, role = Role.Tab) { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tab.icon,
                        tab.label,
                        Modifier.size(27.dp),
                        tint = if (tab == selected) Gloss.colors.ink else Gloss.colors.muted,
                    )
                }
            }
        }
        Box(
            Modifier
                .offset(y = (-14).dp)
                .size(78.dp)
                .clip(CircleShape)
                .background(Gloss.colors.background)
                .padding(4.dp)
                .clip(CircleShape)
                .background(Gloss.colors.ink)
                .clickable(role = Role.Button, onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(GlossIcons.Mic, "Add a word", Modifier.size(30.dp), tint = Gloss.colors.onInk)
        }
    }
}
