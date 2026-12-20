@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.ipatool.gui

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ipatool.gui.mobile.Mobile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal val CHART_COUNTRIES = listOf(
    "us" to "United States",
    "gb" to "United Kingdom",
    "ca" to "Canada",
    "au" to "Australia",
    "de" to "Germany",
    "fr" to "France",
    "es" to "Spain",
    "it" to "Italy",
    "nl" to "Netherlands",
    "ie" to "Ireland",
    "se" to "Sweden",
    "pl" to "Poland",
    "in" to "India",
    "jp" to "Japan",
    "kr" to "South Korea",
    "sg" to "Singapore",
    "ae" to "United Arab Emirates",
    "br" to "Brazil",
    "mx" to "Mexico",
    "nz" to "New Zealand",
)

internal fun countryName(code: String): String {
    if (code.isBlank()) return "Automatic (account store)"
    return CHART_COUNTRIES.firstOrNull { it.first == code.lowercase() }?.second ?: code.uppercase()
}

@Composable
internal fun SettingsScreen(
    tab: Int,
    onTabChange: (Int) -> Unit,
    onClose: () -> Unit,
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
    saveFolder: SaveFolder,
    folderError: String,
    onChooseFolder: (Uri) -> Unit,
    onUseDefaultFolder: () -> Unit,
    chartCountry: String,
    appCountry: String,
    onChartCountryChange: (String) -> Unit,
    versionName: String,
    updateAvailable: UpdateInfo?,
    updateChecking: Boolean,
    updateDownloading: Boolean,
    updateProgressDone: Long,
    updateProgressTotal: Long,
    updateReady: Boolean,
    updateMessage: String,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    signedIn: Boolean,
    accountName: String,
    accountEmail: String,
    accounts: List<SavedAccount>,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    showAddAccount: Boolean,
    onShowAddAccountChange: (Boolean) -> Unit,
    email: String,
    onEmailChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    authCode: String,
    onAuthCodeChange: (String) -> Unit,
    needs2fa: Boolean,
    authBusy: Boolean,
    authMessage: String,
    authError: Boolean,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    autoUpdateEnabled: Boolean,
    onAutoUpdateEnabledChange: (Boolean) -> Unit,
    autoUpdateAllowMobile: Boolean,
    onAutoUpdateAllowMobileChange: (Boolean) -> Unit,
    autoUpdateChecking: Boolean,
    autoUpdateLastCheck: Long,
    autoUpdateStatus: List<String>,
    onAutoUpdateNow: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            PrimaryTabRow(
                selectedTabIndex = tab.coerceIn(0, 2),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Tab(selected = tab == 0, onClick = { onTabChange(0) }, text = { Text("General", fontWeight = if (tab == 0) FontWeight.Bold else FontWeight.Normal) })
                Tab(selected = tab == 1, onClick = { onTabChange(1) }, text = { Text("Appearance", fontWeight = if (tab == 1) FontWeight.Bold else FontWeight.Normal) })
                Tab(selected = tab == 2, onClick = { onTabChange(2) }, text = { Text("Account", fontWeight = if (tab == 2) FontWeight.Bold else FontWeight.Normal) })
            }

            when (tab) {
                0 -> GeneralSettings(
                    modifier = Modifier.weight(1f),
                    appStoreEnabled = appStoreEnabled,
                    onAppStoreEnabledChange = onAppStoreEnabledChange,
                    autoSendEnabled = autoSendEnabled,
                    onAutoSendEnabledChange = onAutoSendEnabledChange,
                    wifiOnlyDownloads = wifiOnlyDownloads,
                    onWifiOnlyDownloadsChange = onWifiOnlyDownloadsChange,
                    saveFolder = saveFolder,
                    folderError = folderError,
                    onChooseFolder = onChooseFolder,
                    onUseDefaultFolder = onUseDefaultFolder,
                    chartCountry = chartCountry,
                    appCountry = appCountry,
                    onChartCountryChange = onChartCountryChange,
                    versionName = versionName,
                    updateAvailable = updateAvailable,
                    updateChecking = updateChecking,
                    updateDownloading = updateDownloading,
                    updateProgressDone = updateProgressDone,
                    updateProgressTotal = updateProgressTotal,
                    updateReady = updateReady,
                    updateMessage = updateMessage,
                    onCheckUpdate = onCheckUpdate,
                    onDownloadUpdate = onDownloadUpdate,
                    onInstallUpdate = onInstallUpdate,
                )

                1 -> VisualSettings(
                    modifier = Modifier.weight(1f),
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                    dynamicColor = dynamicColor,
                    onDynamicColorChange = onDynamicColorChange,
                )

                else -> if (!appStoreEnabled) {
                    Column(
                        modifier = Modifier.weight(1f).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("App Store is off", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Turn on App Store in General to add an Apple ID, search, download .ipa files and use licenses.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    AccountSettings(
                        modifier = Modifier.weight(1f),
                        signedIn = signedIn,
                        accountName = accountName,
                        accountEmail = accountEmail,
                        accounts = accounts,
                        onSwitchAccount = onSwitchAccount,
                        onRemoveAccount = onRemoveAccount,
                        showAddAccount = showAddAccount,
                        onShowAddAccountChange = onShowAddAccountChange,
                        email = email,
                        onEmailChange = onEmailChange,
                        password = password,
                        onPasswordChange = onPasswordChange,
                        authCode = authCode,
                        onAuthCodeChange = onAuthCodeChange,
                        needs2fa = needs2fa,
                        authBusy = authBusy,
                        authMessage = authMessage,
                        authError = authError,
                        onSignIn = onSignIn,
                        onSignOut = onSignOut,
                        autoUpdateEnabled = autoUpdateEnabled,
                        onAutoUpdateEnabledChange = onAutoUpdateEnabledChange,
                        autoUpdateAllowMobile = autoUpdateAllowMobile,
                        onAutoUpdateAllowMobileChange = onAutoUpdateAllowMobileChange,
                        autoUpdateChecking = autoUpdateChecking,
                        autoUpdateLastCheck = autoUpdateLastCheck,
                        autoUpdateStatus = autoUpdateStatus,
                        onAutoUpdateNow = onAutoUpdateNow,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GeneralSettings(
    modifier: Modifier,
    appStoreEnabled: Boolean,
    onAppStoreEnabledChange: (Boolean) -> Unit,
    autoSendEnabled: Boolean,
    onAutoSendEnabledChange: (Boolean) -> Unit,
    wifiOnlyDownloads: Boolean,
    onWifiOnlyDownloadsChange: (Boolean) -> Unit,
    saveFolder: SaveFolder,
    folderError: String,
    onChooseFolder: (Uri) -> Unit,
    onUseDefaultFolder: () -> Unit,
    chartCountry: String,
    appCountry: String,
    onChartCountryChange: (String) -> Unit,
    versionName: String,
    updateAvailable: UpdateInfo?,
    updateChecking: Boolean,
    updateDownloading: Boolean,
    updateProgressDone: Long,
    updateProgressTotal: Long,
    updateReady: Boolean,
    updateMessage: String,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onChooseFolder(uri)
    }
    var countryMenu by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf("") }
    var checkError by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("APP STORE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("App Store", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Off by default. When off, no Apple charts, search, sign-in or license calls run.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = appStoreEnabled, onCheckedChange = onAppStoreEnabledChange)
            }
            Text(
                "App Store .ipa files are encrypted. iDroid only installs unencrypted builds from developers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text("DOWNLOADS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsCard {
            SettingsTitle(R.drawable.ic_folder, "Save folder")
            Text(saveFolder.name, style = MaterialTheme.typography.bodyMedium)
            if (!saveFolder.isDefault) {
                Text(saveFolder.uri, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (folderError.isNotBlank()) {
                Text(folderError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { folderPicker.launch(null) }) { Text("Choose folder") }
                if (!saveFolder.isDefault) OutlinedButton(onClick = onUseDefaultFolder) { Text("Use app storage") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Wi-Fi only downloads", style = MaterialTheme.typography.bodyMedium)
                    Text("Do not start new .ipa downloads on mobile data.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = wifiOnlyDownloads, onCheckedChange = onWifiOnlyDownloadsChange)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Send downloads to iDroid automatically", style = MaterialTheme.typography.bodyMedium)
                    Text("When on, a finished .ipa goes to iDroid. Off by default.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = autoSendEnabled, onCheckedChange = onAutoSendEnabledChange)
            }
            Text(
                "App Store .ipa files are encrypted. iDroid only installs unencrypted builds from developers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text("CHARTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsCard {
            SettingsTitle(R.drawable.ic_browse, "Chart country")
            OutlinedButton(onClick = { countryMenu = true }) { Text(countryName(chartCountry)) }
            DropdownMenu(expanded = countryMenu, onDismissRequest = { countryMenu = false }) {
                DropdownMenuItem(text = { Text("Automatic (${appCountry.uppercase()})") }, onClick = { countryMenu = false; onChartCountryChange("") })
                for ((code, name) in CHART_COUNTRIES) {
                    DropdownMenuItem(text = { Text(name) }, onClick = { countryMenu = false; onChartCountryChange(code) })
                }
            }
        }

        Text("ABOUT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsCard {
            SettingsTitle(R.drawable.ic_info, "IPA Store $versionName")
            FilledTonalButton(
                enabled = !checking,
                onClick = {
                    checking = true
                    checkError = false
                    checkResult = ""
                    scope.launch {
                        val result = runCatching { withContext(Dispatchers.IO) { Mobile.checkAppleHosts() } }
                        result.onSuccess { json ->
                            val lines = ArrayList<String>()
                            val array = JSONArray(json)
                            var failures = 0
                            for (i in 0 until array.length()) {
                                val item = array.getJSONObject(i)
                                val ok = item.optBoolean("ok")
                                if (!ok) failures++
                                lines.add("${if (ok) "OK" else "FAIL"}  ${item.optString("host")}  ${item.optLong("millis")} ms${if (ok) "" else "  ${item.optString("error")}"}")
                            }
                            val heading = if (failures == 0) {
                                "All Apple hosts answer."
                            } else {
                                "Cannot reach some Apple servers. Check your network or VPN."
                            }
                            checkResult = heading + "\n" + lines.joinToString("\n")
                        }.onFailure {
                            checkError = true
                            checkResult = it.message ?: "Connection check failed."
                        }
                        checking = false
                    }
                },
            ) {
                if (checking) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(painterResource(R.drawable.ic_refresh), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Connection check")
            }
            if (checkResult.isNotBlank()) {
                Text(checkResult, style = MaterialTheme.typography.bodySmall, color = if (checkError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                CopyButton(text = checkResult, label = "Copy result")
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text("Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = onCheckUpdate, enabled = !updateChecking) {
                Text(if (updateChecking) "Checking..." else "Check for updates")
            }
            if (updateMessage.isNotBlank()) Text(updateMessage, style = MaterialTheme.typography.bodySmall)
            if (updateAvailable != null && !updateDownloading && !updateReady) {
                FilledTonalButton(onClick = onDownloadUpdate) { Text("Download ${updateAvailable.tag}") }
            }
            if (updateDownloading) {
                val fraction = if (updateProgressTotal > 0) (updateProgressDone.toFloat() / updateProgressTotal).coerceIn(0f, 1f) else 0f
                LinearWavyProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            }
            if (updateReady) Button(onClick = onInstallUpdate) { Text("Install update") }
        }
    }
}

@Composable
internal fun VisualSettings(
    modifier: Modifier,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("APPEARANCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsCard {
            SettingsTitle(R.drawable.ic_palette, "Theme")
            Text("System follows your phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((value, label) in listOf("system" to "System", "light" to "Light", "dark" to "Dark")) {
                    FilterChip(selected = themeMode == value, onClick = { onThemeModeChange(value) }, label = { Text(label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Wallpaper colors", style = MaterialTheme.typography.bodyMedium)
                    Text("Use colors from your phone wallpaper.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = dynamicColor && dynamicSupported, onCheckedChange = onDynamicColorChange, enabled = dynamicSupported)
            }
        }
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsTitle(iconRes: Int, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(iconRes), contentDescription = null)
        Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun AppearanceSettings(
    modifier: Modifier,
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
    saveFolder: SaveFolder,
    folderError: String,
    onChooseFolder: (Uri) -> Unit,
    onUseDefaultFolder: () -> Unit,
    chartCountry: String,
    appCountry: String,
    onChartCountryChange: (String) -> Unit,
    versionName: String,
    updateAvailable: UpdateInfo?,
    updateChecking: Boolean,
    updateDownloading: Boolean,
    updateProgressDone: Long,
    updateProgressTotal: Long,
    updateReady: Boolean,
    updateMessage: String,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onChooseFolder(uri)
    }
    var countryMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsCard {
            SettingsTitle(R.drawable.ic_palette, "Theme")
            Text(
                text = "System follows your phone. Light or Dark keeps that mode even when the phone uses the other one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val modes = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                for ((value, label) in modes) {
                    FilterChip(
                        selected = themeMode == value,
                        onClick = { onThemeModeChange(value) },
                        label = { Text(label) },
                        leadingIcon = if (themeMode == value) {
                            {
                                Icon(
                                    painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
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

        SettingsCard {
            SettingsTitle(R.drawable.ic_folder, "Storage")
            Text(text = "Save downloaded .ipa files in", style = MaterialTheme.typography.titleMedium)
            Text(
                text = saveFolder.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            if (!saveFolder.isDefault) {
                Text(
                    text = saveFolder.uri,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = "Default app storage is used until you pick a folder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = { folderPicker.launch(null) }) {
                    Icon(painterResource(R.drawable.ic_folder), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Choose folder")
                }
                if (!saveFolder.isDefault) {
                    OutlinedButton(onClick = onUseDefaultFolder) {
                        Text("Use default")
                    }
                }
            }
            if (folderError.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(text = folderError, style = MaterialTheme.typography.bodySmall)
                        CopyButton(text = folderError, label = "Copy error")
                    }
                }
            }
        }

        SettingsCard {
            SettingsTitle(R.drawable.ic_browse, "App Store country")
            Text(
                text = "Country for App Store charts. App pages use the same country.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box {
                OutlinedButton(onClick = { countryMenu = true }) {
                    Text(countryName(chartCountry))
                    Spacer(Modifier.width(8.dp))
                    Text("▾")
                }
                DropdownMenu(
                    expanded = countryMenu,
                    onDismissRequest = { countryMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Automatic (account store: ${appCountry.uppercase()})") },
                        onClick = {
                            countryMenu = false
                            onChartCountryChange("")
                        },
                    )
                    for ((code, name) in CHART_COUNTRIES) {
                        DropdownMenuItem(
                            text = { Text("$name (${code.uppercase()})") },
                            onClick = {
                                countryMenu = false
                                onChartCountryChange(code)
                            },
                        )
                    }
                }
            }
        }

        SettingsCard {
            SettingsTitle(R.drawable.ic_download, "App updates")
            Text(text = "Installed version $versionName", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "Updates install over this app. Your Apple ID and settings stay.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onCheckUpdate,
                    enabled = !updateChecking && !updateDownloading && !updateReady,
                ) {
                    if (updateChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (updateChecking) "Checking" else "Check for updates")
                }
                if (updateAvailable != null) {
                    if (updateReady) {
                        Button(onClick = onInstallUpdate) { Text("Install update") }
                    } else {
                        Button(onClick = onDownloadUpdate, enabled = !updateDownloading) {
                            if (updateDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = LocalContentColor.current,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (updateDownloading) "Downloading" else "Download update")
                        }
                    }
                }
            }
            if (updateAvailable != null) {
                Text(
                    text = "Version ${updateAvailable.tag} is available.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (updateDownloading) {
                if (updateProgressTotal > 0) {
                    val fraction = (updateProgressDone.toFloat() / updateProgressTotal).coerceIn(0f, 1f)
                    LinearWavyProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "${formatBytes(updateProgressDone)} / ${formatBytes(updateProgressTotal)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "${formatBytes(updateProgressDone)} downloaded",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (updateMessage.isNotBlank()) {
                Text(
                    text = updateMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SettingsCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AppLogo(size = 52.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = "About", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(text = "IPA Store $versionName", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(
                text = "Downloads .ipa files from the App Store. Use them only with apps you own.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun AccountSettings(
    modifier: Modifier,
    signedIn: Boolean,
    accountName: String,
    accountEmail: String,
    accounts: List<SavedAccount>,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    showAddAccount: Boolean,
    onShowAddAccountChange: (Boolean) -> Unit,
    email: String,
    onEmailChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    authCode: String,
    onAuthCodeChange: (String) -> Unit,
    needs2fa: Boolean,
    authBusy: Boolean,
    authMessage: String,
    authError: Boolean,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    autoUpdateEnabled: Boolean,
    onAutoUpdateEnabledChange: (Boolean) -> Unit,
    autoUpdateAllowMobile: Boolean,
    onAutoUpdateAllowMobileChange: (Boolean) -> Unit,
    autoUpdateChecking: Boolean,
    autoUpdateLastCheck: Long,
    autoUpdateStatus: List<String>,
    onAutoUpdateNow: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var showForm = !signedIn || showAddAccount
    var removeTarget by remember { mutableStateOf<SavedAccount?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsCard {
            SettingsTitle(R.drawable.ic_account, "Apple ID")

            if (signedIn) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Avatar(email = accountEmail, name = accountName, modifier = Modifier.size(56.dp))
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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
                Text(
                    text = "Your Apple ID is saved on this phone. It stays signed in when you close the app and when you install an update.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onSignOut, enabled = !authBusy) {
                        Icon(painterResource(R.drawable.ic_logout), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign out")
                    }
                    if (!showForm) {
                        FilledTonalButton(onClick = { onShowAddAccountChange(true) }, enabled = !authBusy) {
                            Text("Add Apple ID")
                        }
                    }
                }
            }

            if (accounts.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(text = "Saved Apple IDs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Switch quickly between saved Apple IDs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (account in accounts) {
                    val active = account.email.equals(accountEmail, ignoreCase = true)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Avatar(email = account.email, name = account.name, modifier = Modifier.size(40.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (account.name.isNotBlank()) {
                                Text(
                                    text = account.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = account.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (active) {
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            TextButton(
                                onClick = { onSwitchAccount(account.email) },
                                enabled = !authBusy,
                            ) {
                                Text("Switch")
                            }
                        }
                        IconButton(onClick = { removeTarget = account }) {
                            Icon(
                                painterResource(R.drawable.ic_delete),
                                contentDescription = "Remove ${account.email}",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (showForm) {
                if (signedIn) {
                    Text(
                        text = "Add another Apple ID. The current account stays saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Sign in with your Apple ID. The app saves the account on this phone. The first sign-in can take several minutes while Apple's signing runtime downloads.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
                    if (signedIn) {
                        OutlinedButton(
                            onClick = {
                                onShowAddAccountChange(false)
                                onPasswordChange("")
                                onAuthCodeChange("")
                            },
                            enabled = !authBusy,
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }

            if (authMessage.isNotBlank()) {
                if (authError) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(text = authMessage, style = MaterialTheme.typography.bodySmall)
                            CopyButton(text = authMessage, label = "Copy error")
                        }
                    }
                } else {
                    Text(
                        text = authMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        SettingsCard {
            SettingsTitle(R.drawable.ic_refresh, "Auto-update")
            Text(
                text = "Check library apps for newer App Store versions and download updated .ipa files automatically. Off by default.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-update library apps", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Downloads newer versions for apps in your library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoUpdateEnabled,
                    onCheckedChange = onAutoUpdateEnabledChange,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Allow mobile data", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (autoUpdateAllowMobile) {
                            "Updates can download on Wi-Fi or mobile data."
                        } else {
                            "Wi-Fi only. Auto-updates wait for Wi-Fi."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoUpdateAllowMobile,
                    onCheckedChange = onAutoUpdateAllowMobileChange,
                )
            }
            Text(
                text = "Last check: ${formatDateTime(autoUpdateLastCheck)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onAutoUpdateNow, enabled = !autoUpdateChecking) {
                if (autoUpdateChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(painterResource(R.drawable.ic_refresh), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (autoUpdateChecking) "Checking" else "Check now")
            }
            if (autoUpdateStatus.isNotEmpty()) {
                SurfacesStatus(autoUpdateStatus)
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    removeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("Remove saved Apple ID?") },
            text = {
                Text(
                    if (target.email.equals(accountEmail, ignoreCase = true)) {
                        "This signs out ${target.email} and removes it from this phone."
                    } else {
                        "This removes ${target.email} from this phone."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        removeTarget = null
                        onRemoveAccount(target.email)
                    },
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SurfacesStatus(lines: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Auto-update status", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            for (line in lines) {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
