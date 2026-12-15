package com.freecut.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freecut.app.data.EditorUiState
import com.freecut.app.data.TransitionType

@Composable
fun TimelineView(
    uiState: EditorUiState,
    onSelectClip: (String) -> Unit,
    onSelectText: (String) -> Unit,
    onSelectSticker: (String) -> Unit,
    onScrubPlayhead: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var dpPerSecond by remember { mutableFloatStateOf(56f) }
    val scrollState = rememberScrollState()
    val layout = remember(uiState.clips) { uiState.clipLayout() }
    val totalSec = (uiState.totalDurationMs / 1000f).coerceAtLeast(8f)
    val timelineWidthDp = (totalSec * dpPerSecond).dp + 100.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF111116))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Scrub", color = Color(0xFF9898AA), fontSize = 11.sp)
            Slider(
                value = if (uiState.totalDurationMs > 0) {
                    (uiState.playheadMs.toFloat() / uiState.totalDurationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f,
                onValueChange = { frac ->
                    onScrubPlayhead((frac * uiState.totalDurationMs).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF00E5FF),
                    activeTrackColor = Color(0xFF00E5FF)
                ),
                modifier = Modifier.weight(1f)
            )
            Text("Zoom", color = Color(0xFF9898AA), fontSize = 11.sp)
            Slider(
                value = dpPerSecond,
                onValueChange = { dpPerSecond = it },
                valueRange = 28f..120f,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF7C4DFF),
                    activeTrackColor = Color(0xFF7C4DFF)
                ),
                modifier = Modifier.width(86.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .horizontalScroll(scrollState)
        ) {
            Box(modifier = Modifier.width(timelineWidthDp).fillMaxHeight()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Time Ruler
                    Row(modifier = Modifier.height(20.dp).fillMaxWidth()) {
                        val maxSec = totalSec.toInt() + 1
                        for (sec in 0..maxSec) {
                            Box(modifier = Modifier.width(dpPerSecond.dp)) {
                                if (sec % 2 == 0) {
                                    Text("${sec}s", color = Color(0xFF777788), fontSize = 10.sp)
                                }
                            }
                        }
                    }

                    // VIDEO TRACK
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF191922))
                    ) {
                        if (layout.isEmpty()) {
                            Text(
                                text = "VIDEO TRACK",
                                color = Color(0xFF555566),
                                fontSize = 11.sp,
                                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp)
                            )
                        }
                        layout.forEach { pos ->
                            val isSelected = pos.clip.id == uiState.selectedClipId
                            val startDp = (pos.startMs / 1000f * dpPerSecond).dp
                            val widthDp = ((pos.endMs - pos.startMs) / 1000f * dpPerSecond).coerceAtLeast(36f).dp
                            val transTag = if (pos.clip.transition != TransitionType.NONE) " • ${pos.clip.transition.label}" else ""

                            Box(
                                modifier = Modifier
                                    .offset(x = startDp, y = 3.dp)
                                    .width(widthDp)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isSelected) Color(0xFF113C47) else Color(0xFF232B38))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) Color(0xFF00E5FF) else Color(0xFF3E4C5E),
                                        shape = RoundedCornerShape(7.dp)
                                    )
                                    .clickable { onSelectClip(pos.clip.id) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Column {
                                    Text(
                                        text = pos.clip.name,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${String.format("%.1f", pos.clip.clipDurationMs / 1000f)}s • ${pos.clip.filter.label}$transTag",
                                        color = Color(0xFF9898AA),
                                        fontSize = 9.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // TEXT & STICKERS TRACK
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF171720))
                    ) {
                        if (uiState.textOverlays.isEmpty() && uiState.stickers.isEmpty()) {
                            Text(
                                text = "TEXT & STICKERS",
                                color = Color(0xFF555566),
                                fontSize = 10.sp,
                                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp)
                            )
                        }
                        uiState.textOverlays.forEach { txt ->
                            val isSelected = txt.id == uiState.selectedTextId
                            val startDp = (txt.startMs / 1000f * dpPerSecond).dp
                            val widthDp = ((txt.endMs - txt.startMs) / 1000f * dpPerSecond).coerceAtLeast(36f).dp
                            Box(
                                modifier = Modifier
                                    .offset(x = startDp, y = 3.dp)
                                    .width(widthDp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF38226E))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color(0xFF7C4DFF),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSelectText(txt.id) }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(txt.text, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        uiState.stickers.forEach { stk ->
                            val isSelected = stk.id == uiState.selectedStickerId
                            val startDp = (stk.startMs / 1000f * dpPerSecond).dp
                            val widthDp = ((stk.endMs - stk.startMs) / 1000f * dpPerSecond).coerceAtLeast(36f).dp
                            Box(
                                modifier = Modifier
                                    .offset(x = startDp, y = 3.dp)
                                    .width(widthDp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF5A2B3C))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color(0xFFFF6B9D),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSelectSticker(stk.id) }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(stk.emoji, fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // AUDIO TRACK
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF161D19))
                    ) {
                        val music = uiState.music
                        if (music == null) {
                            Text(
                                text = "AUDIO",
                                color = Color(0xFF555566),
                                fontSize = 10.sp,
                                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp)
                            )
                        } else {
                            val musicWidth = ((uiState.totalDurationMs / 1000f).coerceAtLeast(4f) * dpPerSecond).dp
                            Box(
                                modifier = Modifier
                                    .width(musicWidth)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1B4332))
                                    .border(1.dp, Color(0xFF2D6A4F), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text("🎵 ${music.name}", color = Color(0xFFB7E4C7), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Playhead Line
                val playheadX = (uiState.playheadMs / 1000f * dpPerSecond).dp
                Box(
                    modifier = Modifier
                        .offset(x = playheadX)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF00E5FF))
                )
            }
        }
    }
}