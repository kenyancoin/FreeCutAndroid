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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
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
import com.freecut.app.data.FitMode
import com.freecut.app.data.TextStylePreset
import com.freecut.app.data.TransitionType
import com.freecut.app.engine.VideoExportEngine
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
    val activeClip = activePos?.clip

    LaunchedEffect(activeClip?.id, activeClip?.speed, activeClip?.volume) {
        activeClip?.let { clip ->
            videoPlayer.playbackParameters = PlaybackParameters(clip.speed)
            videoPlayer.volume = clip.volume
        }
    }

    // Live GPU preview for Filters & Adjustments
    var appliedEffectsOnce by remember { mutableStateOf(false) }
    LaunchedEffect(activeClip?.id, activeClip?.filter, activeClip?.adjustments) {
        val clip = activeClip ?: return@LaunchedEffect
        val effects = VideoExportEngine.buildColorAndFilterEffects(clip)
        if (effects.isEmpty() && !appliedEffectsOnce) return@LaunchedEffect
        delay(120)
        try {
            videoPlayer.setVideoEffects(effects)
            videoPlayer.prepare()
            appliedEffectsOnce = true
        } catch (_: Throwable) { }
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

    var fadeAlpha = 0f
    var zoomScale = 1f
    if (activePos != null) {
        val elapsed = (uiState.playheadMs - activePos.startMs).coerceAtLeast(0L)
        val remaining = (activePos.endMs - uiState.playheadMs).coerceAtLeast(0L)
        when (activePos.clip.transition) {
            TransitionType.FADE_BLACK -> {
                val fIn = (elapsed / 600f).coerceIn(0f, 1f)
                val fOut = (remaining / 600f).coerceIn(0f, 1f)
                fadeAlpha = (1f - minOf(fIn, fOut)).coerceIn(0f, 0.95f)
            }
            TransitionType.ZOOM_IN -> {
                val p = (elapsed / 650f).coerceIn(0f, 1f)
                zoomScale = 1.28f - 0.28f * p
            }
            TransitionType.NONE -> Unit
        }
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

        // Outer Canvas Frame (Background Color + Padding)
        Box(
            modifier = ratioModifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(uiState.canvasBackground.colorHex))
                .padding(uiState.framePaddingPct.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(uiState.cornerRadiusDp.dp))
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
                            view.resizeMode = if (uiState.fitMode == FitMode.FILL) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        }
                    )

                    if (fadeAlpha > 0f) {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = fadeAlpha)))
                    }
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

            // Live Styled Text Overlays
            uiState.textOverlays
                .filter { uiState.playheadMs in it.startMs..it.endMs }
                .forEach { overlay ->
                    val align = when {
                        overlay.verticalFraction < 0.35f -> Alignment.TopCenter
                        overlay.verticalFraction > 0.65f -> Alignment.BottomCenter
                        else -> Alignment.Center
                    }
                    val pillModifier = if (overlay.style.bgColorHex != null) {
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(overlay.style.bgColorHex))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    } else Modifier

                    Text(
                        text = overlay.text,
                        color = Color(overlay.style.textColorHex),
                        fontSize = overlay.fontSizeSp.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = if (overlay.style == TextStylePreset.CINEMA_SERIF) FontFamily.Serif else FontFamily.Default,
                        fontStyle = if (overlay.style == TextStylePreset.CINEMA_SERIF) FontStyle.Italic else FontStyle.Normal,
                        textAlign = TextAlign.Center,
                        style = if (overlay.style.bgColorHex == null) {
                            TextStyle(
                                shadow = Shadow(
                                    color = if (overlay.style == TextStylePreset.FIRE_RED) Color.White else Color.Black,
                                    blurRadius = 10f
                                )
                            )
                        } else TextStyle.Default,
                        modifier = Modifier
                            .align(align)
                            .padding(horizontal = 16.dp, vertical = 24.dp)
                            .then(pillModifier)
                    )
                }
        }
    }
}