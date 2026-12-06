package com.dudumusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

/** Bottom bar like Zing / Spotify: tap opens the big player. */
@Composable
fun MiniPlayer(act: MainActivity) {
    val c = act.controller.value ?: return
    val now = LocalNow.current
    if (now.count == 0) return
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.fillMaxWidth().height(88.dp).shadow(18.dp, shape).clip(shape).background(Panel)
            .border(1.dp, Line, shape).clickable { act.tab.value = Tab.PLAY }
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Art(now.artKey, 62.dp, corner = 14.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(now.title.ifBlank { "—" }, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (now.subtitle.isNotBlank()) Text(now.subtitle, color = Dim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            RoundIcon(Icons.Filled.SkipPrevious, 60.dp) { c.seekToPreviousMediaItem() }
            Spacer(Modifier.width(6.dp))
            RoundIcon(if (now.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, 64.dp, filled = true) {
                if (c.isPlaying) c.pause() else c.play()
            }
            Spacer(Modifier.width(6.dp))
            RoundIcon(Icons.Filled.SkipNext, 60.dp) { c.seekToNextMediaItem() }
        }
        val frac = if (now.dur > 0) (now.pos.toFloat() / now.dur).coerceIn(0f, 1f) else 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x22FFFFFF)))
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(frac).height(3.dp).background(AccentBrush))
    }
}

/** Full player: big cover on the left, controls on the right. */
@Composable
fun NowPlayingScreen(act: MainActivity) {
    val c = act.controller.value
    val now = LocalNow.current
    if (c == null) {
        Text("Đang kết nối trình phát…", color = Dim, fontSize = 22.sp); return
    }
    var dragging by remember { mutableStateOf(false) }
    var dragVal by remember { mutableFloatStateOf(0f) }
    Row(Modifier.fillMaxSize().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.fillMaxHeight().weight(0.85f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            Box(Modifier.size(side).shadow(40.dp, RoundedCornerShape(32.dp), spotColor = AccentA)) {
                Art(now.artKey, side, corner = 32.dp)
            }
        }
        Spacer(Modifier.width(40.dp))
        Column(Modifier.weight(1.15f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ĐANG PHÁT", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
                    modifier = Modifier.weight(1f))
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(50)).background(Panel2)
                    .clickable { act.tab.value = act.lastTab }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.KeyboardArrowDown, "Thu nhỏ", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(now.title.ifBlank { "Chưa có bài" }, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 42.sp)
            if (now.subtitle.isNotBlank()) Text(now.subtitle, color = Dim, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(22.dp))
            val frac = if (now.dur > 0) (now.pos.toFloat() / now.dur).coerceIn(0f, 1f) else 0f
            Slider(
                value = if (dragging) dragVal else frac,
                onValueChange = { dragging = true; dragVal = it },
                onValueChangeFinished = { if (now.dur > 0) c.seekTo((dragVal * now.dur).toLong()); dragging = false },
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = AccentA,
                    inactiveTrackColor = Color(0x33FFFFFF)),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(fmt(if (dragging) (dragVal * now.dur).toLong() else now.pos), color = Dim, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                Text(fmt(now.dur), color = Dim, fontSize = 16.sp)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Icons.Filled.Shuffle, 60.dp, active = now.shuffle) { c.shuffleModeEnabled = !c.shuffleModeEnabled }
                RoundIcon(Icons.Filled.SkipPrevious, 80.dp) { c.seekToPreviousMediaItem() }
                RoundIcon(if (now.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, 104.dp, filled = true) {
                    if (c.isPlaying) c.pause() else c.play()
                }
                RoundIcon(Icons.Filled.SkipNext, 80.dp) { c.seekToNextMediaItem() }
                RoundIcon(if (now.repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat, 60.dp,
                    active = now.repeat != Player.REPEAT_MODE_OFF) {
                    c.repeatMode = when (c.repeatMode) {
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                        else -> Player.REPEAT_MODE_ALL
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            val ext by com.dudumusic.app.ext.ExternalMusic.last.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (ext.isNotEmpty()) "Gửi sang app khác: $ext" else "${now.count} bài trong hàng đợi",
                    color = Dim, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("+ Thêm file trong máy", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { act.pickAudioFile() }.padding(10.dp))
            }
        }
    }
}
