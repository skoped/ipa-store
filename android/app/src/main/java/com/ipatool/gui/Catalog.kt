package com.ipatool.gui

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class CatalogGenre(val label: String, val id: Int)

data class CatalogPage(
    val apps: List<AppItem>,
    val nextOffset: Int,
    val done: Boolean,
)

data class CatalogState(
    val apps: List<AppItem> = emptyList(),
    val nextOffset: Int = 0,
    val done: Boolean = false,
    val loading: Boolean = false,
    val error: String = "",
)

internal val APP_GENRES = listOf(
    CatalogGenre("All", 36),
    CatalogGenre("Business", 6000),
    CatalogGenre("Developer Tools", 6026),
    CatalogGenre("Education", 6017),
    CatalogGenre("Entertainment", 6016),
    CatalogGenre("Finance", 6015),
    CatalogGenre("Food & Drink", 6023),
    CatalogGenre("Graphics & Design", 6027),
    CatalogGenre("Health & Fitness", 6013),
    CatalogGenre("Lifestyle", 6012),
    CatalogGenre("Magazines & Newspapers", 6021),
    CatalogGenre("Medical", 6020),
    CatalogGenre("Music", 6011),
    CatalogGenre("Navigation", 6010),
    CatalogGenre("News", 6009),
    CatalogGenre("Photo & Video", 6008),
    CatalogGenre("Productivity", 6007),
    CatalogGenre("Reference", 6006),
    CatalogGenre("Shopping", 6024),
    CatalogGenre("Social Networking", 6005),
    CatalogGenre("Sports", 6004),
    CatalogGenre("Travel", 6003),
    CatalogGenre("Utilities", 6002),
    CatalogGenre("Weather", 6001),
    CatalogGenre("Books", 6018),
)

internal val GAME_GENRES = listOf(
    CatalogGenre("All", 6014),
    CatalogGenre("Action", 7001),
    CatalogGenre("Adventure", 7002),
    CatalogGenre("Board", 7004),
    CatalogGenre("Card", 7005),
    CatalogGenre("Casino", 7006),
    CatalogGenre("Casual", 7003),
    CatalogGenre("Family", 7009),
    CatalogGenre("Music", 7011),
    CatalogGenre("Puzzle", 7012),
    CatalogGenre("Racing", 7013),
    CatalogGenre("Role Playing", 7014),
    CatalogGenre("Simulation", 7015),
    CatalogGenre("Sports", 7016),
    CatalogGenre("Strategy", 7017),
    CatalogGenre("Trivia", 7018),
    CatalogGenre("Word", 7019),
)

// The App Store web charts expose up to 200 ids for the free chart and 200 for
// the paid chart. The page gives the full id list before the cards are shown,
// so the app can page through it and ask for details only for the visible page.
private const val CATALOG_PAGE_SIZE = 50

class CatalogRepository {
    val states = mutableStateMapOf<String, CatalogState>()
    private val ids = HashMap<String, List<Long>>()
    private val details = HashMap<Long, AppItem>()

    fun key(kind: String, genreId: Int, country: String): String =
        "$kind|$genreId|${country.lowercase(Locale.US)}"

    fun state(key: String): CatalogState = states[key] ?: CatalogState()

    suspend fun load(
        key: String,
        kind: String,
        genreId: Int,
        country: String,
        reset: Boolean = false,
    ) {
        val current = if (reset) CatalogState() else state(key)
        if (current.loading || (!reset && current.done)) return
        states[key] = current.copy(loading = true, error = "")
        val result = runCatching {
            withContext(Dispatchers.IO) {
                fetchPage(key, kind, genreId, country, current.nextOffset)
            }
        }
        val page = result.getOrNull()
        if (page == null) {
            states[key] = current.copy(
                loading = false,
                error = friendlyAppleError(result.exceptionOrNull()?.message ?: "Could not load this genre."),
            )
            return
        }
        val merged = LinkedHashMap<Long, AppItem>()
        for (app in current.apps) merged[app.id] = app
        for (app in page.apps) merged[app.id] = app
        states[key] = CatalogState(
            apps = merged.values.toList(),
            nextOffset = page.nextOffset,
            done = page.done,
            loading = false,
            error = "",
        )
    }

    private fun fetchPage(
        key: String,
        kind: String,
        genreId: Int,
        country: String,
        offset: Int,
    ): CatalogPage {
        val allIds = ids.getOrPut(key) {
            fetchCatalogIds(kind, genreId, country)
        }
        if (offset >= allIds.size) {
            return CatalogPage(emptyList(), allIds.size, true)
        }
        val pageIds = allIds.subList(offset, minOf(offset + CATALOG_PAGE_SIZE, allIds.size))
        val apps = fetchDetails(pageIds, country)
        return CatalogPage(
            apps = apps,
            nextOffset = offset + pageIds.size,
            done = offset + pageIds.size >= allIds.size,
        )
    }

