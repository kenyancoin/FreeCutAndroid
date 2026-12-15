package com.freecut.app.ui.components

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.freecut.app.data.EditorUiState
import com.freecut.app.data.FilterType
import com.freecut.app.data.TransitionType
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PreviewPlayer(
    uiState: EditorUiState,
    onPlayheadChanged: (Long) -> Unit,
    onPlaybackEnded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val layout = remember(uiState.clips) { uiState.clipLayout() }
    val currentLayout by rememberUpdatedState(layout)
    val currentOnPlayhead by rememberUpdatedState(onPlayheadChanged)
    val currentOnEnded by rememberUpdatedState(onPlaybackEnded)

    val videoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    val musicPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            videoPlayer.release()
            musicPlayer.release()
        }
    }

    val playlistKey = remember(uiState.clips) {
        uiState.clips.map { Triple(it.id, it.trimStartMs, it.trimEndMs) }
    }
    LaunchedEffect(playlistKey) {
        val items = uiState.clips.map { clip ->
            MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs)
                        .setEndPositionMs(clip.trimEndMs)
                        .build()
                )
                .build()
        }
        videoPlayer.setMediaItems(items)
        videoPlayer.prepare()
    }

    LaunchedEffect(uiState.music?.uri) {
        val music = uiState.music
        if (music == null) {
            musicPlayer.stop()
            musicPlayer.clearMediaItems()
        } else {
            musicPlayer.setMediaItem(MediaItem.fromUri(music.uri))
            musicPlayer.prepare()
        }
    }

    LaunchedEffect(uiState.music?.volume) {
        uiState.music?.let { musicPlayer.volume = it.volume }
    }

    val activePos = layout.firstOrNull { uiState.playheadMs in it.startMs..it.endMs }
        ?: layout.lastOrNull()

    LaunchedEffect(activePos?.clip?.id, activePos?.clip?.speed, activePos?.clip?.volume) {
        activePos?.clip?.let { clip ->
            videoPlayer.playbackParameters = PlaybackParameters(clip.speed)
            videoPlayer.volume = clip.volume
        }
    }

    LaunchedEffect(uiState.playheadMs, uiState.isPlaying, layout) {
        if (!uiState.isPlaying && layout.isNotEmpty()) {
            val targetIdx = layout.indexOfFirst {
                uiState.playheadMs >= it.startMs && uiState.playheadMs <= it.endMs
            }.let { if (it == -1) layout.lastIndex else it }

            val pos = layout[targetIdx]
            val offsetInClipMs = ((uiState.playheadMs - pos.startMs).coerceAtLeast(0L) * pos.clip.speed).toLong()
            videoPlayer.seekTo(targetIdx, offsetInClipMs)
        }
    }

    LaunchedEffect(uiState.isPlaying, playlistKey) {
        if (uiState.isPlaying && currentLayout.isNotEmpty()) {
            videoPlayer.play()
            if (uiState.music != null) {
                musicPlayer.seekTo(uiState.playheadMs)
                musicPlayer.play()
            }
            while (true) {
                val idx = videoPlayer.currentMediaItemIndex
                if (idx in currentLayout.indices) {
                    val item = currentLayout[idx]
                    val timelinePos = item.startMs + (videoPlayer.currentPosition / item.clip.speed).toLong()
                    currentOnPlayhead(timelinePos.coerceAtMost(uiState.totalDurationMs))
                }
                if (videoPlayer.playbackState == Player.STATE_ENDED) {
                    currentOnEnded()
                    break
                }
                delay(50)
            }
        } else {
            videoPlayer.pause()
            musicPlayer.pause()
        }
    }

    // Live transition preview helpers
    var fadeAlpha = 0f
    var zoomScale = 1f
    if (activePos != null) {
        val elapsedInClip = (uiState.playheadMs - activePos.startMs).coerceAtLeast(0L)
        val remainingInClip = (activePos.endMs - uiState.playheadMs).coerceAtLeast(0L)
        when (activePos.clip.transition) {
            TransitionType.FADE_BLACK -> {
                val fadeIn = (elapsedInClip / 600f).coerceIn(0f, 1f)
                val fadeOut = (remainingInClip / 600f).coerceIn(0f, 1f)
                fadeAlpha = (1f - minOf(fadeIn, fadeOut)).coerceIn(0f, 0.95f)
            }
            TransitionType.ZOOM_IN -> {
                val p = (elapsedInClip / 650f).coerceIn(0f, 1f)
                zoomScale = 1.28f - 0.28f * p
            }
            TransitionType.NONE -> Unit
        }
    }

    val previewTint = when (activePos?.clip?.filter) {
        FilterType.GRAYSCALE -> Color(0x55222222)
        FilterType.WARM_SUNSET -> Color(0x33FF8822)
        FilterType.VIVID_NATURE -> Color(0x2800E676)
        FilterType.COOL_SNOW -> Color(0x3300B0FF)
        else -> Color.Transparent
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val ratioModifier = if (uiState.aspectRatio.ratio < 1f) {
            Modifier
                .fillMaxHeight()
                .aspectRatio(uiState.aspectRatio.ratio, matchHeightConstraintsFirst = true)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(uiState.aspectRatio.ratio)
        }

        Box(
            modifier = ratioModifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (uiState.clips.isEmpty()) {
                Text(
                    text = "Tap + Video to start editing",
                    color = Color(0xFF8E8E9E),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            } else {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                        },
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = videoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== videoPlayer) view.player = videoPlayer
                    }
                )

                if (previewTint != Color.Transparent) {
                    Box(modifier = Modifier.fillMaxSize().background(previewTint))
                }
                if (fadeAlpha > 0f) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = fadeAlpha)))
                }
            }

            // Live Stickers
            uiState.stickers
                .filter { uiState.playheadMs in it.startMs..it.endMs }
                .forEach { sticker ->
                    val align = BiasAlignment(
                        horizontalBias = (sticker.xFraction * 2f - 1f).coerceIn(-0.9f, 0.9f),
                        verticalBias = (sticker.yFraction * 2f - 1f).coerceIn(-0.9f, 0.9f)
                    )
                    Text(
                        text = sticker.emoji,
                        fontSize = 44.sp,
                        modifier = Modifier.align(align)
                    )
                }

            // Live Text Overlays
            uiState.textOverlays
                .filter { uiState.playheadMs in it.startMs..it.endMs }
                .forEach { overlay ->
                    val align = when {
                        overlay.verticalFraction < 0.35f -> Alignment.TopCenter
                        overlay.verticalFraction > 0.65f -> Alignment.BottomCenter
                        else -> Alignment.Center
                    }
                    Text(
                        text = overlay.text,
                        color = Color(overlay.colorArgb),
                        fontSize = overlay.fontSizeSp.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        style = TextStyle(shadow = Shadow(color = Color.Black, blurRadius = 10f)),
                        modifier = Modifier
                            .align(align)
                            .padding(horizontal = 16.dp, vertical = 28.dp)
                    )
                }
        }
    }
}