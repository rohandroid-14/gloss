package io.github.rohandroid14.gloss.ui.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.domain.LearningState
import io.github.rohandroid14.gloss.domain.LibraryQuery
import io.github.rohandroid14.gloss.domain.LibrarySort
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.Choice
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.edit.PlainField
import io.github.rohandroid14.gloss.ui.theme.GlossType

/** Search, order and filters, in place of the library's title. */
@Composable
fun FindBar(query: LibraryQuery, sources: List<Source>, onChange: (LibraryQuery.() -> LibraryQuery) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!opened) focus.requestFocus()
        opened = true
    }
    Column(Modifier.padding(top = 14.dp)) {
        Row(Modifier.padding(start = 26.dp, end = 14.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            PlainField(
                value = query.text,
                onChange = { text -> onChange { copy(text = text) } },
                hint = "Word, meaning, note or source",
                label = "Search your words",
                style = GlossType.Large,
                modifier = Modifier.weight(1f).focusRequester(focus),
                capitalization = KeyboardCapitalization.None,
                onSearch = { focusManager.clearFocus() },
            )
            BarButton(GlossIcons.Close, "Close search", onClose)
        }
        Row(
            Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 26.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            Menu(query.sort.label, query.sort != LibrarySort.NEWEST, LibrarySort.entries, query.sort, LibrarySort::label) { sort ->
                onChange { copy(sort = sort) }
            }
            Menu(
                query.state?.label ?: "All stages",
                query.state != null,
                listOf(null) + LearningState.entries,
                query.state,
                { it?.label ?: "All stages" },
            ) { state -> onChange { copy(state = state) } }
            if (sources.isNotEmpty()) {
                Menu(
                    query.source ?: "All sources",
                    query.source != null,
                    listOf(null) + sources.map(Source::title),
                    query.source,
                    { it ?: "All sources" },
                ) { source -> onChange { copy(source = source) } }
            }
        }
    }
}

/** A chip that opens a list; black when it changes what the library shows. */
@Composable
private fun <T> Menu(text: String, active: Boolean, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Choice(text, active, { open = true }, Modifier.widthIn(max = 220.dp), Role.DropdownList)
        DropdownMenu(open, { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                    trailingIcon = if (option == selected) ({ Icon(GlossIcons.Check, "Selected") }) else null,
                )
            }
        }
    }
}
