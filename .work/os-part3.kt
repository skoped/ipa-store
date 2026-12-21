    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            state = listState,
            contentPadding = PaddingValues(top = 16.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Open source",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = when (tab) {
                            OpenSourceTab.Apps -> "Developer-published open source apps. IPA Store downloads the latest file from each project's GitHub release."
                            OpenSourceTab.Games -> "Open source games and game emulators, published by their own developers on GitHub releases."
                            OpenSourceTab.Browse -> "Find open source builds by category, release date and popularity."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OpenSourceTab.entries.forEach { entry ->
                            FilterChip(
                                selected = tab == entry,
                                onClick = {
                                    tabIndex = entry.ordinal
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                                label = { Text(entry.label, maxLines = 1) },
                            )
                        }
                    }
                    if (tab != OpenSourceTab.Browse) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(if (tab == OpenSourceTab.Games) "Search open source games" else "Search open source apps")
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                        )
                    }
                }
            }

            if (tab != OpenSourceTab.Browse) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontal),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(genresOf(tabList), key = { "os-genre-$tab-$it" }) { genre ->
                            FilterChip(
                                selected = selectedGenre == genre,
                                onClick = {
                                    if (tab == OpenSourceTab.Games) gameGenre = genre else appGenre = genre
                                },
                                label = { Text(genre, maxLines = 1) },
                            )
                        }
                    }
                }
            }

            if (message.isNotBlank()) {
                item {
                    if (error) {
                        ErrorCard(title = "Open source download", message = message)
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontal),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Text(message, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            when (tab) {
                OpenSourceTab.Apps, OpenSourceTab.Games -> {
                    if (visible.isEmpty()) {
                        item {
                            Text(
                                text = if (tabList.isEmpty()) {
                                    "No open source entries here yet."
                                } else if (query.isNotBlank()) {
                                    "No open source entries match \"$query\"."
                                } else {
                                    "No open source entries in $selectedGenre yet."
                                },
                                modifier = Modifier.padding(horizontal = horizontal, vertical = 24.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(visible, key = { "os-${it.repo}" }) { app -> cardFor(app)() }
                }

