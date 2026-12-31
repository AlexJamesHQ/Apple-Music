/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import dev.citali.lunartune.modules.ModuleField
import dev.citali.lunartune.modules.ResolveResult
import dev.citali.lunartune.modules.SourceModule
import dev.citali.lunartune.modules.StreamSourceManager
import dev.citali.lunartune.modules.TrackQuery
import dev.citali.lunartune.ui.component.DefaultDialog
import dev.citali.lunartune.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.util.concurrent.TimeUnit

/** the YouTube Music row: always the first row, it is the fallback behind every module */
private const val YouTubeRowId = "youtube_music"

/** what a row shows under its name: the answer and how long it took, or why it did not answer */
private data class RowStatus(val text: String, val answering: Boolean)

private val probeClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()
}

/**
 * Drag-to-reorder dialog for the stream source priority. The first row is the source
 * consulted first; YouTube Music is the fallback that always stays there.
 *
 * Every row shows whether its source is answering. The ⋯ menu checks it again, and
 * sources with a server setting can change it.
 */
@Composable
fun StreamSourceOrderDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modules: SnapshotStateList<String> =
        remember { mutableStateListOf(*StreamSourceManager.priorityOrder().toTypedArray()) }
    val statuses = remember { mutableStateMapOf<String, RowStatus>() }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var serverFor by remember { mutableStateOf<String?>(null) }
    val lazyListState = rememberLazyListState()
    val reorderableState =
        rememberReorderableLazyListState(lazyListState) { from, to ->
            val moved = modules.removeAt(from.index)
            modules.add(to.index, moved)
        }

    val checkRow: (String) -> Unit = { id ->
        statuses[id] = RowStatus(context.getString(R.string.stream_source_checking), true)
        scope.launch {
            statuses[id] = if (id == YouTubeRowId) {
                probeYouTube(context)
            } else {
                val module = StreamSourceManager.module(id)
                if (module == null) {
                    RowStatus(context.getString(R.string.stream_source_not_answering, id), false)
                } else {
                    probeModule(module, context)
                }
            }
        }
    }

    // every row is checked as the dialog opens, so the statuses are there straight away
    LaunchedEffect(Unit) {
        checkRow(YouTubeRowId)
        modules.toList().forEach(checkRow)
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

            // YouTube Music sits above the list: it is not part of the drag order
            StatusRow(
                number = "1",
                name = stringResource(R.string.stream_source_youtube),
                status = statuses[YouTubeRowId],
                highlighted = true,
                onMore = null,
            )
            Spacer(Modifier.size(4.dp))

            LazyColumn(
                state = lazyListState,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(
                    items = modules,
                    key = { _, id -> id },
                    contentType = { _, _ -> "stream_source_order_item" },
                ) { index, id ->
                    ReorderableItem(reorderableState, key = id) {
                        val module = StreamSourceManager.module(id)
                        val enabled = StreamSourceManager.isEnabled(id)
                        val status = statuses[id] ?: RowStatus(
                            context.getString(
                                if (enabled) R.string.stream_priority_order_active else R.string.stream_priority_order_off,
                            ),
                            enabled,
                        )
                        val hasServer = module?.fields?.isNotEmpty() == true

                        StatusRow(
                            number = "${index + 2}",
                            name = module?.info?.name ?: id,
                            status = status,
                            highlighted = false,
                            onMore = {
                                Box {
                                    IconButton(onClick = { menuFor = id }) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = null,
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuFor == id,
                                        onDismissRequest = { menuFor = null },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.stream_source_check_status)) },
                                            onClick = {
                                                menuFor = null
                                                checkRow(id)
                                            },
                                        )
                                        if (hasServer) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.stream_source_change_server)) },
                                                onClick = {
                                                    menuFor = null
                                                    serverFor = id
                                                },
                                            )
                                        }
                                    }
                                }
                            },
                            dragHandle = {
                                Icon(
                                    painter = painterResource(R.drawable.drag_handle),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    modifier = Modifier
                                        .size(20.dp)
                                        .draggableHandle(),
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    serverFor?.let { id ->
        val module = StreamSourceManager.module(id)
        val field = module?.fields?.firstOrNull()
        if (module == null || field == null) {
            serverFor = null
        } else {
            ServerDialog(
                module = module,
                field = field,
                onDismiss = { serverFor = null },
                onSaved = {
                    serverFor = null
                    checkRow(id)
                },
            )
        }
    }
}

/** one row of the list; [dragHandle] is null for the pinned YouTube Music row */
@Composable
private fun StatusRow(
    number: String,
    name: String,
    status: RowStatus?,
    highlighted: Boolean,
    onMore: (@Composable () -> Unit)?,
    dragHandle: (@Composable () -> Unit)? = null,
) {
    val containerColor =
        if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor =
        if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(containerColor)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = number,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (status != null) {
                Text(
                    text = status.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (status.answering) {
                        contentColor.copy(alpha = 0.75f)
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        onMore?.invoke()
        dragHandle?.invoke()
    }
}

/** the server box a source asks for, with its current address and a way back to the default */
@Composable
private fun ServerDialog(
    module: SourceModule,
    field: ModuleField,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val current = module.fieldValue(field)
    var text by remember { mutableStateOf(current) }

    DefaultDialog(
        onDismiss = onDismiss,
        buttons = {
            TextButton(
                onClick = {
                    module.setFieldValue(field, null)
                    onSaved()
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.stream_source_server_reset))
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    module.setFieldValue(field, text)
                    onSaved()
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.stream_source_server_save))
            }
        },
    ) {
        Text(
            text = stringResource(R.string.stream_source_server_title, module.info.name),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Text(
            text = field.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.stream_source_server_current, current),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** asks a module to find a known song and play it; a module that answers at all counts as answering */
private suspend fun probeModule(module: SourceModule, context: Context): RowStatus =
    withContext(Dispatchers.IO) {
        val sample = TrackQuery(title = "Blinding Lights", artists = listOf("The Weeknd"), durationMs = 200_000L)
        val startedAt = System.currentTimeMillis()
        val result = runCatching { module.diagnose(sample, emptyMap()) {} }.getOrNull()
        val elapsed = System.currentTimeMillis() - startedAt
        when (result) {
            is ResolveResult.Found,
            is ResolveResult.NotFound,
            -> RowStatus(context.getString(R.string.stream_source_answering, elapsed.toString()), true)
            is ResolveResult.Unavailable ->
                RowStatus(context.getString(R.string.stream_source_not_answering, result.reason), false)
            null -> RowStatus(
                context.getString(R.string.stream_source_not_answering, context.getString(R.string.stream_source_no_reply)),
                false,
            )
        }
    }

/** YouTube Music answers when its public robots file can be read */
private suspend fun probeYouTube(context: Context): RowStatus =
    withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val ok = runCatching {
            val request = Request.Builder().url("https://music.youtube.com/robots.txt").build()
            probeClient.newCall(request).execute().use { it.isSuccessful }
        }.getOrDefault(false)
        val elapsed = System.currentTimeMillis() - startedAt
        if (ok) {
            RowStatus(context.getString(R.string.stream_source_answering, elapsed.toString()), true)
        } else {
            RowStatus(context.getString(R.string.stream_source_not_answering, context.getString(R.string.stream_source_no_reply)), false)
        }
    }
