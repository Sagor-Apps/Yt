package com.example.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.AccentPalette
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CacheSizeLimit
import com.example.domain.model.QualityPreset
import com.example.domain.model.SponsorAction
import com.example.domain.model.SponsorCategory
import com.example.ui.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenCacheManager: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val totalCacheBytes by viewModel.totalCacheBytes.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheStats()
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> viewModel.setDownloadFolderUri(uri) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Appearance & Language
            item { SectionHeader("Appearance & Language") }

            item {
                Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AppThemeMode.entries) { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.name.replace('_', ' ')) },
                        )
                    }
                }
            }

            item {
                SwitchRow("Material You Dynamic Color", settings.dynamicColor, viewModel::setDynamicColor)
            }

            item {
                Text("Accent Palette", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AccentPalette.entries) { pal ->
                        FilterChip(
                            selected = settings.accentPalette == pal,
                            onClick = { viewModel.setAccentPalette(pal) },
                            label = { Text(pal.label) },
                        )
                    }
                }
            }

            item {
                Text("UI Language", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AppLanguage.entries) { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(lang.label) },
                        )
                    }
                }
            }

            item { HorizontalDivider() }

            // Playback Settings
            item { SectionHeader("Playback") }

            item {
                Text("Default Wi-Fi Quality", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QualityPreset.entries) { q ->
                        FilterChip(
                            selected = settings.wifiQuality == q,
                            onClick = { viewModel.setWifiQuality(q) },
                            label = { Text(q.label) },
                        )
                    }
                }
            }

            item {
                Text("Default Mobile Data Quality", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QualityPreset.entries) { q ->
                        FilterChip(
                            selected = settings.mobileQuality == q,
                            onClick = { viewModel.setMobileQuality(q) },
                            label = { Text(q.label) },
                        )
                    }
                }
            }

            item {
                SwitchRow("Autoplay Next Video", settings.autoplayNext, viewModel::setAutoplay)
                SwitchRow("Background Play (MediaSession)", settings.backgroundPlayEnabled, viewModel::setBackgroundPlay)
                SwitchRow("Picture-in-Picture (PiP)", settings.pipEnabled, viewModel::setPipEnabled)
            }

            item { HorizontalDivider() }

            // Smart Playback Cache
            item { SectionHeader("Smart Playback Cache") }

            item {
                Text("Max Cache Size", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CacheSizeLimit.entries) { limit ->
                        FilterChip(
                            selected = settings.cacheSizeLimit == limit,
                            onClick = { viewModel.setCacheSizeLimit(limit) },
                            label = { Text(limit.label) },
                        )
                    }
                }
                SwitchRow("Cache Full Video While Playing", settings.cacheFullVideoWhilePlaying, viewModel::setCacheFullVideo)
                SwitchRow("Pre-Cache on Wi-Fi Only", settings.cacheWifiOnly, viewModel::setCacheWifiOnly)

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onOpenCacheManager, modifier = Modifier.weight(1f)) {
                        Text("Cache Manager (${Formatters.formatBytes(totalCacheBytes)})")
                    }
                    OutlinedButton(onClick = viewModel::clearAllCache) {
                        Text("Clear Cache")
                    }
                }
            }

            item { HorizontalDivider() }

            // Downloads
            item { SectionHeader("Downloads") }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { folderPicker.launch(null) },
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Export Download Folder (SAF)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                settings.downloadFolderUri ?: "App-private storage (tap to pick SAF folder)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Concurrent Downloads: ${settings.concurrentDownloadLimit}", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = settings.concurrentDownloadLimit.toFloat(),
                    onValueChange = { viewModel.setConcurrentDownloads(it.toInt()) },
                    valueRange = 1f..5f,
                    steps = 3,
                )
                SwitchRow("Download on Wi-Fi Only", settings.downloadWifiOnly, viewModel::setDownloadWifiOnly)
            }

            item { HorizontalDivider() }

            // SponsorBlock & Extras
            item { SectionHeader("SponsorBlock & Enhancements") }

            item {
                SwitchRow("Enable SponsorBlock", settings.sponsorBlockEnabled, viewModel::setSponsorBlockEnabled)
            }

            if (settings.sponsorBlockEnabled) {
                items(SponsorCategory.entries) { category ->
                    val currentAction = settings.sponsorActions[category] ?: SponsorAction.SHOW_BUTTON
                    var showPicker by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPicker = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(category.displayLabel, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            currentAction.name.replace('_', ' '),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (showPicker) {
                        AlertDialog(
                            onDismissRequest = { showPicker = false },
                            title = { Text(category.displayLabel) },
                            text = {
                                Column {
                                    SponsorAction.entries.forEach { act ->
                                        Text(
                                            act.name.replace('_', ' '),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    viewModel.setSponsorAction(category, act)
                                                    showPicker = false
                                                }
                                                .padding(vertical = 10.dp),
                                        )
                                    }
                                }
                            },
                            confirmButton = { TextButton(onClick = { showPicker = false }) { Text("Close") } },
                        )
                    }
                }
            }

            item {
                SwitchRow("Return YouTube Dislike (RYD)", settings.returnYouTubeDislikeEnabled, viewModel::setRydEnabled)
                SwitchRow("DeArrow Clean Titles", settings.deArrowEnabled, viewModel::setDeArrowEnabled)
                SwitchRow("Auto-clean Unavailable Playlist Videos", settings.autoCleanUnavailablePlaylistVideos, viewModel::setAutoCleanPlaylists)
                SwitchRow("Pause Watch History", settings.pauseWatchHistory, viewModel::setPauseWatchHistory)
                OutlinedButton(onClick = viewModel::clearHistory, modifier = Modifier.fillMaxWidth()) {
                    Text("Clear Watch History")
                }
            }

            item { HorizontalDivider() }

            // About
            item {
                SectionHeader("About Tube")
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Tube v${viewModel.appVersion}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "NewPipeExtractor ${viewModel.extractorVersion} • Media3 Engine",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "No Google Play Services • No Analytics • Personal Use",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CacheManagerScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val cachedVideos by viewModel.cachedVideos.collectAsStateWithLifecycle()
    val totalBytes by viewModel.totalCacheBytes.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheStats()
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Cache Manager") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::clearAllCache) { Text("Clear All") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.OfflinePin, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Total Playback Cache Used: ${Formatters.formatBytes(totalBytes)}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Cache is automatic and LRU-evicted. Tap Keep to convert a video into a permanent download.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            items(cachedVideos, key = { it.videoId }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${item.qualityLabel} • ${Formatters.formatBytes(item.bytesCached)} (${item.cachedPercentage}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { viewModel.keepCachedVideo(item.videoId) }) {
                            Icon(Icons.Default.Download, contentDescription = "Keep this video permanently")
                        }
                        IconButton(onClick = { viewModel.deleteCachedVideo(item.videoId) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete from cache")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
