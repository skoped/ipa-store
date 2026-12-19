@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.ipatool.gui

import androidx.compose.animation.core.Spring
+import androidx.compose.animation.core.animateFloatAsState
+import androidx.compose.animation.core.spring
+import androidx.compose.animation.core.tween
+import androidx.compose.foundation.background
+import androidx.compose.foundation.clickable
+import androidx.compose.foundation.layout.Arrangement
+import androidx.compose.foundation.layout.Box
+import androidx.compose.foundation.layout.Column
+import androidx.compose.foundation.layout.PaddingValues
+import androidx.compose.foundation.layout.Row
+import androidx.compose.foundation.layout.Spacer
+import androidx.compose.foundation.layout.aspectRatio
+import androidx.compose.foundation.layout.fillMaxSize
+import androidx.compose.foundation.layout.fillMaxWidth
+import androidx.compose.foundation.layout.height
+import androidx.compose.foundation.layout.padding
+import androidx.compose.foundation.layout.size
+import androidx.compose.foundation.layout.statusBarsPadding
+import androidx.compose.foundation.layout.width
+import androidx.compose.foundation.lazy.LazyColumn
+import androidx.compose.foundation.lazy.LazyRow
+import androidx.compose.foundation.lazy.items
+import androidx.compose.foundation.lazy.itemsIndexed
+import androidx.compose.foundation.shape.CircleShape
+import androidx.compose.foundation.shape.RoundedCornerShape
+import androidx.compose.material3.Button
+import androidx.compose.material3.Card
+import androidx.compose.material3.CardDefaults
+import androidx.compose.material3.CircularProgressIndicator
+import androidx.compose.material3.ExperimentalMaterial3Api
+import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
+import androidx.compose.material3.FilledTonalButton
+import androidx.compose.material3.Icon
+import androidx.compose.material3.IconButton
+import androidx.compose.material3.MaterialTheme
+import androidx.compose.material3.OutlinedButton
+import androidx.compose.material3.OutlinedTextField
+import androidx.compose.material3.PullToRefreshBox
+import androidx.compose.material3.Surface
+import androidx.compose.material3.Text
+import androidx.compose.material3.TextButton
+import androidx.compose.runtime.Composable
+import androidx.compose.runtime.getValue
+import androidx.compose.runtime.mutableStateOf
+import androidx.compose.runtime.remember
+import androidx.compose.runtime.setValue
+import androidx.compose.ui.Alignment
+import androidx.compose.ui.Modifier
+import androidx.compose.ui.draw.alpha
+import androidx.compose.ui.draw.clip
+import androidx.compose.ui.graphics.Brush
+import androidx.compose.ui.graphics.Color
+import androidx.compose.ui.layout.ContentScale
+import androidx.compose.ui.platform.LocalContext
+import androidx.compose.ui.res.painterResource
+import androidx.compose.ui.text.font.FontWeight
+import androidx.compose.ui.text.style.TextOverflow
+import androidx.compose.ui.unit.dp
+import androidx.compose.ui.unit.sp
+import coil3.compose.AsyncImage
+
+import androidx.compose.foundation.lazy.LazyListState
+import androidx.compose.foundation.lazy.rememberLazyListState
+
+@Composable
+internal fun HomeScreen(
+    country: String,
+    countryLabel: String,
+    feed: HomeFeed,
+    loading: Boolean,
+    error: String,
+    searchQuery: String,
+    onSearchQueryChange: (String) -> Unit,
+    searchResults: List<AppItem>,
+    searching: Boolean,
+    searchError: String,
+    searchHistory: List<String>,
+    onPickHistory: (String) -> Unit,
+    onClearHistory: () -> Unit,
+    onRefresh: () -> Unit,
+    onOpenApp: (AppItem) -> Unit,
+    onOpenCountry: () -> Unit,
+    wideScreen: Boolean,
+    onSeeAll: (Shelf) -> Unit,
+) {
+    val context = LocalContext.current
+    val listState = rememberLazyListState()
+    PullToRefreshBox(
+        isRefreshing = loading,
+        onRefresh = onRefresh,
+        modifier = Modifier.fillMaxSize(),
+    ) {
+        LazyColumn(
+            state = listState,
+            modifier = Modifier.fillMaxSize().statusBarsPadding(),
+            contentPadding = PaddingValues(top = 8.dp, bottom = 132.dp),
+            verticalArrangement = Arrangement.spacedBy(18.dp),
+        ) {
+            item {
+                Row(
+                    modifier = Modifier.fillMaxWidth().padding(horizontal = if (wideScreen) 32.dp else 16.dp),
+                    verticalAlignment = Alignment.CenterVertically,
+                    horizontalArrangement = Arrangement.spacedBy(8.dp),
+                ) {
+                    AppLogo(size = 44.dp)
+                    Column(modifier = Modifier.weight(1f)) {
+                        Text(
+                            text = "IPA Tool",
+                            style = MaterialTheme.typography.headlineMedium,
+                            fontWeight = FontWeight.ExtraBold,
+                            color = MaterialTheme.colorScheme.onBackground,
+                        )
+                        Text(
+                            text = "App Store downloads · storefront ${country.uppercase()}",
+                            style = MaterialTheme.typography.bodySmall,
+                            color = MaterialTheme.colorScheme.onSurfaceVariant,
+                        )
+                    }
+                    OutlinedButton(
+                        onClick = onOpenCountry,
+                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
+                    ) {
+                        Icon(
+                            painterResource(R.drawable.ic_globe),
+                            contentDescription = null,
+                            modifier = Modifier.size(18.dp),
+                        )
+                        Spacer(Modifier.width(6.dp))
+                        Text(countryLabel, maxLines = 1)
+                    }
+                }
+            }
+
+            item {
+                Column(
+                    modifier = Modifier.fillMaxWidth().padding(horizontal = if (wideScreen) 32.dp else 16.dp),
+                    verticalArrangement = Arrangement.spacedBy(8.dp),
+                ) {
+                    OutlinedTextField(
+                        value = searchQuery,
+                        onValueChange = onSearchQueryChange,
+                        modifier = Modifier.fillMaxWidth(),
+                        placeholder = { Text("Search the App Store") },
+                        leadingIcon = {
+                            Icon(painterResource(R.drawable.ic_search), contentDescription = null)
+                        },
+                        trailingIcon = {
+                            if (searchQuery.isNotEmpty()) {
+                                IconButton(onClick = { onSearchQueryChange("") }) {
+                                    Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear search")
+                                }
+                            }
+                        },
+                        singleLine = true,
+                        shape = RoundedCornerShape(28.dp),
+                    )
+                    if (searchQuery.isBlank() && searchHistory.isNotEmpty()) {
+                        Text(
+                            text = "Recent searches",
+                            style = MaterialTheme.typography.labelLarge,
+                            color = MaterialTheme.colorScheme.onSurfaceVariant,
+                        )
+                        Row(modifier = Modifier.fillMaxWidth()) {
+                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
+                                items(searchHistory) { term ->
+                                    FilledTonalButton(onClick = { onPickHistory(term) }) {
+                                        Text(term, maxLines = 1, overflow = TextOverflow.Ellipsis)
+                                    }
+                                }
+                            }
+                        }
+                        TextButton(onClick = onClearHistory) {
+                            Text("Clear search history")
+                        }
+                    }
+                }
+            }
+
+            if (searchQuery.isNotBlank()) {
+                if (searching && searchResults.isEmpty()) {
+                    item {
+                        Box(
+                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
+                            contentAlignment = Alignment.Center,
+                        ) {
+                            CircularProgressIndicator()
+                        }
+                    }
+                } else if (searchError.isNotBlank()) {
+                    item {
+                        ErrorCard(title = "Search failed", message = searchError, onRetry = onRefresh)
+                    }
+                } else if (searchResults.isEmpty()) {
+                    item {
+                        Text(
+                            text = "No apps found for \"${searchQuery.trim()}\" in ${countryLabel}.",
+                            style = MaterialTheme.typography.bodyMedium,
+                            color = MaterialTheme.colorScheme.onSurfaceVariant,
+                            modifier = Modifier.padding(horizontal = if (wideScreen) 32.dp else 16.dp),
+                        )
+                    }
+                } else {
+                    item {
+                        Text(
+                            text = "Search results",
+                            style = MaterialTheme.typography.titleLarge,
+                            fontWeight = FontWeight.Bold,
+                            color = MaterialTheme.colorScheme.onBackground,
+                            modifier = Modifier.padding(horizontal = if (wideScreen) 32.dp else 16.dp),
+                        )
+                    }
+                    items(searchResults, key = { "search-${it.id}-${it.bundleId}" }) { app ->
+                        AppRow(app = app, onClick = { onOpenApp(app) })
+                    }
+                }
+            } else {
+                if (error.isNotBlank()) {
+                    item {
+                        ErrorCard(title = "Could not load App Store", message = error, onRetry = onRefresh)
+                    }
+                }
+
+                for ((shelfIndex, shelf) in feed.shelves.withIndex()) {
+                    if (shelf.apps.isEmpty()) continue
+                    item(key = "shelf-${shelf.id}-$shelfIndex") {
+                        ShelfSection(
+                            shelf = shelf,
+                            onOpenApp = onOpenApp,
+                            onSeeAll = { onSeeAll(shelf) },
+                            wideScreen = wideScreen,
+                        )
+                    }
+                }
+
+                if (!loading && feed.shelves.all { it.apps.isEmpty() } && error.isBlank()) {
+                    item {
+                        Text(
+                            text = "The App Store returned no apps for this storefront. Pull down to refresh.",
+                            style = MaterialTheme.typography.bodyMedium,
+                            color = MaterialTheme.colorScheme.onSurfaceVariant,
+                            modifier = Modifier.padding(horizontal = if (wideScreen) 32.dp else 16.dp, vertical = 24.dp),
+                        )
+                    }
+                }
+            }
+
+            item {
+                Text(
+                    text = "Downloaded with ipatool. Use .ipa files only with apps you own.",
+                    style = MaterialTheme.typography.bodySmall,
+                    color = MaterialTheme.colorScheme.onSurfaceVariant,
+                    modifier = Modifier.padding(horizontal = if (wideScreen) 32.dp else 16.dp),
+                )
+            }
+        }
+    }
+}
+
+@Composable
+internal fun ShelfSection(
+    shelf: Shelf,
+    onOpenApp: (AppItem) -> Unit,
+    onSeeAll: () -> Unit,
+    wideScreen: Boolean,
+) {
+    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
+        Row(
+            modifier = Modifier.fillMaxWidth().padding(horizontal = if (wideScreen) 32.dp else 16.dp),
+            verticalAlignment = Alignment.CenterVertically,
+        ) {
+            Column(modifier = Modifier.weight(1f)) {
+                Text(
+                    text = shelf.title,
+                    style = MaterialTheme.typography.titleLarge,
+                    fontWeight = FontWeight.Bold,
+                    color = MaterialTheme.colorScheme.onBackground,
+                )
+                if (shelf.subtitle.isNotBlank()) {
+                    Text(
+                        text = shelf.subtitle,
+                        style = MaterialTheme.typography.bodySmall,
+                        color = MaterialTheme.colorScheme.onSurfaceVariant,
+                    )
+                }
+            }
+            if (shelf.kind == "chart") {
+                TextButton(onClick = onSeeAll) {
+                    Text("See all")
+                    Spacer(Modifier.width(4.dp))
+                    Icon(
+                        painterResource(R.drawable.ic_arrow_forward),
+                        contentDescription = null,
+                        modifier = Modifier.size(16.dp),
+                    )
+                }
+            }
+        }
+        LazyRow(
+            contentPadding = PaddingValues(horizontal = if (wideScreen) 32.dp else 16.dp),
+            horizontalArrangement = Arrangement.spacedBy(12.dp),
+        ) {
+            itemsIndexed(shelf.apps, key = { index, app -> "${shelf.id}-$index-${app.id}-${app.bundleId}" }) { index, app ->
+                if (shelf.kind == "chart") {
+                    ChartTile(app = app, rank = index + 1, onClick = { onOpenApp(app) })
+                } else {
+                    AppTile(app = app, onClick = { onOpenApp(app) })
+                }
+            }
+        }
+    }
+}
+
+@Composable
+internal fun AppTile(app: AppItem, onClick: () -> Unit) {
+    Card(
+        modifier = Modifier
+            .width(180.dp)
+            .clickable(onClick = onClick),
+        shape = RoundedCornerShape(24.dp),
+        colors = CardDefaults.cardColors(
+            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
+            contentColor = MaterialTheme.colorScheme.onSurface,
+        ),
+    ) {
+        Column(
+            modifier = Modifier.fillMaxWidth().padding(12.dp),
+            verticalArrangement = Arrangement.spacedBy(8.dp),
+        ) {
+            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
+                AppIcon(app = app, size = 52.dp)
+                Column(modifier = Modifier.weight(1f)) {
+                    Text(
+                        text = app.name,
+                        style = MaterialTheme.typography.titleMedium,
+                        fontWeight = FontWeight.SemiBold,
+                        color = MaterialTheme.colorScheme.onSurface,
+                        maxLines = 2,
+                        overflow = TextOverflow.Ellipsis,
+                        lineHeight = 20.sp,
+                    )
+                    if (app.artistName.isNotBlank()) {
+                        Text(
+                            text = app.artistName,
+                            style = MaterialTheme.typography.bodySmall,
+                            color = MaterialTheme.colorScheme.onSurfaceVariant,
+                            maxLines = 1,
+                            overflow = TextOverflow.Ellipsis,
+                        )
+                    }
+                }
+            }
+            Text(
+                text = priceLabel(app),
+                style = MaterialTheme.typography.labelMedium,
+                color = MaterialTheme.colorScheme.onSurfaceVariant,
+            )
+        }
+    }
+}
+
+@Composable
+internal fun ChartTile(app: AppItem, rank: Int, onClick: () -> Unit) {
+    Card(
+        modifier = Modifier
+            .width(150.dp)
+            .clickable(onClick = onClick),
+        shape = RoundedCornerShape(24.dp),
+        colors = CardDefaults.cardColors(
+            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
+            contentColor = MaterialTheme.colorScheme.onSurface,
+        ),
+    ) {
+        Column(
+            modifier = Modifier.fillMaxWidth().padding(12.dp),
+            verticalArrangement = Arrangement.spacedBy(8.dp),
+        ) {
+            Row(
+                verticalAlignment = Alignment.Bottom,
+                horizontalArrangement = Arrangement.spacedBy(8.dp),
+            ) {
+                Text(
+                    text = "$rank",
+                    style = MaterialTheme.typography.headlineSmall,
+                    fontWeight = FontWeight.ExtraBold,
+                    color = MaterialTheme.colorScheme.onSurfaceVariant,
+                )
+                AppIcon(app = app, size = 46.dp)
+            }
+            Text(
+                text = app.name,
+                style = MaterialTheme.typography.titleSmall,
+                fontWeight = FontWeight.SemiBold,
+                color = MaterialTheme.colorScheme.onSurface,
+                maxLines = 2,
+                overflow = TextOverflow.Ellipsis,
+                lineHeight = 18.sp,
+            )
+            Text(
+                text = if (app.artistName.isNotBlank()) app.artistName else priceLabel(app),
+                style = MaterialTheme.typography.bodySmall,
+                color = MaterialTheme.colorScheme.onSurfaceVariant,
+                maxLines = 1,
+                overflow = TextOverflow.Ellipsis,
+            )
+        }
+    }
+}
+
+@Composable
+internal fun AppRow(app: AppItem, onClick: () -> Unit) {
+    Card(
+        modifier = Modifier
+            .fillMaxWidth()
+            .padding(horizontal = 16.dp)
+            .clickable(onClick = onClick),
+        shape = RoundedCornerShape(22.dp),
+        colors = CardDefaults.cardColors(
+            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
+            contentColor = MaterialTheme.colorScheme.onSurface,
+        ),
+    ) {
+        Row(
+            modifier = Modifier.fillMaxWidth().padding(12.dp),
+            verticalAlignment = Alignment.CenterVertically,
+            horizontalArrangement = Arrangement.spacedBy(12.dp),
+        ) {
+            AppIcon(app = app, size = 58.dp)
+            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
+                Text(
+                    text = app.name,
+                    style = MaterialTheme.typography.titleMedium,
+                    fontWeight = FontWeight.SemiBold,
+                    color = MaterialTheme.colorScheme.onSurface,
+                    maxLines = 2,
+                    overflow = TextOverflow.Ellipsis,
+                )
+                if (app.artistName.isNotBlank()) {
+                    Text(
+                        text = app.artistName,
+                        style = MaterialTheme.typography.bodySmall,
+                        color = MaterialTheme.colorScheme.onSurfaceVariant,
+                        maxLines = 1,
+                        overflow = TextOverflow.Ellipsis,
+                    )
+                }
+            }
+            Text(
+                text = priceLabel(app),
+                style = MaterialTheme.typography.labelMedium,
+                color = MaterialTheme.colorScheme.onSurfaceVariant,
+            )
+            Icon(
+                painterResource(R.drawable.ic_arrow_forward),
+                contentDescription = null,
+                modifier = Modifier.size(18.dp),
+                tint = MaterialTheme.colorScheme.onSurfaceVariant,
+            )
+        }
+    }
+}
+
+@Composable
+internal fun AllAppsScreen(
+    title: String,
+    countryLabel: String,
+    shelves: List<Shelf>,
+    selectedChart: String,
+    chartOptions: List<String>,
+    onSelectChart: (String) -> Unit,
+    loading: Boolean,
+    error: String,
+    onRefresh: () -> Unit,
+    onOpenApp: (AppItem) -> Unit,
+    onBack: () -> Unit,
+    wideScreen: Boolean,
+) {
+    val listState = rememberLazyListState()
+    PullToRefreshBox(
+        isRefreshing = loading,
+        onRefresh = onRefresh,
+        modifier = Modifier.fillMaxSize(),
+    ) {
+        LazyColumn(
+            state = listState,
+            modifier = Modifier.fillMaxSize().statusBarsPadding(),
+            contentPadding = PaddingValues(top = 8.dp, bottom = 132.dp),
+            verticalArrangement = Arrangement.spacedBy(14.dp),
+        ) {
+            item {
+                Row(
+                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp),
+                    verticalAlignment = Alignment.CenterVertically,
+                    horizontalArrangement = Arrangement.spacedBy(4.dp),
+                ) {
+                    IconButton(onClick = onBack) {
+                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
+                    }
+                    Column(modifier = Modifier.weight(1f)) {
+                        Text(
+                            text = title,
+                            style = MaterialTheme.typography.headlineMedium,
+                            fontWeight = FontWeight.ExtraBold,
+                            color = MaterialTheme.colorScheme.onBackground,
+                        )
+                        Text(
+                            text = countryLabel,
+                            style = MaterialTheme.typography.bodySmall,
+                            color = MaterialTheme.colorScheme.onSurfaceVariant,
+                        )
+                    }
+                }
+            }
+
+            item {
+                LazyRow(
+                    contentPadding = PaddingValues(horizontal = if (wideScreen) 32.dp else 16.dp),
+                    horizontalArrangement = Arrangement.spacedBy(8.dp),
+                ) {
+                    items(chartOptions) { option ->
+                        val selected = option == selectedChart
+                        FilledTonalButton(
+                            onClick = { onSelectChart(option) },
+                            enabled = !loading,
+                        ) {
+                            Text(
+                                text = option,
+                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
+                            )
+                        }
+                    }
+                }
+            }
+
+            if (error.isNotBlank()) {
+                item { ErrorCard(title = "Could not load apps", message = error, onRetry = onRefresh) }
+            }
+
+            val list = shelves.firstOrNull()?.apps.orEmpty()
+            if (loading && list.isEmpty()) {
+                item {
+                    Box(
+                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
+                        contentAlignment = Alignment.Center,
+                    ) {
+                        CircularProgressIndicator()
+                    }
+                }
+            }
+
+            if (list.isNotEmpty()) {
+                itemsIndexed(list, key = { index, app -> "all-$index-${app.id}-${app.bundleId}" }) { index, app ->
+                    Row(
+                        modifier = Modifier.fillMaxWidth().padding(horizontal = if (wideScreen) 32.dp else 16.dp),
+                        verticalAlignment = Alignment.CenterVertically,
+                        horizontalArrangement = Arrangement.spacedBy(10.dp),
+                    ) {
+                        Text(
+                            text = "${index + 1}",
+                            style = MaterialTheme.typography.titleMedium,
+                            fontWeight = FontWeight.Bold,
+                            color = MaterialTheme.colorScheme.onSurfaceVariant,
+                            modifier = Modifier.width(28.dp),
+                        )
+                        Box(modifier = Modifier.weight(1f)) {
+                            AppRow(app = app, onClick = { onOpenApp(app) })
+                        }
+                    }
+                }
+            } else if (!loading && error.isBlank()) {
+                item {
+                    Text(
+                        text = "No apps in this chart.",
+                        style = MaterialTheme.typography.bodyMedium,
+                        color = MaterialTheme.colorScheme.onSurfaceVariant,
+                        modifier = Modifier.padding(horizontal = if (wideScreen) 32.dp else 16.dp, vertical = 24.dp),
+                    )
+                }
+            }
+        }
+    }
+}
+
+@Composable
+internal fun PageHeader(title: String, subtitle: String) {
+    Column(
+        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
+        verticalArrangement = Arrangement.spacedBy(4.dp),
+    ) {
+        Text(
+            text = title,
+            style = MaterialTheme.typography.headlineMedium,
+            fontWeight = FontWeight.ExtraBold,
+            color = MaterialTheme.colorScheme.onBackground,
+        )
+        if (subtitle.isNotBlank()) {
+            Text(
+                text = subtitle,
+                style = MaterialTheme.typography.bodySmall,
+                color = MaterialTheme.colorScheme.onSurfaceVariant,
+            )
+        }
+    }
+}
+
+@Composable
+internal fun ErrorCard(title: String, message: String, onRetry: (() -> Unit)? = null) {
+    val context = LocalContext.current
+    Card(
+        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
+        shape = RoundedCornerShape(22.dp),
+        colors = CardDefaults.cardColors(
+            containerColor = MaterialTheme.colorScheme.errorContainer,
+            contentColor = MaterialTheme.colorScheme.onErrorContainer,
+        ),
+    ) {
+        Column(
+            modifier = Modifier.fillMaxWidth().padding(16.dp),
+            verticalArrangement = Arrangement.spacedBy(8.dp),
+        ) {
+            Text(
+                text = title,
+                style = MaterialTheme.typography.titleMedium,
+                fontWeight = FontWeight.Bold,
+                color = MaterialTheme.colorScheme.onErrorContainer,
+            )
+            Text(
+                text = message,
+                style = MaterialTheme.typography.bodySmall,
+                color = MaterialTheme.colorScheme.onErrorContainer,
+            )
+            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
+                OutlinedButton(onClick = { copyText(context, title, message) }) {
+                    Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(16.dp))
+                    Spacer(Modifier.width(6.dp))
+                    Text("Copy error")
+                }
+                if (onRetry != null) {
+                    Button(onClick = onRetry) {
+                        Text("Retry")
+                    }
+                }
+            }
+        }
+    }
+}
+
+@Composable
+internal fun CopyButton(text: String, label: String = "Copy details") {
+    val context = LocalContext.current
+    TextButton(onClick = { copyText(context, label, text) }) {
+        Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(16.dp))
+        Spacer(Modifier.width(6.dp))
+        Text(label)
+    }
+}
+
+@Composable
+internal fun AppIcon(app: AppItem, size: androidx.compose.ui.unit.Dp) {
+    if (app.artworkUrl.isNotBlank()) {
+        AsyncImage(
+            model = app.artworkUrl,
+            contentDescription = app.name,
+            contentScale = ContentScale.Crop,
+            modifier = Modifier
+                .size(size)
+                .clip(RoundedCornerShape(size / 4))
+                .background(MaterialTheme.colorScheme.surfaceVariant),
+        )
+    } else {
+        Box(
+            modifier = Modifier
+                .size(size)
+                .clip(RoundedCornerShape(size / 4))
+                .background(MaterialTheme.colorScheme.surfaceVariant),
+            contentAlignment = Alignment.Center,
+        ) {
+            Icon(
+                painterResource(R.drawable.ic_browse),
+                contentDescription = null,
+                modifier = Modifier.size(size / 2),
+                tint = MaterialTheme.colorScheme.onSurfaceVariant,
+            )
+        }
+    }
+}
+
+@Composable
+internal fun Avatar(email: String, name: String, modifier: Modifier = Modifier) {
+    val label = name.ifBlank { email }.trim().firstOrNull()?.uppercase() ?: "?"
+    Box(
+        modifier = modifier
+            .clip(CircleShape)
+            .background(
+                Brush.linearGradient(
+                    listOf(
+                        MaterialTheme.colorScheme.primary,
+                        MaterialTheme.colorScheme.tertiary,
+                    )
+                )
+            ),
+        contentAlignment = Alignment.Center,
+    ) {
+        Text(
+            text = label,
+            style = MaterialTheme.typography.titleLarge,
+            fontWeight = FontWeight.Bold,
+            color = MaterialTheme.colorScheme.onPrimary,
+        )
+    }
+}
+
+@Composable
+internal fun AppLogo(size: androidx.compose.ui.unit.Dp) {
+    Box(
+        modifier = Modifier
+            .size(size)
+            .clip(RoundedCornerShape(size / 4))
+            .background(
+                Brush.linearGradient(
+                    listOf(
+                        MaterialTheme.colorScheme.primary,
+                        MaterialTheme.colorScheme.tertiary,
+                    )
+                )
+            ),
+        contentAlignment = Alignment.Center,
+    ) {
+        Icon(
+            painterResource(R.drawable.ic_download),
+            contentDescription = "IPA Tool logo",
+            modifier = Modifier.size(size * 0.58f),
+            tint = MaterialTheme.colorScheme.onPrimary,
+        )
+    }
+}
+
+internal fun priceLabel(app: AppItem): String {
+    val formatted = app.formattedPrice
+    if (formatted.isNotBlank()) return formatted
+    return when {
+        app.price > 0.0 -> "$" + String.format(java.util.Locale.US, "%.2f", app.price)
+        else -> "Free"
+    }
+}
+
+internal fun isVersionNewer(candidate: String, current: String): Boolean {
+    if (candidate.isBlank()) return false
+    if (current.isBlank()) return true
+    val left = candidate.split('.', '-', ' ').mapNotNull { it.toIntOrNull() }
+    val right = current.split('.', '-', ' ').mapNotNull { it.toIntOrNull() }
+    if (left.isEmpty() || right.isEmpty()) return candidate != current
+    for (i in 0 until maxOf(left.size, right.size)) {
+        val a = left.getOrElse(i) { 0 }
+        val b = right.getOrElse(i) { 0 }
+        if (a != b) return a > b
+    }
+    return false
+}
+
+internal fun formatBytes(bytes: Long): String {
+    if (bytes <= 0L) return "Unknown size"
+    val units = listOf("B", "KB", "MB", "GB", "TB")
+    var value = bytes.toDouble()
+    var index = 0
+    while (value >= 1024 && index < units.lastIndex) {
+        value /= 1024
+        index++
+    }
+    return if (index == 0) {
+        "${bytes} ${units[index]}"
+    } else {
+        String.format(java.util.Locale.US, "%.1f %s", value, units[index])
+    }
+}
