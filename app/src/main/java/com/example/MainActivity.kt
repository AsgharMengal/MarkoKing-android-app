package com.example

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.util.Consumer
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.MarkoKingApi
import com.example.ui.TvUiState
import com.example.ui.TvViewModel
import com.example.ui.components.AdminPopupDialog
import com.example.ui.components.BlockedAccessScreen
import com.example.ui.components.ChannelGridSection
import com.example.ui.components.CreateAccountDialog
import com.example.ui.components.LiveTickerBanner
import com.example.ui.components.MandatoryForceUpdateScreen
import com.example.ui.components.MyAccountWatchTimeDialog
import com.example.ui.components.NetworkSelectorDialog
import com.example.ui.components.NotificationsDialog
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.SupportChatDialog
import com.example.ui.components.TopAppBarSection
import com.example.ui.components.VideoPlayerSection
import com.example.ui.components.WarningBanner
import com.example.ui.components.WelcomeDialog
import com.example.ui.theme.JazzPink
import com.example.ui.theme.MarkoKingTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ZongLime
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private var canAutoEnterPipOnLeaveHint: Boolean = false
    private var lastVideoRect: Rect = Rect()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#060913")),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#060913")),
        )
        setContent {
            val tvViewModel: TvViewModel = viewModel()
            val state by tvViewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(state.isDarkTheme) {
                if (state.isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#060913")),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#060913")),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.parseColor("#F1F5FB"), AndroidColor.parseColor("#CBD5E1")),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.parseColor("#F1F5FB"), AndroidColor.parseColor("#CBD5E1")),
                    )
                }
            }

            MarkoKingAppRoot(
                state = state,
                viewModel = tvViewModel,
                onPipCapabilityUpdate = { allowed, bounds ->
                    canAutoEnterPipOnLeaveHint = allowed
                    lastVideoRect = bounds
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
                    ) {
                        runCatching {
                            setPictureInPictureParams(buildPipParams(bounds, autoEnter = allowed))
                        }
                    }
                },
                onManualEnterPip = {
                    enterPipSafely()
                },
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S &&
            canAutoEnterPipOnLeaveHint
        ) {
            enterPipSafely()
        }
    }

    private fun enterPipSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            canAutoEnterPipOnLeaveHint
        ) {
            runCatching {
                enterPictureInPictureMode(buildPipParams(lastVideoRect, autoEnter = true))
            }
        }
    }

    private fun buildPipParams(bounds: Rect, autoEnter: Boolean): PictureInPictureParams {
        val ratio = if (bounds.width() > 0 && bounds.height() > 0) {
            val raw = bounds.width().toFloat() / bounds.height().toFloat()
            val clamped = raw.coerceIn(0.45f, 2.35f)
            Rational((clamped * 100).roundToInt(), 100)
        } else {
            Rational(16, 9)
        }
        val builder = PictureInPictureParams.Builder().setAspectRatio(ratio)
        if (bounds.width() > 0 && bounds.height() > 0) {
            builder.setSourceRectHint(bounds)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }
}

