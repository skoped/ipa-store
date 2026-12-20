package com.ipatool.gui

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal const val IDROID_PACKAGE = "dev.idroid.panel"
internal const val ACTION_SEND_TO_IDROID = "com.ipatool.gui.ACTION_SEND_TO_IDROID"
internal const val EXTRA_LIBRARY_ITEM = "library_item"

data class SaveFolder(
    val uri: String,
    val name: String,
) {
    val isDefault: Boolean get() = uri.isBlank()
}

data class SaveOutcome(
    val location: String,
    val isUri: Boolean,
    val displayName: String,
    val error: String? = null,
)

data class LibraryItem(
    val id: Long,
    val bundleId: String,
    val name: String,
    val artistName: String,
    val version: String,
    val artworkUrl: String,
    val location: String,
    val isUri: Boolean,
    val sizeBytes: Long,
    val downloadedAt: Long,
    val pinned: Boolean = false,
) {
    val key: String get() = "$id|$location"

    fun toAppItem(): AppItem = AppItem(
        id = id,
        bundleId = bundleId,
        name = name,
        artistName = artistName,
        version = version,
        price = 0.0,
        artworkUrl = artworkUrl,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("bundleId", bundleId)
        put("name", name)
        put("artistName", artistName)
        put("version", version)
        put("artworkUrl", artworkUrl)
        put("location", location)
        put("isUri", isUri)
        put("sizeBytes", sizeBytes)
        put("downloadedAt", downloadedAt)
        put("pinned", pinned)
    }

    companion object {
        fun fromJson(obj: JSONObject): LibraryItem = LibraryItem(
            id = obj.optLong("id"),
            bundleId = obj.optString("bundleId"),
            name = obj.optString("name", "Unknown app"),
            artistName = obj.optString("artistName"),
            version = obj.optString("version"),
            artworkUrl = obj.optString("artworkUrl"),
            location = obj.optString("location"),
            isUri = obj.optBoolean("isUri", false),
            sizeBytes = obj.optLong("sizeBytes"),
            downloadedAt = obj.optLong("downloadedAt"),
            pinned = obj.optBoolean("pinned", false),
        )
    }
}

data class SavedAccount(
    val name: String,
    val email: String,
    val storeFront: String,
)

internal fun loadLibrary(prefs: android.content.SharedPreferences): List<LibraryItem> {
    val raw = prefs.getString("library_v1", "") ?: ""
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        val out = ArrayList<LibraryItem>(array.length())
        for (i in 0 until array.length()) {
            out.add(LibraryItem.fromJson(array.getJSONObject(i)))
        }
        out
    }.getOrDefault(emptyList())
}

internal fun saveLibrary(prefs: android.content.SharedPreferences, items: List<LibraryItem>) {
    val array = JSONArray()
    items.forEach { array.put(it.toJson()) }
    prefs.edit().putString("library_v1", array.toString()).apply()
}

internal fun scanDefaultDownloads(
    context: Context,
    outputDir: File,
    existing: List<LibraryItem>,
): List<LibraryItem> {
    val known = existing.map { it.location }.toSet()
    val added = ArrayList<LibraryItem>()
    val files = outputDir.listFiles { file -> file.isFile && file.name.endsWith(".ipa", ignoreCase = true) }
        ?: return added

    val versionRegex = Regex("""(\d+(?:\.\d+)+)""")
    for (file in files) {
        if (file.absolutePath in known) continue
        val base = file.name.removeSuffix(".ipa").replace('_', ' ').trim()
        val match = versionRegex.find(base)
        val version = match?.value ?: ""
        val name = if (match != null) base.removeRange(match.range).trim().ifBlank { base } else base
        added.add(
            LibraryItem(
                id = 0L,
                bundleId = "",
                name = name.ifBlank { file.name },
                artistName = "",
                version = version,
                artworkUrl = "",
                location = file.absolutePath,
                isUri = false,
                sizeBytes = file.length(),
                downloadedAt = file.lastModified(),
                pinned = false,
            )
        )
    }
    return added
}

internal fun currentSaveFolder(prefs: android.content.SharedPreferences): SaveFolder {
    val uri = prefs.getString("save_folder_uri", "") ?: ""
    val name = prefs.getString("save_folder_name", "") ?: ""
    return SaveFolder(uri = uri, name = name.ifBlank { "Chosen folder" })
}

internal fun persistSaveFolder(
    context: Context,
    prefs: android.content.SharedPreferences,
    treeUri: Uri,
): SaveFolder? {
    return runCatching {
        context.contentResolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        val name = treeDisplayName(context, treeUri).ifBlank { "Chosen folder" }
        prefs.edit()
            .putString("save_folder_uri", treeUri.toString())
            .putString("save_folder_name", name)
            .apply()
        SaveFolder(treeUri.toString(), name)
    }.getOrNull()
}

internal fun clearSaveFolder(prefs: android.content.SharedPreferences) {
    prefs.edit().remove("save_folder_uri").remove("save_folder_name").apply()
}

