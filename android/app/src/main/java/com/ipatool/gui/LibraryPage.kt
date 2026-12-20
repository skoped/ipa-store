@file:OptIn(ExperimentalFoundationApi::class)

package com.ipatool.gui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun LibraryPage(
    items: List<LibraryItem>,
    latestVersions: Map<Long, String>,
    query: String,
    onQueryChange: (String) -> Unit,
    wideScreen: Boolean,
    onOpenItem: (LibraryItem) -> Unit,
    onPinToggle: (LibraryItem) -> Unit,
    onRedownload: (LibraryItem) -> Unit,
    onSend: (LibraryItem) -> Unit,
    onSendSelected: (List<LibraryItem>) -> Unit,
    onDeleteSelected: (List<LibraryItem>) -> Unit,
    onExport: (List<LibraryItem>) -> Unit,
) {
    var selectionMode by remember { mutableStateOf(false) }
    val selectedKeys = remember { mutableStateListOf<String>() }
    var confirmDelete by remember { mutableStateOf(false) }
    val horizontal = if (wideScreen) 32.dp else 16.dp
    val listState = rememberLazyListState()

    val sorted = items.sortedWith(
        compareByDescending<LibraryItem> { it.pinned }.thenByDescending { it.downloadedAt }
    )
    val trimmed = query.trim()
    val visible = if (trimmed.isEmpty()) sorted else sorted.filter {
        it.name.contains(trimmed, ignoreCase = true) ||
            it.artistName.contains(trimmed, ignoreCase = true) ||
            it.version.contains(trimmed, ignoreCase = true) ||
            it.bundleId.contains(trimmed, ignoreCase = true)
    }
    val selectedItems = sorted.filter { it.key in selectedKeys }

    fun leaveSelection() {
        selectionMode = false
        selectedKeys.clear()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            state = listState,
            contentPadding = PaddingValues(top = 16.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                PageHeader(
                    title = "Library",
                    subtitle = "Downloaded .ipa files. Search, re-download, send, pin, or export them.",
                )
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search your library") },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear library search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (selectionMode) {
                            OutlinedButton(onClick = { leaveSelection() }) {
                                Text("Cancel")
                            }
                            FilledTonalButton(
                                onClick = { onSendSelected(selectedItems) },
                                enabled = selectedItems.isNotEmpty(),
                            ) {
                                Icon(painterResource(R.drawable.ic_send), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send (${selectedItems.size})")
                            }
                            OutlinedButton(
                                onClick = { confirmDelete = true },
                                enabled = selectedItems.isNotEmpty(),
                            ) {
                                Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Delete")
                            }
                            OutlinedButton(
                                onClick = { onExport(selectedItems) },
                                enabled = selectedItems.isNotEmpty(),
                            ) {
                                Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export")
                            }
                            TextButton(
                                onClick = {
                                    if (selectedKeys.size == visible.size) {
                                        selectedKeys.clear()
                                    } else {
                                        selectedKeys.clear()
                                        selectedKeys.addAll(visible.map { it.key })
                                    }
                                },
                            ) {
                                Text(if (selectedKeys.size == visible.size) "Clear all" else "Select all")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { selectionMode = true },
                                enabled = items.isNotEmpty(),
                            ) {
                                Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Select")
                            }
                            OutlinedButton(
                                onClick = { onExport(items) },
                                enabled = items.isNotEmpty(),
                            ) {
                                Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export list")
                            }
                            Text(
                                text = "${visible.size} of ${items.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "App Store .ipa files are encrypted. iDroid only installs unencrypted builds from developers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = horizontal),
                )
            }

            if (items.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppLogo(size = 72.dp)
                        Text(
                            text = "Your library is empty",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Downloaded .ipa files appear here. Tap an app in Browse, Apps, or Games to download it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (visible.isEmpty()) {
                item {
                    Text(
                        text = "No downloaded apps match \"$trimmed\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = horizontal, vertical = 24.dp),
                    )
                }
            }

            items(visible, key = { it.key }) { item ->
                val selected = item.key in selectedKeys
                LibraryRow(
                    item = item,
                    latestVersion = latestVersions[item.id] ?: "",
                    selectionMode = selectionMode,
                    selected = selected,
                    horizontal = horizontal,
                    onClick = {
                        if (selectionMode) {
                            if (selected) selectedKeys.remove(item.key) else selectedKeys.add(item.key)
                        } else {
                            onOpenItem(item)
                        }
                    },
                    onLongClick = {
                        if (!selectionMode) selectionMode = true
                        if (item.key !in selectedKeys) selectedKeys.add(item.key)
                    },
                    onPinToggle = { onPinToggle(item) },
                    onRedownload = { onRedownload(item) },
                    onSend = { onSend(item) },
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete downloaded files?") },
            text = {
                Text("This removes ${selectedItems.size} .ipa file(s) from the phone. This cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDeleteSelected(selectedItems)
                        leaveSelection()
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun LibraryRow(
    item: LibraryItem,
    latestVersion: String,
    selectionMode: Boolean,
    selected: Boolean,
    horizontal: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPinToggle: () -> Unit,
    onRedownload: () -> Unit,
    onSend: () -> Unit,
) {
    val updateAvailable = isVersionNewer(latestVersion, item.version)
    val rowBackground = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val rowContent = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontal)
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = rowBackground,
            contentColor = rowContent,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                )
            }
            AppIcon(app = item.toAppItem(), size = 58.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.pinned) {
                        Icon(
                            painterResource(R.drawable.ic_star),
                            contentDescription = "Pinned",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = rowContent,
                        lineHeight = 22.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.artistName.isNotBlank()) {
                    Text(
                        text = item.artistName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val details = buildString {
                    if (item.version.isNotBlank()) append("v${item.version} · ")
                    append(formatBytes(item.sizeBytes))
                    if (item.downloadedAt > 0) append(" · ${formatDateTime(item.downloadedAt)}")
                }
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp,
                )
                if (updateAvailable) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Text(
                            text = "Update available: v$latestVersion",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (!selectionMode) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onPinToggle) {
                        Icon(
                            painter = painterResource(if (item.pinned) R.drawable.ic_star else R.drawable.ic_star_border),
                            contentDescription = if (item.pinned) "Unpin ${item.name}" else "Pin ${item.name}",
                            modifier = Modifier.size(22.dp),
                            tint = if (item.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onRedownload, enabled = item.id > 0) {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = "Re-download ${item.name}",
                            modifier = Modifier.size(22.dp),
                            tint = if (item.id > 0) MaterialTheme.colorScheme.onSurfaceVariant else Color.Gray,
                        )
                    }
                    IconButton(onClick = onSend) {
                        Icon(
                            painter = painterResource(R.drawable.ic_send),
                            contentDescription = "Send ${item.name} to iDroid",
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
