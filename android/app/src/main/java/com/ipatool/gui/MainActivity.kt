@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.ipatool.gui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ipatool.gui.mobile.Mobile
import com.ipatool.gui.mobile.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppItem(
    val id: Long,
    val bundleId: String,
    val name: String,
    val artistName: String,
    val version: String,
    val price: Double,
    val artworkUrl: String,
    val externalVersionID: String = "",
)

data class Shelf(
    val title: String,
    val apps: List<AppItem>,
)

data class UpdateInfo(
    val tag: String,
    val url: String,
)

internal const val RELEASES_API = "https://api.github.com/repos/skoped/ipa-store/releases/latest"
internal const val UPDATE_ASSET = "app-debug.apk"

class MainActivity : ComponentActivity() {
    private val shortcutAction = mutableStateOf<String?>(null)
    private val sharedText = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        shortcutAction.value = shortcutFromIntent(intent)
        sharedText.value = sharedTextFromIntent(intent)

        val stateDir = File(filesDir, "state")
        val assetsCacheDir = File(cacheDir, "ipatool-cache")
        val outputDir = File(getExternalFilesDir(null) ?: filesDir, "downloads")

        val initError = runCatching {
            Mobile.init(
                stateDir.absolutePath,
                assetsCacheDir.absolutePath,
                applicationInfo.nativeLibraryDir,
            )
        }.exceptionOrNull()

        setContent {
            val context = LocalContext.current
            val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
            var themeMode by remember { mutableStateOf(prefs.getString("theme_mode", "system") ?: "system") }
            var dynamicColor by remember { mutableStateOf(prefs.getBoolean("dynamic_color", true)) }
            var appStoreEnabled by remember { mutableStateOf(prefs.getBoolean("app_store_enabled", false)) }
            var autoSendEnabled by remember { mutableStateOf(prefs.getBoolean("auto_send_idroid", false)) }
            var wifiOnlyDownloads by remember { mutableStateOf(prefs.getBoolean("wifi_only_downloads", false)) }

            IpaToolTheme(themeMode = themeMode, dynamicColor = dynamicColor) {
                AppScreen(
                    initError = initError,
                    outputDir = outputDir,
                    themeMode = themeMode,
                    onThemeModeChange = { mode ->
                        themeMode = mode
                        prefs.edit().putString("theme_mode", mode).apply()
                    },
                    dynamicColor = dynamicColor,
                    onDynamicColorChange = { enabled ->
                        dynamicColor = enabled
                        prefs.edit().putBoolean("dynamic_color", enabled).apply()
                    },
                    appStoreEnabled = appStoreEnabled,
                    onAppStoreEnabledChange = { enabled ->
                        appStoreEnabled = enabled
                        prefs.edit().putBoolean("app_store_enabled", enabled).apply()
                    },
                    autoSendEnabled = autoSendEnabled,
                    onAutoSendEnabledChange = { enabled ->
                        autoSendEnabled = enabled
                        prefs.edit().putBoolean("auto_send_idroid", enabled).apply()
                    },
                    wifiOnlyDownloads = wifiOnlyDownloads,
                    onWifiOnlyDownloadsChange = { enabled ->
                        wifiOnlyDownloads = enabled
                        prefs.edit().putBoolean("wifi_only_downloads", enabled).apply()
                    },
                    pendingShortcut = shortcutAction.value,
                    onShortcutHandled = { shortcutAction.value = null },
                    pendingSharedText = sharedText.value,
                    onSharedHandled = { sharedText.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shortcutAction.value = shortcutFromIntent(intent)
        sharedText.value = sharedTextFromIntent(intent)
    }

    private fun shortcutFromIntent(intent: Intent?): String? = when (intent?.action) {
        "com.ipatool.gui.SHORTCUT_SEARCH" -> "search"
        "com.ipatool.gui.SHORTCUT_LIBRARY" -> "library"
        else -> null
    }

    private fun sharedTextFromIntent(intent: Intent?): String? = when (intent?.action) {
        Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
        Intent.ACTION_VIEW -> intent.dataString
        else -> null
    }
}

@Composable
internal fun IpaToolTheme(
    themeMode: String,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val darkTheme = when (themeMode.lowercase()) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            content()
        }
    }
}

internal fun formatBytes(value: Long): String {
    if (value < 1024) return "$value B"
    val units = arrayOf("KB", "MB", "GB")
    var size = value.toDouble()
    var unit = -1
    while (size >= 1024 && unit < units.lastIndex) {
        size /= 1024
        unit++
    }
    return String.format("%.1f %s", size, units[unit])
}

internal fun priceLabel(app: AppItem): String =
    if (app.price > 0) String.format("$%.2f", app.price) else "Free"

internal fun gravatarUrl(email: String): String {
    val address = email.trim().lowercase()
    if (address.isEmpty()) return ""
    val hash = MessageDigest.getInstance("MD5")
        .digest(address.toByteArray())
        .joinToString("") { "%02x".format(it) }
    return "https://www.gravatar.com/avatar/$hash?d=404&s=200"
}

internal fun parseApp(item: JSONObject): AppItem = AppItem(
    id = item.optLong("id"),
    bundleId = item.optString("bundleId"),
    name = item.optString("name"),
    artistName = item.optString("artistName"),
    version = item.optString("version"),
    price = item.optDouble("price", 0.0),
    artworkUrl = item.optString("artworkUrl"),
)

internal fun parseShelves(json: String): List<Shelf> {
    val array = JSONArray(json)
    val shelves = ArrayList<Shelf>(array.length())
    for (i in 0 until array.length()) {
        val obj = array.getJSONObject(i)
        val appsArray = obj.optJSONArray("apps") ?: JSONArray()
        val apps = ArrayList<AppItem>(appsArray.length())
        for (j in 0 until appsArray.length()) {
            apps.add(parseApp(appsArray.getJSONObject(j)))
        }
        if (apps.isNotEmpty()) {
            shelves.add(Shelf(title = obj.optString("title"), apps = apps))
        }
    }
    return shelves
}

internal fun friendlyAppleError(raw: String): String {
    val lower = raw.lowercase()
    val network = lower.contains("i/o timeout") || lower.contains("no such host") ||
        lower.contains("connection refused") || lower.contains("network is unreachable") ||
        lower.contains("connect:") || lower.contains("tls handshake") ||
        lower.contains("server misbehaving") || lower.contains("context deadline")
    return if (network) {
        "Cannot reach Apple's servers. Check your network or VPN.\n$raw"
    } else {
        raw
    }
}

internal fun isNewerVersion(candidate: String, current: String): Boolean {
    fun parts(value: String): List<Int> =
        value.trim().trimStart('v', 'V').split('.', '-').mapNotNull { it.toIntOrNull() }

    val a = parts(candidate)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

internal fun fetchLatestRelease(): UpdateInfo {
    val connection = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 15000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "IPA-Store-Android")
    }
    try {
        val code = connection.responseCode
        if (code != 200) throw IllegalStateException("GitHub returned HTTP $code.")
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val obj = JSONObject(body)
        val tag = obj.optString("tag_name")
        val assets = obj.optJSONArray("assets") ?: JSONArray()
        var url = ""
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name") == UPDATE_ASSET) {
                url = asset.optString("browser_download_url")
                break
            }
        }
        if (tag.isBlank() || url.isBlank()) {
            throw IllegalStateException("The latest release has no APK file.")
        }
        return UpdateInfo(tag = tag, url = url)
    } finally {
        connection.disconnect()
    }
}

