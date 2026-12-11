package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.extractor.ExtractorMapper
import com.example.domain.model.VideoItem
import com.example.ui.MainViewModel
import com.example.ui.navigation.TubeAppShell
import com.example.ui.theme.TubeTheme
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Playback & Download notifications proceed cleanly if granted */ }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestPostNotificationsIfNeeded()
        handleIncomingIntent(intent)

        setContent {
            val settings by mainViewModel.settings.collectAsStateWithLifecycle()
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass

            val localizedContext = remember(settings.language.code) {
                createLocalizedContext(this, settings.language.code)
            }
            CompositionLocalProvider(LocalContext provides localizedContext) {
                TubeTheme(
                    themeMode = settings.themeMode,
                    dynamicColor = settings.dynamicColor,
                    accentPalette = settings.accentPalette,
                ) {
                    TubeAppShell(
                        mainViewModel = mainViewModel,
                        widthSizeClass = widthSizeClass,
                        onEnterPip = ::triggerPictureInPicture,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val settings = mainViewModel.settings.value
        val playerState = mainViewModel.playerState.value
        if (settings.pipEnabled && playerState.isPlaying && playerState.isExpanded && !playerState.isAudioOnly) {
            triggerPictureInPicture()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        mainViewModel.playerController.setPipMode(isInPictureInPictureMode)
    }

    private fun triggerPictureInPicture() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataUrl = intent?.dataString ?: return
        if (dataUrl.contains("youtube.com") || dataUrl.contains("youtu.be")) {
            val videoId = ExtractorMapper.extractVideoId(dataUrl)
            if (videoId.isNotBlank() && !dataUrl.contains("/channel/") && !dataUrl.contains("/playlist")) {
                mainViewModel.playVideo(
                    VideoItem(
                        id = videoId,
                        url = dataUrl,
                        title = "Loading video…",
                        channelName = "",
                        thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                    )
                )
            }
        }
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun createLocalizedContext(base: Context, langCode: String): Context {
        val locale = Locale.forLanguageTag(langCode)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        val localizedRes = base.createConfigurationContext(config).resources
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = localizedRes
        }
    }
}
