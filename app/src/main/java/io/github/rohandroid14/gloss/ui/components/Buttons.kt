package io.github.rohandroid14.gloss.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

/** A round icon button, black when [filled]. Give it an outline where the background is almost its own colour. */
@Composable
fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    filled: Boolean = false,
    outlined: Boolean = false,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) Gloss.colors.ink else Gloss.colors.surface)
            .then(if (outlined) Modifier.border(1.5.dp, Gloss.colors.ink, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(size * 0.44f), tint = if (filled) Gloss.colors.onInk else Gloss.colors.ink)
    }
}

/** One of a few options in a row; the chosen one is black. */
@Composable
fun Choice(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (selected) Gloss.colors.ink else Gloss.colors.surface)
            .border(1.5.dp, Gloss.colors.ink, CircleShape)
            .selectable(selected, role = role, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        ChipText(text, selected)
    }
}

/** A one-tap suggestion. */
@Composable
fun Suggestion(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(Gloss.colors.surface)
            .border(1.dp, Gloss.colors.muted, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        ChipText(text, selected = false)
    }
}

@Composable
private fun ChipText(text: String, selected: Boolean) = Text(
    text,
    color = if (selected) Gloss.colors.onInk else Gloss.colors.ink,
    style = GlossType.Small,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

/** Keeps scrolling text from running through the clock and battery. Place it on top of the scrolling content. */
@Composable
fun StatusBarCover(color: Color, modifier: Modifier = Modifier) =
    Spacer(modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(color))

/** A small action in the flow of the text, lined up with the page margin. */
@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, alignment: Alignment = Alignment.CenterStart) {
    Box(
        modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = alignment,
    ) {
        Text(text, style = GlossType.Label, textDecoration = TextDecoration.Underline)
    }
}
