@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.ipatool.gui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import com.ipatool.gui.mobile.Mobile
import com.ipatool.gui.mobile.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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
)

data class Shelf(
    val title: String,
    val apps: List<AppItem>,
)

data class UpdateInfo(
    val tag: String,
    val url: String,
)

internal const val IDROID_PACKAGE = "dev.idroid.panel"
internal const val RELEASES_API = "https://api.github.com/repos/skoped/ipatool-android/releases/latest"
internal const val UPDATE_ASSET = "app-debug.apk"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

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
            var dynamicColor by remember { mutableStateOf(prefs.getBoolean("dynamic_color", true)) }

            IpaToolTheme(dynamicColor = dynamicColor) {
                AppScreen(
                    initError = initError,
                    outputDir = outputDir,
                    dynamicColor = dynamicColor,
                    onDynamicColorChange = { enabled ->
                        dynamicColor = enabled
                        prefs.edit().putBoolean("dynamic_color", enabled).apply()
                    },
                )
            }
        }
    }
}

@Composable
internal fun IpaToolTheme(dynamicColor: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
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

internal fun isIdroidInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getPackageInfo(IDROID_PACKAGE, 0) }.isSuccess

// Sends the downloaded .ipa to iDroid when it is installed, or opens the
// Android share menu so the user can pick iDroid or another app.
internal fun sendIpa(context: Context, path: String) {
    runCatching {
        val file = File(path)
        if (!file.exists()) {
            throw IllegalStateException("The .ipa file is not on the phone anymore.")
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val direct = Intent(send).setPackage(IDROID_PACKAGE)
        if (direct.resolveActivity(context.packageManager) != null) {
            context.startActivity(direct)
        } else {
            context.startActivity(Intent.createChooser(send, "Send ${file.name} to iDroid"))
        }
    }.onFailure { error ->
        Toast.makeText(context, error.message ?: "Could not send the file.", Toast.LENGTH_LONG).show()
    }
}

// Apple does not give apps a profile picture for an Apple ID. Use the
// Gravatar picture for the account email when one exists. Otherwise the
// avatar shows the first letter of the account.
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
        setRequestProperty("User-Agent", "IPA-Tool-Android")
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
        setRequestProperty("User-Agent", "IPA-Tool-Android")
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

// Opens the Android installer for a downloaded update APK. When the app is not
// allowed to install packages, it opens the system setting first.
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
        return "Allow installs from IPA Tool, then tap Install update again."
    }
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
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
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "0.3.0"
    }

    var page by rememberSaveable { mutableStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var settingsTab by rememberSaveable { mutableStateOf(0) }

    var accountName by remember { mutableStateOf("") }
    var accountEmail by remember { mutableStateOf("") }
    var authBusy by remember { mutableStateOf(false) }
    var authMessage by remember { mutableStateOf("") }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var authCode by remember { mutableStateOf("") }
    var needs2fa by remember { mutableStateOf(false) }

    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var searchMessage by remember { mutableStateOf("") }
    val results = remember { mutableStateListOf<AppItem>() }

    val shelvesByPage = remember { mutableStateMapOf<Int, List<Shelf>>() }
    val pageLoading = remember { mutableStateMapOf<Int, Boolean>() }
    val pageErrors = remember { mutableStateMapOf<Int, String>() }

    var selectedApp by remember { mutableStateOf<AppItem?>(null) }

    var acquireLicense by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableLongStateOf(-1L) }
    var downloadTargetId by remember { mutableLongStateOf(-1L) }
    var progressDone by remember { mutableLongStateOf(0L) }
    var progressTotal by remember { mutableLongStateOf(-1L) }
    var downloadMessage by remember { mutableStateOf("") }
    var downloadedId by remember { mutableLongStateOf(-1L) }
    var downloadedPath by remember { mutableStateOf("") }

    var updateAvailable by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgressDone by remember { mutableLongStateOf(0L) }
    var updateProgressTotal by remember { mutableLongStateOf(-1L) }
    var updateReadyPath by remember { mutableStateOf("") }
    var updateMessage by remember { mutableStateOf("") }

    fun refreshAccount() {
        scope.launch {
            val json = runCatching { withContext(Dispatchers.IO) { Mobile.accountInfo() } }.getOrNull()
            if (!json.isNullOrBlank()) {
                val obj = JSONObject(json)
                accountName = obj.optString("name")
                accountEmail = obj.optString("email")
            }
        }
    }

    fun loadRecommendations(target: Int) {
        if (pageLoading[target] == true) return
        pageLoading[target] = true
        val key = when (target) {
            1 -> "apps"
            2 -> "games"
            else -> "browse"
        }
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { Mobile.recommendations(key) }
            }
            result.onSuccess { json ->
                shelvesByPage[target] = parseShelves(json)
                pageErrors.remove(target)
            }.onFailure {
                pageErrors[target] = it.message ?: "Could not load App Store charts."
            }
            pageLoading[target] = false
        }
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

    LaunchedEffect(Unit) {
        if (initError == null) {
            refreshAccount()
            checkForUpdates(silent = true)
        }
    }

    LaunchedEffect(page, showSettings) {
        if (initError == null && !showSettings && !shelvesByPage.containsKey(page) &&
            pageErrors[page] == null && pageLoading[page] != true
        ) {
            loadRecommendations(page)
        }
    }

    fun openSettings(tab: Int) {
        settingsTab = tab
        showSettings = true
    }

    fun signIn() {
        if (authBusy) return
        authBusy = true
        authMessage = "Signing in. The first sign-in can take several minutes while Apple's signing runtime downloads."
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { Mobile.login(email.trim(), password, authCode.trim()) }
            }
            result.onSuccess { json ->
                val obj = JSONObject(json)
                if (obj.optString("status") == "2fa_required") {
                    needs2fa = true
                    authMessage = "Enter the 6-digit code from your Apple device, then sign in again."
                } else {
                    val account = obj.optJSONObject("account")
                    accountName = account?.optString("name") ?: ""
                    accountEmail = account?.optString("email") ?: ""
                    needs2fa = false
                    authCode = ""
                    password = ""
                    authMessage = "Signed in. Your Apple ID stays saved on this phone."
                    // Charts use the account's App Store country. Load again.
                    shelvesByPage.clear()
                    pageErrors.clear()
                    loadRecommendations(page)
                }
            }.onFailure {
                authMessage = it.message ?: "Sign-in failed."
            }
            authBusy = false
        }
    }

    fun signOut() {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Mobile.logout() } }
            accountName = ""
            accountEmail = ""
            results.clear()
            searchActive = false
            searchMessage = ""
            selectedApp = null
            downloadedId = -1L
            downloadedPath = ""
            downloadMessage = ""
            downloadTargetId = -1L
            authMessage = "Signed out."
            shelvesByPage.clear()
            pageErrors.clear()
            loadRecommendations(page)
        }
    }

    fun search() {
        val term = query.trim()
        if (term.isEmpty() || searching || accountEmail.isEmpty()) return
        searching = true
        searchActive = true
        searchMessage = "Searching..."
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { Mobile.search(term, 15) }
            }
            result.onSuccess { json ->
                val array = JSONArray(json)
                results.clear()
                for (i in 0 until array.length()) {
                    results.add(parseApp(array.getJSONObject(i)))
                }
                searchMessage = if (results.isEmpty()) "No apps found." else "${results.size} apps found."
            }.onFailure {
                results.clear()
                searchMessage = it.message ?: "Search failed."
            }
            searching = false
        }
    }

    fun clearSearch() {
        query = ""
        searchActive = false
        searchMessage = ""
        results.clear()
    }

    fun download(app: AppItem) {
        if (downloadingId >= 0) return
        downloadingId = app.id
        downloadTargetId = app.id
        progressDone = 0
        progressTotal = -1
        downloadedId = -1L
        downloadedPath = ""
        downloadMessage = "Starting download of ${app.name}..."
        scope.launch {
            val listener = Progress { done, total ->
                mainHandler.post {
                    progressDone = done
                    progressTotal = total
                }
            }
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    Mobile.download(app.id, app.bundleId, outputDir.absolutePath, acquireLicense, listener)
                }
            }
            result.onSuccess { path ->
                downloadedId = app.id
                downloadedPath = path
                downloadMessage = "Saved ${app.name}."
            }.onFailure {
                downloadMessage = it.message ?: "Download failed."
            }
            downloadingId = -1L
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when {
            initError != null -> InitError(initError, Modifier.statusBarsPadding())

            showSettings -> SettingsScreen(
                tab = settingsTab,
                onTabChange = { settingsTab = it },
                onClose = { showSettings = false },
                signedIn = accountEmail.isNotEmpty(),
                accountName = accountName,
                accountEmail = accountEmail,
                email = email,
                onEmailChange = { email = it },
                password = password,
                onPasswordChange = { password = it },
                authCode = authCode,
                onAuthCodeChange = { authCode = it.filter { ch -> ch.isDigit() }.take(6) },
                needs2fa = needs2fa,
                authBusy = authBusy,
                authMessage = authMessage,
                onSignIn = { signIn() },
                onSignOut = { signOut() },
                dynamicColor = dynamicColor,
                onDynamicColorChange = onDynamicColorChange,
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
            )

            page == 0 -> BrowsePage(
                signedIn = accountEmail.isNotEmpty(),
                query = query,
                onQueryChange = { value ->
                    query = value
                    if (value.isBlank()) {
                        searchActive = false
                        searchMessage = ""
                        results.clear()
                    }
                },
                searching = searching,
                searchActive = searchActive,
                searchMessage = searchMessage,
                onSearch = { search() },
                onClearSearch = { clearSearch() },
                onOpenAccount = { openSettings(1) },
                shelves = shelvesByPage[0],
                loading = pageLoading[0] == true,
                error = pageErrors[0],
                onRetry = {
                    pageErrors.remove(0)
                    loadRecommendations(0)
                },
                results = results,
                onAppClick = { selectedApp = it },
            )

            else -> ChartsPage(
                title = if (page == 1) "Apps" else "Games",
                subtitle = if (page == 1) {
                    "The top apps the App Store recommends right now."
                } else {
                    "The top games the App Store recommends right now."
                },
                shelves = shelvesByPage[page],
                loading = pageLoading[page] == true,
                error = pageErrors[page],
                onRetry = {
                    pageErrors.remove(page)
                    loadRecommendations(page)
                },
                onAppClick = { selectedApp = it },
            )
        }

        if (initError == null && !showSettings) {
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

            FloatingBottomBar(
                page = page,
                onPageChange = { page = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
            )
        }
    }

    selectedApp?.let { app ->
        AppDetailsSheet(
            app = app,
            signedIn = accountEmail.isNotEmpty(),
            acquireLicense = acquireLicense,
            onAcquireLicenseChange = { acquireLicense = it },
            downloadingId = downloadingId,
            downloadTargetId = downloadTargetId,
            progressDone = progressDone,
            progressTotal = progressTotal,
            downloadedId = downloadedId,
            downloadedPath = downloadedPath,
            downloadMessage = downloadMessage,
            onDownload = { download(app) },
            onSend = { path -> sendIpa(context, path) },
            onOpenAccount = {
                selectedApp = null
                openSettings(1)
            },
            onDismiss = { selectedApp = null },
        )
    }
}
