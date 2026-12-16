package com.freecut.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brightness6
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.freecut.app.data.CanvasBackground
import com.freecut.app.data.FilterType
import com.freecut.app.data.FitMode
import com.freecut.app.data.TextStylePreset
import com.freecut.app.data.TransitionType
import com.freecut.app.ui.components.PreviewPlayer
import com.freecut.app.ui.components.TimelineView
import com.freecut.app.viewmodel.EditorViewModel

private enum class ActivePanel {
    NONE, TRIM, FILTERS, ADJUST, LAYOUT, STYLES, TRANSITION, SPEED, VOLUME, STICKER_POS
}

@Composable
fun EditorScreen(viewModel: EditorViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    var activePanel by remember { mutableStateOf(ActivePanel.NONE) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showStickerDialog by remember { mutableStateOf(false) }
    var newTextValue by remember { mutableStateOf("") }
    var chosenTextStyle by remember { mutableStateOf(TextStylePreset.CLASSIC) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris -> viewModel.addVideos(uris) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { viewModel.setBackgroundMusic(it) } }

    val selectedClip = uiState.clips.firstOrNull { it.id == uiState.selectedClipId }
    val selectedText = uiState.textOverlays.firstOrNull { it.id == uiState.selectedTextId }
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
                TextButton(onClick = {
                    activePanel = if (activePanel == ActivePanel.LAYOUT) ActivePanel.NONE else ActivePanel.LAYOUT
                }) {
                    Text("${uiState.aspectRatio.label} • ${uiState.fitMode.label}", color = Color.White, fontSize = 11.sp)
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

        // Video Preview
        PreviewPlayer(
            uiState = uiState,
            onPlayheadChanged = { viewModel.updatePlayhead(it) },
            onPlaybackEnded = { viewModel.setPlaying(false); viewModel.updatePlayhead(0L) },
            modifier = Modifier.weight(1f).padding(10.dp)
        )

        // Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.setPlaying(false); viewModel.updatePlayhead(0L) }) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Restart", tint = Color.White)
            }
            IconButton(
                onClick = { if (uiState.clips.isNotEmpty()) viewModel.togglePlay() },
                modifier = Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF00E5FF))
            ) {
                Icon(
                    imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.Black
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text("${formatMs(uiState.playheadMs)} / ${formatMs(uiState.totalDurationMs)}", color = Color(0xFF00E5FF), fontSize = 12.sp)
        }

        // Timeline with Direct Drag-Trim Handles
        TimelineView(
            uiState = uiState,
            onSelectClip = { viewModel.selectClip(it) },
            onSelectText = {
                viewModel.selectText(it)
                activePanel = ActivePanel.STYLES
            },
            onSelectSticker = {
                viewModel.selectSticker(it)
                activePanel = ActivePanel.STICKER_POS
            },
            onTrimClipDelta = { id, dStart, dEnd -> viewModel.adjustClipTrimDelta(id, dStart, dEnd) },
            onScrubPlayhead = { viewModel.setPlaying(false); viewModel.updatePlayhead(it) }
        )

        // Scrollable Tool Sub-Panel
        if (activePanel != ActivePanel.NONE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 205.dp)
                    .background(Color(0xFF191922))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (activePanel) {
                    ActivePanel.TRIM -> {
                        if (selectedClip == null) {
                            Text("Select a video clip on the timeline to trim it.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Trim: ${formatMs(selectedClip.trimStartMs)} — ${formatMs(selectedClip.trimEndMs)}", color = Color.White, fontSize = 12.sp)
                                Text("Or drag cyan handles", color = Color(0xFF00E5FF), fontSize = 11.sp)
                            }
                            RangeSlider(
                                value = selectedClip.trimStartMs.toFloat()..selectedClip.trimEndMs.toFloat(),
                                valueRange = 0f..selectedClip.sourceDurationMs.toFloat().coerceAtLeast(500f),
                                onValueChange = { r -> viewModel.updateSelectedTrim(r.start.toLong(), r.endInclusive.toLong()) }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { viewModel.trimStartToPlayhead() }, modifier = Modifier.weight(1f)) {
                                    Text("⇤ Trim Start Here", fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = { viewModel.trimEndToPlayhead() }, modifier = Modifier.weight(1f)) {
                                    Text("Trim End Here ⇥", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    ActivePanel.FILTERS -> {
                        if (selectedClip == null) {
                            Text("Select a video clip first.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        } else {
                            Text("Choose Filter (${selectedClip.filter.label})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilterType.entries.forEach { filter ->
                                    val selected = selectedClip.filter == filter
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(66.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) Color(0xFF143642) else Color(0xFF22222E))
                                            .border(if (selected) 2.dp else 1.dp, if (selected) Color(0xFF00E5FF) else Color.Transparent, RoundedCornerShape(10.dp))
                                            .clickable { viewModel.updateSelectedFilter(filter) }
                                            .padding(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(32.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(filter.swatchHex))
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(filter.label, color = Color.White, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    ActivePanel.ADJUST -> {
                        if (selectedClip == null) {
                            Text("Select a video clip first.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        } else {
                            val adj = selectedClip.adjustments
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Color Adjustments", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                TextButton(onClick = { viewModel.resetSelectedAdjustments() }) {
                                    Text("Reset", color = Color(0xFF00E5FF), fontSize = 12.sp)
                                }
                            }
                            AdjustSlider("Brightness", adj.brightness, -45f..45f) { viewModel.updateSelectedAdjustments(adj.copy(brightness = it)) }
                            AdjustSlider("Contrast", adj.contrast * 100f, -50f..70f) { viewModel.updateSelectedAdjustments(adj.copy(contrast = it / 100f)) }
                            AdjustSlider("Saturation", adj.saturation, -100f..100f) { viewModel.updateSelectedAdjustments(adj.copy(saturation = it)) }
                            AdjustSlider("Warmth", adj.warmth * 100f, 0f..100f) { viewModel.updateSelectedAdjustments(adj.copy(warmth = it / 100f)) }
                            AdjustSlider("Tint / Hue", adj.hue, -180f..180f) { viewModel.updateSelectedAdjustments(adj.copy(hue = it)) }
                        }
                    }

                    ActivePanel.LAYOUT -> {
                        Text("Aspect Ratio & Frame Fit", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AspectRatio.entries.forEach { ratio ->
                                FilterChip(selected = uiState.aspectRatio == ratio, onClick = { viewModel.setAspectRatio(ratio) }, label = { Text(ratio.label, fontSize = 11.sp) })
                            }
                            FitMode.entries.forEach { fm ->
                                FilterChip(selected = uiState.fitMode == fm, onClick = { viewModel.setFitMode(fm) }, label = { Text(fm.label, fontSize = 11.sp) })
                            }
                        }
                        Text("Canvas Background", color = Color(0xFF9898AA), fontSize = 11.sp)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CanvasBackground.entries.forEach { bg ->
                                FilterChip(selected = uiState.canvasBackground == bg, onClick = { viewModel.setCanvasBackground(bg) }, label = { Text(bg.label, fontSize = 11.sp) })
                            }
                        }
                        AdjustSlider("Padding (${uiState.framePaddingPct.toInt()}dp)", uiState.framePaddingPct, 0f..20f) { viewModel.setFramePadding(it) }
                        AdjustSlider("Rounded Corners (${uiState.cornerRadiusDp.toInt()}dp)", uiState.cornerRadiusDp, 0f..36f) { viewModel.setCornerRadius(it) }
                    }

                    ActivePanel.STYLES -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Text Styles", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Button(onClick = { showTextDialog = true }, shape = RoundedCornerShape(8.dp)) {
                                Text("+ New Caption", fontSize = 11.sp)
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextStylePreset.entries.forEach { preset ->
                                val activeStyle = selectedText?.style ?: chosenTextStyle
                                FilterChip(
                                    selected = activeStyle == preset,
                                    onClick = {
                                        chosenTextStyle = preset
                                        if (selectedText != null) viewModel.updateSelectedTextStyle(preset)
                                    },
                                    label = { Text(preset.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        selectedText?.let { txt ->
                            AdjustSlider("Vertical Position", txt.verticalFraction * 100f, 10f..90f) {
                                viewModel.updateSelectedTextPosition(it / 100f)
                            }
                        }
                    }

                    ActivePanel.TRANSITION -> {
                        if (selectedClip == null) Text("Select a video clip first.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TransitionType.entries.forEach { trans ->
                                FilterChip(selected = selectedClip.transition == trans, onClick = { viewModel.updateSelectedTransition(trans) }, label = { Text(trans.label, fontSize = 12.sp) })
                            }
                        }
                    }

                    ActivePanel.SPEED -> {
                        if (selectedClip == null) Text("Select a video clip first.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { spd ->
                                FilterChip(selected = selectedClip.speed == spd, onClick = { viewModel.updateSelectedSpeed(spd) }, label = { Text("${spd}x", fontSize = 12.sp) })
                            }
                        }
                    }

                    ActivePanel.VOLUME -> {
                        if (selectedClip != null) {
                            AdjustSlider("Clip Volume (${(selectedClip.volume * 100).toInt()}%)", selectedClip.volume * 100f, 0f..100f) {
                                viewModel.updateSelectedVolume(it / 100f)
                            }
                        }
                        uiState.music?.let { music ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Music: ${(music.volume * 100).toInt()}%", color = Color(0xFF95D5B2), fontSize = 12.sp)
                                TextButton(onClick = { viewModel.removeMusic() }) { Text("Remove", color = Color(0xFFFF4757), fontSize = 12.sp) }
                            }
                            Slider(value = music.volume, onValueChange = { viewModel.updateMusicVolume(it) })
                        }
                        if (selectedClip == null && uiState.music == null) {
                            Text("Select a clip or add music first.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        }
                    }

                    ActivePanel.STICKER_POS -> {
                        if (selectedSticker == null) Text("Tap a sticker on the timeline to move it.", color = Color(0xFF9898AA), fontSize = 12.sp)
                        else {
                            Text("Move Sticker ${selectedSticker.emoji}", color = Color.White, fontSize = 12.sp)
                            AdjustSlider("Left ↔ Right", selectedSticker.xFraction * 100f, 10f..90f) {
                                viewModel.updateSelectedStickerPosition(it / 100f, selectedSticker.yFraction)
                            }
                            AdjustSlider("Top ↕ Bottom", selectedSticker.yFraction * 100f, 10f..90f) {
                                viewModel.updateSelectedStickerPosition(selectedSticker.xFraction, it / 100f)
                            }
                        }
                    }

                    ActivePanel.NONE -> Unit
                }
            }
        }

        // Bottom CapCut Tool Rail
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111116))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ToolButton("Split", Icons.Default.ContentCut) { viewModel.splitClipAtPlayhead() }
            ToolButton("Trim", Icons.Default.Tune, activePanel == ActivePanel.TRIM) {
                activePanel = if (activePanel == ActivePanel.TRIM) ActivePanel.NONE else ActivePanel.TRIM
            }
            ToolButton("Filters", Icons.Default.AutoAwesome, activePanel == ActivePanel.FILTERS) {
                activePanel = if (activePanel == ActivePanel.FILTERS) ActivePanel.NONE else ActivePanel.FILTERS
            }
            ToolButton("Adjust", Icons.Default.Brightness6, activePanel == ActivePanel.ADJUST) {
                activePanel = if (activePanel == ActivePanel.ADJUST) ActivePanel.NONE else ActivePanel.ADJUST
            }
            ToolButton("Layout", Icons.Default.AspectRatio, activePanel == ActivePanel.LAYOUT) {
                activePanel = if (activePanel == ActivePanel.LAYOUT) ActivePanel.NONE else ActivePanel.LAYOUT
            }
            ToolButton("Styles", Icons.Default.Title, activePanel == ActivePanel.STYLES) {
                activePanel = if (activePanel == ActivePanel.STYLES) ActivePanel.NONE else ActivePanel.STYLES
            }
            ToolButton("Transition", Icons.Default.BlurOn, activePanel == ActivePanel.TRANSITION) {
                activePanel = if (activePanel == ActivePanel.TRANSITION) ActivePanel.NONE else ActivePanel.TRANSITION
            }
            ToolButton("Sticker", Icons.Default.EmojiEmotions) { showStickerDialog = true }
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

    if (showStickerDialog) {
        AlertDialog(
            onDismissRequest = { showStickerDialog = false },
            title = { Text("Add Sticker") },
            text = {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("🔥", "😂", "❤️", "✨", "🎬", "💯", "👑", "🚀").forEach { emoji ->
                        Text(
                            text = emoji, fontSize = 32.sp,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                viewModel.addSticker(emoji)
                                activePanel = ActivePanel.STICKER_POS
                                showStickerDialog = false
                            }.padding(6.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStickerDialog = false }) { Text("Close") } }
        )
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add Styled Caption") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = newTextValue, onValueChange = { newTextValue = it }, label = { Text("Caption text") }, singleLine = true)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextStylePreset.entries.forEach { preset ->
                            FilterChip(selected = chosenTextStyle == preset, onClick = { chosenTextStyle = preset }, label = { Text(preset.label, fontSize = 11.sp) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addTextOverlay(newTextValue, chosenTextStyle)
                    newTextValue = ""
                    activePanel = ActivePanel.STYLES
                    showTextDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showTextDialog = false }) { Text("Cancel") } }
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
            confirmButton = { Button(onClick = { viewModel.clearStatus() }) { Text("OK") } }
        )
    }
}

@Composable
private fun AdjustSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFB4B4C4), fontSize = 11.sp)
            Text("${value.toInt()}", color = Color(0xFF00E5FF), fontSize = 11.sp)
        }
        Slider(value = value, valueRange = range, onValueChange = onChange)
    }
}

@Composable
private fun ToolButton(label: String, icon: ImageVector, selected: Boolean = false, tint: Color = Color.White, onClick: () -> Unit) {
    val activeTint = if (selected) Color(0xFF00E5FF) else tint
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onClick() }.padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = activeTint, modifier = Modifier.size(21.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(label, color = activeTint, fontSize = 10.sp)
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    val mins = totalSec / 60
    val secs = totalSec % 60
    val tenths = (ms % 1000) / 100
    return "%02d:%02d.%d".format(mins, secs, tenths)
}