@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.ipatool.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ipatool.gui.mobile.Mobile
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import java.util.Locale

data class AppStoreVersion(
    val externalVersionID: String,
    val version: String,
    val releaseDate: Long,
    val sizeBytes: Long = 0L,
)

@Composable
internal fun AppPage(
    app: AppItem,
    country: String,
    signedIn: Boolean,
    savedItem: LibraryItem?,
    downloading: Boolean,
    queued: Boolean,
    progressDone: Long,
    progressTotal: Long,
    canCancel: Boolean,
    downloadMessage: String,
    downloadError: Boolean,
    licenseBusy: Boolean,
    licenseMessage: String,
    licenseError: Boolean,
    wideScreen: Boolean,
    onBack: () -> Unit,
    onDownload: () -> Unit,
    onDownloadVersion: (AppStoreVersion) -> Unit,
    onCancelDownload: () -> Unit,
    onCancelQueued: () -> Unit,
    onGetLicense: () -> Unit,
    onSend: (LibraryItem) -> Unit,
    onPinToggle: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val context = LocalContext.current
    var detail by remember(app.id) { mutableStateOf<AppDetail?>(null) }
    var detailLoading by remember(app.id) { mutableStateOf(false) }
    var detailError by remember(app.id) { mutableStateOf("") }
    var reloadKey by remember(app.id) { mutableIntStateOf(0) }
    var confirmLowSpace by remember(app.id) { mutableStateOf(false) }
    var versions by remember(app.id) { mutableStateOf<List<AppStoreVersion>>(emptyList()) }
    var versionsLoading by remember(app.id) { mutableStateOf(false) }
    var versionsError by remember(app.id) { mutableStateOf("") }
    var versionsRequested by remember(app.id) { mutableStateOf(false) }
    var versionsTick by remember(app.id) { mutableIntStateOf(0) }
    val idroidInstalled = remember { isIdroidInstalled(context) }
    val horizontal = if (wideScreen) 32.dp else 16.dp

    LaunchedEffect(app.id, country, reloadKey) {
        detailLoading = true
        detailError = ""
        val result = runCatching {
            withContext(Dispatchers.IO) { fetchAppDetail(app.id, app.bundleId, country) }
        }
        result.onSuccess { detail = it }
            .onFailure { detailError = it.message ?: "Could not load app details from the App Store." }
        detailLoading = false
    }

    LaunchedEffect(versionsTick) {
        if (versionsTick == 0) return@LaunchedEffect
        versionsLoading = true
        versionsError = ""
        val result = runCatching {
            withTimeout(60_000) {
                withContext(Dispatchers.IO) { Mobile.listAppVersions(app.id, app.bundleId) }
            }
        }
        result.onSuccess { json ->
            val array = runCatching { JSONArray(json) }.getOrElse { JSONArray() }
            val parsed = ArrayList<AppStoreVersion>(array.length())
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val version = item.optString("version")
                val external = item.optString("externalVersionId")
                if (version.isBlank() || external.isBlank()) continue
                parsed.add(
                    AppStoreVersion(
                        externalVersionID = external,
                        version = version,
                        releaseDate = item.optLong("releaseDate"),
                        sizeBytes = item.optLong("size"),
                    )
                )
            }
            versions = parsed
            if (parsed.isEmpty()) versionsError = "Apple returned no older versions for this app."
        }.onFailure {
            versionsError = friendlyAppleError(it.message ?: "Could not load older versions.")
        }
        versionsLoading = false
    }

    val loaded = detail
    val storeLink = appStoreLink(app, loaded?.trackViewUrl ?: "")
    val updateAvailable = savedItem != null && loaded != null &&
        isVersionNewer(loaded.version, savedItem.version)
    val sizeBytes = loaded?.sizeBytes ?: 0L

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                    Text(
                        text = "App Store",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.weight(1f))
                    if (savedItem != null) {
                        IconButton(onClick = onPinToggle) {
                            Icon(
                                painter = painterResource(
                                    if (savedItem.pinned) R.drawable.ic_star else R.drawable.ic_star_border
                                ),
                                contentDescription = if (savedItem.pinned) "Unpin app" else "Pin app",
                                tint = if (savedItem.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    AppIcon(app = app.copy(artworkUrl = app.artworkUrl.ifBlank { loaded?.artworkUrl ?: "" }), size = 96.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = app.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            lineHeight = 30.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (app.artistName.isNotBlank()) {
                            Text(
                                text = app.artistName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = buildString {
                                append(priceLabel(app))
                                val version = loaded?.version?.ifBlank { app.version } ?: app.version
                                if (version.isNotBlank()) append(" · v$version")
                                if (loaded?.genre?.isNotBlank() == true) append(" · ${loaded.genre}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (savedItem != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                ) {
                                    Text(
                                        text = "Already downloaded",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                        if (updateAvailable && loaded != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ) {
                                Text(
                                    text = "Update available: v${loaded.version}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (loaded != null && loaded.rating > 0.0) {
                        Text(
                            text = "${String.format(Locale.US, "%.1f", loaded.rating)} ★",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${compactCount(loaded.ratingCount)} ratings",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (sizeBytes > 0) {
                        Text(
                            text = formatBytes(sizeBytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (loaded != null && loaded.minimumOsVersion.isNotBlank()) {
                        Text(
                            text = "iOS ${loaded.minimumOsVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!signedIn) {
                        Text(
                            text = "Sign in to download apps and games.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(onClick = onOpenAccount) {
                            Icon(
                                painterResource(R.drawable.ic_account),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Open account settings")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = {
                                    val needed = loaded?.sizeBytes ?: 0L
                                    val free = availableStorageBytes(context)
                                    if (needed > 0 && free < needed + needed / 5) {
                                        confirmLowSpace = true
                                    } else {
                                        onDownload()
                                    }
                                },
                                enabled = !downloading && !queued,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                            ) {
                                if (downloading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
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
                                Text(
                                    when {
                                        downloading -> "Downloading"
                                        queued -> "In queue"
                                        savedItem != null -> "Download again"
                                        else -> "Download .ipa"
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = onGetLicense,
                                enabled = !licenseBusy,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
                            ) {
                                if (licenseBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                } else {
                                    Icon(
                                        painterResource(R.drawable.ic_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("Get free license")
                            }
                        }

                        if (sizeBytes > 0) {
                            Text(
                                text = "Download size: ${formatBytes(sizeBytes)}. Free space: ${formatBytes(availableStorageBytes(context))}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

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
                        if (canCancel) {
                            OutlinedButton(onClick = onCancelDownload) {
                                Icon(
                                    painterResource(R.drawable.ic_cancel),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel download")
                            }
                        }
                    }

                    if (queued && !downloading) {
                        Text(
                            text = "This app is in the download queue. It starts when the current download finishes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = onCancelQueued) {
                            Icon(
                                painterResource(R.drawable.ic_cancel),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel queued download")
                        }
                    }
                }
            }

            if (licenseMessage.isNotBlank()) {
                item {
                    if (licenseError) {
                        ErrorCard(title = "License error", message = licenseMessage)
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Text(
                                text = licenseMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }

            if (downloadMessage.isNotBlank()) {
                item {
                    if (downloadError) {
                        ErrorCard(title = "Download error", message = downloadMessage)
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Text(
                                text = downloadMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(
                    title = "Versions",
                    modifier = Modifier.padding(horizontal = horizontal),
                ) {
                    Text(
                        text = "Download an older App Store version. The file name includes the version, so files do not overwrite each other.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!versionsRequested) {
                        FilledTonalButton(onClick = {
                            versionsRequested = true
                            versionsTick++
                        }) {
                            Text("Show older versions")
                        }
                    } else if (versionsLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Checking Apple for older versions…", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (versionsError.isNotBlank()) {
                        Text(
                            text = versionsError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CopyButton(text = versionsError, label = "Copy error")
                            FilledTonalButton(onClick = { versionsTick++ }) { Text("Try again") }
                        }
                    } else {
                        for (version in versions) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "v${version.version}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = buildString {
                                            if (version.releaseDate > 0) append(formatDateTime(version.releaseDate))
                                            if (version.sizeBytes > 0) {
                                                if (isNotEmpty()) append(" · ")
                                                append(formatBytes(version.sizeBytes))
                                            } else {
                                                if (isNotEmpty()) append(" · ")
                                                append("Size not reported")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedButton(onClick = { onDownloadVersion(version) }) {
                                    Text("Download")
                                }
                            }
                        }
                    }
                }
            }

            if (savedItem != null) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalButton(
                                onClick = { onSend(savedItem) },
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_send),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (idroidInstalled) "Send to iDroid" else "Send .ipa")
                            }
                            if (savedItem.pinned) {
                                Text(
                                    text = "Pinned in library",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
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
                        Text(
                            text = "App Store .ipa files are encrypted. iDroid only installs unencrypted builds from developers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "File: ${savedItem.location}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (storeLink.isNotBlank()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = { copyText(context, "App Store link", storeLink) }) {
                            Icon(
                                painterResource(R.drawable.ic_copy),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Copy App Store link")
                        }
                        OutlinedButton(onClick = { shareText(context, "Share ${app.name}", storeLink) }) {
                            Icon(
                                painterResource(R.drawable.ic_share),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }

            val screenshots = loaded?.screenshots.orEmpty()
            if (screenshots.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Screenshots",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = horizontal),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontal),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(screenshots) { index, url ->
                                val cardWidth = if (wideScreen) 260.dp else 200.dp
                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    modifier = Modifier.width(cardWidth).height(cardWidth * 1.5f),
                                ) {
                                    AsyncImage(
                                        model = url,
                                        contentDescription = "${app.name} screenshot ${index + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(22.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (detailLoading && loaded == null) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            if (detailError.isNotBlank()) {
                item {
                    ErrorCard(
                        title = "Could not load App Store details",
                        message = detailError,
                        onRetry = { reloadKey++ },
                    )
                }
            }

            if (loaded != null) {
                if (loaded.releaseNotes.isNotBlank() || loaded.version.isNotBlank()) {
                    item {
                        SectionCard(
                            title = "What's New",
                            modifier = Modifier.padding(horizontal = horizontal),
                        ) {
                            if (loaded.version.isNotBlank()) {
                                Text(
                                    text = "Version ${loaded.version}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (loaded.releaseNotes.isNotBlank()) {
                                Text(
                                    text = loaded.releaseNotes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 22.sp,
                                )
                            } else {
                                Text(
                                    text = "No release notes for this version.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (loaded.description.isNotBlank()) {
                    item {
                        SectionCard(
                            title = "Description",
                            modifier = Modifier.padding(horizontal = horizontal),
                        ) {
                            Text(
                                text = loaded.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 22.sp,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp).navigationBarsPadding()) }
        }
    }

    if (confirmLowSpace) {
        val needed = loaded?.sizeBytes ?: 0L
        val free = availableStorageBytes(context)
        AlertDialog(
            onDismissRequest = { confirmLowSpace = false },
            title = { Text("Low storage space") },
            text = {
                Text(
                    "${app.name} needs about ${formatBytes(needed)}. " +
                        "Only ${formatBytes(free)} is free on this phone. " +
                        "The download can fail, or other apps and photos can run out of space."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLowSpace = false
                        onDownload()
                    },
                ) {
                    Text("Download anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLowSpace = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            content()
        }
    }
}

internal fun compactCount(value: Long): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}