internal fun treeDisplayName(context: Context, treeUri: Uri): String {
    return runCatching {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri),
        )
        context.contentResolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) ?: "" else ""
        } ?: ""
    }.getOrDefault("")
}

internal fun sanitizeFileName(value: String): String {
    val clean = value.trim().replace(Regex("""[\\/:*?"<>|\x00-\x1f]"""), "_")
        .replace(Regex("""\s+"""), " ").take(80)
    return clean.ifBlank { "app" }
}

internal fun ipaFileName(app: AppItem): String {
    val version = if (app.version.isBlank()) "" else " ${sanitizeFileName(app.version)}"
    return "${sanitizeFileName(app.name)}$version.ipa"
}

// Copies a finished .ipa to the chosen system folder. When no folder is chosen,
// the file stays in the app's default downloads folder. If the chosen folder
// cannot be written, the default file is kept and a clear error is returned.
internal fun saveIpaToChosenFolder(
    context: Context,
    prefs: android.content.SharedPreferences,
    source: File,
    preferredName: String,
): SaveOutcome {
    val folder = currentSaveFolder(prefs)
    if (folder.isDefault) {
        val targetName = if (preferredName.endsWith(".ipa", ignoreCase = true)) preferredName else "$preferredName.ipa"
        if (source.name != targetName) {
            val target = File(source.parentFile, sanitizeFileName(targetName))
            if (target.absolutePath != source.absolutePath) {
                val moved = runCatching {
                    if (target.exists()) target.delete()
                    source.renameTo(target)
                }.getOrDefault(false)
                if (moved) {
                    return SaveOutcome(target.absolutePath, false, target.name, null)
                }
            }
        }
        return SaveOutcome(source.absolutePath, false, source.name, null)
    }

    val treeUri = runCatching { Uri.parse(folder.uri) }.getOrNull()
        ?: return SaveOutcome(
            source.absolutePath,
            false,
            source.name,
            "The chosen save folder is not valid. Pick the folder again in Settings.",
        )

    val resolver = context.contentResolver
    val fileName = if (preferredName.endsWith(".ipa", ignoreCase = true)) preferredName else "$preferredName.ipa"
    return try {
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)

        var target: Uri? = null
        runCatching {
            resolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == fileName) {
                        target = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(0))
                        break
                    }
                }
            }
        }

        if (target == null) {
            target = DocumentsContract.createDocument(
                resolver,
                parentDoc,
                "application/octet-stream",
                fileName,
            )
        }
        val doc = target ?: throw IOException("The folder did not allow a new file.")
        val output = resolver.openOutputStream(doc, "wt")
            ?: resolver.openOutputStream(doc, "w")
            ?: throw IOException("The folder is read-only.")
        output.use { out ->
            source.inputStream().use { input -> input.copyTo(out) }
            out.flush()
        }
        SaveOutcome(doc.toString(), true, fileName, null)
    } catch (error: Exception) {
        val detail = error.message?.take(160) ?: "permission denied"
        SaveOutcome(
            source.absolutePath,
            false,
            source.name,
            "Could not write to \"${folder.name}\": $detail. The .ipa is saved in app storage. Pick another folder in Settings.",
        )
    }
}

internal fun copyLibraryItemToCache(context: Context, item: LibraryItem): File? {
    val targetDir = File(context.cacheDir, "send").apply { mkdirs() }
    val target = File(targetDir, sanitizeFileName(item.name) + "_" + sanitizeFileName(item.version) + ".ipa")
    return runCatching {
        if (!item.isUri) {
            val source = File(item.location)
            if (!source.exists()) return null
            return source
        }
        val input = context.contentResolver.openInputStream(Uri.parse(item.location)) ?: return null
        input.use { source ->
            target.outputStream().use { dest -> source.copyTo(dest) }
        }
        target
    }.getOrNull()
}

internal fun deleteLibraryItem(context: Context, item: LibraryItem): Boolean {
    return runCatching {
        if (item.isUri) {
            DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(item.location))
        } else {
            val file = File(item.location)
            !file.exists() || file.delete()
        }
    }.getOrDefault(false)
}

internal fun resolveLibraryItemUri(context: Context, item: LibraryItem): Uri? {
    val file = copyLibraryItemToCache(context, item) ?: return null
    return runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}

internal fun isIdroidInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getPackageInfo(IDROID_PACKAGE, 0) }.isSuccess

internal fun sendIpaUri(context: Context, uri: Uri, name: String) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val direct = Intent(send).setPackage(IDROID_PACKAGE)
        if (direct.resolveActivity(context.packageManager) != null) {
            context.startActivity(direct)
        } else {
            context.startActivity(Intent.createChooser(send, "Send $name to iDroid"))
        }
    }.onFailure { error ->
        Toast.makeText(context, error.message ?: "Could not send the file.", Toast.LENGTH_LONG).show()
    }
}

