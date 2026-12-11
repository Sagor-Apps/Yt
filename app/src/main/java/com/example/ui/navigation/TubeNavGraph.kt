package com.example.ui.navigation

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.domain.model.SmartPlaylistType
import com.example.domain.model.VideoItem
import com.example.ui.MainViewModel
import com.example.ui.components.AddToPlaylistBottomSheet
import com.example.ui.screens.channel.ChannelScreen
import com.example.ui.screens.downloads.DownloadsScreen
import com.example.ui.screens.home.FeedViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.TrendingScreen
import com.example.ui.screens.library.LibraryScreen
import com.example.ui.screens.library.PlaylistDetailScreen
import com.example.ui.screens.library.SmartPlaylistScreen
import com.example.ui.screens.player.MiniPlayerBar
import com.example.ui.screens.player.PlayerScreen
import com.example.ui.screens.playlist.RemotePlaylistScreen
import com.example.ui.screens.search.SearchScreen
import com.example.ui.screens.settings.CacheManagerScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.subscriptions.SubscriptionsScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object TrendingRoute
@Serializable data object SubscriptionsRoute
@Serializable data object LibraryRoute
@Serializable data object SearchRoute
@Serializable data class ChannelRoute(val channelUrl: String)
@Serializable data class PlaylistDetailRoute(val playlistId: Long)
@Serializable data class SmartPlaylistRoute(val typeName: String)
@Serializable data class RemotePlaylistRoute(val playlistUrl: String)
@Serializable data object DownloadsRoute
@Serializable data object SettingsRoute
@Serializable data object CacheManagerRoute

