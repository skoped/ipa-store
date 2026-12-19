package com.ipatool.gui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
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

data class AppItem(
    val id: Long,
    val bundleId: String,
    val name: String,
    val version: String,
    val price: Double,
    val artworkUrl: String,
)

private const val IDROID_PACKAGE = "dev.idroid.panel"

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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun IpaToolTheme(dynamicColor: Boolean, content: @Composable () -> Unit) {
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

private fun formatBytes(value: Long): String {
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

private fun isIdroidInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getPackageInfo(IDROID_PACKAGE, 0) }.isSuccess

// Sends the downloaded .ipa to iDroid when it is installed, or opens the
// Android share menu so the user can pick iDroid or another app.
private fun sendIpa(context: Context, path: String) {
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

@Composable
private fun AppScreen(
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
        }.getOrNull() ?: "0.2.0"
    }

    var tab by rememberSaveable { mutableStateOf(0) }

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
    var searchMessage by remember { mutableStateOf("") }
    val results = remember { mutableStateListOf<AppItem>() }

    var acquireLicense by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableLongStateOf(-1L) }
    var progressDone by remember { mutableLongStateOf(0L) }
    var progressTotal by remember { mutableLongStateOf(-1L) }
    var downloadMessage by remember { mutableStateOf("") }
    var downloadedId by remember { mutableLongStateOf(-1L) }
    var downloadedPath by remember { mutableStateOf("") }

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

    LaunchedEffect(Unit) {
        if (initError == null) refreshAccount()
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
                    authMessage = "Signed in."
                    tab = 0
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
            searchMessage = ""
            downloadedId = -1L
            downloadedPath = ""
            downloadMessage = ""
            authMessage = "Signed out."
        }
    }

    fun search() {
        val term = query.trim()
        if (term.isEmpty() || searching || accountEmail.isEmpty()) return
        searching = true
        searchMessage = "Searching..."
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { Mobile.search(term, 15) }
            }
            result.onSuccess { json ->
                val array = JSONArray(json)
                results.clear()
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    results.add(
                        AppItem(
                            id = item.optLong("id"),
                            bundleId = item.optString("bundleId"),
                            name = item.optString("name"),
                            version = item.optString("version"),
                            price = item.optDouble("price", 0.0),
                            artworkUrl = item.optString("artworkUrl"),
                        )
                    )
                }
                searchMessage = if (results.isEmpty()) "No apps found." else "${results.size} apps found."
            }.onFailure {
                searchMessage = it.message ?: "Search failed."
            }
            searching = false
        }
    }

    fun download(app: AppItem) {
        if (downloadingId >= 0) return
        downloadingId = app.id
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

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                    label = { Text("Search") },
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = null) },
                    label = { Text("Settings") },
                )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                initError != null -> InitError(initError)
                tab == 0 -> SearchScreen(
                    signedIn = accountEmail.isNotEmpty(),
                    onOpenSettings = { tab = 1 },
                    query = query,
                    onQueryChange = { query = it },
                    searching = searching,
                    searchMessage = searchMessage,
                    onSearch = { search() },
                    acquireLicense = acquireLicense,
                    onAcquireLicenseChange = { acquireLicense = it },
                    results = results,
                    downloadingId = downloadingId,
                    progressDone = progressDone,
                    progressTotal = progressTotal,
                    downloadMessage = downloadMessage,
                    downloadedId = downloadedId,
                    downloadedPath = downloadedPath,
                    onDownload = { download(it) },
                )

                else -> SettingsScreen(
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
                )
            }
        }
    }
}

