package com.freecut.app.data

import android.net.Uri
import java.util.UUID

enum class FilterType(val label: String, val swatchHex: Long) {
    NONE("Original", 0xFF666677),
    WARM_SUNSET("Sunset", 0xFFFF7E5F),
    VIVID_NATURE("Nature", 0xFF1DB954),
    COOL_SNOW("Snow", 0xFF66A6FF),
    TEAL_ORANGE("Teal/Org", 0xFF00B4DB),
    GRAYSCALE("Noir B&W", 0xFF333333),
    RETRO_FILM("Retro", 0xFFC79081),
    CYBERPUNK("Cyber", 0xFFF953C6),
    MOODY_DARK("Moody", 0xFF232526),
    WARM_PEACH("Peach", 0xFFFF9A9E),
    DREAMY_FADE("Dreamy", 0xFFA18CD1),
    HIGH_DRAMA("Drama", 0xFF1E3C72)
}

enum class TransitionType(val label: String) {
    NONE("None"),
    FADE_BLACK("Fade"),
    ZOOM_IN("Zoom")
}

enum class AspectRatio(val ratio: Float, val label: String) {
    PORTRAIT_9_16(9f / 16f, "9:16"),
    LANDSCAPE_16_9(16f / 9f, "16:9"),
    SQUARE_1_1(1f, "1:1"),
    PORTRAIT_4_5(4f / 5f, "4:5")
}

enum class FitMode(val label: String) {
    FIT("Fit"),
    FILL("Fill / Crop")
}

enum class CanvasBackground(val label: String, val colorHex: Long) {
    BLACK("Black", 0xFF000000),
    CHARCOAL("Charcoal", 0xFF181822),
    MIDNIGHT("Midnight", 0xFF0F1B33),
    DEEP_PURPLE("Violet", 0xFF201138),
    CREAM("Light", 0xFFF2F2F7)
}

enum class TextStylePreset(val label: String, val textColorHex: Int, val bgColorHex: Int?) {
    CLASSIC("Classic", android.graphics.Color.WHITE, null),
    VIRAL_YELLOW("Yellow Pop", android.graphics.Color.YELLOW, null),
    NEON_CYBER("Neon", android.graphics.Color.CYAN, 0xCC0A0A14.toInt()),
    HIGHLIGHT_BOX("Highlight", android.graphics.Color.BLACK, android.graphics.Color.YELLOW),
    CINEMA_SERIF("Cinema", 0xFFF4F4F4.toInt(), null),
    FIRE_RED("Fire", 0xFFFF5252.toInt(), null)
}

data class ClipAdjustments(
    val brightness: Float = 0f,   // -45f..45f
    val contrast: Float = 0f,     // -0.5f..0.7f
    val saturation: Float = 0f,   // -100f..100f
    val warmth: Float = 0f,       // 0f..1f
    val hue: Float = 0f           // -180f..180f
)

data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val name: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val filter: FilterType = FilterType.NONE,
    val adjustments: ClipAdjustments = ClipAdjustments(),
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
    val style: TextStylePreset = TextStylePreset.CLASSIC,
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
    val fitMode: FitMode = FitMode.FIT,
    val canvasBackground: CanvasBackground = CanvasBackground.BLACK,
    val framePaddingPct: Float = 0f,
    val cornerRadiusDp: Float = 0f,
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