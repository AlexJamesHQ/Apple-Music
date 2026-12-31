/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import dev.citali.lunartune.R
import dev.citali.lunartune.constants.StreamSourceOrderKey
import dev.citali.lunartune.modules.ResolveResult
import dev.citali.lunartune.modules.StreamSourceManager
import dev.citali.lunartune.modules.TrackQuery
import dev.citali.lunartune.ui.component.DefaultDialog
import dev.citali.lunartune.utils.dataStore
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * Drag-to-reorder dialog for the stream source priority: the first row is the source
 * consulted first when a track needs a stream, so it wins every race it can serve.
 *
 * Order is saved as a comma separated list of module ids; unknown ids are dropped and
 * newly installed modules are appended by [StreamSourceManager.priorityOrder].
 */
@Composable
fun StreamSourceOrderDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modules: SnapshotStateList<String> =
        remember { mutableStateListOf(*StreamSourceManager.priorityOrder().toTypedArray()) }
    val statuses = remember { mutableStateMapOf<String, String>() }
    val lazyListState = rememberLazyListState()
    val reorderableState =
        rememberReorderableLazyListState(lazyListState) { from, to ->
            val moved = modules.removeAt(from.index)
            modules.add(to.index, moved)
        }

    DefaultDialog(
        onDismiss = onDismiss,
        constrainContentHeight = true,
        buttons = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(android.R.string.cancel))
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    val order = modules.toList()
                    scope.launch {
                        context.dataStore.edit { prefs ->
                            prefs[StreamSourceOrderKey] = order.joinToString(",")
                        }
                        onDismiss()
                    }
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
    ) {
        Column(modifier = Modifier.padding(top = 4.dp)) {
            Text(
                text = stringResource(R.string.stream_priority_order),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            Text(
                text = stringResource(R.string.stream_priority_order_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )

            LazyColumn(
                state = lazyListState,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(
                    items = modules,
                    key = { _, id -> id },
                    contentType = { _, _ -> "stream_source_order_item" },
                ) { index, id ->
                    ReorderableItem(reorderableState, key = id) {
                        val isFirst = index == 0
                        val containerColor =
                            if (isFirst) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        val contentColor =
                            if (isFirst) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        val module = StreamSourceManager.module(id)
                        val enabled = StreamSourceManager.isEnabled(id)

                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(containerColor)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = contentColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = module?.info?.name ?: id,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(
                                        if (enabled) {
                                            R.string.stream_priority_order_active
                                        } else {
                                            R.string.stream_priority_order_off
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor.copy(alpha = 0.7f),
                                )
                                statuses[id]?.let { status ->
                                    Text(
                                        text = status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = contentColor.copy(alpha = 0.9f),
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    val sample = TrackQuery(
                                        title = "Blinding Lights",
                                        artists = listOf("The Weeknd"),
                                        durationMs = 200_000L,
                                    )
                                    statuses[id] = context.getString(R.string.stream_source_checking)
                                    scope.launch {
                                        statuses[id] = when (val result = module?.diagnose(sample, emptyMap()) {}) {
                                            is ResolveResult.Found,
                                            is ResolveResult.NotFound,
                                            -> context.getString(R.string.stream_source_status_ok)
                                            is ResolveResult.Unavailable ->
                                                context.getString(R.string.stream_source_status_fail, result.reason)
                                            null -> context.getString(R.string.stream_source_status_fail, id)
                                        }
                                    }
                                },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    text = stringResource(R.string.stream_source_check_status),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.drag_handle),
                                contentDescription = null,
                                tint = contentColor.copy(alpha = 0.6f),
                                modifier =
                                    Modifier
                                        .size(20.dp)
                                        .draggableHandle(),
                            )
                        }
                    }
                }
            }
        }
    }
}
