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

