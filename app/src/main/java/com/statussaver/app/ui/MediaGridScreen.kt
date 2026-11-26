package com.statussaver.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.statussaver.app.data.MediaFilter
import com.statussaver.app.data.StatusItem
import com.statussaver.app.data.WaApp

private val TileShape = RoundedCornerShape(16.dp)
private val Scrim = Color(0x99000000)

/**
 * Shared screen for Recent and Saved. [savedNames] is null on the Saved tab, which hides the
 * per-tile save button and switches the selection action from Save to Delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGridScreen(
    modifier: Modifier,
    title: String,
    subtitle: String,
    items: List<StatusItem>,
    filter: MediaFilter,
    onFilter: (MediaFilter) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    gridState: LazyGridState,
    savedNames: Set<String>?,
    selected: Set<String>,
    onSelectedChange: (Set<String>) -> Unit,
    onOpen: (List<StatusItem>, Int) -> Unit,
    onSave: (List<StatusItem>) -> Unit,
    onShare: (List<StatusItem>) -> Unit,
    onDelete: ((List<StatusItem>) -> Unit)?,
    emptyContent: @Composable () -> Unit,
    banner: (@Composable () -> Unit)? = null,
) {
    val visible = remember(items, filter) { items.filter(filter::matches) }
    val selectionMode = selected.isNotEmpty()
    fun selectedItems() = visible.filter { it.id in selected }

    Column(modifier.fillMaxSize()) {
        if (selectionMode) {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { onSelectedChange(emptySet()) }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear selection")
                    }
                },
                title = { Text("${selected.size} selected") },
                actions = {
                    IconButton(onClick = { onSelectedChange(visible.mapTo(HashSet()) { it.id }) }) {
                        Icon(Icons.Outlined.SelectAll, contentDescription = "Select all")
                    }
                    IconButton(onClick = { onShare(selectedItems()) }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share")
                    }
                    if (onDelete != null) {
                        IconButton(onClick = { onDelete(selectedItems()); onSelectedChange(emptySet()) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete")
                        }
                    } else {
                        IconButton(onClick = { onSave(selectedItems()); onSelectedChange(emptySet()) }) {
                            Icon(Icons.Outlined.Download, contentDescription = "Save")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        } else {
            TopAppBar(
                title = {
                    Column {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        }

        Row(
            Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MediaFilter.entries.forEach { f ->
                FilterChip(selected = f == filter, onClick = { onFilter(f) }, label = { Text(f.label) })
            }
        }

        banner?.invoke()

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (visible.isEmpty()) {
                // Scrollable so pull-to-refresh still works on an empty screen.
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (items.isNotEmpty()) {
                        EmptyState("Nothing here", "No ${filter.label.lowercase()} in this list.")
                    } else {
                        emptyContent()
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    state = gridState,
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(
                        items = visible,
                        key = { _, item -> item.id },
                        contentType = { _, item -> if (item.isVideo) 1 else 0 },
                    ) { index, item ->
                        val isSelected = item.id in selected
                        StatusTile(
                            item = item,
                            showSaveButton = savedNames != null && !selectionMode,
                            isSaved = savedNames?.contains(item.name) == true,
                            selectionMode = selectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (selectionMode) {
                                    onSelectedChange(if (isSelected) selected - item.id else selected + item.id)
                                } else {
                                    onOpen(visible, index)
                                }
                            },
                            onLongClick = {
                                onSelectedChange(if (isSelected) selected - item.id else selected + item.id)
                            },
                            onSave = { onSave(listOf(item)) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StatusTile(
    item: StatusItem,
    showSaveButton: Boolean,
    isSaved: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .aspectRatio(0.8f)
            .clip(TileShape)
            .background(colors.surfaceContainerHigh)
            .then(if (isSelected) Modifier.border(3.dp, colors.primary, TileShape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (item.isVideo) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
                    .background(Scrim, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Video", tint = Color.White)
            }
        }

        if (showSaveButton) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isSaved) colors.primary else Scrim)
                    .combinedClickable(onClick = onSave),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isSaved) Icons.Filled.DownloadDone else Icons.Filled.Download,
                    contentDescription = if (isSaved) "Saved" else "Save",
                    tint = if (isSaved) colors.onPrimary else Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (selectionMode) {
            Icon(
                if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) colors.primary else Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .background(Scrim, CircleShape),
            )
        }
    }
}

@Composable
fun EmptyState(title: String, body: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SavedAccessBanner(openSettings: Boolean, onAllow: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
            Text("Show all your saves", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Allow photo and video access so saves still appear here after you reinstall or clear the app.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Not now") }
                TextButton(onClick = onAllow) { Text(if (openSettings) "Open settings" else "Allow") }
            }
        }
    }
}

@Composable
fun AccessPrompt(app: WaApp, installed: Boolean, usesFolderGrant: Boolean, onGrant: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text("Allow access to statuses", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                !installed -> "${app.label} doesn't seem to be installed. Install it or switch apps in Settings."
                usesFolderGrant -> "Android keeps ${app.label}'s status folder private. Tap below, then tap \"Use this folder\" and allow. You only do this once."
                else -> "The app needs storage access to read ${app.label} statuses."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onGrant) { Text("Grant access") }
    }
}
