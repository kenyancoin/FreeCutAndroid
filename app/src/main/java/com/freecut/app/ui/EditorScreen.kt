package com.freecut.app.ui

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.freecut.app.data.AspectRatio
import com.freecut.app.data.FilterType
import com.freecut.app.data.TransitionType
import com.freecut.app.ui.components.PreviewPlayer
import com.freecut.app.ui.components.TimelineView
import com.freecut.app.viewmodel.EditorViewModel

private enum class ActivePanel { NONE, TRIM, FILTER, TRANSITION, SPEED, VOLUME, STICKER_POS }

@Composable
fun EditorScreen(viewModel: EditorViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    var activePanel by remember { mutableStateOf(ActivePanel.NONE) }
    var showRatioMenu by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showStickerDialog by remember { mutableStateOf(false) }
    var newTextValue by remember { mutableStateOf("") }
    var selectedTextColor by remember { mutableIntStateOf(AndroidColor.WHITE) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris -> viewModel.addVideos(uris) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { viewModel.setBackgroundMusic(it) } }

    val selectedClip = uiState.clips.firstOrNull { it.id == uiState.selectedClipId }
    val selectedSticker = uiState.stickers.firstOrNull { it.id == uiState.selectedStickerId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07070A))
            .systemBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111116))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("FreeCut", color = Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box {
                    TextButton(onClick = { showRatioMenu = true }) {
                        Text(uiState.aspectRatio.label, color = Color.White, fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = showRatioMenu, onDismissRequest = { showRatioMenu = false }) {
                        AspectRatio.entries.forEach { ratio ->
                            DropdownMenuItem(
                                text = { Text(ratio.label) },
                                onClick = { viewModel.setAspectRatio(ratio); showRatioMenu = false }
                            )
                        }
                    }
                }

                IconButton(onClick = {
                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Add Video", tint = Color.White)
                }

                IconButton(onClick = { audioPicker.launch("audio/*") }) {
                    Icon(Icons.Default.MusicNote, contentDescription = "Add Music", tint = Color(0xFF95D5B2))
                }

                Button(
                    onClick = { viewModel.exportVideo() },
                    enabled = uiState.clips.isNotEmpty() && !uiState.isExporting,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Export", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        // Preview Canvas
        PreviewPlayer(
            uiState = uiState,
            onPlayheadChanged = { viewModel.updatePlayhead(it) },
            onPlaybackEnded = { viewModel.setPlaying(false); viewModel.updatePlayhead(0L) },
            modifier = Modifier.weight(1f).padding(12.dp)
        )

        // Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.setPlaying(false); viewModel.updatePlayhead(0L) }) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Restart", tint = Color.White)
            }
            IconButton(
                onClick = { if (uiState.clips.isNotEmpty()) viewModel.togglePlay() },
                modifier = Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF00E5FF))
            ) {
                Icon(
                    imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.Black
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "${formatMs(uiState.playheadMs)} / ${formatMs(uiState.totalDurationMs)}",
                color = Color(0xFF00E5FF),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Multi-Track Timeline
        TimelineView(
            uiState = uiState,
            onSelectClip = { viewModel.selectClip(it) },
            onSelectText = { viewModel.selectText(it) },
            onSelectSticker = {
                viewModel.selectSticker(it)
                activePanel = ActivePanel.STICKER_POS
            },
            onScrubPlayhead = { viewModel.setPlaying(false); viewModel.updatePlayhead(it) }
        )

        // Contextual Sub-Panel
        if (activePanel != ActivePanel.NONE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF191922))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                when (activePanel) {
                    ActivePanel.TRIM -> {
                        if (selectedClip == null) {
                            Text("Select a video clip on the timeline to trim it.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        } else {
                            Text(
                                text = "Trim: ${formatMs(selectedClip.trimStartMs)} — ${formatMs(selectedClip.trimEndMs)}",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                            RangeSlider(
                                value = selectedClip.trimStartMs.toFloat()..selectedClip.trimEndMs.toFloat(),
                                valueRange = 0f..selectedClip.sourceDurationMs.toFloat().coerceAtLeast(500f),
                                onValueChange = { range ->
                                    viewModel.updateSelectedTrim(range.start.toLong(), range.endInclusive.toLong())
                                }
                            )
                        }
                    }

                    ActivePanel.FILTER -> {
                        if (selectedClip == null) {
                            Text("Select a video clip first.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        } else {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterType.entries.forEach { filter ->
                                    FilterChip(
                                        selected = selectedClip.filter == filter,
                                        onClick = { viewModel.updateSelectedFilter(filter) },
                                        label = { Text(filter.label, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    ActivePanel.TRANSITION -> {
                        if (selectedClip == null) {
                            Text("Select a video clip first.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TransitionType.entries.forEach { trans ->
                                    FilterChip(
                                        selected = selectedClip.transition == trans,
                                        onClick = { viewModel.updateSelectedTransition(trans) },
                                        label = { Text(trans.label, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    ActivePanel.SPEED -> {
                        if (selectedClip == null) {
                            Text("Select a video clip first.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { spd ->
                                    FilterChip(
                                        selected = selectedClip.speed == spd,
                                        onClick = { viewModel.updateSelectedSpeed(spd) },
                                        label = { Text("${spd}x", fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    ActivePanel.VOLUME -> {
                        if (selectedClip != null) {
                            Text("Clip Volume: ${(selectedClip.volume * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                            Slider(value = selectedClip.volume, onValueChange = { viewModel.updateSelectedVolume(it) })
                        }
                        uiState.music?.let { music ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Music Volume: ${(music.volume * 100).toInt()}%", color = Color(0xFF95D5B2), fontSize = 12.sp)
                                TextButton(onClick = { viewModel.removeMusic() }) {
                                    Text("Remove", color = Color(0xFFFF4757), fontSize = 12.sp)
                                }
                            }
                            Slider(value = music.volume, onValueChange = { viewModel.updateMusicVolume(it) })
                        }
                        if (selectedClip == null && uiState.music == null) {
                            Text("Select a clip or add background music.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        }
                    }

                    ActivePanel.STICKER_POS -> {
                        if (selectedSticker == null) {
                            Text("Tap a sticker on the timeline to move it.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        } else {
                            Text("Move Sticker ${selectedSticker.emoji}", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = selectedSticker.xFraction,
                                valueRange = 0.1f..0.9f,
                                onValueChange = { x -> viewModel.updateSelectedStickerPosition(x, selectedSticker.yFraction) }
                            )
                            Slider(
                                value = selectedSticker.yFraction,
                                valueRange = 0.1f..0.9f,
                                onValueChange = { y -> viewModel.updateSelectedStickerPosition(selectedSticker.xFraction, y) }
                            )
                        }
                    }

                    ActivePanel.NONE -> Unit
                }
            }
        }

        // Bottom CapCut Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111116))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ToolButton("Split", Icons.Default.ContentCut) { viewModel.splitClipAtPlayhead() }
            ToolButton("Trim", Icons.Default.Tune, activePanel == ActivePanel.TRIM) {
                activePanel = if (activePanel == ActivePanel.TRIM) ActivePanel.NONE else ActivePanel.TRIM
            }
            ToolButton("Transition", Icons.Default.BlurOn, activePanel == ActivePanel.TRANSITION) {
                activePanel = if (activePanel == ActivePanel.TRANSITION) ActivePanel.NONE else ActivePanel.TRANSITION
            }
            ToolButton("Filter", Icons.Default.AutoAwesome, activePanel == ActivePanel.FILTER) {
                activePanel = if (activePanel == ActivePanel.FILTER) ActivePanel.NONE else ActivePanel.FILTER
            }
            ToolButton("Sticker", Icons.Default.EmojiEmotions) { showStickerDialog = true }
            ToolButton("Text", Icons.Default.Title) { showTextDialog = true }
            ToolButton("Speed", Icons.Default.Speed, activePanel == ActivePanel.SPEED) {
                activePanel = if (activePanel == ActivePanel.SPEED) ActivePanel.NONE else ActivePanel.SPEED
            }
            ToolButton("Volume", Icons.Default.VolumeUp, activePanel == ActivePanel.VOLUME) {
                activePanel = if (activePanel == ActivePanel.VOLUME) ActivePanel.NONE else ActivePanel.VOLUME
            }
            ToolButton("Left", Icons.Default.ChevronLeft) { viewModel.moveSelectedClip(-1) }
            ToolButton("Right", Icons.Default.ChevronRight) { viewModel.moveSelectedClip(1) }
            ToolButton("Delete", Icons.Default.Delete, tint = Color(0xFFFF4757)) { viewModel.deleteSelected() }
        }
    }

    // Sticker Picker Dialog
    if (showStickerDialog) {
        AlertDialog(
            onDismissRequest = { showStickerDialog = false },
            title = { Text("Add Sticker") },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    listOf("🔥", "😂", "❤️", "✨", "🎬", "💯", "👑", "🚀").forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 32.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.addSticker(emoji)
                                    activePanel = ActivePanel.STICKER_POS
                                    showStickerDialog = false
                                }
                                .padding(6.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStickerDialog = false }) { Text("Close") }
            }
        )
    }

    // Add Text Overlay Dialog
    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add Text Caption") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newTextValue,
                        onValueChange = { newTextValue = it },
                        label = { Text("Caption text") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            AndroidColor.WHITE to Color.White,
                            AndroidColor.CYAN to Color(0xFF00E5FF),
                            AndroidColor.YELLOW to Color.Yellow,
                            AndroidColor.MAGENTA to Color(0xFFFF66CC)
                        ).forEach { (argb, composeColor) ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(composeColor)
                                    .clickable { selectedTextColor = argb }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addTextOverlay(newTextValue, colorArgb = selectedTextColor)
                    newTextValue = ""
                    showTextDialog = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (uiState.isExporting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Rendering Video...") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(progress = { uiState.exportProgress }, modifier = Modifier.fillMaxWidth())
                    Text("${(uiState.exportProgress * 100).toInt()}% complete")
                }
            },
            confirmButton = {}
        )
    }

    uiState.statusMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearStatus() },
            title = { Text("FreeCut") },
            text = { Text(msg) },
            confirmButton = {
                Button(onClick = { viewModel.clearStatus() }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun ToolButton(
    label: String,
    icon: ImageVector,
    selected: Boolean = false,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    val activeTint = if (selected) Color(0xFF00E5FF) else tint
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = activeTint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(label, color = activeTint, fontSize = 11.sp)
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    val mins = totalSec / 60
    val secs = totalSec % 60
    val tenths = (ms % 1000) / 100
    return "%02d:%02d.%d".format(mins, secs, tenths)
}