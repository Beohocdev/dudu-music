package com.dudumusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.dudumusic.app.MainActivity
import kotlinx.coroutines.delay

/** What is playing right now, shared by the mini bar, the big player and the song lists. */
@Stable
class NowState {
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    var album by mutableStateOf("")
    var mediaId by mutableStateOf("")
    var playing by mutableStateOf(false)
    var pos by mutableLongStateOf(0L)
    var dur by mutableLongStateOf(0L)
    var count by mutableIntStateOf(0)
    var shuffle by mutableStateOf(false)
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_ALL)

    val artKey get() = title.ifBlank { mediaId }
    val subtitle get() = listOf(artist, album).filter { it.isNotBlank() }.distinct().joinToString(" · ")
}

val LocalNow = staticCompositionLocalOf { NowState() }

@Composable
fun rememberNow(c: MediaController?): NowState {
    val s = remember { NowState() }
    DisposableEffect(c) {
        fun refresh(p: Player) {
            val m = p.mediaMetadata
            s.title = m.title?.toString().orEmpty()
            s.artist = m.artist?.toString().orEmpty()
            s.album = m.albumTitle?.toString().orEmpty()
            s.mediaId = p.currentMediaItem?.mediaId.orEmpty()
            s.playing = p.isPlaying
            s.count = p.mediaItemCount
            s.shuffle = p.shuffleModeEnabled
            s.repeat = p.repeatMode
        }
        val l = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = refresh(player)
        }
        c?.addListener(l)
        c?.let { refresh(it) }
        onDispose { c?.removeListener(l) }
    }
    LaunchedEffect(c) {
        while (c != null) {
            s.pos = c.currentPosition
            s.dur = c.duration.coerceAtLeast(0)
            delay(500)
        }
    }
    return s
}

internal fun fmt(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun MiniPlayer(act: MainActivity) {
    val c = act.controller.value ?: return
    val now = LocalNow.current
    if (now.count == 0) return
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().height(88.dp).clip(shape).background(Panel).border(1.dp, Line, shape)) {
        Row(Modifier.fillMaxSize().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).fillMaxHeight()
                    .clickable(role = Role.Button, onClickLabel = "Mở trình phát") { act.tab.value = Tab.PLAY }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Art(now.artKey, 56.dp, corner = 11.dp)
                Column(Modifier.weight(1f)) {
                    Text(now.title.ifBlank { "Đang phát" }, color = Color.White, fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (now.subtitle.isNotBlank()) {
                        Text(now.subtitle, color = Dim, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Icon(Icons.Filled.KeyboardArrowUp, null, tint = Accent, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Icons.Filled.SkipPrevious, 76.dp, "Bài trước") { c.seekToPreviousMediaItem() }
                PlayPause(c, now, 76.dp)
                RoundIcon(Icons.Filled.SkipNext, 76.dp, "Bài tiếp theo") { c.seekToNextMediaItem() }
            }
        }
        val progress = if (now.dur > 0) (now.pos.toFloat() / now.dur).coerceIn(0f, 1f) else 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Panel2))
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp).background(AccentBrush))
    }
}

@Composable
private fun PlayPause(c: MediaController, now: NowState, size: Dp) {
    RoundIcon(
        if (now.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        size,
        if (now.playing) "Tạm dừng" else "Phát",
        filled = true,
    ) {
        if (c.isPlaying) c.pause() else c.play()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(act: MainActivity) {
    val c = act.controller.value
    val now = LocalNow.current
    if (c == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Đang kết nối trình phát…", color = Dim, fontSize = 22.sp)
        }
        return
    }
    var dragging by remember(now.mediaId) { mutableStateOf(false) }
    var dragVal by remember(now.mediaId) { mutableFloatStateOf(0f) }
    val shape = RoundedCornerShape(24.dp)
    BoxWithConstraints(
        Modifier.fillMaxSize().clip(shape).background(Panel).border(1.dp, Line, shape).padding(20.dp),
    ) {
        val panelWidth = maxWidth
        val wide = panelWidth >= 680.dp
        val controlsSize = if (panelWidth >= 900.dp) 82.dp else 76.dp
        val scroll = rememberScrollState()
        val panelHeight = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(scroll).heightIn(min = panelHeight)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("ĐANG PHÁT", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 2.5.sp, modifier = Modifier.weight(1f))
                RoundIcon(Icons.Filled.KeyboardArrowDown, 52.dp, "Thu nhỏ trình phát") { act.tab.value = act.lastTab }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().heightIn(min = (panelHeight - 62.dp).coerceAtLeast(0.dp)),
                horizontalArrangement = Arrangement.spacedBy(if (wide) 28.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (wide) {
                    val cover = minOf(panelWidth * 0.37f, (panelHeight - 62.dp).coerceAtLeast(96.dp), 410.dp)
                    Art(now.artKey, cover, corner = 17.dp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(now.title.ifBlank { "Chưa có bài" }, color = Color.White,
                            fontSize = if (panelWidth >= 900.dp) 40.sp else 34.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 45.sp)
                        if (now.subtitle.isNotBlank()) {
                            Text(now.subtitle, color = Dim, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    val fraction = if (now.dur > 0) (now.pos.toFloat() / now.dur).coerceIn(0f, 1f) else 0f
                    Column {
                        Slider(
                            value = if (dragging) dragVal else fraction,
                            onValueChange = { dragging = true; dragVal = it },
                            onValueChangeFinished = {
                                if (now.dur > 0) c.seekTo((dragVal * now.dur).toLong())
                                dragging = false
                            },
                            enabled = now.dur > 0,
                            modifier = Modifier.semantics { contentDescription = "Vị trí phát" },
                            colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = AccentA,
                                inactiveTrackColor = Panel2),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fmt(if (dragging) (dragVal * now.dur).toLong() else now.pos),
                                color = Dim, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
                            Text(fmt(now.dur), color = Dim, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    val repeatLabel = when (now.repeat) {
                        Player.REPEAT_MODE_ALL -> "Lặp cả hàng đợi"
                        Player.REPEAT_MODE_ONE -> "Lặp một bài"
                        else -> "Tắt lặp"
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        RoundIcon(Icons.Filled.Shuffle, 56.dp, if (now.shuffle) "Đang trộn bài" else "Trộn bài",
                            active = now.shuffle) { c.shuffleModeEnabled = !c.shuffleModeEnabled }
                        RoundIcon(Icons.Filled.SkipPrevious, controlsSize, "Bài trước") { c.seekToPreviousMediaItem() }
                        PlayPause(c, now, controlsSize + 10.dp)
                        RoundIcon(Icons.Filled.SkipNext, controlsSize, "Bài tiếp theo") { c.seekToNextMediaItem() }
                        RoundIcon(if (now.repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            56.dp, repeatLabel, active = now.repeat != Player.REPEAT_MODE_OFF) {
                            c.repeatMode = when (c.repeatMode) {
                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                                else -> Player.REPEAT_MODE_ALL
                            }
                        }
                    }
                    val ext by com.dudumusic.app.ext.ExternalMusic.last.collectAsState()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (ext.isNotEmpty()) "Gửi sang app khác: $ext" else "${now.count} bài trong hàng đợi",
                            color = Dim, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                        Btn("Thêm file", primary = false, icon = Icons.Filled.Add) { act.pickAudioFile() }
                    }
                }
            }
        }
    }
}
