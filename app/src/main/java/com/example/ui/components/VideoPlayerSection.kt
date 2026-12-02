package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.Channel
import com.example.data.QualityOption
import com.example.data.ResizeModeOption
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StatusOffline
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerSection(
    channel: Channel?,
    isFullscreen: Boolean,
    isInPipMode: Boolean,
    shouldPauseForLock: Boolean,
    sleepSecondsRemaining: Int,
    networkSpeedTypeLabel: String,
    accentColor: Color,
    onPlayingStateChanged: (Boolean) -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onPreviousChannel: () -> Unit,
    onNextChannel: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentShouldPause by rememberUpdatedState(shouldPauseForLock)
    val currentInPip by rememberUpdatedState(isInPipMode)
    val currentChannel by rememberUpdatedState(channel)

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var hasFatalError by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var isFastSpeed by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableStateOf(ResizeModeOption.FIT) }
    var downloadKbps by remember { mutableIntStateOf(0) }
    var bufferPercent by remember { mutableIntStateOf(0) }
    var activeHeight by remember { mutableIntStateOf(0) }
    var qualityOptions by remember {
        mutableStateOf(listOf(QualityOption(label = "Auto", height = 0, isAuto = true)))
    }
    var selectedQuality by remember {
        mutableStateOf(QualityOption(label = "Auto", height = 0, isAuto = true))
    }
    var showQualityMenu by remember { mutableStateOf(false) }
    var usedBackup by remember { mutableStateOf(false) }
    var retryCounter by remember { mutableIntStateOf(0) }

    var hudType by remember { mutableStateOf<String?>(null) } // "brightness" or "volume"
    var hudValue by remember { mutableFloatStateOf(0.5f) }

    val exoPlayer = remember(context) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; MarkoKING TV) AppleWebKit/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(12_000)
        val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build().apply {
                playWhenReady = true
            }
    }

    // Listen to ExoPlayer state, tracks, video size & fallback errors
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                onPlayingStateChanged(playing)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING ||
                    (playbackState == Player.STATE_IDLE && !hasFatalError)
                if (playbackState == Player.STATE_READY) {
                    hasFatalError = false
                    isBuffering = false
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    activeHeight = videoSize.height
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val options = mutableListOf(QualityOption(label = "Auto", height = 0, isAuto = true))
                val seenHeights = mutableSetOf<Int>()
                tracks.groups.forEach { group ->
                    if (group.type == C.TRACK_TYPE_VIDEO) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            if (format.height > 0 && seenHeights.add(format.height)) {
                                options.add(
                                    QualityOption(
                                        label = "${format.height}p",
                                        height = format.height,
                                        bitrateKbps = (format.bitrate / 1000).coerceAtLeast(0),
                                        isAuto = false,
                                    )
                                )
                            }
                        }
                    }
                }
                qualityOptions = listOf(options.first()) + options.drop(1).sortedByDescending { it.height }
            }

            override fun onPlayerError(error: PlaybackException) {
                val ch = currentChannel
                if (ch != null && !usedBackup && ch.backupUrl.isNotBlank()) {
                    usedBackup = true
                    hasFatalError = false
                    isBuffering = true
                    exoPlayer.setMediaItem(MediaItem.fromUri(ch.backupUrl))
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    hasFatalError = true
                    isBuffering = false
                    onPlayingStateChanged(false)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            onPlayingStateChanged(false)
            exoPlayer.release()
        }
    }

    // Lifecycle pause/resume (respecting PiP)
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!currentInPip) {
                        exoPlayer.playWhenReady = false
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (!currentShouldPause && currentChannel != null && !hasFatalError) {
                        exoPlayer.playWhenReady = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Load stream whenever channel or retryCounter changes
    LaunchedEffect(channel?.id, retryCounter, shouldPauseForLock) {
        if (shouldPauseForLock) {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
            return@LaunchedEffect
        }
        val url = channel?.primaryUrl.orEmpty()
        if (url.isNotBlank()) {
            usedBackup = false
            hasFatalError = false
            isBuffering = true
            activeHeight = 0
            selectedQuality = QualityOption(label = "Auto", height = 0, isAuto = true)
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .build()
            exoPlayer.setMediaItem(MediaItem.fromUri(url))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    // Pause automatically when sleep timer expires
    var prevSleep by remember { mutableIntStateOf(sleepSecondsRemaining) }
    LaunchedEffect(sleepSecondsRemaining) {
        if (prevSleep > 0 && sleepSecondsRemaining == 0) {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
        prevSleep = sleepSecondsRemaining
    }

    // Monitor download speed KB/s and buffer percentage every second
    LaunchedEffect(exoPlayer) {
        var lastBytes = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
        var lastTime = System.currentTimeMillis()
        while (true) {
            delay(1000)
            val nowBytes = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
            val nowTime = System.currentTimeMillis()
            val dtMs = (nowTime - lastTime).coerceAtLeast(1L)
            val diffBytes = (nowBytes - lastBytes).coerceAtLeast(0L)
            downloadKbps = ((diffBytes * 1000L) / dtMs / 1024L).toInt()
            lastBytes = nowBytes
            lastTime = nowTime
            bufferPercent = exoPlayer.bufferedPercentage.coerceIn(0, 99)
        }
    }

    // Auto-hide controls after 4 seconds
    LaunchedEffect(controlsVisible, isPlaying, isLocked, showQualityMenu) {
        if (controlsVisible && isPlaying && !isLocked && !showQualityMenu) {
            delay(4000)
            controlsVisible = false
        }
    }

    // Auto-hide brightness/volume HUD
    LaunchedEffect(hudType, hudValue) {
        if (hudType != null) {
            delay(1100)
            hudType = null
        }
    }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInWindow())
            }
            .then(
                if (isInPipMode) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(isLocked) {
                            detectTapGestures(
                                onTap = {
                                    controlsVisible = !controlsVisible
                                    if (!controlsVisible) showQualityMenu = false
                                },
                                onPress = {
                                    tryAwaitRelease()
                                    if (isFastSpeed) {
                                        isFastSpeed = false
                                        exoPlayer.playbackParameters = PlaybackParameters(1.0f)
                                    }
                                },
                                onLongPress = {
                                    if (!isLocked) {
                                        isFastSpeed = true
                                        exoPlayer.playbackParameters = PlaybackParameters(2.0f)
                                    }
                                },
                            )
                        }
                        .pointerInput(isLocked) {
                            if (isLocked) return@pointerInput
                            var isLeftSide = true
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    isLeftSide = offset.x < size.width / 2f
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val delta = -dragAmount / size.height.coerceAtLeast(1) * 1.4f
                                    if (isLeftSide) {
                                        val activity = context as? Activity
                                        val win = activity?.window
                                        if (win != null) {
                                            val lp = win.attributes
                                            val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                            val next = (cur + delta).coerceIn(0.05f, 1.0f)
                                            lp.screenBrightness = next
                                            win.attributes = lp
                                            hudType = "brightness"
                                            hudValue = next
                                        }
                                    } else if (audioManager != null) {
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        val curNorm = if (hudType == "volume") hudValue else curVol.toFloat() / maxVol
                                        val nextNorm = (curNorm + delta).coerceIn(0f, 1f)
                                        val targetVol = (nextNorm * maxVol).toInt().coerceIn(0, maxVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        isMuted = targetVol == 0
                                        exoPlayer.volume = if (isMuted) 0f else 1f
                                        hudType = "volume"
                                        hudValue = nextNorm
                                    }
                                },
                            )
                        }
                }
            ),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize().testTag("exo_player_view"),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            update = { playerView ->
                playerView.player = exoPlayer
                playerView.keepScreenOn = isPlaying
                playerView.resizeMode = when (resizeMode) {
                    ResizeModeOption.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    ResizeModeOption.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    ResizeModeOption.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            },
        )

        // Custom Buffering / Loading Overlay matching Screenshots 3 & 4
        if (isBuffering && !hasFatalError && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xD90A152C), Color(0xF5040812))
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = NeonCyan.copy(alpha = 0.08f),
                        radius = size.minDimension * 0.48f,
                        style = Stroke(width = 2f),
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = 0.05f),
                        radius = size.minDimension * 0.72f,
                        style = Stroke(width = 2f),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                        CircularProgressIndicator(
                            color = NeonCyan,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            strokeWidth = 3.5.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Icon(
                            imageVector = Icons.Rounded.LiveTv,
                            contentDescription = "Loading stream",
                            tint = NeonCyan,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "MarkoKING Live TV",
                            color = NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = channel?.name ?: "Loading Channel",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusChipPill(text = "Loading... $bufferPercent%", accent = NeonCyan)
                        StatusChipPill(
                            text = "$networkSpeedTypeLabel • ↓ $downloadKbps KB/s",
                            accent = Color(0xFF94A3B8),
                        )
                    }
                }
            }
        }

        // Stream Error Overlay with Retry
        if (hasFatalError && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE6050812)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Stream offline",
                        tint = StatusOffline,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = "${channel?.name ?: "Channel"} abhi offline hai ya stream load nahi hui",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Button(
                        onClick = { retryCounter++ },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                        modifier = Modifier.testTag("player_retry_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry Stream", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2.0x Hold-Speed Boost Badge
        AnimatedVisibility(
            visible = isFastSpeed && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(1.dp, NeonCyan, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Icon(Icons.Rounded.FastForward, contentDescription = "2.0x speed", tint = NeonCyan, modifier = Modifier.size(16.dp))
                Text("2.0x Speed", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Brightness / Volume Swipe HUD
        AnimatedVisibility(
            visible = hudType != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            val isBright = hudType == "brightness"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xD90A1020))
                    .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = if (isBright) Icons.Rounded.BrightnessHigh else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = hudType,
                    tint = NeonCyan,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "${if (isBright) "Brightness" else "Volume"} ${(hudValue * 100).toInt()}%",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Pro Player Controls Overlay
        if (!isInPipMode) {
            if (isLocked) {
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                ) {
                    IconButton(
                        onClick = { isLocked = false },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .border(1.dp, NeonCyan, CircleShape)
                            .testTag("player_unlock_button"),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Unlock screen", tint = NeonCyan)
                    }
                }
            } else {
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.68f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.72f),
                                    )
                                )
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        // Top Row Controls
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        ) {
                            Text(
                                text = channel?.name ?: "MarkoKING TV",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )

                            IconButton(
                                onClick = onOpenSleepTimer,
                                modifier = Modifier.size(48.dp).testTag("player_sleep_timer_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = "Sleep Timer",
                                    tint = if (sleepSecondsRemaining > 0) NeonCyan else Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            Text(
                                text = if (isFastSpeed) "2.0x" else "1.0x",
                                color = if (isFastSpeed) NeonCyan else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                            )

                            Spacer(Modifier.width(6.dp))

                            Box {
                                val qualityText = if (selectedQuality.isAuto && activeHeight > 0) {
                                    "Auto • ${activeHeight}p"
                                } else if (selectedQuality.isAuto) {
                                    "Auto"
                                } else {
                                    selectedQuality.label
                                }
                                Text(
                                    text = qualityText,
                                    color = NeonCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                        .clickable { showQualityMenu = true }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                        .testTag("player_quality_button"),
                                )
                                DropdownMenu(
                                    expanded = showQualityMenu,
                                    onDismissRequest = { showQualityMenu = false },
                                ) {
                                    qualityOptions.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                val suffix = if (option.bitrateKbps > 0) " (${option.bitrateKbps} kbps)" else ""
                                                Text(
                                                    text = "${option.label}$suffix",
                                                    fontWeight = if (option == selectedQuality) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (option == selectedQuality) NeonCyan else MaterialTheme.colorScheme.onSurface,
                                                )
                                            },
                                            onClick = {
                                                selectedQuality = option
                                                showQualityMenu = false
                                                applyVideoQuality(exoPlayer, option)
                                            },
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = onEnterPip,
                                modifier = Modifier.size(48.dp).testTag("player_pip_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = "Picture in Picture",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        // Center Prev / Play-Pause / Next Row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            IconButton(
                                onClick = onPreviousChannel,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.52f))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    .testTag("player_prev_button"),
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous channel", tint = Color.White)
                            }

                            IconButton(
                                onClick = {
                                    if (exoPlayer.isPlaying) {
                                        exoPlayer.playWhenReady = false
                                        exoPlayer.pause()
                                    } else {
                                        exoPlayer.playWhenReady = true
                                        exoPlayer.play()
                                    }
                                },
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                                    .testTag("player_play_pause_button"),
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }

                            IconButton(
                                onClick = onNextChannel,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.52f))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    .testTag("player_next_button"),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next channel", tint = Color.White)
                            }
                        }

                        // Bottom Row Controls
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                        ) {
                            IconButton(
                                onClick = { isLocked = true },
                                modifier = Modifier.size(48.dp).testTag("player_lock_button"),
                            ) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = "Lock screen", tint = Color.White, modifier = Modifier.size(20.dp))
                            }

                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    exoPlayer.volume = if (isMuted) 0f else 1f
                                },
                                modifier = Modifier.size(48.dp).testTag("player_mute_button"),
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            // Red LIVE badge + KB/s pill
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(StatusOffline.copy(alpha = 0.22f))
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(StatusOffline)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("LIVE", color = StatusOffline, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                }

                                Text(
                                    text = "↓ $downloadKbps KB/s",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }

                            Spacer(Modifier.weight(1f))

                            IconButton(
                                onClick = {
                                    val entries = ResizeModeOption.entries
                                    resizeMode = entries[(entries.indexOf(resizeMode) + 1) % entries.size]
                                },
                                modifier = Modifier.size(48.dp).testTag("player_resize_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AspectRatio,
                                    contentDescription = "Resize ${resizeMode.label}",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            IconButton(
                                onClick = onToggleFullscreen,
                                modifier = Modifier.size(48.dp).testTag("player_fullscreen_button"),
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = if (isFullscreen) "Exit Fullscreen" else "Fullscreen",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun applyVideoQuality(exoPlayer: ExoPlayer, option: QualityOption) {
    val builder = exoPlayer.trackSelectionParameters.buildUpon()
    if (option.isAuto || option.height <= 0) {
        builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
    } else {
        builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        for (group in exoPlayer.currentTracks.groups) {
            if (group.type == C.TRACK_TYPE_VIDEO) {
                for (i in 0 until group.length) {
                    if (group.getTrackFormat(i).height == option.height) {
                        builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, i))
                        exoPlayer.trackSelectionParameters = builder.build()
                        return
                    }
                }
            }
        }
    }
    exoPlayer.trackSelectionParameters = builder.build()
}

@Composable
private fun StatusChipPill(text: String, accent: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
        )
    }
}
