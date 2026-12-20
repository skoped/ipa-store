package com.ipatool.gui

import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
)

data class OpenSourceRelease(
    val tag: String,
    val publishedAt: String,
    val size: Long,
    val url: String,
    val assetName: String,
)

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
    var query by rememberSaveable { mutableStateOf("") }
    var downloadingRepo by remember { mutableStateOf("") }
    var cancelFlag by remember { mutableStateOf(false) }
    var progressDone by remember { mutableStateOf(0L) }
    var progressTotal by remember { mutableStateOf(-1L) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val horizontal = if (wideScreen) 32.dp else 16.dp

    LaunchedEffect(Unit) {
        releases.putAll(cached)
        if (apps.isEmpty()) return@LaunchedEffect
        val fetched = withContext(Dispatchers.IO) {
            coroutineScope {
                apps.map { app ->
                    async {
                        app.repo to runCatching { fetchOpenSourceRelease(app) }.getOrNull()
                    }
                }.map { it.await() }
            }
        }
        for ((repo, release) in fetched) {
            if (release != null) releases[repo] = release
        }
        if (releases.isNotEmpty()) saveReleaseCache(context, releases)
    }

    val visible = apps.filter {
        query.isBlank() ||
            it.name.contains(query, ignoreCase = true) ||
            it.developer.contains(query, ignoreCase = true) ||
            it.description.contains(query, ignoreCase = true)
    }
    val updates = apps.mapNotNull { app ->
        val release = releases[app.repo] ?: return@mapNotNull null
        val installed = installedTags[app.repo] ?: return@mapNotNull null
        if (release.tag.trimStart('v', 'V') != installed.trimStart('v', 'V')) app to release else null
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
                        text = "Developer-published .ipa builds. IPA Store downloads the latest file from each project's GitHub release.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "App Store .ipa files are encrypted. iDroid only installs unencrypted builds from developers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search open source apps") },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                    )
                }
            }

            if (recentApps.isNotEmpty()) {
                item {
                    FeedShelf(
                        title = "Recently viewed",
                        horizontal = horizontal,
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(recentApps, key = { it.id }) { app ->
                                AppStoreCard(app = app, onClick = { onOpenApp(app) })
                            }
                        }
                    }
                }
            }

            if (idroidItems.isNotEmpty()) {
                item {
                    FeedShelf(
                        title = "On iDroid",
                        horizontal = horizontal,
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(idroidItems, key = { it.key }) { item ->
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

            if (updates.isNotEmpty()) {
                item {
                    FeedShelf(
                        title = "Updates",
                        horizontal = horizontal,
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(updates, key = { it.first.repo }) { (app, release) ->
                                FeedItemCard(
                                    name = app.name,
                                    subtitle = "v${installedTags[app.repo]} → v${release.tag.trimStart('v', 'V')}",
                                    artworkUrl = "https://github.com/${app.repo.substringBefore('/')}.png?size=120",
                                    onClick = { query = app.name },
                                )
                            }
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

            if (visible.isEmpty()) {
                item {
                    Text(
                        text = "No open source apps match \"$query\".",
                        modifier = Modifier.padding(horizontal = horizontal, vertical = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(visible, key = { it.repo }) { app ->
                val release = releases[app.repo]
                val downloading = downloadingRepo == app.repo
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
                                    model = "https://github.com/${app.repo.substringBefore('/')}.png?size=120",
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

                        val details = buildString {
                            if (release != null) {
                                append("v${release.tag}")
                                if (release.publishedAt.isNotBlank()) {
                                    val date = runCatching {
                                        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                                        val parsed = parser.parse(release.publishedAt)
                                        SimpleDateFormat("d MMM yyyy", Locale.US).format(parsed ?: Date())
                                    }.getOrDefault(release.publishedAt.take(10))
                                    append(" · $date")
                                }
                                if (release.size > 0) append(" · ${formatBytes(release.size)}")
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
                            OutlinedButton(onClick = { cancelFlag = true }) {
                                Icon(painterResource(R.drawable.ic_cancel), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel")
                            }
                        } else {
                            Button(
                                enabled = release != null && downloadingRepo.isBlank(),
                                onClick = {
                                    val target = release ?: return@Button
                                    if (target.size > 0 && availableStorageBytes(context) < target.size + 256L * 1024L * 1024L) {
                                        message = "Not enough free space for ${app.name}. Free up space, then try again."
                                        error = true
                                        return@Button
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
                                },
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

            item {
                Text(
                    text = "Only apps whose own developers publish an .ipa file are listed. No decrypted App Store copies are used.",
                    modifier = Modifier.padding(horizontal = horizontal, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
