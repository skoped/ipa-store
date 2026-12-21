                OpenSourceTab.Browse -> {
                    if (updates.isNotEmpty()) {
                        item {
                            FeedShelf(title = "Updates", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(updates, key = { "os-update-${it.first.repo}" }) { (app, release) ->
                                        FeedItemCard(
                                            name = app.name,
                                            subtitle = "v${installedTags[app.repo]} to v${release.tag.trimStart('v', 'V')}",
                                            artworkUrl = githubIcon(app.repo),
                                            onClick = { openCategory(app.type, app.genre) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (latest.isNotEmpty()) {
                        item {
                            FeedShelf(title = "Latest releases", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(latest, key = { "os-latest-${it.repo}" }) { app ->
                                        val release = releases[app.repo]
                                        FeedItemCard(
                                            name = app.name,
                                            subtitle = listOfNotNull(
                                                release?.tag?.takeIf { it.isNotBlank() }?.let { "v${it.trimStart('v', 'V')}" },
                                                app.genre,
                                            ).joinToString(" · "),
                                            artworkUrl = githubIcon(app.repo),
                                            onClick = { openCategory(app.type, app.genre) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (popular.isNotEmpty()) {
                        item {
                            FeedShelf(title = "Popular", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(popular, key = { "os-popular-${it.repo}" }) { app ->
                                        FeedItemCard(
                                            name = app.name,
                                            subtitle = listOfNotNull(
                                                starLabel(releases[app.repo]?.stars ?: 0).takeIf { it.isNotBlank() },
                                                app.genre,
                                            ).joinToString(" · "),
                                            artworkUrl = githubIcon(app.repo),
                                            onClick = { openCategory(app.type, app.genre) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (recentApps.isNotEmpty()) {
                        item {
                            FeedShelf(title = "Recently viewed", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(recentApps, key = { "os-recent-${it.id}" }) { app ->
                                        AppStoreCard(app = app, onClick = { onOpenApp(app) })
                                    }
                                }
                            }
                        }
                    }

                    if (idroidItems.isNotEmpty()) {
                        item {
                            FeedShelf(title = "On iDroid", horizontal = horizontal) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontal - 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(idroidItems, key = { "os-idroid-${it.key}" }) { item ->
                                        FeedItemCard(
                                            name = item.name,
                                            subtitle = if (item.version.isBlank()) "Sent to iDroid" else "v${item.version} · Sent to iDroid",
                                            artworkUrl = item.artworkUrl,
                                            onClick = { onSendItem(item) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Browse by category",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Tap a category to see its entries with filters.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontal),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val categories = buildList {
                                genresOf(appsTab).filter { it != OS_ALL }.forEach { add(OS_TYPE_APP to it) }
                                genresOf(gamesTab).filter { it != OS_ALL }.forEach { add(OS_TYPE_GAME to it) }
                            }
                            items(categories, key = { "os-cat-${it.first}-${it.second}" }) { (type, genre) ->
                                val count = apps.count { it.type == type && it.genre == genre }
                                val label = if (type == OS_TYPE_GAME) "$genre · $count games" else "$genre · $count apps"
                                FilterChip(
                                    selected = false,
                                    onClick = { openCategory(type, genre) },
                                    label = { Text(label, maxLines = 1) },
                                )
                            }
                        }
                    }

                    item {
                        Text(
                            text = "All open source builds",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = horizontal),
                        )
                    }

                    items(apps.sortedBy { it.name }, key = { "os-all-${it.repo}" }) { app ->
                        cardFor(app)()
                    }
                }
            }

            item {
                Text(
                    text = "Only apps and games whose own developers publish an .ipa file are listed. No decrypted App Store copies are used.",
                    modifier = Modifier.padding(horizontal = horizontal, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

