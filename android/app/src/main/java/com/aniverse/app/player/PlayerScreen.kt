package com.aniverse.app.player

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.aniverse.app.ui.components.ErrorState
import com.aniverse.app.ui.components.FullScreenLoading
import com.aniverse.app.util.formatDuration
import com.aniverse.app.util.mediaUrl
import kotlinx.coroutines.delay

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(vm: PlayerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val info = vm.info
    val error = vm.error
    val loading = vm.loading

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            setHandleAudioBecomingNoisy(true)
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var buffering by remember { mutableStateOf(true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    var speed by remember { mutableStateOf(1f) }
    var volume by remember { mutableStateOf(1f) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showAudioMenu by remember { mutableStateOf(false) }
    var showSubtitleMenu by remember { mutableStateOf(false) }
    var subtitlesOn by remember { mutableStateOf(false) }
    var audioGroups by remember { mutableStateOf<List<TrackGroup>>(emptyList()) }

    DisposableEffect(Unit) {
        onDispose {
            vm.saveProgress(player.currentPosition, player.duration)
            player.release()
        }
    }

    // Pause and save when the user leaves the app (home button, lock, call).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                player.pause()
                vm.saveProgress(player.currentPosition, player.duration)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED && vm.info?.autoplay == true && vm.hasNext()) {
                    vm.playNext()
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(info?.episodeId) {
        val current = info ?: return@LaunchedEffect
        val uri = mediaUrl(current.hlsUrl ?: current.videoUrl) ?: return@LaunchedEffect
        val subtitles = current.subtitles.mapIndexed { index, subtitle ->
            val subUrl = mediaUrl(subtitle.url) ?: return@mapIndexed null
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                .setMimeType(MimeTypes.TEXT_VTT)
                .setLanguage(subtitle.lang)
                .setLabel(subtitle.label ?: subtitle.lang)
                .setSelectionFlags(if (index == 0) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }.filterNotNull()

        val item = MediaItem.Builder()
            .setUri(uri)
            .setSubtitleConfigurations(subtitles)
            .build()

        player.setMediaItem(item, (current.resumeAtSec * 1000).toLong())
        player.prepare()
        player.playWhenReady = true
        controlsVisible = true
    }

    LaunchedEffect(player) {
        while (true) {
            isPlaying = player.isPlaying
            position = player.currentPosition.coerceAtLeast(0)
            player.duration.takeIf { it > 0 }?.let { duration = it }
            delay(500)
        }
    }

    LaunchedEffect(player) {
        while (true) {
            delay(10_000)
            vm.saveProgress(player.currentPosition, player.duration)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(4000)
            controlsVisible = false
        }
    }

    Box(modifier = Modifier
        .fillMaxSize()
        .background(Color.Black)) {
        when {
            info == null && loading -> FullScreenLoading("Starting stream...")
            info == null && error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ErrorState(error) { vm.retry() }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onBack) { Text("Go back") }
                }
            }
            else -> {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setBackgroundColor(android.graphics.Color.BLACK)
                            this.player = player
                        }
                    },
                    update = { it.player = player },
                    modifier = Modifier.fillMaxSize(),
                )

                // Tap area for the controls
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { controlsVisible = !controlsVisible }
                )

                if (buffering) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(42.dp),
                    )
                }

                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    info?.titleName.orEmpty(),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                )
                                Text(
                                    buildString {
                                        append("E${info?.episodeNumber ?: 1}")
                                        info?.episodeName?.let { append(" · $it") }
                                    },
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 12.sp,
                                )
                            }
                            Box {
                                TextButton(onClick = {
                                    audioGroups = player.currentTracks.groups
                                        .filter { it.type == C.TRACK_TYPE_AUDIO }
                                        .map { it.mediaTrackGroup }
                                    showAudioMenu = true
                                }) {
                                    Text("Audio", color = Color.White, fontSize = 12.sp)
                                }
                                DropdownMenu(expanded = showAudioMenu, onDismissRequest = { showAudioMenu = false }) {
                                    audioGroups.forEach { group ->
                                        Text(
                                            text = group.getFormat(0).label
                                                ?: group.getFormat(0).language
                                                ?: "Audio",
                                            modifier = Modifier
                                                .clickable {
                                                    player.trackSelectionParameters = player.trackSelectionParameters
                                                        .buildUpon()
                                                        .setOverrideForType(TrackSelectionOverride(group, 0))
                                                        .build()
                                                    showAudioMenu = false
                                                }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                            Box {
                                TextButton(onClick = { showSubtitleMenu = true }) {
                                    Text("Subtitles", color = Color.White, fontSize = 12.sp)
                                }
                                DropdownMenu(expanded = showSubtitleMenu, onDismissRequest = { showSubtitleMenu = false }) {
                                    Text(
                                        "Off",
                                        modifier = Modifier
                                            .clickable {
                                                player.trackSelectionParameters = player.trackSelectionParameters
                                                    .buildUpon()
                                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                                    .build()
                                                subtitlesOn = false
                                                showSubtitleMenu = false
                                            }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                    )
                                    info?.subtitles?.forEach { subtitle ->
                                        Text(
                                            subtitle.label ?: subtitle.lang,
                                            modifier = Modifier
                                                .clickable {
                                                    player.trackSelectionParameters = player.trackSelectionParameters
                                                        .buildUpon()
                                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                                        .setPreferredTextLanguage(subtitle.lang)
                                                        .build()
                                                    subtitlesOn = true
                                                    showSubtitleMenu = false
                                                }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                            Box {
                                TextButton(onClick = { showSpeedMenu = true }) {
                                    Text("${speed}x", color = Color.White, fontSize = 12.sp)
                                }
                                DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                                    SPEEDS.forEach { option ->
                                        Text(
                                            "${option}x",
                                            modifier = Modifier
                                                .clickable {
                                                    speed = option
                                                    player.setPlaybackSpeed(option)
                                                    showSpeedMenu = false
                                                }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }) {
                                Text("-10s", color = Color.White)
                            }
                            Spacer(Modifier.width(18.dp))
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable {
                                        if (player.isPlaying) player.pause() else player.play()
                                        controlsVisible = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                            Spacer(Modifier.width(18.dp))
                            TextButton(onClick = { player.seekTo(player.currentPosition + 10_000) }) {
                                Text("+10s", color = Color.White)
                            }
                            if (vm.hasNext()) {
                                Spacer(Modifier.width(18.dp))
                                OutlinedButton(onClick = { vm.playNext() }) {
                                    Text("Next episode", color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(formatDuration(position / 1000), color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = dragPosition ?: if (duration > 0) position.toFloat() / duration else 0f,
                                onValueChange = { dragPosition = it },
                                onValueChangeFinished = {
                                    dragPosition?.let { player.seekTo((it * duration).toLong()) }
                                    dragPosition = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                            )
                            Text(formatDuration(duration / 1000), color = Color.White, fontSize = 12.sp)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Vol", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                            Slider(
                                value = volume,
                                onValueChange = {
                                    volume = it
                                    player.volume = it
                                },
                                modifier = Modifier
                                    .width(110.dp)
                                    .padding(horizontal = 6.dp),
                            )
                            Spacer(Modifier.weight(1f))
                            if (subtitlesOn) {
                                Text("CC on", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                            } else {
                                Text("CC off", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