internal fun sendIpa(context: Context, path: String) {
    val file = File(path)
    if (!file.exists()) {
        Toast.makeText(context, "The .ipa file is not on the phone anymore.", Toast.LENGTH_LONG).show()
        return
    }
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
    if (uri == null) {
        Toast.makeText(context, "Could not open the .ipa file.", Toast.LENGTH_LONG).show()
        return
    }
    sendIpaUri(context, uri, file.name)
}

internal fun sendLibraryItem(context: Context, item: LibraryItem) {
    val uri = resolveLibraryItemUri(context, item)
    if (uri == null) {
        Toast.makeText(context, "The .ipa file is not on the phone anymore.", Toast.LENGTH_LONG).show()
        return
    }
    sendIpaUri(context, uri, item.name)
}

internal fun sendLibraryItems(context: Context, items: List<LibraryItem>) {
    val uris = ArrayList<Uri>()
    for (item in items) {
        resolveLibraryItemUri(context, item)?.let { uris.add(it) }
    }
    if (uris.isEmpty()) {
        Toast.makeText(context, "No .ipa files were found to send.", Toast.LENGTH_LONG).show()
        return
    }
    if (uris.size == 1) {
        sendIpaUri(context, uris[0], items.first().name)
        return
    }
    runCatching {
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "application/octet-stream"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            var clip: ClipData? = null
            for ((index, uri) in uris.withIndex()) {
                val name = items.getOrNull(index)?.name ?: "app.ipa"
                if (clip == null) clip = ClipData.newUri(context.contentResolver, name, uri)
                else clip.addItem(ClipData.Item(uri))
            }
            clipData = clip
        }
        val direct = Intent(send).setPackage(IDROID_PACKAGE)
        if (direct.resolveActivity(context.packageManager) != null) {
            context.startActivity(direct)
        } else {
            context.startActivity(Intent.createChooser(send, "Send ${uris.size} .ipa files to iDroid"))
        }
    }.onFailure { error ->
        Toast.makeText(context, error.message ?: "Could not send the files.", Toast.LENGTH_LONG).show()
    }
}

internal fun copyText(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied.", Toast.LENGTH_SHORT).show()
}

internal fun shareText(context: Context, title: String, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }.onFailure {
        copyText(context, title, text)
    }
}

internal fun exportLibraryText(items: List<LibraryItem>): String {
    if (items.isEmpty()) return "IPA Store library is empty."
    return buildString {
        appendLine("IPA Store library (${items.size} files)")
        for (item in items) {
            val version = if (item.version.isBlank()) "" else " v${item.version}"
            appendLine("${item.name}$version")
            appendLine("  ${item.location}")
        }
    }.trim()
}

internal fun isOnWifi(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}

internal fun availableStorageBytes(context: Context): Long {
    return runCatching {
        val stat = StatFs(context.filesDir.path)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) stat.availableBytes else stat.availableBlocks.toLong() * stat.blockSize.toLong()
    }.getOrDefault(0L)
}

internal fun requestNotificationPermissionIfNeeded(context: Context, prefs: android.content.SharedPreferences) {
    if (Build.VERSION.SDK_INT < 33) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (manager.areNotificationsEnabled()) return
    if (prefs.getBoolean("asked_notifications", false)) return
    prefs.edit().putBoolean("asked_notifications", true).apply()
    runCatching {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

internal fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (manager.getNotificationChannel("downloads") != null) return
    val channel = NotificationChannel(
        "downloads",
        "Downloads",
        NotificationManager.IMPORTANCE_DEFAULT,
    ).apply {
        description = "Shows finished downloads and auto-updates."
    }
    manager.createNotificationChannel(channel)
}

internal fun notifyDownloadFinished(
    context: Context,
    title: String,
    text: String,
    item: LibraryItem?,
) {
    runCatching {
        ensureNotificationChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            1000 + (item?.name?.hashCode() ?: title.hashCode()),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, "downloads")
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (item != null) {
            val sendIntent = Intent(context, SendToIdroidReceiver::class.java).apply {
                action = ACTION_SEND_TO_IDROID
                putExtra(EXTRA_LIBRARY_ITEM, item.toJson().toString())
            }
            val sendPending = PendingIntent.getBroadcast(
                context,
                2000 + item.name.hashCode(),
                sendIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(R.drawable.ic_send, "Send to iDroid", sendPending)
        }
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (permission) {
            NotificationManagerCompat.from(context).notify(3000 + title.hashCode(), builder.build())
        }
    }
}

class SendToIdroidReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEND_TO_IDROID) return
        val raw = intent.getStringExtra(EXTRA_LIBRARY_ITEM) ?: return
        val item = runCatching { LibraryItem.fromJson(JSONObject(raw)) }.getOrNull() ?: return
        sendLibraryItem(context, item)
    }
}

internal fun appStoreLink(app: AppItem, fallback: String): String {
    if (fallback.isNotBlank()) return fallback
    if (app.id > 0) return "https://apps.apple.com/app/id${app.id}"
    return ""
}

internal fun formatDateTime(millis: Long): String {
    if (millis <= 0) return "Never"
    return runCatching {
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(millis))
    }.getOrDefault("Unknown")
}
