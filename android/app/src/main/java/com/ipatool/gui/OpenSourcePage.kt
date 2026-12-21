package com.ipatool.gui

import android.content.Context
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OpenSourceApp(
    val name: String,
    val developer: String,
    val description: String,
    val repo: String,
    val license: String,
    val asset: String,
    val type: String,
    val genre: String,
)

data class OpenSourceRelease(
    val tag: String,
    val publishedAt: String,
    val size: Long,
    val url: String,
    val assetName: String,
    val stars: Int = 0,
)

/* Open source type and genre filters. */
internal const val OS_TYPE_APP = "app"
internal const val OS_TYPE_GAME = "game"
internal const val OS_ALL = "All"

private enum class OpenSourceTab(val label: String) {
    Apps("Apps"),
    Games("Games"),
    Browse("Browse"),
}

internal fun loadOpenSourceApps(context: Context): List<OpenSourceApp> = runCatching {
    val raw = context.assets.open("open-source-apps.json").bufferedReader().use { it.readText() }
    val array = JSONArray(raw)
    val out = ArrayList<OpenSourceApp>(array.length())
    for (i in 0 until array.length()) {
        val item = array.getJSONObject(i)
        out.add(
            OpenSourceApp(
                name = item.optString("name"),
                developer = item.optString("developer"),
                description = item.optString("description"),
                repo = item.optString("repo"),
                license = item.optString("license"),
                asset = item.optString("asset"),
                type = item.optString("type", OS_TYPE_APP).ifBlank { OS_TYPE_APP },
                genre = item.optString("genre").ifBlank { "Other" },
            )
        )
    }
    out
}.getOrDefault(emptyList())

internal fun loadReleaseCache(context: Context): Map<String, OpenSourceRelease> {
    val raw = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        .getString("open_source_releases", "") ?: ""
    if (raw.isBlank()) return emptyMap()
    return runCatching {
        val root = JSONObject(raw)
        val out = HashMap<String, OpenSourceRelease>()
        for (repo in root.keys()) {
            val item = root.getJSONObject(repo)
            out[repo] = OpenSourceRelease(
                tag = item.optString("tag"),
                publishedAt = item.optString("publishedAt"),
                size = item.optLong("size"),
                url = item.optString("url"),
                assetName = item.optString("assetName"),
                stars = item.optInt("stars"),
            )
        }
        out
    }.getOrDefault(emptyMap())
}

internal fun saveReleaseCache(context: Context, releases: Map<String, OpenSourceRelease>) {
    val root = JSONObject()
    for ((repo, release) in releases) {
        root.put(
            repo,
            JSONObject().apply {
                put("tag", release.tag)
                put("publishedAt", release.publishedAt)
                put("size", release.size)
                put("url", release.url)
                put("assetName", release.assetName)
                put("stars", release.stars)
            }
        )
    }
    context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        .edit().putString("open_source_releases", root.toString()).apply()
}

internal fun fetchOpenSourceRelease(app: OpenSourceApp): OpenSourceRelease? {
    val connection = (URL("https://api.github.com/repos/${app.repo}/releases/latest").openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "IPA-Store-Android")
    }
    try {
        if (connection.responseCode != 200) return null
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val assets = json.optJSONArray("assets") ?: JSONArray()
        var chosen: JSONObject? = null
        for (i in 0 until assets.length()) {
            val item = assets.getJSONObject(i)
            val name = item.optString("name")
            if (!name.endsWith(".ipa", ignoreCase = true)) continue
            if (app.asset.isNotBlank() && name == app.asset) {
                chosen = item
                break
            }
            if (chosen == null) chosen = item
        }
        val asset = chosen ?: return null
        return OpenSourceRelease(
            tag = json.optString("tag_name"),
            publishedAt = json.optString("published_at"),
            size = asset.optLong("size"),
            url = asset.optString("browser_download_url"),
            assetName = asset.optString("name"),
        )
    } finally {
        connection.disconnect()
    }
}

