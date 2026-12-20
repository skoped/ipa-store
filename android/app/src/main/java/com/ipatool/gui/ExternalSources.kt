package com.ipatool.gui

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A public IPA asset attached to a developer or project release. */
data class ExternalIpaRelease(
    val name: String,
    val version: String,
    val publisher: String,
    val source: String,
    val artworkUrl: String,
    val pageUrl: String,
    val downloadUrl: String,
)

private fun getJson(url: String): JSONObject {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 15000
        setRequestProperty("Accept", "application/vnd.github+json, application/json")
        setRequestProperty("User-Agent", "IPA-Store-Android")
    }
    try {
        if (connection.responseCode != 200) throw IllegalStateException("Source returned HTTP ${connection.responseCode}.")
        return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

private fun getJsonArray(url: String): JSONArray {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 15000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "IPA-Store-Android")
    }
    try {
        if (connection.responseCode != 200) throw IllegalStateException("Source returned HTTP ${connection.responseCode}.")
        return JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

/** Search public GitHub and GitLab projects, then include only IPA files in their releases. */
internal fun searchExternalIpas(term: String, country: String = "us"): List<ExternalIpaRelease> {
    val encoded = URLEncoder.encode(term.trim(), "UTF-8")
    val storefront = country.lowercase().takeIf { it.length == 2 } ?: "us"
    val found = ArrayList<ExternalIpaRelease>()
    val failures = ArrayList<String>()
    val appStoreArt = runCatching {
        val response = getJson("https://itunes.apple.com/search?term=$encoded&entity=software&limit=25&country=$storefront")
        val items = response.optJSONArray("results") ?: JSONArray()
        buildList {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                val name = item.optString("trackName")
                val artwork = item.optString("artworkUrl512").ifBlank { item.optString("artworkUrl100") }
                if (name.isNotBlank() && artwork.isNotBlank()) add(name to artwork)
            }
        }
    }.getOrDefault(emptyList())

    fun artworkFor(name: String, fallback: String): String {
        fun normalize(value: String) = value.lowercase().filter { it.isLetterOrDigit() }
        val normalizedName = normalize(name)
        val exact = appStoreArt.firstOrNull { normalize(it.first) == normalizedName }
        if (exact != null) return exact.second
        val near = appStoreArt.firstOrNull { (catalogName, _) ->
            val normalizedCatalogName = normalize(catalogName)
            val shorter = minOf(normalizedName.length, normalizedCatalogName.length)
            shorter >= 6 &&
                (normalizedName.startsWith(normalizedCatalogName) || normalizedCatalogName.startsWith(normalizedName)) &&
                shorter.toFloat() / maxOf(normalizedName.length, normalizedCatalogName.length) >= 0.8f
        }
        return near?.second ?: fallback
    }

    runCatching {
        val repos = getJson("https://api.github.com/search/repositories?q=$encoded+ipa&sort=updated&per_page=8")
            .optJSONArray("items") ?: JSONArray()
        for (index in 0 until repos.length()) {
            val repo = repos.getJSONObject(index)
            val releases = runCatching {
                getJsonArray("https://api.github.com/repos/${repo.optString("full_name")}/releases?per_page=3")
            }.getOrDefault(JSONArray())
            for (ri in 0 until releases.length()) {
                val release = releases.getJSONObject(ri)
                val assets = release.optJSONArray("assets") ?: JSONArray()
                for (ai in 0 until assets.length()) {
                    val asset = assets.getJSONObject(ai)
                    val file = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (file.endsWith(".ipa", true) && url.startsWith("https://")) {
                        found.add(ExternalIpaRelease(
                            name = repo.optString("name").ifBlank { file.removeSuffix(".ipa") },
                            version = release.optString("tag_name"),
                            publisher = repo.optJSONObject("owner")?.optString("login").orEmpty(),
                            source = "GitHub",
                            artworkUrl = artworkFor(
                                repo.optString("name").ifBlank { file.removeSuffix(".ipa") },
                                repo.optJSONObject("owner")?.optString("avatar_url").orEmpty(),
                            ),
                            pageUrl = release.optString("html_url"),
                            downloadUrl = url,
                        ))
                    }
                }
            }
        }
    }.onFailure { failures.add("GitHub: ${it.message}") }

    runCatching {
        val projects = getJsonArray("https://gitlab.com/api/v4/projects?search=$encoded&order_by=last_activity_at&per_page=8")
        for (index in 0 until projects.length()) {
            val project = projects.getJSONObject(index)
            val id = project.optLong("id")
            if (id <= 0) continue
            val releases = runCatching { getJsonArray("https://gitlab.com/api/v4/projects/$id/releases?per_page=3") }
                .getOrDefault(JSONArray())
            for (ri in 0 until releases.length()) {
                val release = releases.getJSONObject(ri)
                val links = release.optJSONObject("assets")?.optJSONArray("links") ?: JSONArray()
                for (ai in 0 until links.length()) {
                    val asset = links.getJSONObject(ai)
                    val file = asset.optString("name")
                    val url = asset.optString("direct_asset_url").ifBlank { asset.optString("url") }
                    if (file.endsWith(".ipa", true) && url.startsWith("https://")) {
                        found.add(ExternalIpaRelease(
                            name = project.optString("name").ifBlank { file.removeSuffix(".ipa") },
                            version = release.optString("tag_name"),
                            publisher = project.optString("path_with_namespace"),
                            source = "GitLab",
                            artworkUrl = artworkFor(
                                project.optString("name").ifBlank { file.removeSuffix(".ipa") },
                                project.optString("avatar_url"),
                            ),
                            pageUrl = release.optString("_links").ifBlank { project.optString("web_url") },
                            downloadUrl = url,
                        ))
                    }
                }
            }
        }
    }.onFailure { failures.add("GitLab: ${it.message}") }

    if (found.isEmpty() && failures.size == 2) throw IllegalStateException("Could not search GitHub or GitLab. Check your connection and try again.")
    return found.distinctBy { it.downloadUrl }.take(20)
}

internal fun downloadExternalIpa(
    release: ExternalIpaRelease,
    outputDir: File,
    onProgress: (Long, Long) -> Unit,
): File {
    val url = URL(release.downloadUrl)
    require(url.protocol == "https" && (url.host == "github.com" || url.host.endsWith(".githubusercontent.com") || url.host == "gitlab.com" || url.host.endsWith(".gitlab.com"))) {
        "This release uses an unsupported download host. Open the release page to check the publisher's download."
    }
    outputDir.mkdirs()
    val target = File(outputDir, "${sanitizeFileName(release.name)}_${sanitizeFileName(release.version.ifBlank { "external" })}.ipa")
    val temp = File(outputDir, target.name + ".part")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "IPA-Store-Android")
    }
    try {
        if (connection.responseCode != 200) throw IllegalStateException("Download returned HTTP ${connection.responseCode}.")
        val finalHost = connection.url.host
        require(finalHost == "github.com" || finalHost.endsWith(".githubusercontent.com") || finalHost == "gitlab.com" || finalHost.endsWith(".gitlab.com") || finalHost == "storage.googleapis.com") {
            "The release redirected to an unsupported download host. Open the release page to check the publisher's download."
        }
        val total = connection.contentLengthLong
        var done = 0L
        connection.inputStream.use { input ->
            temp.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    done += count
                    onProgress(done, total)
                }
            }
        }
        if (done == 0L) throw IllegalStateException("The release file was empty.")
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) temp.copyTo(target, overwrite = true)
        return target
    } catch (error: Exception) {
        temp.delete()
        throw error
    } finally {
        connection.disconnect()
    }
}
