package com.freecut.app.viewmodel

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.freecut.app.data.AspectRatio
import com.freecut.app.data.AudioTrackItem
import com.freecut.app.data.EditorUiState
import com.freecut.app.data.FilterType
import com.freecut.app.data.StickerItem
import com.freecut.app.data.TextOverlayItem
import com.freecut.app.data.TransitionType
import com.freecut.app.data.VideoClip
import com.freecut.app.engine.VideoExportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    fun addVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val newClips = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val duration = readDurationMs(uri).coerceAtLeast(1000L)
                    val name = readDisplayName(uri) ?: "Clip"
                    VideoClip(
                        uri = uri,
                        name = name,
                        sourceDurationMs = duration,
                        trimStartMs = 0L,
                        trimEndMs = duration
                    )
                }
            }
            if (newClips.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        clips = state.clips + newClips,
                        selectedClipId = newClips.first().id,
                        selectedTextId = null,
                        selectedStickerId = null
                    )
                }
            }
        }
    }

    fun setBackgroundMusic(uri: Uri) {
        val name = readDisplayName(uri) ?: "Background Music"
        _uiState.update { it.copy(music = AudioTrackItem(uri = uri, name = name)) }
    }

    fun removeMusic() {
        _uiState.update { it.copy(music = null) }
    }

    fun updateMusicVolume(volume: Float) {
        _uiState.update { state ->
            state.copy(music = state.music?.copy(volume = volume.coerceIn(0f, 1f)))
        }
    }

    fun selectClip(clipId: String?) {
        _uiState.update { it.copy(selectedClipId = clipId, selectedTextId = null, selectedStickerId = null) }
    }

    fun selectText(textId: String?) {
        _uiState.update { it.copy(selectedTextId = textId, selectedClipId = null, selectedStickerId = null) }
    }

    fun selectSticker(stickerId: String?) {
        _uiState.update { it.copy(selectedStickerId = stickerId, selectedClipId = null, selectedTextId = null) }
    }

    fun setAspectRatio(ratio: AspectRatio) {
        _uiState.update { it.copy(aspectRatio = ratio) }
    }

    fun setPlaying(playing: Boolean) {
        _uiState.update { it.copy(isPlaying = playing) }
    }

    fun togglePlay() {
        _uiState.update { state ->
            val restart = if (!state.isPlaying && state.playheadMs >= state.totalDurationMs) 0L else state.playheadMs
            state.copy(isPlaying = !state.isPlaying, playheadMs = restart)
        }
    }

    fun updatePlayhead(ms: Long) {
        _uiState.update { state ->
            state.copy(playheadMs = ms.coerceIn(0L, state.totalDurationMs.coerceAtLeast(0L)))
        }
    }

    fun splitClipAtPlayhead() {
        _uiState.update { state ->
            val playhead = state.playheadMs
            val layout = state.clipLayout()
            val target = layout.firstOrNull { playhead > it.startMs + 150 && playhead < it.endMs - 150 }
                ?: return@update state.copy(statusMessage = "Move playhead inside a clip to split it.")

            val index = state.clips.indexOfFirst { it.id == target.clip.id }
            if (index == -1) return@update state

            val orig = state.clips[index]
            val timelineOffsetMs = playhead - target.startMs
            val sourceSplitMs = orig.trimStartMs + (timelineOffsetMs * orig.speed).toLong()

            val firstHalf = orig.copy(trimEndMs = sourceSplitMs)
            val secondHalf = VideoClip(
                uri = orig.uri,
                name = orig.name,
                sourceDurationMs = orig.sourceDurationMs,
                trimStartMs = sourceSplitMs,
                trimEndMs = orig.trimEndMs,
                filter = orig.filter,
                transition = orig.transition,
                volume = orig.volume,
                speed = orig.speed
            )

            val updated = state.clips.toMutableList().apply {
                removeAt(index)
                add(index, secondHalf)
                add(index, firstHalf)
            }
            state.copy(clips = updated, selectedClipId = secondHalf.id, isPlaying = false)
        }
    }

    fun deleteSelected() {
        _uiState.update { state ->
            when {
                state.selectedClipId != null -> {
                    val remaining = state.clips.filterNot { it.id == state.selectedClipId }
                    state.copy(
                        clips = remaining,
                        selectedClipId = null,
                        isPlaying = false,
                        playheadMs = state.playheadMs.coerceAtMost(remaining.sumOf { it.clipDurationMs })
                    )
                }
                state.selectedTextId != null -> {
                    state.copy(
                        textOverlays = state.textOverlays.filterNot { it.id == state.selectedTextId },
                        selectedTextId = null
                    )
                }
                state.selectedStickerId != null -> {
                    state.copy(
                        stickers = state.stickers.filterNot { it.id == state.selectedStickerId },
                        selectedStickerId = null
                    )
                }
                else -> state
            }
        }
    }

    fun moveSelectedClip(direction: Int) {
        _uiState.update { state ->
            val id = state.selectedClipId ?: return@update state
            val idx = state.clips.indexOfFirst { it.id == id }
            val targetIdx = idx + direction
            if (idx == -1 || targetIdx !in state.clips.indices) return@update state

            val updated = state.clips.toMutableList()
            val item = updated.removeAt(idx)
            updated.add(targetIdx, item)
            state.copy(clips = updated, isPlaying = false)
        }
    }

    fun updateSelectedTrim(trimStartMs: Long, trimEndMs: Long) {
        _uiState.update { state ->
            val id = state.selectedClipId ?: return@update state
            state.copy(
                isPlaying = false,
                clips = state.clips.map { clip ->
                    if (clip.id == id) {
                        val safeStart = trimStartMs.coerceIn(0L, (clip.sourceDurationMs - 500L).coerceAtLeast(0L))
                        val safeEnd = trimEndMs.coerceIn((safeStart + 500L).coerceAtMost(clip.sourceDurationMs), clip.sourceDurationMs)
                        clip.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
                    } else clip
                }
            )
        }
    }

    fun updateSelectedFilter(filter: FilterType) {
        _uiState.update { state ->
            val id = state.selectedClipId ?: return@update state
            state.copy(clips = state.clips.map { if (it.id == id) it.copy(filter = filter) else it })
        }
    }

    fun updateSelectedTransition(transition: TransitionType) {
        _uiState.update { state ->
            val id = state.selectedClipId ?: return@update state
            state.copy(clips = state.clips.map { if (it.id == id) it.copy(transition = transition) else it })
        }
    }

    fun updateSelectedSpeed(speed: Float) {
        _uiState.update { state ->
            val id = state.selectedClipId ?: return@update state
            state.copy(clips = state.clips.map { if (it.id == id) it.copy(speed = speed) else it })
        }
    }

    fun updateSelectedVolume(volume: Float) {
        _uiState.update { state ->
            val id = state.selectedClipId ?: return@update state
            state.copy(clips = state.clips.map { if (it.id == id) it.copy(volume = volume) else it })
        }
    }

    fun addTextOverlay(text: String, durationMs: Long = 3000L, colorArgb: Int = android.graphics.Color.WHITE) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            val start = state.playheadMs
            val item = TextOverlayItem(
                text = clean,
                startMs = start,
                endMs = start + durationMs.coerceAtLeast(500L),
                colorArgb = colorArgb
            )
            state.copy(
                textOverlays = state.textOverlays + item,
                selectedTextId = item.id,
                selectedClipId = null,
                selectedStickerId = null
            )
        }
    }

    fun addSticker(emoji: String, durationMs: Long = 3000L) {
        _uiState.update { state ->
            val start = state.playheadMs
            val item = StickerItem(
                emoji = emoji,
                startMs = start,
                endMs = start + durationMs.coerceAtLeast(500L)
            )
            state.copy(
                stickers = state.stickers + item,
                selectedStickerId = item.id,
                selectedClipId = null,
                selectedTextId = null
            )
        }
    }

    fun updateSelectedStickerPosition(xFraction: Float, yFraction: Float) {
        _uiState.update { state ->
            val id = state.selectedStickerId ?: return@update state
            state.copy(
                stickers = state.stickers.map {
                    if (it.id == id) it.copy(
                        xFraction = xFraction.coerceIn(0.1f, 0.9f),
                        yFraction = yFraction.coerceIn(0.1f, 0.9f)
                    ) else it
                }
            )
        }
    }

    fun exportVideo() {
        val current = _uiState.value
        if (current.isExporting) return

        _uiState.update { it.copy(isPlaying = false, isExporting = true, exportProgress = 0f, statusMessage = null) }

        VideoExportEngine.export(
            context = getApplication(),
            clips = current.clips,
            textOverlays = current.textOverlays,
            stickers = current.stickers,
            music = current.music,
            aspectRatio = current.aspectRatio,
            onProgress = { progress ->
                _uiState.update { it.copy(exportProgress = progress) }
            },
            onSuccess = { savedPath ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 1f,
                        statusMessage = "Export saved to $savedPath"
                    )
                }
            },
            onError = { message ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 0f,
                        statusMessage = "Export error: $message"
                    )
                }
            }
        )
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun readDurationMs(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(getApplication(), uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3000L
        } catch (_: Exception) {
            3000L
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun readDisplayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}