internal fun downloadUpdateApk(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
    dest.parentFile?.mkdirs()
    val temp = File(dest.parentFile, dest.name + ".part")
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 30000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "IPA-Store-Android")
    }
    try {
        val code = connection.responseCode
        if (code != 200) throw IllegalStateException("Download returned HTTP $code.")
        val total = connection.contentLengthLong
        var done = 0L
        connection.inputStream.use { input ->
            temp.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    done += read
                    onProgress(done, total)
                }
            }
        }
        if (dest.exists()) dest.delete()
        if (!temp.renameTo(dest)) {
            temp.copyTo(dest, overwrite = true)
            temp.delete()
        }
    } finally {
        connection.disconnect()
    }
}

internal fun installUpdateApk(context: Context, file: File): String? {
    if (!file.exists()) {
        return "The update file is missing. Download it again."
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                )
            )
        }
        return "Allow installs from IPA Store, then tap Install update again."
    }
    return runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        null
    }.getOrElse { it.message ?: "Could not open the installer." }
}

@Composable
internal fun AppScreen(
    initError: Throwable?,
    outputDir: File,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    appStoreEnabled: Boolean,
    onAppStoreEnabledChange: (Boolean) -> Unit,
    autoSendEnabled: Boolean,
    onAutoSendEnabledChange: (Boolean) -> Unit,
    wifiOnlyDownloads: Boolean,
    onWifiOnlyDownloadsChange: (Boolean) -> Unit,
    pendingShortcut: String?,
    onShortcutHandled: () -> Unit,
    pendingSharedText: String?,
    onSharedHandled: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val pageStateHolder = rememberSaveableStateHolder()
    val catalogRepository = remember { CatalogRepository() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val wideScreen = LocalConfiguration.current.screenWidthDp >= 700
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "0.8.0"
    }

    var page by rememberSaveable {
        val stored = prefs.getInt("last_tab", 0)
        val safe = if (stored == 2) 3 else stored.coerceIn(0, 4)
        mutableStateOf(if (appStoreEnabled) safe else 4)
    }
    var appGenre by rememberSaveable { mutableStateOf(APP_GENRES.first().id) }
    var gameGenre by rememberSaveable { mutableStateOf(GAME_GENRES.first().id) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var settingsTab by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf(prefs.getString("last_query", "") ?: "") }
    var libraryQuery by rememberSaveable { mutableStateOf("") }
    var focusSearchTick by remember { mutableIntStateOf(0) }

    var accountName by remember { mutableStateOf("") }
    var accountEmail by remember { mutableStateOf("") }
    val accounts = remember { mutableStateListOf<SavedAccount>() }
    var appCountry by remember { mutableStateOf(prefs.getString("app_country", "us") ?: "us") }
    var chartCountry by remember { mutableStateOf(prefs.getString("chart_country", "") ?: "") }

    var authBusy by remember { mutableStateOf(false) }
    var authMessage by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var authCode by remember { mutableStateOf("") }
    var needs2fa by remember { mutableStateOf(false) }
    var showAddAccount by rememberSaveable { mutableStateOf(false) }

    var searching by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var searchMessage by remember { mutableStateOf("") }
    var searchError by remember { mutableStateOf(false) }
    val results = remember { mutableStateListOf<AppItem>() }

    val searchHistory = remember {
        mutableStateListOf<String>().apply {
            val raw = prefs.getString("search_history", "") ?: ""
            if (raw.isNotBlank()) {
                runCatching {
                    val array = JSONArray(raw)
                    for (i in 0 until array.length()) add(array.optString(i))
                }
            }
        }
    }

    val shelvesByPage = remember { mutableStateMapOf<Int, List<Shelf>>() }
    val pageLoading = remember { mutableStateMapOf<Int, Boolean>() }
    val pageErrors = remember { mutableStateMapOf<Int, String>() }

    var library by remember { mutableStateOf(loadLibrary(prefs)) }
    val latestVersions = remember { mutableStateMapOf<Long, String>() }
    val recentApps = remember {
        mutableStateListOf<AppItem>().apply {
            val raw = prefs.getString("recent_apps", "") ?: ""
            if (raw.isNotBlank()) {
                runCatching {
                    val array = JSONArray(raw)
                    for (i in 0 until array.length()) add(parseApp(array.getJSONObject(i)))
                }
            }
        }
    }
    val sentNames = remember {
        mutableStateListOf<String>().apply {
            val raw = prefs.getString("idroid_sent_names", "") ?: ""
            if (raw.isNotBlank()) {
                runCatching {
                    val array = JSONArray(raw)
                    for (i in 0 until array.length()) add(array.optString(i))
                }
            }
        }
    }
    var saveFolder by remember { mutableStateOf(currentSaveFolder(prefs)) }
    var folderError by remember { mutableStateOf("") }

    var selectedApp by remember { mutableStateOf<AppItem?>(null) }
    val licenseBusy = remember { mutableStateMapOf<String, Boolean>() }
    val licenseResults = remember { mutableStateMapOf<String, Pair<String, Boolean>>() }

    val downloadQueue = remember { mutableStateListOf<AppItem>() }
    var currentDownload by remember { mutableStateOf<AppItem?>(null) }
    var progressDone by remember { mutableLongStateOf(0L) }
    var progressTotal by remember { mutableLongStateOf(-1L) }
    var downloadMessage by remember { mutableStateOf("") }
    var downloadStage by remember { mutableStateOf("") }
    var downloadError by remember { mutableStateOf(false) }
    var lastDownloadAppId by remember { mutableLongStateOf(-1L) }
    var lastFinished by remember { mutableStateOf<LibraryItem?>(null) }

    var updateAvailable by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgressDone by remember { mutableLongStateOf(0L) }
    var updateProgressTotal by remember { mutableLongStateOf(-1L) }
    var updateReadyPath by remember { mutableStateOf("") }
    var updateMessage by remember { mutableStateOf("") }

    var autoUpdateEnabled by remember { mutableStateOf(prefs.getBoolean("auto_update_enabled", false)) }
    var autoUpdateAllowMobile by remember { mutableStateOf(prefs.getBoolean("auto_update_mobile", false)) }
    var autoUpdateChecking by remember { mutableStateOf(false) }
    var autoUpdateLastCheck by remember { mutableLongStateOf(prefs.getLong("auto_update_last_check", 0L)) }
    val autoUpdateStatus = remember {
        mutableStateListOf<String>().apply {
            val raw = prefs.getString("auto_update_status", "") ?: ""
            if (raw.isNotBlank()) {
                runCatching {
                    val array = JSONArray(raw)
                    for (i in 0 until array.length()) add(array.optString(i))
                }
            }
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    LaunchedEffect(page) { prefs.edit().putInt("last_tab", page).apply() }
    LaunchedEffect(query) { prefs.edit().putString("last_query", query).apply() }

    fun appKey(app: AppItem): String = "${app.id}|${app.bundleId}"

    fun cacheKey(target: Int): String =
        "charts_v1_${target}_${chartCountry.ifBlank { appCountry.ifBlank { "us" } }.lowercase()}"

    fun resolvedCountry(): String = chartCountry.ifBlank { appCountry.ifBlank { "us" } }

    fun saveSearchHistory() {
        prefs.edit().putString("search_history", JSONArray(searchHistory).toString()).apply()
    }

    fun recordSearch(term: String) {
        searchHistory.removeAll { it.equals(term, ignoreCase = true) }
        searchHistory.add(0, term)
        while (searchHistory.size > 12) searchHistory.removeAt(searchHistory.lastIndex)
        saveSearchHistory()
    }

    fun clearSearchHistory() {
        searchHistory.clear()
        saveSearchHistory()
    }

    fun buildSeeds(): String {
        val array = JSONArray()
        val seen = mutableSetOf<String>()
        fun add(value: String) {
            val term = value.trim()
            if (term.length < 2 || array.length() >= 4) return
            val key = term.lowercase()
            if (seen.add(key)) array.put(term)
        }
        searchHistory.take(2).forEach(::add)
        library.sortedByDescending { it.downloadedAt }.take(2).forEach { add(it.name) }
        searchHistory.drop(2).forEach(::add)
        library.sortedByDescending { it.downloadedAt }.drop(2).forEach { add(it.name) }
        return array.toString()
    }

    fun saveAutoUpdateStatus() {
        prefs.edit().putString("auto_update_status", JSONArray(autoUpdateStatus).toString()).apply()
    }

    fun addAutoUpdateStatus(line: String) {
        autoUpdateStatus.add(0, line)
        while (autoUpdateStatus.size > 12) autoUpdateStatus.removeAt(autoUpdateStatus.lastIndex)
        saveAutoUpdateStatus()
    }

    suspend fun reloadAccountState() {
        val infoJson = runCatching { withContext(Dispatchers.IO) { Mobile.accountInfo() } }.getOrNull()
        if (!infoJson.isNullOrBlank()) {
            val obj = runCatching { JSONObject(infoJson) }.getOrNull()
            accountName = obj?.optString("name") ?: ""
            accountEmail = obj?.optString("email") ?: ""
        } else {
            accountName = ""
            accountEmail = ""
        }

        val accountsJson = runCatching { withContext(Dispatchers.IO) { Mobile.listAccounts() } }.getOrNull()
        val parsedAccounts = ArrayList<SavedAccount>()
        if (!accountsJson.isNullOrBlank()) {
            runCatching {
                val array = JSONArray(accountsJson)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    parsedAccounts.add(
                        SavedAccount(
                            name = obj.optString("name"),
                            email = obj.optString("email"),
                            storeFront = obj.optString("storeFront"),
                        )
                    )
                }
            }
        }
        accounts.clear()
        accounts.addAll(parsedAccounts)

        val code = runCatching { withContext(Dispatchers.IO) { Mobile.countryCode() } }.getOrNull()
        if (!code.isNullOrBlank() && code.length == 2) {
            appCountry = code.lowercase()
            prefs.edit().putString("app_country", appCountry).apply()
        }
    }

    fun refreshAccount() {
        scope.launch { reloadAccountState() }
    }

    fun refreshLatestVersions() {
        val snapshot = library.filter { it.id > 0 }
        if (snapshot.isEmpty()) return
        val country = resolvedCountry()
        scope.launch {
            val fetched = runCatching {
                withContext(Dispatchers.IO) {
                    coroutineScope {
                        snapshot.map { item ->
                            async { item.id to fetchLatestAppVersion(item.id, item.bundleId, country) }
                        }.awaitAll()
                    }
                }
            }.getOrDefault(emptyList())
            for ((id, version) in fetched) {
                if (version.isNotBlank()) latestVersions[id] = version
            }
        }
    }

    fun loadRecommendations(target: Int) {
        if (!appStoreEnabled || target !in 0..2) return
        if (pageLoading[target] == true) return
        pageLoading[target] = true
        val key = when (target) {
            1 -> "apps"
            2 -> "games"
            else -> "browse"
        }
        val seeds = buildSeeds()
        val country = chartCountry
        scope.launch {
            val result = runCatching {
                withTimeout(45_000) {
                    withContext(Dispatchers.IO) { Mobile.recommendationsFor(key, country, seeds) }
                }
            }
            result.onSuccess { json ->
                val parsed = runCatching { parseShelves(json) }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) {
                    shelvesByPage[target] = parsed
                    prefs.edit().putString(cacheKey(target), json).apply()
                }
                pageErrors.remove(target)
            }.onFailure {
                pageErrors[target] = it.message ?: "Could not load App Store charts."
            }
            pageLoading[target] = false
        }
    }

    fun cancelActiveDownload() {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Mobile.cancelDownload() } }
        }
    }

    fun rememberRecent(app: AppItem) {
        if (app.id <= 0) return
        recentApps.removeAll { it.id == app.id }
        recentApps.add(0, app)
        while (recentApps.size > 12) recentApps.removeAt(recentApps.lastIndex)
        val array = JSONArray()
        for (item in recentApps) {
            array.put(JSONObject().apply {
                put("id", item.id)
                put("bundleId", item.bundleId)
                put("name", item.name)
                put("artistName", item.artistName)
                put("version", item.version)
                put("price", item.price)
                put("artworkUrl", item.artworkUrl)
            })
        }
        prefs.edit().putString("recent_apps", array.toString()).apply()
    }

    fun markSent(item: LibraryItem) {
        if (sentNames.any { it.equals(item.name, ignoreCase = true) }) return
        sentNames.add(item.name)
        prefs.edit().putString("idroid_sent_names", JSONArray(sentNames).toString()).apply()
    }

    fun removeQueued(app: AppItem) {
        val removed = downloadQueue.removeAll { it.id == app.id && it.bundleId == app.bundleId }
        if (removed) Toast.makeText(context, "${app.name} removed from the queue.", Toast.LENGTH_SHORT).show()
    }

    fun pumpDownloads() {
        if (currentDownload != null) return
        val next = downloadQueue.removeFirstOrNull() ?: return
        currentDownload = next
        lastDownloadAppId = next.id
        progressDone = 0L
        progressTotal = -1L
        downloadStage = "Contacting Apple…"
        downloadMessage = downloadStage
        downloadError = false

        scope.launch {
            delay(1800)
            if (currentDownload?.id == next.id && progressDone == 0L && downloadStage == "Contacting Apple…") {
                downloadStage = "Checking license…"
                downloadMessage = downloadStage
            }
            val listener = Progress { done, total ->
                mainHandler.post {
                    if (currentDownload?.id == next.id) {
                        progressDone = done
                        progressTotal = total
                        if (done > 0 && downloadStage != "Downloading…") {
                            downloadStage = "Downloading…"
                            downloadMessage = downloadStage
                        }
                    }
                }
            }
            val result = runCatching {
                val path = withContext(Dispatchers.IO) {
                    if (next.externalVersionID.isNotBlank()) {
                        Mobile.downloadVersion(
                            next.id,
                            next.bundleId,
                            next.externalVersionID,
                            outputDir.absolutePath,
                            true,
                            listener,
                        )
                    } else {
                        Mobile.download(next.id, next.bundleId, outputDir.absolutePath, true, listener)
                    }
                }
                val version = next.version.ifBlank {
                    withContext(Dispatchers.IO) {
                        fetchLatestAppVersion(next.id, next.bundleId, resolvedCountry())
                    }
                }
                val namedApp = next.copy(version = version)
                val outcome = withContext(Dispatchers.IO) {
                    saveIpaToChosenFolder(context, prefs, File(path), ipaFileName(namedApp))
                }
                val size = withContext(Dispatchers.IO) {
                    runCatching { File(path).length() }.getOrDefault(0L)
                }
                val pinned = library.firstOrNull { it.id == next.id }?.pinned == true
                val item = LibraryItem(
                    id = next.id,
                    bundleId = next.bundleId,
                    name = next.name,
                    artistName = next.artistName,
                    version = version,
                    artworkUrl = next.artworkUrl,
                    location = outcome.location,
                    isUri = outcome.isUri,
                    sizeBytes = size,
                    downloadedAt = System.currentTimeMillis(),
                    pinned = pinned,
                )
                Triple(item, outcome.error, path)
            }
            result.onSuccess { triple ->
                val item = triple.first
                val saveError = triple.second
                library = library.filterNot { it.location == item.location } + item
                saveLibrary(prefs, library)
                lastFinished = item
                lastDownloadAppId = next.id
                downloadStage = ""
                val autoSent = prefs.getBoolean("auto_send_idroid", false)
                if (autoSent) {
                    sendLibraryItem(context, item)
                    markSent(item)
                }
                if (saveError != null) {
                    downloadMessage = saveError
                    downloadError = true
                    folderError = saveError
                    notifyDownloadFinished(
                        context,
                        "Download finished",
                        "${next.name} is saved in app storage. $saveError",
                        item,
                    )
                } else {
                    downloadMessage = "Saved ${next.name}." + if (autoSent) " Sent to iDroid." else ""
                    downloadError = false
                    notifyDownloadFinished(
                        context,
                        "Download finished",
                        "${next.name} is ready. Tap to open IPA Store.",
                        item,
                    )
                }
                refreshLatestVersions()
            }.onFailure { error ->
                lastDownloadAppId = next.id
                val raw = error.message ?: "Download failed."
                val canceled = raw.contains("cancel", ignoreCase = true)
                downloadStage = ""
                downloadMessage = if (canceled) "Download canceled." else friendlyAppleError(raw)
                downloadError = !canceled
            }
            currentDownload = null
            pumpDownloads()
        }
    }

    fun enqueueDownload(app: AppItem) {
        if (!appStoreEnabled) {
            Toast.makeText(context, "Turn on App Store in Settings first.", Toast.LENGTH_SHORT).show()
            return
        }
        if (accountEmail.isEmpty()) {
            Toast.makeText(context, "Sign in first.", Toast.LENGTH_SHORT).show()
            return
        }
        if (wifiOnlyDownloads && !isOnWifi(context)) {
            Toast.makeText(context, "Wi-Fi only downloads are on. Connect to Wi-Fi first.", Toast.LENGTH_LONG).show()
            return
        }
        if (currentDownload?.id == app.id || downloadQueue.any { it.id == app.id }) return
        downloadQueue.add(app)
        pumpDownloads()
    }

    fun togglePin(item: LibraryItem) {
        library = library.map {
            if (it.key == item.key) it.copy(pinned = !it.pinned) else it
        }
        saveLibrary(prefs, library)
    }

    fun deleteLibraryItems(items: List<LibraryItem>) {
        if (items.isEmpty()) return
        val keys = items.map { it.key }.toSet()
        val removed = items.filter { deleteLibraryItem(context, it) }
        val removedKeys = removed.map { it.key }.toSet()
        library = library.filterNot { it.key in removedKeys }
        saveLibrary(prefs, library)
        refreshLatestVersions()
        val failed = keys.size - removedKeys.size
        val message = if (failed > 0) {
            "Deleted ${removed.size} file(s). $failed file(s) could not be deleted."
        } else {
            "Deleted ${removed.size} file(s)."
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun redownload(item: LibraryItem) {
        if (item.id <= 0) return
        scope.launch {
            val country = resolvedCountry()
            val discovered = withContext(Dispatchers.IO) {
                fetchLatestAppVersion(item.id, item.bundleId, country)
            }
            val version = discovered.ifBlank { latestVersions[item.id] ?: item.version }
            val app = item.toAppItem().copy(version = version)
            if (currentDownload?.id == app.id || downloadQueue.any { it.id == app.id }) {
                Toast.makeText(context, "${item.name} is already downloading.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            enqueueDownload(app)
            Toast.makeText(context, "${item.name} added to the download queue.", Toast.LENGTH_SHORT).show()
        }
    }

    fun openApp(app: AppItem) {
        rememberRecent(app)
        selectedApp = app
        if (currentDownload?.id != app.id) {
            lastDownloadAppId = -1L
            downloadMessage = ""
            downloadError = false
        }
    }

    fun getLicense(app: AppItem) {
        if (accountEmail.isEmpty()) {
            Toast.makeText(context, "Sign in first.", Toast.LENGTH_SHORT).show()
            return
        }
        val key = appKey(app)
        if (licenseBusy[key] == true) return
        licenseBusy[key] = true
        licenseResults[key] = "" to false
        scope.launch {
            val result = runCatching {
                withTimeout(60_000) {
                    withContext(Dispatchers.IO) { Mobile.getLicense(app.id, app.bundleId) }
                }
            }
            result.onSuccess {
                licenseResults[key] = "License added. You can download this app now." to false
            }.onFailure {
                val raw = it.message ?: "Could not get a free license."
                licenseResults[key] = (if (raw.contains("timed out", ignoreCase = true)) {
                    "Cannot reach Apple's servers. Apple did not answer in time. Check your network or VPN, then try again.\n$raw"
                } else {
                    friendlyAppleError(raw)
                }) to true
            }
            licenseBusy[key] = false
        }
    }

    fun openStoreAppById(appId: Long, sourceText: String) {
        if (!appStoreEnabled) {
            Toast.makeText(context, "Turn on App Store in Settings to open App Store links.", Toast.LENGTH_SHORT).show()
            return
        }
        searching = true
        searchError = false
        searchMessage = "Opening the App Store page…"
        scope.launch {
            val result = runCatching {
                withTimeout(20_000) {
                    withContext(Dispatchers.IO) { fetchStoreApp(appId, resolvedCountry()) }
                }
            }
            val app = result.getOrNull()
            searching = false
            if (app == null) {
                searchMessage = "This link is not an app. Paste an App Store app link or app id."
                searchError = true
                Toast.makeText(context, searchMessage, Toast.LENGTH_LONG).show()
            } else {
                query = sourceText.trim()
                searchActive = false
                searchMessage = ""
                searchError = false
                showSettings = false
                openApp(app)
            }
        }
    }

    fun search(termOverride: String? = null) {
        val term = (termOverride ?: query).trim()
        if (!appStoreEnabled) {
            Toast.makeText(context, "Turn on App Store in Settings to search.", Toast.LENGTH_SHORT).show()
            return
        }
        val linkedId = extractAppStoreId(term)
        if (linkedId != null) {
            openStoreAppById(linkedId, term)
            return
        }
        if (term.isEmpty() || searching) return
        if (accountEmail.isEmpty()) {
            Toast.makeText(context, "Sign in first to search the App Store.", Toast.LENGTH_SHORT).show()
            return
        }
        query = term
        searching = true
        searchActive = true
        searchError = false
        searchMessage = "Searching..."
        recordSearch(term)
        scope.launch {
            val result = runCatching {
                withTimeout(45_000) {
                    withContext(Dispatchers.IO) { Mobile.search(term, 15) }
                }
            }
            result.onSuccess { json ->
                val array = JSONArray(json)
                results.clear()
                for (i in 0 until array.length()) {
                    results.add(parseApp(array.getJSONObject(i)))
                }
                searchMessage = if (results.isEmpty()) "No apps found." else "${results.size} apps found."
                searchError = false
            }.onFailure {
                results.clear()
                searchMessage = friendlyAppleError(it.message ?: "Search failed.")
                searchError = true
            }
            searching = false
        }
    }

    fun clearSearch() {
        query = ""
        searchActive = false
        searchMessage = ""
        searchError = false
        results.clear()
    }

    fun checkForUpdates(silent: Boolean) {
        if (updateChecking || updateDownloading) return
        updateChecking = true
        if (!silent) updateMessage = "Checking GitHub for a new version..."
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { fetchLatestRelease() }
            }
            result.onSuccess { info ->
                if (isNewerVersion(info.tag, versionName)) {
                    updateAvailable = info
                    updateMessage = "Version ${info.tag} is available."
                } else {
                    updateAvailable = null
                    updateMessage = "You have the latest version."
                }
            }.onFailure {
                if (!silent) updateMessage = it.message ?: "Could not check for updates."
            }
            updateChecking = false
        }
    }

    fun startUpdateDownload() {
        val info = updateAvailable ?: return
        if (updateDownloading) return
        updateDownloading = true
        updateProgressDone = 0L
        updateProgressTotal = -1L
        updateReadyPath = ""
        updateMessage = "Downloading ${info.tag}..."
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val dest = File(context.cacheDir, "updates/app-update.apk")
                    downloadUpdateApk(info.url, dest) { done, total ->
                        mainHandler.post {
                            updateProgressDone = done
                            updateProgressTotal = total
                        }
                    }
                    dest
                }
            }
            result.onSuccess { file ->
                updateReadyPath = file.absolutePath
                updateMessage = "Downloaded ${info.tag}. Tap Install update. Your Apple ID and settings stay."
            }.onFailure {
                updateMessage = it.message ?: "Update download failed."
            }
            updateDownloading = false
        }
    }

    fun startUpdateInstall() {
        val path = updateReadyPath
        if (path.isEmpty()) return
        val error = installUpdateApk(context, File(path))
        if (error != null) {
            updateMessage = error
            if (!File(path).exists()) updateReadyPath = ""
        }
    }

    fun runAutoUpdate(manual: Boolean) {
        if (autoUpdateChecking) return
        if (!manual && !autoUpdateEnabled) return
        val checkOnly = !autoUpdateEnabled
        if (!checkOnly && !autoUpdateAllowMobile && !isOnWifi(context)) {
            addAutoUpdateStatus("Waiting for Wi-Fi. Auto-updates download only on Wi-Fi.")
            return
        }
        val snapshot = library.filter { it.id > 0 }
        autoUpdateChecking = true
        scope.launch {
            val started = System.currentTimeMillis()
            if (snapshot.isEmpty()) {
                autoUpdateLastCheck = started
                prefs.edit().putLong("auto_update_last_check", started).apply()
                addAutoUpdateStatus("No downloaded apps to check.")
                autoUpdateChecking = false
                return@launch
            }
            val country = resolvedCountry()
            var found = 0
            var downloaded = 0
            var failed = 0
            for (item in snapshot) {
                val latest = runCatching {
                    withContext(Dispatchers.IO) { fetchLatestAppVersion(item.id, item.bundleId, country) }
                }.getOrNull() ?: ""
                if (latest.isBlank()) {
                    failed++
                    addAutoUpdateStatus("${item.name}: could not check the App Store version.")
                    continue
                }
                latestVersions[item.id] = latest
                if (!isVersionNewer(latest, item.version)) continue
                found++
                if (checkOnly) {
                    addAutoUpdateStatus("Update available: ${item.name} v$latest (auto-update is off).")
                    continue
                }
                addAutoUpdateStatus("Downloading update for ${item.name} to v$latest...")
                val result = runCatching {
                    val updatedApp = item.toAppItem().copy(version = latest)
                    val path = withContext(Dispatchers.IO) {
                        Mobile.download(item.id, item.bundleId, outputDir.absolutePath, true, null)
                    }
                    val outcome = withContext(Dispatchers.IO) {
                        saveIpaToChosenFolder(context, prefs, File(path), ipaFileName(updatedApp))
                    }
                    val size = withContext(Dispatchers.IO) {
                        runCatching { File(path).length() }.getOrDefault(item.sizeBytes)
                    }
                    val updated = item.copy(
                        version = latest,
                        location = outcome.location,
                        isUri = outcome.isUri,
                        sizeBytes = size,
                        downloadedAt = System.currentTimeMillis(),
                    )
                    Triple(updated, outcome.error, path)
                }
                result.onSuccess { triple ->
                    val updated = triple.first
                    val saveError = triple.second
                    library = library.filterNot { it.id == item.id || it.location == updated.location } + updated
                    saveLibrary(prefs, library)
                    lastFinished = updated
                    downloaded++
                    if (saveError != null) {
                        folderError = saveError
                        addAutoUpdateStatus("Updated ${item.name} to v$latest, but the chosen folder failed: $saveError")
                        notifyDownloadFinished(
                            context,
                            "Auto-update finished",
                            "${item.name} updated to v$latest in app storage. $saveError",
                            updated,
                        )
                    } else {
                        addAutoUpdateStatus("Updated ${item.name} to v$latest.")
                        notifyDownloadFinished(
                            context,
                            "Auto-update finished",
                            "${item.name} updated to v$latest.",
                            updated,
                        )
                    }
                }.onFailure { error ->
                    failed++
                    val raw = error.message ?: "download failed"
                    addAutoUpdateStatus("Could not update ${item.name}: $raw")
                    notifyDownloadFinished(context, "Auto-update failed", "${item.name}: $raw", null)
                }
            }
            autoUpdateLastCheck = System.currentTimeMillis()
            prefs.edit().putLong("auto_update_last_check", autoUpdateLastCheck).apply()
            val summary = when {
                found == 0 && failed == 0 -> "Library is up to date."
                checkOnly -> "Check complete. $found update(s) available."
                else -> "Check complete. $found update(s), $downloaded downloaded, $failed failed."
            }
            addAutoUpdateStatus(summary)
            autoUpdateChecking = false
            refreshLatestVersions()
        }
    }

    fun chooseFolder(uri: Uri) {
        val saved = persistSaveFolder(context, prefs, uri)
        if (saved == null) {
            saveFolder = currentSaveFolder(prefs)
            folderError = "Could not get write access to that folder. Pick another folder."
            return
        }
        val probeError = runCatching {
            val resolver = context.contentResolver
            val treeId = DocumentsContract.getTreeDocumentId(uri)
            val parentDoc = DocumentsContract.buildDocumentUriUsingTree(uri, treeId)
            val probe = DocumentsContract.createDocument(
                resolver,
                parentDoc,
                "application/octet-stream",
                "ipatool_write_test.tmp",
            ) ?: throw IOException("The folder did not allow a new file.")
            runCatching { DocumentsContract.deleteDocument(resolver, probe) }
        }.exceptionOrNull()
        if (probeError != null) {
            clearSaveFolder(prefs)
            saveFolder = currentSaveFolder(prefs)
            folderError = "Could not write to this folder: ${probeError.message ?: "permission denied"}. Pick another folder."
        } else {
            saveFolder = saved
            folderError = ""
            Toast.makeText(context, "New downloads will be saved in ${saved.name}.", Toast.LENGTH_SHORT).show()
        }
    }

    fun useDefaultFolder() {
        clearSaveFolder(prefs)
        saveFolder = currentSaveFolder(prefs)
        folderError = ""
    }

    fun signIn() {
        if (authBusy) return
        if (email.isBlank() || password.isBlank()) {
            authMessage = "Enter your Apple ID and password."
            authError = true
            return
        }
        authBusy = true
        authError = false
        authMessage = if (needs2fa) {
            "Checking the 2FA code..."
        } else {
            "Signing in. The first sign-in can take several minutes while Apple's signing runtime downloads."
        }
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { Mobile.login(email.trim(), password, authCode.trim()) }
            }
            result.onSuccess { json ->
                val obj = JSONObject(json)
                if (obj.optString("status") == "2fa_required") {
                    needs2fa = true
                    authMessage = "Enter the 6-digit code from your Apple device, then tap Verify code."
                    authError = false
                } else {
                    needs2fa = false
                    authCode = ""
                    password = ""
                    showAddAccount = false
                    reloadAccountState()
                    authMessage = "Signed in. ${accountEmail.ifBlank { email.trim() }} is saved on this phone."
                    authError = false
                    results.clear()
                    searchActive = false
                    searchMessage = ""
                    searchError = false
                    shelvesByPage.clear()
                    pageErrors.clear()
                    loadRecommendations(page)
                    refreshLatestVersions()
                }
            }.onFailure {
                authMessage = it.message ?: "Sign-in failed."
                authError = true
            }
            authBusy = false
        }
    }

    fun signOut() {
        if (authBusy) return
        authBusy = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Mobile.cancelDownload() } }
            runCatching { withContext(Dispatchers.IO) { Mobile.logout() } }
            downloadQueue.clear()
            currentDownload = null
            accountName = ""
            accountEmail = ""
            results.clear()
            searchActive = false
            searchMessage = ""
            searchError = false
            selectedApp = null
            lastFinished = null
            showAddAccount = false
            downloadMessage = ""
            downloadError = false
            authMessage = "Signed out. Downloaded .ipa files stay in your library."
            authError = false
            reloadAccountState()
            shelvesByPage.clear()
            pageErrors.clear()
            loadRecommendations(page)
            authBusy = false
        }
    }

    fun switchAccount(targetEmail: String) {
        if (authBusy) return
        authBusy = true
        authMessage = "Switching Apple ID..."
        authError = false
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { Mobile.switchAccount(targetEmail) }
            }
            result.onSuccess {
                reloadAccountState()
                authMessage = "Switched to ${accountEmail.ifBlank { targetEmail }}."
                authError = false
                showAddAccount = false
                shelvesByPage.clear()
                pageErrors.clear()
                loadRecommendations(page)
                refreshLatestVersions()
            }.onFailure {
                authMessage = it.message ?: "Could not switch Apple ID."
                authError = true
            }
            authBusy = false
        }
    }

    fun removeAccount(targetEmail: String) {
        if (authBusy) return
        val wasActive = targetEmail.equals(accountEmail, ignoreCase = true)
        authBusy = true
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { Mobile.removeAccount(targetEmail) }
            }
            result.onSuccess {
                reloadAccountState()
                authMessage = "Removed saved Apple ID $targetEmail."
                authError = false
                if (wasActive) {
                    selectedApp = null
                    results.clear()
                    searchActive = false
                    shelvesByPage.clear()
                    pageErrors.clear()
                    loadRecommendations(page)
                }
            }.onFailure {
                authMessage = it.message ?: "Could not remove the Apple ID."
                authError = true
            }
            authBusy = false
        }
    }

    // Load the saved library and scan the default download folder once.
    LaunchedEffect(appStoreEnabled) {
        if (!appStoreEnabled && page in 0..2) page = 4
    }

    LaunchedEffect(Unit) {
        if (initError == null) {
            val scanned = scanDefaultDownloads(context, outputDir, library)
            if (scanned.isNotEmpty()) {
                library = library + scanned
                saveLibrary(prefs, library)
            }
            if (appStoreEnabled) {
                refreshAccount()
                refreshLatestVersions()
            }
            checkForUpdates(silent = true)
            if (appStoreEnabled && autoUpdateEnabled) runAutoUpdate(manual = false)
        }
    }

    LaunchedEffect(chartCountry, appCountry, appStoreEnabled) {
        if (initError == null && appStoreEnabled) {
            for (target in 0..2) {
                val raw = prefs.getString(cacheKey(target), null)
                if (!raw.isNullOrBlank()) {
                    runCatching { parseShelves(raw) }.getOrNull()?.let {
                        if (it.isNotEmpty() && pageLoading[target] != true) shelvesByPage[target] = it
                    }
                }
            }
            pageErrors.clear()
            loadRecommendations(page)
        }
    }

    LaunchedEffect(pendingSharedText) {
        val text = pendingSharedText ?: return@LaunchedEffect
        val appId = extractAppStoreId(text)
        if (appId == null) {
            Toast.makeText(context, "This share is not an App Store app link.", Toast.LENGTH_LONG).show()
        } else {
            openStoreAppById(appId, text)
        }
        onSharedHandled()
    }

    LaunchedEffect(pendingShortcut) {
        when (pendingShortcut) {
            "search" -> {
                page = if (appStoreEnabled) 0 else 4
                showSettings = false
                selectedApp = null
                focusSearchTick++
                onShortcutHandled()
            }

            "library" -> {
                page = 3
                showSettings = false
                selectedApp = null
                onShortcutHandled()
            }
        }
    }

    LaunchedEffect(page, showSettings, selectedApp, appStoreEnabled) {
        if (initError == null && appStoreEnabled && selectedApp == null && !showSettings &&
            page in 0..2 && shelvesByPage[page] == null && pageErrors[page] == null && pageLoading[page] != true
        ) {
            loadRecommendations(page)
        }
    }

    LaunchedEffect(autoUpdateEnabled) {
        if (autoUpdateEnabled) {
            while (true) {
                delay(6L * 60L * 60L * 1000L)
                runAutoUpdate(manual = false)
            }
        }
    }

    fun changePage(target: Int) {
        page = if (target == 2) 3 else target
    }

    fun openSettings(tab: Int) {
        settingsTab = tab
        showSettings = true
    }

    BackHandler(enabled = selectedApp != null || showSettings) {
        when {
            selectedApp != null -> selectedApp = null
            showSettings -> showSettings = false
        }
    }

    fun saveOpenSource(app: OpenSourceApp, file: File, tag: String) {
        scope.launch {
            val item = withContext(Dispatchers.IO) {
                val version = tag.trimStart('v', 'V')
                val named = AppItem(0L, "", app.name, app.developer, version, 0.0, "https://github.com/${app.repo.substringBefore('/')}.png?size=120")
                val outcome = saveIpaToChosenFolder(context, prefs, file, ipaFileName(named))
                val size = runCatching { File(outcome.location).length() }.getOrDefault(file.length())
                LibraryItem(
                    id = 0L,
                    bundleId = "",
                    name = app.name,
                    artistName = app.developer,
                    version = version,
                    artworkUrl = named.artworkUrl,
                    location = outcome.location,
                    isUri = outcome.isUri,
                    sizeBytes = size,
                    downloadedAt = System.currentTimeMillis(),
                    pinned = false,
                )
            }
            library = library.filterNot { it.name.equals(item.name, ignoreCase = true) } + item
            saveLibrary(prefs, library)
            lastFinished = item
            notifyDownloadFinished(context, "Open source download finished", "${app.name} is ready. Send it to iDroid.", item)
        }
    }

    val selectedAppSafe = selectedApp
    val savedForSelected = selectedAppSafe?.let { app ->
        library.firstOrNull {
            (app.id > 0 && it.id == app.id) ||
                (app.bundleId.isNotBlank() && it.bundleId == app.bundleId) ||
                (app.id == 0L && it.name.equals(app.name, ignoreCase = true))
        }
    }

    when {
        initError != null -> InitError(initError, Modifier.fillMaxSize().statusBarsPadding())

        selectedAppSafe != null -> {
            val key = appKey(selectedAppSafe)
            val isDownloading = currentDownload?.id == selectedAppSafe.id
            val isQueued = downloadQueue.any { it.id == selectedAppSafe.id && it.bundleId == selectedAppSafe.bundleId }
            AppPage(
                app = selectedAppSafe,
                country = resolvedCountry(),
                signedIn = accountEmail.isNotEmpty(),
                savedItem = savedForSelected,
                downloading = isDownloading,
                queued = isQueued,
                progressDone = if (isDownloading) progressDone else 0L,
                progressTotal = if (isDownloading) progressTotal else -1L,
                canCancel = isDownloading,
                downloadMessage = if (lastDownloadAppId == selectedAppSafe.id) downloadMessage else "",
                downloadError = downloadError,
                licenseBusy = licenseBusy[key] == true,
                licenseMessage = licenseResults[key]?.first ?: "",
                licenseError = licenseResults[key]?.second ?: false,
                wideScreen = wideScreen,
                onBack = { selectedApp = null },
                onDownload = { enqueueDownload(selectedAppSafe) },
                onDownloadVersion = { version ->
                    val chosen = selectedAppSafe.copy(
                        version = version.version,
                        externalVersionID = version.externalVersionID,
                    )
                    enqueueDownload(chosen)
                },
                onCancelDownload = { cancelActiveDownload() },
                onCancelQueued = { removeQueued(selectedAppSafe) },
                onGetLicense = { getLicense(selectedAppSafe) },
                onSend = { item ->
                    sendLibraryItem(context, item)
                    markSent(item)
                },
                onPinToggle = { savedForSelected?.let { togglePin(it) } },
                onOpenAccount = {
                    selectedApp = null
                    openSettings(2)
                },
            )
        }

        showSettings -> SettingsScreen(
            tab = settingsTab,
            onTabChange = { settingsTab = it },
            onClose = { showSettings = false },
            themeMode = themeMode,
            onThemeModeChange = onThemeModeChange,
            dynamicColor = dynamicColor,
            onDynamicColorChange = onDynamicColorChange,
            appStoreEnabled = appStoreEnabled,
            onAppStoreEnabledChange = onAppStoreEnabledChange,
            autoSendEnabled = autoSendEnabled,
            onAutoSendEnabledChange = onAutoSendEnabledChange,
            wifiOnlyDownloads = wifiOnlyDownloads,
            onWifiOnlyDownloadsChange = onWifiOnlyDownloadsChange,
            saveFolder = saveFolder,
            folderError = folderError,
            onChooseFolder = { uri -> chooseFolder(uri) },
            onUseDefaultFolder = { useDefaultFolder() },
            chartCountry = chartCountry,
            appCountry = appCountry,
            onChartCountryChange = { code ->
                chartCountry = code
                prefs.edit().putString("chart_country", code).apply()
            },
            versionName = versionName,
            updateAvailable = updateAvailable,
            updateChecking = updateChecking,
            updateDownloading = updateDownloading,
            updateProgressDone = updateProgressDone,
            updateProgressTotal = updateProgressTotal,
            updateReady = updateReadyPath.isNotEmpty(),
            updateMessage = updateMessage,
            onCheckUpdate = { checkForUpdates(silent = false) },
            onDownloadUpdate = { startUpdateDownload() },
            onInstallUpdate = { startUpdateInstall() },
            signedIn = accountEmail.isNotEmpty(),
            accountName = accountName,
            accountEmail = accountEmail,
            accounts = accounts,
            onSwitchAccount = { target -> switchAccount(target) },
            onRemoveAccount = { target -> removeAccount(target) },
            showAddAccount = showAddAccount,
            onShowAddAccountChange = { showAddAccount = it },
            email = email,
            onEmailChange = { email = it },
            password = password,
            onPasswordChange = { password = it },
            authCode = authCode,
            onAuthCodeChange = { authCode = it.filter { ch -> ch.isDigit() }.take(6) },
            needs2fa = needs2fa,
            authBusy = authBusy,
            authMessage = authMessage,
            authError = authError,
            onSignIn = { signIn() },
            onSignOut = { signOut() },
            autoUpdateEnabled = autoUpdateEnabled,
            onAutoUpdateEnabledChange = { enabled ->
                autoUpdateEnabled = enabled
                prefs.edit().putBoolean("auto_update_enabled", enabled).apply()
                if (enabled) runAutoUpdate(manual = false)
            },
            autoUpdateAllowMobile = autoUpdateAllowMobile,
            onAutoUpdateAllowMobileChange = { allowed ->
                autoUpdateAllowMobile = allowed
                prefs.edit().putBoolean("auto_update_mobile", allowed).apply()
            },
            autoUpdateChecking = autoUpdateChecking,
            autoUpdateLastCheck = autoUpdateLastCheck,
            autoUpdateStatus = autoUpdateStatus.toList(),
            onAutoUpdateNow = { runAutoUpdate(manual = true) },
        )

        else -> Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            AnimatedContent(
                targetState = page,
                modifier = if (wideScreen) {
                    Modifier.fillMaxSize().padding(start = 100.dp)
                } else {
                    Modifier.fillMaxSize()
                },
                transitionSpec = {
                    if (targetState > initialState) {
                        (fadeIn(spring(dampingRatio = 0.9f, stiffness = 700f)) + slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 12 }) togetherWith
                            (fadeOut(spring(dampingRatio = 0.9f, stiffness = 800f)) + slideOutHorizontally(spring(dampingRatio = 0.9f, stiffness = 800f)) { -it / 12 })
                    } else {
                        (fadeIn(spring(dampingRatio = 0.9f, stiffness = 700f)) + slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 700f)) { -it / 12 }) togetherWith
                            (fadeOut(spring(dampingRatio = 0.9f, stiffness = 800f)) + slideOutHorizontally(spring(dampingRatio = 0.9f, stiffness = 800f)) { it / 12 })
                    }
                },
                label = "mainPages",
            ) { currentPage ->
                pageStateHolder.SaveableStateProvider("page-$currentPage") {
                when (currentPage) {
                    0, 1 -> CatalogScreen(
                        title = if (currentPage == 0) "Apps" else "Games",
                        kind = if (currentPage == 0) "apps" else "games",
                        genres = if (currentPage == 0) APP_GENRES else GAME_GENRES,
                        selectedGenre = if (currentPage == 0) appGenre else gameGenre,
                        onGenreSelected = { id ->
                            if (currentPage == 0) appGenre = id else gameGenre = id
                        },
                        country = resolvedCountry(),
                        repository = catalogRepository,
                        signedIn = accountEmail.isNotEmpty(),
                        query = query,
                        onQueryChange = { value ->
                            query = value
                            if (value.isBlank()) {
                                searchActive = false
                                searchMessage = ""
                                searchError = false
                                results.clear()
                            }
                        },
                        searching = searching,
                        searchActive = searchActive,
                        searchMessage = searchMessage,
                        searchError = searchError,
                        onSearch = { term -> search(term) },
                        onClearSearch = { clearSearch() },
                        results = results,
                        onAppClick = { openApp(it) },
                        onOpenAccount = { openSettings(2) },
                        focusSearchTick = focusSearchTick,
                    )

                    2, 3 -> LibraryPage(
                        items = library,
                        latestVersions = latestVersions,
                        query = libraryQuery,
                        onQueryChange = { libraryQuery = it },
                        wideScreen = wideScreen,
                        onOpenItem = { item -> openApp(item.toAppItem()) },
                        onPinToggle = { item -> togglePin(item) },
                        onRedownload = { item -> redownload(item) },
                        onSend = { item ->
                            sendLibraryItem(context, item)
                            markSent(item)
                        },
                        onSendSelected = { items ->
                            sendLibraryItems(context, items)
                            items.forEach { markSent(it) }
                        },
                        onDeleteSelected = { items -> deleteLibraryItems(items) },
                        onExport = { items ->
                            shareText(context, "IPA Store library", exportLibraryText(items))
                        },
                    )

                    4 -> OpenSourcePage(
                        wideScreen = wideScreen,
                        recentApps = if (appStoreEnabled) recentApps.toList() else emptyList(),
                        idroidItems = library.filter { item ->
                            sentNames.any { it.equals(item.name, ignoreCase = true) }
                        },
                        onOpenApp = { app -> openApp(app) },
                        onSendItem = { item ->
                            sendLibraryItem(context, item)
                            markSent(item)
                        },
                        onDownloaded = { app, file, tag -> saveOpenSource(app, file, tag) },
                    )

                    else -> CatalogScreen(
                        title = "Apps",
                        kind = "apps",
                        genres = APP_GENRES,
                        selectedGenre = appGenre,
                        onGenreSelected = { appGenre = it },
                        country = resolvedCountry(),
                        repository = catalogRepository,
                        signedIn = accountEmail.isNotEmpty(),
                        query = query,
                        onQueryChange = { query = it },
                        searching = searching,
                        searchActive = searchActive,
                        searchMessage = searchMessage,
                        searchError = searchError,
                        onSearch = { term -> search(term) },
                        onClearSearch = { clearSearch() },
                        results = results,
                        onAppClick = { openApp(it) },
                        onOpenAccount = { openSettings(2) },
                        focusSearchTick = focusSearchTick,
                    )
                }
                }
            }

            if (wideScreen) {
                SideNavBar(
                    page = page,
                    appStoreEnabled = appStoreEnabled,
                    onPageChange = { changePage(it) },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 12.dp),
                )
            }

            ProfileButton(
                email = accountEmail,
                name = accountName,
                hasUpdate = updateAvailable != null,
                onClick = { openSettings(settingsTab) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 12.dp, end = 16.dp),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(visible = lastFinished != null) {
                    val finished = lastFinished
                    if (finished != null) {
                        FinishedBanner(
                            item = finished,
                            onSend = {
                                sendLibraryItem(context, finished)
                                markSent(finished)
                            },
                            onDismiss = { lastFinished = null },
                        )
                    }
                }
                val active = currentDownload
                if (active != null) {
                    QueueBanner(
                        app = active,
                        queuedCount = downloadQueue.size,
                        done = progressDone,
                        total = progressTotal,
                        stage = downloadStage,
                        onCancel = { cancelActiveDownload() },
                    )
                }
                if (!wideScreen) {
                    FloatingBottomBar(
                        page = page,
                        appStoreEnabled = appStoreEnabled,
                        onPageChange = { changePage(it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueBanner(
    app: AppItem,
    queuedCount: Int,
    done: Long,
    total: Long,
    stage: String,
    onCancel: () -> Unit,
) {
    Card(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Downloading ${app.name}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val detail = buildString {
                        if (stage.isNotBlank()) append(stage)
                        if (stage.isNotBlank() && (total > 0 || done > 0)) append(" · ")
                        if (total > 0) {
                            append("${formatBytes(done)} / ${formatBytes(total)}")
                        } else if (done > 0) {
                            append("${formatBytes(done)} downloaded")
                        } else {
                            append("Starting...")
                        }
                        if (queuedCount > 0) append(" · $queuedCount in queue")
                    }
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }
            if (total > 0) {
                val fraction = (done.toFloat() / total).coerceIn(0f, 1f)
                LinearWavyProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                )
            } else {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth().padding(end = 8.dp))
            }
        }
    }
}

@Composable
private fun FinishedBanner(
    item: LibraryItem,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Download finished",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FilledTonalButton(onClick = onSend) {
                Icon(
                    painter = painterResource(R.drawable.ic_send),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Send to iDroid")
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "Dismiss download banner",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
