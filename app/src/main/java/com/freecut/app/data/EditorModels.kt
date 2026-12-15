package com.freecut.app.data

import android.net.Uri
import java.util.UUID

enum class FilterType(val label: String) {
    NONE("Normal"),
    GRAYSCALE("B&W"),
    WARM_SUNSET("Sunset"),
    VIVID_NATURE("Nature"),
    COOL_SNOW("Snow")
}

enum class TransitionType(val label: String) {
    NONE("None"),
    FADE_BLACK("Fade"),
    ZOOM_IN("Zoom")
}

enum class AspectRatio(val ratio: Float, val label: String) {
    PORTRAIT_9_16(9f / 16f, "9:16"),
    LANDSCAPE_16_9(16f / 9f, "16:9"),
    SQUARE_1_1(1f, "1:1")
}

data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val name: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val filter: FilterType = FilterType.NONE,
    val transition: TransitionType = TransitionType.NONE,
    val volume: Float = 1f,
    val speed: Float = 1f
) {
    val clipDurationMs: Long
        get() = (((trimEndMs - trimStartMs).coerceAtLeast(100L)) / speed).toLong()
}

data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val colorArgb: Int = android.graphics.Color.WHITE,
    val fontSizeSp: Float = 26f,
    val verticalFraction: Float = 0.78f
)

data class StickerItem(
    val id: String = UUID.randomUUID().toString(),
    val emoji: String,
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.4f
)

data class AudioTrackItem(
    val uri: Uri,
    val name: String,
    val volume: Float = 0.6f
)

data class ClipTimelinePosition(
    val clip: VideoClip,
    val startMs: Long,
    val endMs: Long
)

data class EditorUiState(
    val clips: List<VideoClip> = emptyList(),
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val stickers: List<StickerItem> = emptyList(),
    val music: AudioTrackItem? = null,
    val aspectRatio: AspectRatio = AspectRatio.PORTRAIT_9_16,
    val selectedClipId: String? = null,
    val selectedTextId: String? = null,
    val selectedStickerId: String? = null,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val statusMessage: String? = null
) {
    val totalDurationMs: Long
        get() {
            val videoTotal = clips.sumOf { it.clipDurationMs }
            val textMax = textOverlays.maxOfOrNull { it.endMs } ?: 0L
            val stickerMax = stickers.maxOfOrNull { it.endMs } ?: 0L
            return maxOf(videoTotal, textMax, stickerMax)
        }

    fun clipLayout(): List<ClipTimelinePosition> {
        var cursor = 0L
        return clips.map { clip ->
            val dur = clip.clipDurationMs
            val pos = ClipTimelinePosition(clip, cursor, cursor + dur)
            cursor += dur
            pos
        }
    }
}