internal fun fetchRepoStars(repo: String): Int {
    val connection = (URL("https://api.github.com/repos/$repo").openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "IPA-Store-Android")
    }
    try {
        if (connection.responseCode != 200) return 0
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        return JSONObject(body).optInt("stargazers_count")
    } finally {
        connection.disconnect()
    }
}

internal fun downloadOpenSource(
    release: OpenSourceRelease,
    destination: File,
    isCancelled: () -> Boolean,
    onProgress: (Long, Long) -> Unit,
): File {
    destination.parentFile?.mkdirs()
    val temp = File(destination.parentFile, destination.name + ".part")
    val connection = (URL(release.url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 30000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "IPA-Store-Android")
    }
    try {
        val code = connection.responseCode
        if (code != 200) throw IllegalStateException("GitHub returned HTTP $code.")
        val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.size
        var done = 0L
        connection.inputStream.use { input ->
            temp.outputStream().use { output ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    if (isCancelled()) throw IllegalStateException("Download canceled.")
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    done += read
                    onProgress(done, total)
                }
            }
        }
        if (destination.exists()) destination.delete()
        if (!temp.renameTo(destination)) {
            temp.copyTo(destination, overwrite = true)
            temp.delete()
        }
        return destination
    } catch (error: Exception) {
        temp.delete()
        throw error
    } finally {
        connection.disconnect()
    }
}

private fun releaseDateLabel(publishedAt: String): String {
    if (publishedAt.isBlank()) return ""
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val parsed = parser.parse(publishedAt)
        SimpleDateFormat("d MMM yyyy", Locale.US).format(parsed ?: Date())
    }.getOrDefault(publishedAt.take(10))
}

private fun starLabel(stars: Int): String = when {
    stars >= 1000 -> String.format(Locale.US, "%.1fk stars", stars / 1000.0)
    stars > 0 -> "$stars stars"
    else -> ""
}

private fun githubIcon(repo: String): String = "https://github.com/${repo.substringBefore('/')}.png?size=120"

