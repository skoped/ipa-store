package com.ipatool.gui

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class AppDetail(
    val description: String = "",
    val rating: Double = 0.0,
    val ratingCount: Long = 0L,
    val sizeBytes: Long = 0L,
    val version: String = "",
    val releaseNotes: String = "",
    val screenshots: List<String> = emptyList(),
    val trackViewUrl: String = "",
    val genre: String = "",
    val formattedPrice: String = "",
    val minimumOsVersion: String = "",
    val artworkUrl: String = "",
) {
    val isLoaded: Boolean get() = description.isNotBlank() || ratingCount > 0 || screenshots.isNotEmpty() || version.isNotBlank()
}

internal fun fetchAppDetail(
    appId: Long,
    bundleId: String,
    country: String,
): AppDetail {
    val cc = country.lowercase(Locale.US).takeIf { it.length == 2 } ?: "us"
    val query = when {
        appId > 0 -> "id=$appId"
        bundleId.isNotBlank() -> "bundleId=${URLEncoder.encode(bundleId, "UTF-8")}"
        else -> return AppDetail()
    }
    val endpoint = "https://itunes.apple.com/lookup?$query&country=$cc&entity=software"
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 15000
        setRequestProperty("User-Agent", "IPA-Tool-Android")
        setRequestProperty("Accept", "application/json")
    }
    try {
        val code = connection.responseCode
        if (code != 200) throw IllegalStateException("App Store returned HTTP $code.")
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val results = JSONObject(body).optJSONArray("results")
        if (results == null || results.length() == 0) return AppDetail()
        val item = results.getJSONObject(0)

        val screenshots = ArrayList<String>()
        val phone = item.optJSONArray("screenshotUrls")
        if (phone != null) {
            for (i in 0 until phone.length()) {
                phone.optString(i).takeIf { it.isNotBlank() }?.let { screenshots.add(upgradeScreenshot(it)) }
            }
        }
        if (screenshots.isEmpty()) {
            val ipad = item.optJSONArray("ipadScreenshotUrls")
            if (ipad != null) {
                for (i in 0 until ipad.length()) {
                    ipad.optString(i).takeIf { it.isNotBlank() }?.let { screenshots.add(upgradeScreenshot(it)) }
                }
            }
        }

        return AppDetail(
            description = item.optString("description"),
            rating = item.optDouble("averageUserRating", 0.0),
            ratingCount = item.optLong("userRatingCount", 0L),
            sizeBytes = item.optString("fileSizeBytes").toLongOrNull() ?: 0L,
            version = item.optString("version"),
            releaseNotes = item.optString("releaseNotes"),
            screenshots = screenshots,
            trackViewUrl = item.optString("trackViewUrl"),
            genre = item.optString("primaryGenreName"),
            formattedPrice = item.optString("formattedPrice"),
            minimumOsVersion = item.optString("minimumOsVersion"),
            artworkUrl = upgradeArtwork(item.optString("artworkUrl512").ifBlank { item.optString("artworkUrl100") }),
        )
    } finally {
        connection.disconnect()
    }
}

internal fun extractAppStoreId(text: String): Long? {
    val value = text.trim()
    if (value.isEmpty()) return null
    val urlMatch = Regex("""(?:apps\.apple\.com|itunes\.apple\.com)/[^\s]*?/id(\d{6,})""", RegexOption.IGNORE_CASE)
        .find(value)
    if (urlMatch != null) return urlMatch.groupValues[1].toLongOrNull()
    val bare = Regex("""^(?:id)?(\d{6,})$""", RegexOption.IGNORE_CASE).matchEntire(value)
    return bare?.groupValues?.get(1)?.toLongOrNull()
}

internal fun fetchStoreApp(appId: Long, country: String): AppItem? {
    if (appId <= 0) return null
    val cc = country.lowercase(Locale.US).takeIf { it.length == 2 } ?: "us"
    val endpoint = "https://itunes.apple.com/lookup?id=$appId&country=$cc&entity=software"
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 15000
        setRequestProperty("User-Agent", "IPA-Tool-Android")
        setRequestProperty("Accept", "application/json")
    }
    try {
        if (connection.responseCode != 200) return null
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val results = JSONObject(body).optJSONArray("results") ?: return null
        if (results.length() == 0) return null
        val item = results.getJSONObject(0)
        val id = item.optLong("trackId", 0L)
        if (id <= 0L) return null
        return AppItem(
            id = id,
            bundleId = item.optString("bundleId"),
            name = item.optString("trackName").ifBlank { "App Store app" },
            artistName = item.optString("artistName"),
            version = item.optString("version"),
            price = item.optDouble("price", 0.0),
            artworkUrl = upgradeArtwork(item.optString("artworkUrl512").ifBlank { item.optString("artworkUrl100") }),
        )
    } finally {
        connection.disconnect()
    }
}

internal fun upgradeArtwork(url: String): String {
    if (url.isBlank()) return ""
    return url.replace("100x100", "400x400").replace("200x200", "400x400")
}

internal fun upgradeScreenshot(url: String): String =
    url.replace("/320x480bb.", "/600x900bb.").replace("/320x480.", "/600x900.")

internal fun fetchLatestAppVersion(id: Long, bundleId: String, country: String): String {
    if (id <= 0 && bundleId.isBlank()) return ""
    return runCatching { fetchAppDetail(id, bundleId, country).version }.getOrDefault("")
}

internal fun isVersionNewer(candidate: String, current: String): Boolean {
    if (candidate.isBlank() || current.isBlank()) return false
    return isNewerVersion(candidate, current)
}