@Composable
fun TubeAppShell(
    mainViewModel: MainViewModel,
    widthSizeClass: WindowWidthSizeClass,
    onEnterPip: () -> Unit,
) {
    val navController = rememberNavController()
    val feedViewModel: FeedViewModel = hiltViewModel()
    val networkState by mainViewModel.networkState.collectAsStateWithLifecycle()
    val playerState by mainViewModel.playerState.collectAsStateWithLifecycle()
    val playlists by mainViewModel.playlists.collectAsStateWithLifecycle()
    val lowStorage by mainViewModel.lowStorageWarning.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingPlaylistVideo by remember { mutableStateOf<VideoItem?>(null) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val isExpandedWidth = widthSizeClass != WindowWidthSizeClass.Compact

    val topLevelRoutes = listOf(HomeRoute, TrendingRoute, SubscriptionsRoute, LibraryRoute)
    val showTopLevelNav = !playerState.isInPipMode && topLevelRoutes.any { route ->
        currentDest?.hasRoute(route::class) == true
    }

    val shareVideo: (VideoItem) -> Unit = { video ->
        shareText(context, "${video.title}\n${video.url}")
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (isExpandedWidth && showTopLevelNav) {
                NavigationRail {
                    NavigationRailItem(
                        selected = currentDest?.hasRoute<HomeRoute>() == true,
                        onClick = { navController.navigateSingleTop(HomeRoute) },
                        icon = { Icon(if (currentDest?.hasRoute<HomeRoute>() == true) Icons.Filled.Home else Icons.Outlined.Home, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_home)) },
                    )
                    NavigationRailItem(
                        selected = currentDest?.hasRoute<TrendingRoute>() == true,
                        onClick = { navController.navigateSingleTop(TrendingRoute) },
                        icon = { Icon(if (currentDest?.hasRoute<TrendingRoute>() == true) Icons.Filled.Explore else Icons.Outlined.Explore, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_trending)) },
                    )
                    NavigationRailItem(
                        selected = currentDest?.hasRoute<SubscriptionsRoute>() == true,
                        onClick = { navController.navigateSingleTop(SubscriptionsRoute) },
                        icon = { Icon(if (currentDest?.hasRoute<SubscriptionsRoute>() == true) Icons.Filled.Subscriptions else Icons.Outlined.Subscriptions, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_subscriptions)) },
                    )
                    NavigationRailItem(
                        selected = currentDest?.hasRoute<LibraryRoute>() == true,
                        onClick = { navController.navigateSingleTop(LibraryRoute) },
                        icon = { Icon(if (currentDest?.hasRoute<LibraryRoute>() == true) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_library)) },
                    )
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    Column {
                        if (playerState.currentVideo != null && !playerState.isExpanded && !playerState.isInPipMode) {
                            MiniPlayerBar(
                                state = playerState,
                                onExpand = { mainViewModel.playerController.expandPlayer() },
                                onTogglePlayPause = { mainViewModel.playerController.togglePlayPause() },
                                onNext = { mainViewModel.playerController.playNext() },
                                onClose = { mainViewModel.playerController.stopAndDismiss() },
                            )
                        }
                        if (!isExpandedWidth && showTopLevelNav) {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = currentDest?.hasRoute<HomeRoute>() == true,
                                    onClick = { navController.navigateSingleTop(HomeRoute) },
                                    icon = { Icon(if (currentDest?.hasRoute<HomeRoute>() == true) Icons.Filled.Home else Icons.Outlined.Home, contentDescription = null) },
                                    label = { Text(stringResource(R.string.nav_home)) },
                                    modifier = Modifier.testTag("nav_home"),
                                )
                                NavigationBarItem(
                                    selected = currentDest?.hasRoute<TrendingRoute>() == true,
                                    onClick = { navController.navigateSingleTop(TrendingRoute) },
                                    icon = { Icon(if (currentDest?.hasRoute<TrendingRoute>() == true) Icons.Filled.Explore else Icons.Outlined.Explore, contentDescription = null) },
                                    label = { Text(stringResource(R.string.nav_trending)) },
                                    modifier = Modifier.testTag("nav_trending"),
                                )
                                NavigationBarItem(
                                    selected = currentDest?.hasRoute<SubscriptionsRoute>() == true,
                                    onClick = { navController.navigateSingleTop(SubscriptionsRoute) },
                                    icon = { Icon(if (currentDest?.hasRoute<SubscriptionsRoute>() == true) Icons.Filled.Subscriptions else Icons.Outlined.Subscriptions, contentDescription = null) },
                                    label = { Text(stringResource(R.string.nav_subscriptions)) },
                                    modifier = Modifier.testTag("nav_subscriptions"),
                                )
                                NavigationBarItem(
                                    selected = currentDest?.hasRoute<LibraryRoute>() == true,
                                    onClick = { navController.navigateSingleTop(LibraryRoute) },
                                    icon = { Icon(if (currentDest?.hasRoute<LibraryRoute>() == true) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary, contentDescription = null) },
                                    label = { Text(stringResource(R.string.nav_library)) },
                                    modifier = Modifier.testTag("nav_library"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = Modifier.padding(innerPadding).fillMaxSize(),
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            viewModel = feedViewModel,
                            isOnline = networkState.isOnline,
                            isExpandedWidth = isExpandedWidth,
                            onOpenSearch = { navController.navigate(SearchRoute) },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                            onOpenChannel = { url -> navController.navigate(ChannelRoute(url)) },
                            onPlayNext = mainViewModel::playNextInQueue,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = { pendingPlaylistVideo = it },
                            onWatchLater = {
                                mainViewModel.addToWatchLater(it)
                                scope.launch { snackbarHostState.showSnackbar("Saved to Watch Later") }
                            },
                            onShare = shareVideo,
                            onRetryConnectivity = mainViewModel::refreshConnectivity,
                        )
                    }

                    composable<TrendingRoute> {
                        TrendingScreen(
                            viewModel = feedViewModel,
                            isOnline = networkState.isOnline,
                            onOpenSearch = { navController.navigate(SearchRoute) },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                            onOpenChannel = { url -> navController.navigate(ChannelRoute(url)) },
                            onPlayNext = mainViewModel::playNextInQueue,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = { pendingPlaylistVideo = it },
                            onWatchLater = {
                                mainViewModel.addToWatchLater(it)
                                scope.launch { snackbarHostState.showSnackbar("Saved to Watch Later") }
                            },
                            onShare = shareVideo,
                            onRetryConnectivity = mainViewModel::refreshConnectivity,
                        )
                    }

                    composable<SubscriptionsRoute> {
                        SubscriptionsScreen(
                            isOnline = networkState.isOnline,
                            onOpenChannel = { url -> navController.navigate(ChannelRoute(url)) },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                            onPlayNext = mainViewModel::playNextInQueue,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = { pendingPlaylistVideo = it },
                            onWatchLater = {
                                mainViewModel.addToWatchLater(it)
                                scope.launch { snackbarHostState.showSnackbar("Saved to Watch Later") }
                            },
                            onShare = shareVideo,
                            onRetryConnectivity = mainViewModel::refreshConnectivity,
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            onOpenPlaylist = { id -> navController.navigate(PlaylistDetailRoute(id)) },
                            onOpenSmartPlaylist = { type -> navController.navigate(SmartPlaylistRoute(type.name)) },
                            onOpenDownloads = { navController.navigate(DownloadsRoute) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                        )
                    }

                    composable<SearchRoute> {
                        SearchScreen(
                            onBack = { navController.popBackStack() },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                            onOpenChannel = { url -> navController.navigate(ChannelRoute(url)) },
                            onOpenRemotePlaylist = { url -> navController.navigate(RemotePlaylistRoute(url)) },
                            onPlayNext = mainViewModel::playNextInQueue,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = { pendingPlaylistVideo = it },
                            onWatchLater = {
                                mainViewModel.addToWatchLater(it)
                                scope.launch { snackbarHostState.showSnackbar("Saved to Watch Later") }
                            },
                            onShare = shareVideo,
                        )
                    }

                    composable<ChannelRoute> { entry ->
                        val route = entry.toRoute<ChannelRoute>()
                        ChannelScreen(
                            channelUrl = route.channelUrl,
                            onBack = { navController.popBackStack() },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                            onPlayNext = mainViewModel::playNextInQueue,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = { pendingPlaylistVideo = it },
                            onWatchLater = mainViewModel::addToWatchLater,
                            onShare = shareVideo,
                        )
                    }

                    composable<PlaylistDetailRoute> { entry ->
                        val route = entry.toRoute<PlaylistDetailRoute>()
                        PlaylistDetailScreen(
                            playlistId = route.playlistId,
                            onBack = { navController.popBackStack() },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                            onPlayNext = mainViewModel::playNextInQueue,
                        )
                    }

                    composable<SmartPlaylistRoute> { entry ->
                        val route = entry.toRoute<SmartPlaylistRoute>()
                        val type = runCatching { SmartPlaylistType.valueOf(route.typeName) }
                            .getOrDefault(SmartPlaylistType.RECENTLY_PLAYED)
                        SmartPlaylistScreen(
                            type = type,
                            onBack = { navController.popBackStack() },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                            onOpenChannel = { url -> navController.navigate(ChannelRoute(url)) },
                            onPlayNext = mainViewModel::playNextInQueue,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = { pendingPlaylistVideo = it },
                            onWatchLater = mainViewModel::addToWatchLater,
                            onShare = shareVideo,
                        )
                    }

                    composable<RemotePlaylistRoute> { entry ->
                        val route = entry.toRoute<RemotePlaylistRoute>()
                        RemotePlaylistScreen(
                            playlistUrl = route.playlistUrl,
                            onBack = { navController.popBackStack() },
                            onPlayVideo = { v, q -> mainViewModel.playVideo(v, q) },
                            onOpenChannel = { url -> navController.navigate(ChannelRoute(url)) },
                            onPlayNext = mainViewModel::playNextInQueue,
                            onAddToQueue = mainViewModel::addToQueue,
                            onAddToPlaylist = { pendingPlaylistVideo = it },
                            onWatchLater = mainViewModel::addToWatchLater,
                            onShare = shareVideo,
                            onImported = { newId ->
                                navController.popBackStack()
                                navController.navigate(PlaylistDetailRoute(newId))
                            },
                        )
                    }

                    composable<DownloadsRoute> {
                        DownloadsScreen(
                            onBack = { navController.popBackStack() },
                            onPlayOffline = { v, q -> mainViewModel.playVideo(v, q) },
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenCacheManager = { navController.navigate(CacheManagerRoute) },
                        )
                    }

                    composable<CacheManagerRoute> {
                        CacheManagerScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }

        // Fullscreen / Expanded Player Overlay
        AnimatedVisibility(
            visible = playerState.currentVideo != null && (playerState.isExpanded || playerState.isInPipMode),
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            PlayerScreen(
                onCollapse = { mainViewModel.playerController.collapsePlayer() },
                onEnterPip = onEnterPip,
                onOpenChannel = { url ->
                    mainViewModel.playerController.collapsePlayer()
                    navController.navigate(ChannelRoute(url))
                },
                onAddToPlaylist = { pendingPlaylistVideo = it },
                onShare = shareVideo,
            )
        }
    }

    pendingPlaylistVideo?.let { video ->
        AddToPlaylistBottomSheet(
            video = video,
            playlists = playlists,
            onDismiss = { pendingPlaylistVideo = null },
            onCreatePlaylist = mainViewModel::createPlaylist,
            onAddSelected = { ids, allowDups ->
                mainViewModel.addVideoToPlaylists(video, ids, allowDups)
                scope.launch { snackbarHostState.showSnackbar("Added to playlist") }
            },
            checkDuplicates = { ids -> mainViewModel.findDuplicatePlaylists(video.id, ids) },
        )
    }
}

private fun <T : Any> androidx.navigation.NavHostController.navigateSingleTop(route: T) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share"))
}