@Composable
internal fun OpenSourcePage(
    wideScreen: Boolean,
    recentApps: List<AppItem>,
    idroidItems: List<LibraryItem>,
    onOpenApp: (AppItem) -> Unit,
    onSendItem: (LibraryItem) -> Unit,
    onDownloaded: (OpenSourceApp, File, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps = remember { loadOpenSourceApps(context) }
    val releases = remember { mutableStateMapOf<String, OpenSourceRelease>() }
    val cached = remember { loadReleaseCache(context) }
    val installedTags = remember {
        mutableStateMapOf<String, String>().apply {
            val raw = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getString("open_source_installed", "") ?: ""
            if (raw.isNotBlank()) {
                runCatching {
                    val root = JSONObject(raw)
                    for (repo in root.keys()) put(repo, root.optString(repo))
                }
            }
        }
    }
    val listState = rememberLazyListState()
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var appGenre by rememberSaveable { mutableStateOf(OS_ALL) }
    var gameGenre by rememberSaveable { mutableStateOf(OS_ALL) }
    var downloadingRepo by remember { mutableStateOf("") }
    var cancelFlag by remember { mutableStateOf(false) }
    var progressDone by remember { mutableStateOf(0L) }
    var progressTotal by remember { mutableStateOf(-1L) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val tab = OpenSourceTab.entries.getOrElse(tabIndex) { OpenSourceTab.Apps }
    val horizontal = if (wideScreen) 32.dp else 16.dp

    LaunchedEffect(Unit) {
        releases.putAll(cached)
        if (apps.isEmpty()) return@LaunchedEffect
        val fetched = withContext(Dispatchers.IO) {
            coroutineScope {
                apps.map { app ->
                    async {
                        val release = runCatching { fetchOpenSourceRelease(app) }.getOrNull()
                        val known = cached[app.repo]?.stars ?: 0
                        val stars = if (known > 0) known else runCatching { fetchRepoStars(app.repo) }.getOrDefault(0)
                        Triple(app.repo, release, stars)
                    }
                }.map { it.await() }
            }
        }
        for ((repo, release, stars) in fetched) {
            if (release == null) continue
            val merged = release.copy(stars = stars)
            if (releases[repo]?.tag != merged.tag || releases[repo]?.stars != merged.stars || !cached.containsKey(repo)) {
                releases[repo] = merged
            }
        }
        if (releases.isNotEmpty()) saveReleaseCache(context, releases)
    }

    val appsTab = apps.filter { it.type == OS_TYPE_APP }
    val gamesTab = apps.filter { it.type == OS_TYPE_GAME }

    fun matchesFilters(app: OpenSourceApp, genre: String): Boolean {
        val genreOk = genre == OS_ALL || app.genre.equals(genre, ignoreCase = true)
        val queryOk = query.isBlank() ||
            app.name.contains(query, ignoreCase = true) ||
            app.developer.contains(query, ignoreCase = true) ||
            app.description.contains(query, ignoreCase = true)
        return genreOk && queryOk
    }

    fun genresOf(list: List<OpenSourceApp>): List<String> =
        listOf(OS_ALL) + list.map { it.genre }.distinct().sorted()

    val selectedGenre = if (tab == OpenSourceTab.Games) gameGenre else appGenre
    val tabList = if (tab == OpenSourceTab.Games) gamesTab else appsTab
    val visible = tabList.filter { matchesFilters(it, selectedGenre) }
    val updates = apps.mapNotNull { app ->
        val release = releases[app.repo] ?: return@mapNotNull null
        val installed = installedTags[app.repo] ?: return@mapNotNull null
        if (release.tag.trimStart('v', 'V') != installed.trimStart('v', 'V')) app to release else null
    }
    val latest = apps.filter { releases[it.repo] != null }
        .sortedByDescending { releases[it.repo]?.publishedAt ?: "" }
    val popular = apps.filter { (releases[it.repo]?.stars ?: 0) > 0 }
        .sortedByDescending { releases[it.repo]?.stars ?: 0 }

    fun openCategory(type: String, genre: String) {
        tabIndex = if (type == OS_TYPE_GAME) OpenSourceTab.Games.ordinal else OpenSourceTab.Apps.ordinal
        if (type == OS_TYPE_GAME) gameGenre = genre else appGenre = genre
        query = ""
        scope.launch { listState.animateScrollToItem(0) }
    }

    fun startDownload(app: OpenSourceApp, target: OpenSourceRelease) {
        if (target.size > 0 && availableStorageBytes(context) < target.size + 256L * 1024L * 1024L) {
            message = "Not enough free space for ${app.name}. Free up space, then try again."
            error = true
            return
        }
        downloadingRepo = app.repo
        cancelFlag = false
        progressDone = 0L
        progressTotal = target.size
        message = "Downloading ${app.name}..."
        error = false
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val dest = File(context.cacheDir, "open-source/${sanitizeFileName(target.assetName)}")
                    downloadOpenSource(target, dest, { cancelFlag }) { done, total ->
                        progressDone = done
                        progressTotal = total
                    }
                }
            }
            result.onSuccess { file ->
                installedTags[app.repo] = target.tag
                val root = JSONObject()
                for ((repo, tag) in installedTags) root.put(repo, tag)
                context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                    .edit().putString("open_source_installed", root.toString()).apply()
                message = "Downloaded ${app.name}. Use Send to iDroid when it appears."
                onDownloaded(app, file, target.tag)
            }.onFailure {
                val canceled = it.message?.contains("cancel", ignoreCase = true) == true
                message = if (canceled) "Download canceled." else (it.message ?: "Download failed.")
                error = !canceled
            }
            downloadingRepo = ""
        }
    }

    fun cardFor(app: OpenSourceApp): @Composable () -> Unit = {
        OpenSourceCard(
            app = app,
            release = releases[app.repo],
            installedTag = installedTags[app.repo],
            downloading = downloadingRepo == app.repo,
            downloadBusy = downloadingRepo.isNotBlank(),
            progressDone = progressDone,
            progressTotal = progressTotal,
            horizontal = horizontal,
            onDownload = {
                val target = releases[app.repo]
                if (target != null) startDownload(app, target)
            },
            onCancel = { cancelFlag = true },
        )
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
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Open source",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = when (tab) {
                            OpenSourceTab.Apps -> "Developer-published open source apps. IPA Store downloads the latest file from each project's GitHub release."
                            OpenSourceTab.Games -> "Open source games and game emulators, published by their own developers on GitHub releases."
                            OpenSourceTab.Browse -> "Find open source builds by category, release date and popularity."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OpenSourceTab.entries.forEach { entry ->
                            FilterChip(
                                selected = tab == entry,
                                onClick = {
                                    tabIndex = entry.ordinal
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                                label = { Text(entry.label, maxLines = 1) },
                            )
                        }
                    }
                    if (tab != OpenSourceTab.Browse) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(if (tab == OpenSourceTab.Games) "Search open source games" else "Search open source apps")
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                        )
                    }
                }
            }

            if (tab != OpenSourceTab.Browse) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontal),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(genresOf(tabList), key = { "os-genre-$tab-$it" }) { genre ->
                            FilterChip(
                                selected = selectedGenre == genre,
                                onClick = {
                                    if (tab == OpenSourceTab.Games) gameGenre = genre else appGenre = genre
                                },
                                label = { Text(genre, maxLines = 1) },
                            )
                        }
                    }
                }
            }

            if (message.isNotBlank()) {
                item {
                    if (error) {
                        ErrorCard(title = "Open source download", message = message)
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Text(message, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            when (tab) {
                OpenSourceTab.Apps, OpenSourceTab.Games -> {
                    if (visible.isEmpty()) {
                        item {
                            Text(
                                text = if (tabList.isEmpty()) {
                                    "No open source entries here yet."
                                } else if (query.isNotBlank()) {
                                    "No open source entries match \"$query\"."
                                } else {
                                    "No open source entries in $selectedGenre yet."
                                },
                                modifier = Modifier.padding(horizontal = horizontal, vertical = 24.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(visible, key = { "os-${it.repo}" }) { app -> cardFor(app)() }
                }

                OpenSourceTab.Browse -> {
                    if (updates.isNotEmpty()) {
                        item {
                            FeedShelf(title = "Updates", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(updates, key = { "os-update-${it.first.repo}" }) { (app, release) ->
                                        FeedItemCard(
                                            name = app.name,
                                            subtitle = "v${installedTags[app.repo]} to v${release.tag.trimStart('v', 'V')}",
                                            artworkUrl = githubIcon(app.repo),
                                            onClick = { openCategory(app.type, app.genre) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (latest.isNotEmpty()) {
                        item {
                            FeedShelf(title = "Latest releases", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(latest, key = { "os-latest-${it.repo}" }) { app ->
                                        val release = releases[app.repo]
                                        FeedItemCard(
                                            name = app.name,
                                            subtitle = listOfNotNull(
                                                release?.tag?.takeIf { it.isNotBlank() }?.let { "v${it.trimStart('v', 'V')}" },
                                                app.genre,
                                            ).joinToString(" · "),
                                            artworkUrl = githubIcon(app.repo),
                                            onClick = { openCategory(app.type, app.genre) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (popular.isNotEmpty()) {
                        item {
                            FeedShelf(title = "Popular", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(popular, key = { "os-popular-${it.repo}" }) { app ->
                                        FeedItemCard(
                                            name = app.name,
                                            subtitle = listOfNotNull(
                                                starLabel(releases[app.repo]?.stars ?: 0).takeIf { it.isNotBlank() },
                                                app.genre,
                                            ).joinToString(" · "),
                                            artworkUrl = githubIcon(app.repo),
                                            onClick = { openCategory(app.type, app.genre) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (recentApps.isNotEmpty()) {
                        item {
                            FeedShelf(title = "Recently viewed", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(recentApps, key = { "os-recent-${it.id}" }) { app ->
                                        AppStoreCard(app = app, onClick = { onOpenApp(app) })
                                    }
                                }
                            }
                        }
                    }

                    if (idroidItems.isNotEmpty()) {
                        item {
                            FeedShelf(title = "On iDroid", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(idroidItems, key = { "os-idroid-${it.key}" }) { item ->
                                        FeedItemCard(
                                            name = item.name,
                                            subtitle = if (item.version.isBlank()) "Sent to iDroid" else "v${item.version} · Sent to iDroid",
                                            artworkUrl = item.artworkUrl,
                                            onClick = { onSendItem(item) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Browse by category",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Tap a category to see its entries with filters.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontal),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val categories = buildList {
                                genresOf(appsTab).filter { it != OS_ALL }.forEach { add(OS_TYPE_APP to it) }
                                genresOf(gamesTab).filter { it != OS_ALL }.forEach { add(OS_TYPE_GAME to it) }
                            }
                            items(categories, key = { "os-cat-${it.first}-${it.second}" }) { (type, genre) ->
                                val count = apps.count { it.type == type && it.genre == genre }
                                val label = if (type == OS_TYPE_GAME) "$genre · $count games" else "$genre · $count apps"
                                FilterChip(
                                    selected = false,
                                    onClick = { openCategory(type, genre) },
                                    label = { Text(label, maxLines = 1) },
                                )
                            }
                        }
                    }

                    item {
                        Text(
                            text = "All open source builds",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = horizontal),
                        )
                    }

                    items(apps.sortedBy { it.name }, key = { "os-all-${it.repo}" }) { app ->
                        cardFor(app)()
                    }
                }
            }

            item {
                Text(
                    text = "Only apps and games whose own developers publish an .ipa file are listed. No decrypted App Store copies are used.",
                    modifier = Modifier.padding(horizontal = horizontal, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OpenSourceCard(
    app: OpenSourceApp,
    release: OpenSourceRelease?,
    installedTag: String?,
    downloading: Boolean,
    downloadBusy: Boolean,
    progressDone: Long,
    progressTotal: Long,
    horizontal: androidx.compose.ui.unit.Dp,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(app.name.take(1), style = MaterialTheme.typography.titleLarge)
                    AsyncImage(
                        model = githubIcon(app.repo),
                        contentDescription = "${app.name} icon",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        app.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${app.developer} · ${app.license}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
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

            Text(
                text = "Genre: ${app.genre}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val details = buildString {
                if (release != null) {
                    append("v${release.tag}")
                    val date = releaseDateLabel(release.publishedAt)
                    if (date.isNotBlank()) append(" · $date")
                    if (release.size > 0) append(" · ${formatBytes(release.size)}")
                    if (release.stars > 0) append(" · ${starLabel(release.stars)}")
                    val installed = installedTag
                    if (installed != null) {
                        append(if (installed.trimStart('v', 'V') == release.tag.trimStart('v', 'V')) " · Downloaded" else " · Downloaded v$installed")
                    }
                } else {
                    append("Checking the latest GitHub release...")
                }
            }
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (downloading) {
                if (progressTotal > 0) {
                    LinearWavyProgressIndicator(
                        progress = { (progressDone.toFloat() / progressTotal).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "${formatBytes(progressDone)} / ${formatBytes(progressTotal)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        "${formatBytes(progressDone)} downloaded",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onCancel) {
                    Icon(painterResource(R.drawable.ic_cancel), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cancel")
                }
            } else {
                Button(
                    enabled = release != null && !downloadBusy,
                    onClick = onDownload,
                ) {
                    if (release == null) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (release == null) "Checking release" else "Download .ipa")
                }
            }
        }
    }
}

@Composable
private fun FeedShelf(
    title: String,
    horizontal: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = horizontal),
        )
        content()
    }
}

@Composable
private fun FeedItemCard(
    name: String,
    subtitle: String,
    artworkUrl: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
            if (artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = "$name icon",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
