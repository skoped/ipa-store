@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.ipatool.gui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

@Composable
internal fun InitError(error: Throwable, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "IPA Store",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Core setup failed: ${error.message}",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (error.message != null) {
            CopyButton(text = error.message ?: "", label = "Copy error")
        }
    }
}

@Composable
internal fun CopyButton(text: String, label: String = "Copy error") {
    val context = LocalContext.current
    TextButton(onClick = { copyText(context, label, text) }) {
        Icon(
            painter = painterResource(R.drawable.ic_copy),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
internal fun ErrorCard(
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text = message, style = MaterialTheme.typography.bodySmall)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CopyButton(text = message, label = "Copy error")
                if (onRetry != null) {
                    FilledTonalButton(onClick = onRetry) {
                        Text("Try again")
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppLogo(size: Dp = 56.dp) {
    Surface(
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(size * 0.23f),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        AsyncImage(
            model = R.mipmap.ic_launcher,
            contentDescription = "IPA Store logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun ProfileButton(
    email: String,
    name: String,
    hasUpdate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(52.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (email.isNotBlank()) {
                Avatar(email = email, name = name, modifier = Modifier.fillMaxSize())
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_account),
                    contentDescription = "Open settings",
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (hasUpdate) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
internal fun Avatar(email: String, name: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .semantics { contentDescription = "Profile picture for ${name.ifBlank { email }}" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = (name.ifBlank { email }).trim().take(1).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        val url = remember(email) { gravatarUrl(email) }
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun FloatingBottomBar(
    page: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BottomBarItem("Browse", R.drawable.ic_browse, selected = page == 0) { onPageChange(0) }
            BottomBarItem("Apps", R.drawable.ic_apps, selected = page == 1) { onPageChange(1) }
            BottomBarItem("Games", R.drawable.ic_games, selected = page == 2) { onPageChange(2) }
            BottomBarItem("Library", R.drawable.ic_library, selected = page == 3) { onPageChange(3) }
        }
    }
}

@Composable
internal fun BottomBarItem(
    label: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = tween(180),
        label = "barContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "barContent",
    )
    val horizontal by animateDpAsState(
        targetValue = if (selected) 18.dp else 12.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "barPadding",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "barIconScale",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontal, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            )
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(140)) + expandHorizontally(
                    animationSpec = tween(220),
                    expandFrom = Alignment.Start,
                ),
                exit = fadeOut(tween(90)) + shrinkHorizontally(
                    animationSpec = tween(160),
                    shrinkTowards = Alignment.Start,
                ),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun SideNavBar(
    page: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val items = listOf(
                Triple("Browse", R.drawable.ic_browse, 0),
                Triple("Apps", R.drawable.ic_apps, 1),
                Triple("Games", R.drawable.ic_games, 2),
                Triple("Library", R.drawable.ic_library, 3),
            )
            for ((label, icon, index) in items) {
                val selected = page == index
                val container by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    animationSpec = tween(180),
                    label = "sideContainer",
                )
                val content by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(180),
                    label = "sideContent",
                )
                Surface(
                    onClick = { onPageChange(index) },
                    modifier = Modifier.width(78.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = container,
                    contentColor = content,
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(icon),
                            contentDescription = label,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PageHeader(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 80.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ShelfSection(shelf: Shelf, onAppClick: (AppItem) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = shelf.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(shelf.apps, key = { it.id }) { app ->
                AppStoreCard(app = app, onClick = { onAppClick(app) })
            }
        }
    }
}

@Composable
internal fun AppStoreCard(app: AppItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppIcon(app = app, size = 104.dp)
        Text(
            text = app.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 19.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Text(
            text = priceLabel(app),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 4.dp),
        )
    }
}

@Composable
internal fun AppRowCard(app: AppItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(app = app, size = 60.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = app.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (app.artistName.isNotBlank()) {
                    Text(
                        text = app.artistName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = priceLabel(app),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 1.dp, bottom = 1.dp),
                )
            }
            Text(
                text = if (app.price > 0) String.format("$%.2f", app.price) else "GET",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun AppIcon(app: AppItem, size: Dp = 60.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.22f))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = app.name.take(1).uppercase(),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (app.artworkUrl.isNotBlank()) {
            AsyncImage(
                model = app.artworkUrl,
                contentDescription = "${app.name} icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun BrowsePage(
    signedIn: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    searchActive: Boolean,
    searchMessage: String,
    searchError: Boolean,
    sourceFilter: String,
    onSourceFilterChange: (String) -> Unit,
    onSearch: (String?) -> Unit,
    onClearSearch: () -> Unit,
    onOpenAccount: () -> Unit,
    shelves: List<Shelf>?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    results: List<AppItem>,
    externalResults: List<ExternalIpaRelease>,
    externalLoading: Boolean,
    externalError: String,
    externalDownloading: String,
    externalStatus: String,
    externalStatusError: Boolean,
    onExternalDownload: (ExternalIpaRelease) -> Unit,
    onAppClick: (AppItem) -> Unit,
    history: List<String>,
    onClearHistory: () -> Unit,
    focusSearchTick: Int = 0,
) {
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    var searchFocused by remember { mutableStateOf(false) }
    val visibleStoreResults = if (sourceFilter == "All" || sourceFilter == "App Store") results else emptyList()
    val visibleExternalResults = externalResults.filter { sourceFilter == "All" || it.source == sourceFilter }

    LaunchedEffect(focusSearchTick) {
        if (focusSearchTick > 0) {
            delay(200)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    PullToRefreshBox(
        isRefreshing = loading && shelves != null && !searchActive,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                PageHeader(
                    title = "Browse",
                    subtitle = "Apps and games the App Store recommends.",
                )
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { searchFocused = it.isFocused },
                            placeholder = { Text("Search apps and games") },
                            leadingIcon = {
                                Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                            },
                            trailingIcon = {
                                if (query.isNotEmpty() && !searching) {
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
                            enabled = !searching && query.isNotBlank(),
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

                    if (searchFocused && history.isNotEmpty() && !searching) {
                        val suggestions = history
                            .filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }
                            .take(6)
                        if (suggestions.isNotEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    for (term in suggestions) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(role = Role.Button) {
                                                    onQueryChange(term)
                                                    focusManager.clearFocus()
                                                    onSearch(term)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ic_search),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(term, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(onClick = onClearHistory) {
                                            Text("Clear history")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!signedIn) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_account), contentDescription = null)
                                Column {
                                    Text("Sign in for App Store downloads", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Public IPA releases can be searched without an account. Add your Apple ID to search and download from the App Store.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                            FilledTonalButton(onClick = onOpenAccount) {
                                Icon(
                                    painterResource(R.drawable.ic_account),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Open account settings")
                            }
                        }
                    }
                }
            }

            if (searchActive) {
                item(key = "source-filters") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(listOf("All", "App Store", "GitHub", "GitLab"), key = { it }) { source ->
                            FilterChip(
                                selected = sourceFilter == source,
                                onClick = { onSourceFilterChange(source) },
                                label = { Text(source) },
                            )
                        }
                    }
                }
                if (searchError && searchMessage.isNotEmpty()) {
                    item(key = "search-error") {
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
                items(visibleStoreResults, key = { "app-store-${it.id}" }) { app ->
                    AppRowCard(
                        app = app,
                        onClick = { onAppClick(app) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (externalLoading) {
                    item(key = "external-loading") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Checking public GitHub and GitLab releases…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (externalError.isNotBlank()) {
                    item(key = "external-error") {
                        Text(
                            externalError,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(visibleExternalResults, key = { "external-${it.downloadUrl}" }) { release ->
                    ExternalReleaseCard(
                        release = release,
                        downloading = externalDownloading == release.downloadUrl,
                        enabled = externalDownloading.isBlank(),
                        onDownload = { onExternalDownload(release) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (externalStatus.isNotBlank()) {
                    item(key = "external-status") {
                        Text(
                            externalStatus,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (externalStatusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!externalLoading && externalError.isBlank() && visibleStoreResults.isEmpty() && visibleExternalResults.isEmpty() && !searchError) {
                    item(key = "source-empty") {
                        Text(
                            text = when (sourceFilter) {
                                "App Store" -> "No App Store apps found."
                                "GitHub" -> "No GitHub IPA releases found."
                                "GitLab" -> "No GitLab IPA releases found."
                                else -> "No apps or public IPA releases found."
                            },
                            modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                chartContent(
                    shelves = shelves,
                    loading = loading,
                    error = error,
                    onRetry = onRetry,
                    onAppClick = onAppClick,
                )
            }
        }
    }
}

@Composable
private fun ExternalReleaseCard(
    release: ExternalIpaRelease,
    downloading: Boolean,
    enabled: Boolean,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(
                app = AppItem(
                    id = 0L,
                    bundleId = "",
                    name = release.name,
                    artistName = release.publisher,
                    version = release.version,
                    price = 0.0,
                    artworkUrl = release.artworkUrl,
                ),
                size = 60.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(release.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(release.source, release.publisher, release.version).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FilledTonalButton(
                onClick = onDownload,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (downloading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (downloading) "Downloading" else "Download")
            }
        }
    }
}

@Composable
internal fun ChartsPage(
    title: String,
    subtitle: String,
    shelves: List<Shelf>?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onAppClick: (AppItem) -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = loading && shelves != null,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                PageHeader(title = title, subtitle = subtitle)
            }
            chartContent(
                shelves = shelves,
                loading = loading,
                error = error,
                onRetry = onRetry,
                onAppClick = onAppClick,
            )
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.chartContent(
    shelves: List<Shelf>?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onAppClick: (AppItem) -> Unit,
) {
    if (error != null) {
        item(key = "chart-error") {
            ErrorCard(
                title = "Could not load App Store charts",
                message = error,
                onRetry = onRetry,
            )
        }
    }

    if (shelves == null && loading) {
        item(key = "chart-loading") {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }

    if (shelves != null) {
        for (shelf in shelves) {
            item(key = "shelf-${shelf.title}") {
                ShelfSection(shelf = shelf, onAppClick = onAppClick)
            }
        }
    }
}
