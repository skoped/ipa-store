package com.ipatool.gui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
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
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
            MaterialTheme {
                AppScreen(
                    initError = initError,
                    outputDir = outputDir,
                )
            }
        }
    }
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

@Composable
private fun AppScreen(initError: Throwable?, outputDir: File) {
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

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
            authMessage = "Signed out."
        }
    }

    fun search() {
        val term = query.trim()
        if (term.isEmpty() || searching) return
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
                downloadedPath = path
                downloadMessage = "Saved ${app.name}."
            }.onFailure {
                downloadMessage = it.message ?: "Download failed."
            }
            downloadingId = -1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = "IPA Tool", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            text = "Search the App Store and download .ipa files with your Apple ID.",
            style = MaterialTheme.typography.bodyMedium,
        )

        if (initError != null) {
            Text(
                text = "Core setup failed: ${initError.message}",
                color = MaterialTheme.colorScheme.error,
            )
            return@Column
        }

        // Account section
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "Account", style = MaterialTheme.typography.titleMedium)

                if (accountEmail.isNotEmpty()) {
                    Text(text = "Signed in as ${if (accountName.isNotBlank()) "$accountName ($accountEmail)" else accountEmail}")
                    OutlinedButton(onClick = { signOut() }, enabled = !authBusy) {
                        Text("Sign out")
                    }
                } else {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Apple ID (email)") },
                        singleLine = true,
                        enabled = !authBusy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        enabled = !authBusy,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (needs2fa) {
                        OutlinedTextField(
                            value = authCode,
                            onValueChange = { authCode = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("2FA code") },
                            singleLine = true,
                            enabled = !authBusy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(onClick = { signIn() }, enabled = !authBusy) {
                        if (authBusy) {
                            CircularProgressIndicator(modifier = Modifier.height(18.dp).width(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(if (needs2fa) "Verify code" else "Sign in")
                    }
                }

                if (authMessage.isNotEmpty()) {
                    Text(text = authMessage, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Search section
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "Search apps", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("App name") },
                        singleLine = true,
                        enabled = !searching,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { search() }, enabled = !searching && accountEmail.isNotEmpty()) {
                        Text("Search")
                    }
                }
                if (searchMessage.isNotEmpty()) {
                    Text(text = searchMessage, style = MaterialTheme.typography.bodySmall)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = acquireLicense, onCheckedChange = { acquireLicense = it })
                    Text(text = "Get free license if the app is not owned", style = MaterialTheme.typography.bodySmall)
                }

                results.forEach { app ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(text = app.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${app.bundleId}  ·  ID ${app.id}  ·  v${app.version}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { download(app) },
                                enabled = downloadingId < 0 && accountEmail.isNotEmpty(),
                            ) {
                                Text(if (downloadingId == app.id) "Downloading..." else "Download .ipa")
                            }
                        }
                    }
                }
            }
        }

        // Download status section
        if (downloadMessage.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "Download", style = MaterialTheme.typography.titleMedium)
                    Text(text = downloadMessage, style = MaterialTheme.typography.bodyMedium)
                    if (downloadingId >= 0) {
                        val fraction = if (progressTotal > 0) (progressDone.toFloat() / progressTotal).coerceIn(0f, 1f) else 0f
                        if (progressTotal > 0) {
                            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "${formatBytes(progressDone)} / ${formatBytes(progressTotal)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "${formatBytes(progressDone)} downloaded",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (downloadedPath.isNotEmpty()) {
                        Text(text = "File: $downloadedPath", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