@Composable
private fun InitError(error: Throwable) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("IPA Tool", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
        Text(
            text = "Core setup failed: ${error.message}",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchScreen(
    signedIn: Boolean,
    onOpenSettings: () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    searchMessage: String,
    onSearch: () -> Unit,
    acquireLicense: Boolean,
    onAcquireLicenseChange: (Boolean) -> Unit,
    results: List<AppItem>,
    downloadingId: Long,
    progressDone: Long,
    progressTotal: Long,
    downloadMessage: String,
    downloadedId: Long,
    downloadedPath: String,
    onDownload: (AppItem) -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val idroidInstalled = remember { isIdroidInstalled(context) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "IPA Tool",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "Search the App Store and download .ipa files with your Apple ID.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search apps") },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                },
                trailingIcon = {
                    if (query.isNotEmpty() && !searching) {
                        IconButton(onClick = { onQueryChange("") }) {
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
                    onSearch()
                }),
            )
        }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onSearch()
                    },
                    enabled = !searching && signedIn && query.isNotBlank(),
                ) {
                    if (searching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (searching) "Searching" else "Search")
                }
                FilterChip(
                    selected = acquireLicense,
                    onClick = { onAcquireLicenseChange(!acquireLicense) },
                    label = { Text("Get free license") },
                    leadingIcon = {
                        if (acquireLicense) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
            }
        }

        if (!signedIn) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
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
                                Text("Sign in to search", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Add your Apple ID in Settings.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        FilledTonalButton(onClick = onOpenSettings) {
                            Icon(
                                painterResource(R.drawable.ic_settings),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Open settings")
                        }
                    }
                }
            }
        }

        if (searchMessage.isNotEmpty()) {
            item {
                Text(
                    text = searchMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (downloadMessage.isNotEmpty()) {
            item {
                DownloadCard(
                    message = downloadMessage,
                    downloading = downloadingId >= 0,
                    progressDone = progressDone,
                    progressTotal = progressTotal,
                    path = downloadedPath,
                )
            }
        }

        items(results, key = { it.id }) { app ->
            val downloading = downloadingId == app.id
            val savedPath = if (downloadedId == app.id) downloadedPath else ""
            AppRow(
                app = app,
                enabled = downloadingId < 0 && signedIn,
                downloading = downloading,
                savedPath = savedPath,
                idroidInstalled = idroidInstalled,
                onDownload = { onDownload(app) },
                onSend = { sendIpa(context, savedPath) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DownloadCard(
    message: String,
    downloading: Boolean,
    progressDone: Long,
    progressTotal: Long,
    path: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                Text(text = "Download", style = MaterialTheme.typography.titleMedium)
            }
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
            if (downloading) {
                if (progressTotal > 0) {
                    val fraction = (progressDone.toFloat() / progressTotal).coerceIn(0f, 1f)
                    LinearWavyProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "${formatBytes(progressDone)} / ${formatBytes(progressTotal)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "${formatBytes(progressDone)} downloaded",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (path.isNotEmpty()) {
                Text(
                    text = "File: $path",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AppIcon(app: AppItem) {
    Box(
        modifier = Modifier
            .size(60.dp)
            .clip(RoundedCornerShape(16.dp))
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
private fun AppRow(
    app: AppItem,
    enabled: Boolean,
    downloading: Boolean,
    savedPath: String,
    idroidInstalled: Boolean,
    onDownload: () -> Unit,
    onSend: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(app)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = app.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.bundleId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "v${app.version} · " + if (app.price > 0) String.format("$%.2f", app.price) else "Free",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onDownload,
                    enabled = enabled && savedPath.isEmpty(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    if (downloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(
                            painterResource(R.drawable.ic_download),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (downloading) "Downloading" else "Download .ipa")
                }
                if (savedPath.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = onSend,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_send),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (idroidInstalled) "Send to iDroid" else "Send .ipa")
                    }
                    Text(
                        text = if (idroidInstalled) {
                            "Opens iDroid to install this app."
                        } else {
                            "iDroid is not installed. The share menu will open."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    signedIn: Boolean,
    accountName: String,
    accountEmail: String,
    email: String,
    onEmailChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    authCode: String,
    onAuthCodeChange: (String) -> Unit,
    needs2fa: Boolean,
    authBusy: Boolean,
    authMessage: String,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    versionName: String,
) {
    val focusManager = LocalFocusManager.current
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
        )

        // Account / login
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_account), contentDescription = null)
                    Text(text = "Account", style = MaterialTheme.typography.titleLarge)
                }

                if (signedIn) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = (accountName.ifBlank { accountEmail }).take(1).uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            if (accountName.isNotBlank()) {
                                Text(
                                    text = accountName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = accountEmail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        enabled = !authBusy,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_logout),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Sign out")
                    }
                } else {
                    Text(
                        text = "Sign in with your Apple ID. The first sign-in can take several minutes while Apple's signing runtime downloads.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = onEmailChange,
                        label = { Text("Apple ID (email)") },
                        singleLine = true,
                        enabled = !authBusy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = { Text("Password") },
                        singleLine = true,
                        enabled = !authBusy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            onSignIn()
                        }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (needs2fa) {
                        OutlinedTextField(
                            value = authCode,
                            onValueChange = onAuthCodeChange,
                            label = { Text("2FA code") },
                            singleLine = true,
                            enabled = !authBusy,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = {
                                focusManager.clearFocus()
                                onSignIn()
                            }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            onSignIn()
                        },
                        enabled = !authBusy,
                    ) {
                        if (authBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LocalContentColor.current,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (needs2fa) "Verify code" else "Sign in")
                    }
                }

                if (authMessage.isNotEmpty()) {
                    Text(
                        text = authMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Appearance / Material You
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_palette), contentDescription = null)
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(text = "Wallpaper colors", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (dynamicSupported) {
                            "Use Material You colors from your wallpaper."
                        } else {
                            "Needs Android 12 or newer."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = dynamicColor && dynamicSupported,
                    onCheckedChange = onDynamicColorChange,
                    enabled = dynamicSupported,
                )
            }
        }

        // About
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_info), contentDescription = null)
                    Text(text = "About", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    text = "IPA Tool $versionName",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Downloads .ipa files from the App Store with ipatool. Use them only with apps you own.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
