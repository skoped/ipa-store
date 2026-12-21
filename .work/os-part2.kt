@Composable
internal fun OpenSourcePage(
    wideScreen: Boolean,
    recentApps: List<AppItem>,
    idroidItems: List<LibraryItem>,
    onOpenApp: (AppItem) -> Unit,
    onSendItem: (LibraryItem) -> Unit,
    onDownloaded: (OpenSourceApp, File, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps = remember { loadOpenSourceApps(context) }
    val releases = remember { mutableStateMapOf<String, OpenSourceRelease>() }
    val cached = remember { loadReleaseCache(context) }
    val installedTags = remember {
        mutableStateMapOf<String, String>().apply {
            val raw = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getString("open_source_installed", "") ?: ""
            if (raw.isNotBlank()) {
                runCatching {
                    val root = JSONObject(raw)
                    for (repo in root.keys()) put(repo, root.optString(repo))
                }
            }
        }
    }
    val listState = rememberLazyListState()
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var appGenre by rememberSaveable { mutableStateOf(OS_ALL) }
    var gameGenre by rememberSaveable { mutableStateOf(OS_ALL) }
    var downloadingRepo by remember { mutableStateOf("") }
    var cancelFlag by remember { mutableStateOf(false) }
    var progressDone by remember { mutableStateOf(0L) }
    var progressTotal by remember { mutableStateOf(-1L) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val tab = OpenSourceTab.entries.getOrElse(tabIndex) { OpenSourceTab.Apps }
    val horizontal = if (wideScreen) 32.dp else 16.dp

    LaunchedEffect(Unit) {
        releases.putAll(cached)
        if (apps.isEmpty()) return@LaunchedEffect
        val fetched = withContext(Dispatchers.IO) {
            coroutineScope {
                apps.map { app ->
                    async {
                        val release = runCatching { fetchOpenSourceRelease(app) }.getOrNull()
                        val known = cached[app.repo]?.stars ?: 0
                        val stars = if (known > 0) known else runCatching { fetchRepoStars(app.repo) }.getOrDefault(0)
                        Triple(app.repo, release, stars)
                    }
                }.map { it.await() }
            }
        }
        for ((repo, release, stars) in fetched) {
            if (release == null) continue
            val merged = release.copy(stars = stars)
            if (releases[repo]?.tag != merged.tag || releases[repo]?.stars != merged.stars || !cached.containsKey(repo)) {
                releases[repo] = merged
            }
        }
        if (releases.isNotEmpty()) saveReleaseCache(context, releases)
    }

    val appsTab = apps.filter { it.type == OS_TYPE_APP }
    val gamesTab = apps.filter { it.type == OS_TYPE_GAME }

    fun matchesFilters(app: OpenSourceApp, genre: String): Boolean {
        val genreOk = genre == OS_ALL || app.genre.equals(genre, ignoreCase = true)
        val queryOk = query.isBlank() ||
            app.name.contains(query, ignoreCase = true) ||
            app.developer.contains(query, ignoreCase = true) ||
            app.description.contains(query, ignoreCase = true)
        return genreOk && queryOk
    }

    fun genresOf(list: List<OpenSourceApp>): List<String> =
        listOf(OS_ALL) + list.map { it.genre }.distinct().sorted()

    val selectedGenre = if (tab == OpenSourceTab.Games) gameGenre else appGenre
    val tabList = if (tab == OpenSourceTab.Games) gamesTab else appsTab
    val visible = tabList.filter { matchesFilters(it, selectedGenre) }
    val updates = apps.mapNotNull { app ->
        val release = releases[app.repo] ?: return@mapNotNull null
        val installed = installedTags[app.repo] ?: return@mapNotNull null
        if (release.tag.trimStart('v', 'V') != installed.trimStart('v', 'V')) app to release else null
    }
    val latest = apps.filter { releases[it.repo] != null }
        .sortedByDescending { releases[it.repo]?.publishedAt ?: "" }
    val popular = apps.filter { (releases[it.repo]?.stars ?: 0) > 0 }
        .sortedByDescending { releases[it.repo]?.stars ?: 0 }

    fun openCategory(type: String, genre: String) {
        tabIndex = if (type == OS_TYPE_GAME) OpenSourceTab.Games.ordinal else OpenSourceTab.Apps.ordinal
        if (type == OS_TYPE_GAME) gameGenre = genre else appGenre = genre
        query = ""
        scope.launch { listState.animateScrollToItem(0) }
    }

    fun startDownload(app: OpenSourceApp, target: OpenSourceRelease) {
        if (target.size > 0 && availableStorageBytes(context) < target.size + 256L * 1024L * 1024L) {
            message = "Not enough free space for ${app.name}. Free up space, then try again."
            error = true
            return
        }
        downloadingRepo = app.repo
        cancelFlag = false
        progressDone = 0L
        progressTotal = target.size
        message = "Downloading ${app.name}..."
        error = false
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val dest = File(context.cacheDir, "open-source/${sanitizeFileName(target.assetName)}")
                    downloadOpenSource(target, dest, { cancelFlag }) { done, total ->
                        progressDone = done
                        progressTotal = total
                    }
                }
            }
            result.onSuccess { file ->
                installedTags[app.repo] = target.tag
                val root = JSONObject()
                for ((repo, tag) in installedTags) root.put(repo, tag)
                context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                    .edit().putString("open_source_installed", root.toString()).apply()
                message = "Downloaded ${app.name}. Use Send to iDroid when it appears."
                onDownloaded(app, file, target.tag)
            }.onFailure {
                val canceled = it.message?.contains("cancel", ignoreCase = true) == true
                message = if (canceled) "Download canceled." else (it.message ?: "Download failed.")
                error = !canceled
            }
            downloadingRepo = ""
        }
    }

    fun cardFor(app: OpenSourceApp): @Composable () -> Unit = {
        OpenSourceCard(
            app = app,
            release = releases[app.repo],
            installedTag = installedTags[app.repo],
            downloading = downloadingRepo == app.repo,
            downloadBusy = downloadingRepo.isNotBlank(),
            progressDone = progressDone,
            progressTotal = progressTotal,
            horizontal = horizontal,
            onDownload = {
                val target = releases[app.repo]
                if (target != null) startDownload(app, target)
            },
            onCancel = { cancelFlag = true },
        )
    }