    /* Apple moved the chart pages to /<cc>/iphone/charts/<genreId>. Genre 36 is
       All Apps and genre 6014 is All Games, so the app no longer needs a
       separate URL per section. The older addresses stay as a fallback in
       case Apple redirects or moves the page again. */
    private fun chartUrls(kind: String, genreId: Int, cc: String): List<String> {
        val section = if (kind == "games") "games" else "apps"
        return listOf(
            "https://apps.apple.com/$cc/iphone/charts/$genreId",
            "https://apps.apple.com/$cc/charts/iphone/$section/$genreId",
            "https://apps.apple.com/$cc/charts/iphone/$section",
        )
    }

    private fun fetchCatalogIds(kind: String, genreId: Int, country: String): List<Long> {
        val cc = country.lowercase(Locale.US).takeIf { it.length == 2 } ?: "us"
        var html = ""
        var lastError: Exception? = null
        for (url in chartUrls(kind, genreId, cc)) {
            try {
                html = getText(url)
                break
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (html.isBlank()) {
            throw lastError ?: IllegalStateException("The App Store returned an empty chart.")
        }
        val start = html.indexOf("id=\"serialized-server-data\"")
        if (start < 0) throw IllegalStateException("The App Store chart page could not be read. Apple may have changed it.")
        val open = html.indexOf('>', start)
        val close = html.indexOf("</script>", open)
        if (open < 0 || close < 0) throw IllegalStateException("The App Store chart page could not be read. Apple may have changed it.")
        val root = JSONObject(html.substring(open + 1, close))
        val data = root.optJSONArray("data") ?: throw IllegalStateException("The App Store chart page has no chart data. Apple may have changed it.")
        val result = LinkedHashSet<Long>()
        for (i in 0 until data.length()) {
            val segments = data.getJSONObject(i).optJSONObject("data")?.optJSONArray("segments") ?: continue
            for (j in 0 until segments.length()) {
                val segment = segments.getJSONObject(j)
                val shelves = segment.optJSONArray("shelves") ?: continue
                for (k in 0 until shelves.length()) {
                    val items = shelves.getJSONObject(k).optJSONArray("items") ?: continue
                    for (m in 0 until items.length()) {
                        val id = items.getJSONObject(m).optString("adamId").toLongOrNull()
                        if (id != null) result.add(id)
                    }
                }
                val remaining = segment.optJSONObject("nextPage")?.optJSONArray("remainingContent")
                if (remaining != null) {
                    for (m in 0 until remaining.length()) {
                        val id = remaining.getJSONObject(m).optString("id").toLongOrNull()
                        if (id != null) result.add(id)
                    }
                }
            }
        }
        return result.toList()
    }

    private fun fetchDetails(pageIds: List<Long>, country: String): List<AppItem> {
        val needed = pageIds.filter { details[it] == null }
        if (needed.isNotEmpty()) {
            val cc = country.lowercase(Locale.US).takeIf { it.length == 2 } ?: "us"
            for (chunk in needed.chunked(100)) {
                val idList = chunk.joinToString(",")
                val endpoint = "https://itunes.apple.com/lookup?id=$idList&country=$cc&entity=software"
                val body = getText(endpoint)
                val results = JSONObject(body).optJSONArray("results") ?: continue
                for (i in 0 until results.length()) {
                    val item = results.getJSONObject(i)
                    val app = parseCatalogApp(item)
                    if (app.id > 0) details[app.id] = app
                }
            }
        }
        return pageIds.mapNotNull { details[it] }
    }

    private fun parseCatalogApp(item: JSONObject): AppItem {
        val id = item.optLong("trackId", 0L)
        return AppItem(
            id = id,
            bundleId = item.optString("bundleId"),
            name = item.optString("trackName").ifBlank { "App Store app" },
            artistName = item.optString("artistName"),
            version = item.optString("version"),
            price = item.optDouble("price", 0.0),
            artworkUrl = upgradeArtwork(
                item.optString("artworkUrl512").ifBlank { item.optString("artworkUrl100") }
            ),
        )
    }

    private fun getText(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 25000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) IPA-Store")
            setRequestProperty("Accept", "text/html,application/json")
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        }
        try {
            val code = connection.responseCode
            if (code == 404) {
                throw IllegalStateException("The App Store has no chart at this link (HTTP 404). Pick another genre, or try again later.")
            }
            if (code != 200) throw IllegalStateException("App Store returned HTTP $code.")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
