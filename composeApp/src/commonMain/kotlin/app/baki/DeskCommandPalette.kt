package app.baki

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Global Ctrl+K surface: records, sections, settings and safe commands. */
@Composable
internal fun DeskCommandPalette(
    store: Store,
    routes: List<ShiftRoute>,
    onDismiss: () -> Unit,
    onOpen: (DeskSearchHit) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(0) }
    val hits = remember(store, routes, query) { deskSearchHits(store, routes, query) }
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(hits) {
        if (hits.isEmpty()) selected = 0 else selected = selected.coerceIn(0, hits.lastIndex)
    }
    LaunchedEffect(selected) {
        if (hits.isNotEmpty() && selected in hits.indices) runCatching { listState.animateScrollToItem(selected) }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.58f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 68.dp)
                .widthIn(min = 520.dp, max = 760.dp).fillMaxWidth(0.72f),
        ) {
            Column(Modifier.padding(Space.s)) {
                TextField(
                    value = query,
                    onValueChange = { query = it; selected = 0 },
                    singleLine = true,
                    placeholder = { Text("Search entries, shifts, routes, statements, settings…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Text("⌕", style = MaterialTheme.typography.titleMedium) },
                    shape = MaterialTheme.shapes.large,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = scheme.surfaceContainerHighest,
                        unfocusedContainerColor = scheme.surfaceContainerHighest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.key) {
                            Key.DirectionDown -> {
                                if (hits.isNotEmpty()) selected = (selected + 1).coerceAtMost(hits.lastIndex)
                                true
                            }
                            Key.DirectionUp -> {
                                if (hits.isNotEmpty()) selected = (selected - 1).coerceAtLeast(0)
                                true
                            }
                            Key.Enter -> {
                                hits.getOrNull(selected)?.let(onOpen)
                                hits.isNotEmpty()
                            }
                            Key.Escape -> { onDismiss(); true }
                            else -> false
                        }
                    },
                )
                Spacer(Modifier.height(Space.xs))
                if (hits.isEmpty()) {
                    Text(
                        "No matches.",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = Space.m, vertical = Space.l),
                    )
                } else {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp)) {
                        itemsIndexed(hits, key = { _, hit -> hit.id }) { index, hit ->
                            val active = index == selected
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(if (active) scheme.secondaryContainer else Color.Transparent, MaterialTheme.shapes.small)
                                    .clickable { onOpen(hit) }
                                    .padding(horizontal = Space.m, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    hit.kind.name,
                                    color = if (active) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                    fontFamily = LocalBakiMono.current,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.width(78.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        hit.title,
                                        color = if (active) scheme.onSecondaryContainer else scheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        hit.subtitle,
                                        color = if (active) scheme.onSecondaryContainer.copy(alpha = 0.78f) else scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.xs),
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    Text("↑↓ move", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    Text("Enter open", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    Text("Esc close", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.weight(1f))
                    Text("${hits.size} result${if (hits.size == 1) "" else "s"}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
