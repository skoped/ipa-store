@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.ipatool.gui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

@Composable
internal fun CatalogScreen(
    title: String,
    kind: String,
    genres: List<CatalogGenre>,
    selectedGenre: Int,
    onGenreSelected: (Int) -> Unit,
    country: String,
    repository: CatalogRepository,
    signedIn: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    searchActive: Boolean,
    searchMessage: String,
    searchError: Boolean,
    onSearch: (String?) -> Unit,
    onClearSearch: () -> Unit,
    results: List<AppItem>,
    onAppClick: (AppItem) -> Unit,
    onOpenAccount: () -> Unit,
    focusSearchTick: Int,
    openSourceApps: List<OpenSourceApp> = emptyList(),
    onOpenSourceClick: (OpenSourceApp) -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var searchFocused by remember { mutableStateOf(false) }
    val key = repository.key(kind, selectedGenre, country)

    LaunchedEffect(focusSearchTick) {
        if (focusSearchTick > 0) {
            delay(200)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val state = repository.states[key] ?: CatalogState()
    LaunchedEffect(key) {
        if (state.apps.isEmpty() && !state.done && !state.loading && state.error.isBlank()) {
            repository.load(key, kind, selectedGenre, country)
        }
    }

    LaunchedEffect(listState, state, searchActive, key) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                val total = listState.layoutInfo.totalItemsCount
                if (!searchActive && !state.done && !state.loading && state.error.isBlank() &&
                    state.apps.isNotEmpty() && total > 0 && last >= total - 7
                ) {
                    repository.load(key, kind, selectedGenre, country)
                }
            }
    }

    PullToRefreshBox(
        isRefreshing = state.loading && state.apps.isNotEmpty() && !searchActive,
        onRefresh = {
            scope.launch { repository.load(key, kind, selectedGenre, country, reset = true) }
        },
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 16.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                PageHeader(
                    title = title,
                    subtitle = if (kind == "games") {
                        "Every game in this genre. Scroll to load more."
                    } else {
                        "Every app in this genre. Games are not included."
                    },
                )
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .then(Modifier),
                            placeholder = { Text(if (kind == "games") "Search games" else "Search apps") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = onClearSearch) {
                                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            enabled = !searching,
                            shape = RoundedCornerShape(28.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                focusManager.clearFocus()
                                onSearch(null)
                            }),
                        )
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onSearch(null)
                            },
                            enabled = !searching && signedIn && query.isNotBlank(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                        ) {
                            if (searching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = LocalContentColor.current,
                                )
                            } else {
                                Text("Search")
                            }
                        }
                    }

                    if (searchFocused && results.isEmpty()) {
                        // Keep this space stable while the user types.
                        Spacer(Modifier.height(1.dp))
                    }
                }
            }

            if (!searchActive) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(genres, key = { "${kind}-${it.id}-${it.label}" }) { genre ->
                            FilterChip(
                                selected = selectedGenre == genre.id,
                                onClick = { onGenreSelected(genre.id) },
                                label = { Text(genre.label, maxLines = 1) },
                            )
                        }
                    }
                }
            }

            if (!signedIn && !searchActive) {
                item {
                    Button(
                        onClick = onOpenAccount,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Text("Sign in to download apps")
                    }
                }
            }

            if (searchActive) {
                if (searchError && searchMessage.isNotEmpty()) {
                    item {
                        ErrorCard(
                            title = "Search failed",
                            message = searchMessage,
                            onRetry = { onSearch(null) },
                        )
                    }
                } else if (searchMessage.isNotEmpty()) {
                    item {
                        Text(
                            text = searchMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                items(results, key = { "search-${it.id}" }) { app ->
                    AppRowCard(
                        app = app,
                        onClick = { onAppClick(app) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                val openSourceMatches = if (query.isBlank()) emptyList() else openSourceApps.filter { app ->
                    (if (kind == "games") app.type == OS_TYPE_GAME else app.type == OS_TYPE_APP) &&
                        (app.name.contains(query, ignoreCase = true) ||
                            app.developer.contains(query, ignoreCase = true) ||
                            app.description.contains(query, ignoreCase = true))
                }
                if (openSourceMatches.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "From the open-source catalogue",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Builds published by their own developers on GitHub.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(openSourceMatches, key = { "os-search-${it.repo}" }) { app ->
                        OpenSourceSearchRow(
                            app = app,
                            onClick = { onOpenSourceClick(app) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            } else {
                if (state.apps.isEmpty() && state.loading) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                if (state.apps.isEmpty() && state.error.isNotBlank()) {
                    item {
                        ErrorCard(
                            title = "Could not load this genre",
                            message = state.error,
                            onRetry = { scope.launch { repository.load(key, kind, selectedGenre, country) } },
                        )
                    }
                }

                if (state.apps.isEmpty() && !state.loading && state.error.isBlank() && state.done) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Nothing found in this genre",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Button(onClick = {
                                scope.launch { repository.load(key, kind, selectedGenre, country, reset = true) }
                            }) {
                                Text("Try again")
                            }
                        }
                    }
                }

                items(state.apps, key = { "catalog-${it.id}" }) { app ->
                    AppRowCard(
                        app = app,
                        onClick = { onAppClick(app) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                if (state.loading && state.apps.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Loading more apps…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (state.error.isNotBlank() && state.apps.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Could not load the next page.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = state.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                lineHeight = 17.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CopyButton(text = state.error, label = "Copy error")
                                Button(onClick = {
                                    scope.launch { repository.load(key, kind, selectedGenre, country) }
                                }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }

                if (state.done && state.apps.isNotEmpty()) {
                    item {
                        Text(
                            text = "That's everything in this genre",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenSourceSearchRow(
    app: OpenSourceApp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = app.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = app.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${app.developer} · open source",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