@Composable
private fun MarkoKingAppRoot(
    state: TvUiState,
    viewModel: TvViewModel,
    onPipCapabilityUpdate: (Boolean, Rect) -> Unit,
    onManualEnterPip: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val snackbarHostState = remember { SnackbarHostState() }
    var videoBounds by remember { mutableStateOf(Rect()) }

    val accentColor: Color = when (state.network) {
        "jazz_tv" -> JazzPink
        "zong_tv" -> ZongLime
        else -> NeonCyan
    }

    // Listen for PiP mode transitions
    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            viewModel.setInPipMode(info.isInPictureInPictureMode)
        }
        activity?.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            activity?.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    // Update PiP eligibility and source rect
    LaunchedEffect(
        videoBounds,
        state.isBlocked,
        state.isForceUpdateRequired,
        state.currentChannel?.id,
    ) {
        val allowed = !state.isBlocked && !state.isForceUpdateRequired && state.currentChannel != null
        onPipCapabilityUpdate(allowed, videoBounds)
    }

    // Handle fullscreen orientation and immersive system bars
    LaunchedEffect(state.isFullscreen, state.isInPipMode) {
        val win = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, win.decorView)
        if (state.isFullscreen && !state.isInPipMode) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Show Snackbar toasts
    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Back from fullscreen
    BackHandler(enabled = state.isFullscreen && !state.isForceUpdateRequired && !state.isBlocked) {
        viewModel.setFullscreen(false)
    }

    MarkoKingTheme(darkTheme = state.isDarkTheme, accentColor = NeonCyan) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = if (state.isFullscreen || state.isInPipMode) {
                WindowInsets(0, 0, 0, 0)
            } else {
                WindowInsets.safeDrawing
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding),
            ) {
                when {
                    // Priority 1: Admin-controlled Mandatory App Update Lock Screen
                    state.isForceUpdateRequired -> {
                        MandatoryForceUpdateScreen(
                            updateInfo = state.updateInfo,
                            isChecking = state.isCheckingUpdate,
                            onInstallUpdate = {
                                openExternalUrl(context, state.updateInfo.apkUrl)
                            },
                            onRecheck = {
                                viewModel.checkVersionManually(fromForceScreen = true)
                            },
                        )
                    }

                    // Priority 2: Admin Ban / IP Block Lock Screen
                    state.isBlocked -> {
                        BlockedAccessScreen(
                            userId = state.userId,
                            reason = state.blockReason,
                            onContactSupport = { viewModel.openSupportChat() },
                        )
                    }

                    // Priority 3: Picture-in-Picture or Fullscreen Player
                    state.isInPipMode || state.isFullscreen -> {
                        VideoPlayerSection(
                            channel = state.currentChannel,
                            isFullscreen = state.isFullscreen,
                            isInPipMode = state.isInPipMode,
                            shouldPauseForLock = false,
                            sleepSecondsRemaining = state.sleepSecondsRemaining,
                            networkSpeedTypeLabel = state.networkSpeedTypeLabel,
                            accentColor = accentColor,
                            onPlayingStateChanged = { viewModel.setPlayingState(it) },
                            onToggleFullscreen = { viewModel.setFullscreen(!state.isFullscreen) },
                            onEnterPip = onManualEnterPip,
                            onPreviousChannel = { viewModel.playPreviousChannel() },
                            onNextChannel = { viewModel.playNextChannel() },
                            onOpenSleepTimer = { viewModel.openSleepTimerDialog() },
                            onBoundsChanged = { rect ->
                                videoBounds = Rect(
                                    rect.left.roundToInt(),
                                    rect.top.roundToInt(),
                                    rect.right.roundToInt(),
                                    rect.bottom.roundToInt(),
                                )
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Priority 4: Standard Portrait / Adaptive Tablet & Landscape TV UI
                    else -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            TopAppBarSection(
                                network = state.network,
                                accentColor = accentColor,
                                unreadNotifCount = state.unreadNotifCount,
                                hasUnreadChat = state.hasUnreadChat,
                                sleepSecondsRemaining = state.sleepSecondsRemaining,
                                isDarkTheme = state.isDarkTheme,
                                onSwitchNetwork = { viewModel.switchNetworkToggle() },
                                onOpenNotifications = { viewModel.openNotifications() },
                                onOpenWelcome = { viewModel.openWelcomeDialog() },
                                onOpenMyAccount = { viewModel.openMyAccountDialog() },
                                onOpenSupportChat = { viewModel.openSupportChat() },
                                onOpenSleepTimer = { viewModel.openSleepTimerDialog() },
                                onToggleTheme = { viewModel.toggleTheme() },
                                onCheckAppUpdate = { viewModel.checkVersionManually(fromForceScreen = false) },
                                onOpenWhatsAppChannel = {
                                    openExternalUrl(context, MarkoKingApi.WHATSAPP_CHANNEL_URL)
                                },
                                onShareApp = { shareMarkoKingApp(context) },
                            )

                            if (state.warningMessage.isNotBlank()) {
                                WarningBanner(
                                    message = state.warningMessage,
                                    onAcknowledge = { viewModel.acknowledgeWarning() },
                                )
                            }

                            if (state.tickerText.isNotBlank()) {
                                LiveTickerBanner(text = state.tickerText)
                            }

                            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                val isWide = maxWidth >= 720.dp
                                val gridCols = when {
                                    isWide && maxWidth >= 1100.dp -> 3
                                    isWide -> 2
                                    maxWidth >= 540.dp -> 4
                                    else -> 3
                                }

                                if (isWide) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        VideoPlayerSection(
                                            channel = state.currentChannel,
                                            isFullscreen = false,
                                            isInPipMode = false,
                                            shouldPauseForLock = false,
                                            sleepSecondsRemaining = state.sleepSecondsRemaining,
                                            networkSpeedTypeLabel = state.networkSpeedTypeLabel,
                                            accentColor = accentColor,
                                            onPlayingStateChanged = { viewModel.setPlayingState(it) },
                                            onToggleFullscreen = { viewModel.setFullscreen(true) },
                                            onEnterPip = onManualEnterPip,
                                            onPreviousChannel = { viewModel.playPreviousChannel() },
                                            onNextChannel = { viewModel.playNextChannel() },
                                            onOpenSleepTimer = { viewModel.openSleepTimerDialog() },
                                            onBoundsChanged = { rect ->
                                                videoBounds = Rect(
                                                    rect.left.roundToInt(),
                                                    rect.top.roundToInt(),
                                                    rect.right.roundToInt(),
                                                    rect.bottom.roundToInt(),
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1.35f)
                                                .fillMaxHeight(),
                                        )
                                        ChannelGridSection(
                                            currentChannel = state.currentChannel,
                                            channels = state.filteredChannels,
                                            categoryTabs = state.categoryTabs,
                                            selectedCategory = state.selectedCategory,
                                            searchQuery = state.searchQuery,
                                            favorites = state.favorites,
                                            streamHealthMap = state.streamHealthMap,
                                            accentColor = accentColor,
                                            gridColumns = gridCols,
                                            onSelectCategory = { viewModel.selectCategory(it) },
                                            onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                                            onSelectChannel = { viewModel.selectChannel(it) },
                                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                                            onRequestChannel = { prefill -> viewModel.openSupportChat(prefill) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                        )
                                    }
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        VideoPlayerSection(
                                            channel = state.currentChannel,
                                            isFullscreen = false,
                                            isInPipMode = false,
                                            shouldPauseForLock = false,
                                            sleepSecondsRemaining = state.sleepSecondsRemaining,
                                            networkSpeedTypeLabel = state.networkSpeedTypeLabel,
                                            accentColor = accentColor,
                                            onPlayingStateChanged = { viewModel.setPlayingState(it) },
                                            onToggleFullscreen = { viewModel.setFullscreen(true) },
                                            onEnterPip = onManualEnterPip,
                                            onPreviousChannel = { viewModel.playPreviousChannel() },
                                            onNextChannel = { viewModel.playNextChannel() },
                                            onOpenSleepTimer = { viewModel.openSleepTimerDialog() },
                                            onBoundsChanged = { rect ->
                                                videoBounds = Rect(
                                                    rect.left.roundToInt(),
                                                    rect.top.roundToInt(),
                                                    rect.right.roundToInt(),
                                                    rect.bottom.roundToInt(),
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f),
                                        )
                                        ChannelGridSection(
                                            currentChannel = state.currentChannel,
                                            channels = state.filteredChannels,
                                            categoryTabs = state.categoryTabs,
                                            selectedCategory = state.selectedCategory,
                                            searchQuery = state.searchQuery,
                                            favorites = state.favorites,
                                            streamHealthMap = state.streamHealthMap,
                                            accentColor = accentColor,
                                            gridColumns = gridCols,
                                            onSelectCategory = { viewModel.selectCategory(it) },
                                            onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                                            onSelectChannel = { viewModel.selectChannel(it) },
                                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                                            onRequestChannel = { prefill -> viewModel.openSupportChat(prefill) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Modals & Popups (only when not locked by Force Update)
                if (!state.isForceUpdateRequired) {
                    if (state.showNetworkDialog && !state.isBlocked) {
                        NetworkSelectorDialog(
                            currentNetwork = state.network,
                            onSelect = { viewModel.selectNetwork(it) },
                        )
                    }
                    if (state.showCreateAccountDialog && !state.isBlocked) {
                        CreateAccountDialog(
                            isRegistering = state.isRegistering,
                            onRegister = { name, wa -> viewModel.registerAccount(name, wa) },
                        )
                    }
                    if (state.showWelcomeDialog && !state.isBlocked && !state.showNetworkDialog && !state.showCreateAccountDialog) {
                        WelcomeDialog(
                            username = state.username,
                            totalUsers = state.totalUsers,
                            hideOnStartup = state.hideWelcomeOnStartup,
                            onToggleHideOnStartup = { viewModel.setHideWelcomeOnStartup(it) },
                            onWhatsApp = { openExternalUrl(context, MarkoKingApi.WHATSAPP_CHANNEL_URL) },
                            onShare = { shareMarkoKingApp(context) },
                            onDismiss = { viewModel.closeWelcomeDialog() },
                        )
                    }
                    if (state.showMyAccountDialog) {
                        MyAccountWatchTimeDialog(
                            username = state.username,
                            userId = state.userId,
                            network = state.network,
                            watchSeconds = state.watchSeconds,
                            channelHistory = state.channelHistory,
                            onDismiss = { viewModel.closeMyAccountDialog() },
                        )
                    }
                    if (state.showSleepTimerDialog) {
                        SleepTimerDialog(
                            remainingSeconds = state.sleepSecondsRemaining,
                            onSelectMinutes = { viewModel.setSleepTimerMinutes(it) },
                            onDismiss = { viewModel.closeSleepTimerDialog() },
                        )
                    }
                    if (state.showNotificationsDialog) {
                        NotificationsDialog(
                            notifications = state.notifications,
                            onSelectNotification = { viewModel.openNotificationAsPopup(it) },
                            onDismiss = { viewModel.closeNotifications() },
                        )
                    }
                    if (state.activeAdminPopup != null && !state.isBlocked) {
                        AdminPopupDialog(
                            popup = state.activeAdminPopup,
                            onOpenLink = { url -> openExternalUrl(context, url) },
                            onSendReply = { reply -> viewModel.sendQuickReply(reply) },
                            onDismiss = { viewModel.dismissAdminPopup() },
                        )
                    }
                    if (state.showSupportChatDialog) {
                        SupportChatDialog(
                            savedWhatsapp = state.whatsapp,
                            prefillMessage = state.chatPrefill,
                            messages = state.chatMessages,
                            onSendMessage = { wa, msg -> viewModel.sendChatMessage(wa, msg) },
                            onDismiss = { viewModel.closeSupportChat() },
                        )
                    }
                }
            }
        }
    }
}

private fun openExternalUrl(context: Context, rawUrl: String) {
    val clean = rawUrl.trim().ifBlank { MarkoKingApi.SITE_URL }
    val normalized = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun shareMarkoKingApp(context: Context) {
    runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "MarkoKING Live Tv")
            putExtra(
                Intent.EXTRA_TEXT,
                "Watch Free Pakistani, Sports, News & Drama Live TV Channels on MarkoKING TV!\n${MarkoKingApi.SITE_URL}",
            )
        }
        val chooser = Intent.createChooser(sendIntent, "Share MarkoKING TV").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
