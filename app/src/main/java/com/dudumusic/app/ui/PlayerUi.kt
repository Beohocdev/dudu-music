package com.dudumusic.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.OpenInNew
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.dudumusic.app.ext.ExtNow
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
            if (p.isPlaying) ExtNow.preferExt.value = false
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

/**
 * What the bar and the big player show: our own player, or the song YouTube Music / YouTube / Zing is playing
 * (read from its media session; the buttons press that app's own controls). Null = nothing to show.
 */
class Shown(
    val key: String, val title: String, val subtitle: String, val artKey: String, val art: Bitmap?,
    val playing: Boolean, val pos: Long, val dur: Long, val canSeek: Boolean,
    /** "YouTube Music" etc. when the song plays in an outside app; null for our own player. */
    val extLabel: String?,
    val toggle: () -> Unit, val prev: () -> Unit, val next: () -> Unit, val seek: (Long) -> Unit,
)

@Composable
fun rememberShown(act: MainActivity): Shown? {
    val now = LocalNow.current
    val ext by ExtNow.track.collectAsState()
    val preferExt by ExtNow.preferExt.collectAsState()
    val c = act.controller.value
    val e = ext
    if (e != null && (e.playing || (!now.playing && (preferExt || c == null || now.count == 0)))) {
        var pos by remember { mutableLongStateOf(e.posNow()) }
        LaunchedEffect(e) {
            while (true) { pos = e.posNow(); delay(500) }
        }
        return Shown(
            key = e.pkg + "|" + e.title,
            title = e.title, subtitle = listOf(e.artist, e.album).filter { it.isNotBlank() }.distinct().joinToString(" · "),
            artKey = e.title.ifBlank { e.pkg }, art = e.art, playing = e.playing, pos = pos, dur = e.dur,
            canSeek = e.canSeek && e.dur > 0, extLabel = e.label,
            toggle = { ExtNow.toggle() }, prev = { ExtNow.prev() }, next = { ExtNow.next() }, seek = { ExtNow.seek(it) },
        )
    }
    if (c == null || now.count == 0) return null
    return Shown(
        key = now.mediaId, title = now.title, subtitle = now.subtitle, artKey = now.artKey, art = null,
        playing = now.playing, pos = now.pos, dur = now.dur, canSeek = now.dur > 0, extLabel = null,
        toggle = { if (c.isPlaying) c.pause() else c.play() },
        prev = { c.seekToPreviousMediaItem() }, next = { c.seekToNextMediaItem() }, seek = { c.seekTo(it) },
    )
}

/** The outside app's real cover when it sends one, else our generated record art. */
@Composable
internal fun Cover(key: String, art: Bitmap?, size: Dp, corner: Dp) {
    if (art == null) { Art(key, size, corner = corner); return }
    val img = remember(art) { art.asImageBitmap() }
    Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(RoundedCornerShape(corner)))
}

@Composable
fun MiniPlayer(act: MainActivity) {
    val sh = rememberShown(act) ?: return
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
                Cover(sh.artKey, sh.art, 56.dp, corner = 11.dp)
                Column(Modifier.weight(1f)) {
                    Text(sh.title.ifBlank { "Đang phát" }, color = Color.White, fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(sh.extLabel, sh.subtitle.ifBlank { null }).joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(sub, color = Dim, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Icon(Icons.Filled.KeyboardArrowUp, null, tint = Accent, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Icons.Filled.SkipPrevious, 76.dp, "Bài trước") { sh.prev() }
                PlayPause(sh, 76.dp)
                RoundIcon(Icons.Filled.SkipNext, 76.dp, "Bài tiếp theo") { sh.next() }
            }
        }
        val progress = if (sh.dur > 0) (sh.pos.toFloat() / sh.dur).coerceIn(0f, 1f) else 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Panel2))
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp).background(AccentBrush))
    }
}

@Composable
private fun PlayPause(sh: Shown, size: Dp) {
    RoundIcon(
        if (sh.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        size,
        if (sh.playing) "Tạm dừng" else "Phát",
        filled = true,
    ) { sh.toggle() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(act: MainActivity) {
    val c = act.controller.value
    val now = LocalNow.current
    val sh = rememberShown(act)
    if (sh == null && c == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Đang kết nối trình phát…", color = Dim, fontSize = 22.sp)
        }
        return
    }
    val ext = sh?.extLabel
    val dur = sh?.dur ?: 0L
    val pos = sh?.pos ?: 0L
    var dragging by remember(sh?.key) { mutableStateOf(false) }
    var dragVal by remember(sh?.key) { mutableFloatStateOf(0f) }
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
                Text(if (ext != null) "ĐANG PHÁT · ${ext.uppercase()}" else "ĐANG PHÁT", color = Accent, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.5.sp, modifier = Modifier.weight(1f))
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
                    Cover(sh?.artKey ?: now.artKey, sh?.art, cover, corner = 17.dp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(sh?.title?.ifBlank { null } ?: "Chưa có bài", color = Color.White,
                            fontSize = if (panelWidth >= 900.dp) 40.sp else 34.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 45.sp)
                        val sub = sh?.subtitle.orEmpty()
                        if (sub.isNotBlank()) {
                            Text(sub, color = Dim, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    val fraction = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
                    Column {
                        Slider(
                            value = if (dragging) dragVal else fraction,
                            onValueChange = { dragging = true; dragVal = it },
                            onValueChangeFinished = {
                                if (dur > 0) sh?.seek?.invoke((dragVal * dur).toLong())
                                dragging = false
                            },
                            enabled = sh?.canSeek == true,
                            modifier = Modifier.semantics { contentDescription = "Vị trí phát" },
                            colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = AccentA,
                                inactiveTrackColor = Panel2),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fmt(if (dragging) (dragVal * dur).toLong() else pos),
                                color = Dim, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
                            Text(if (dur > 0) fmt(dur) else "", color = Dim, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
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
                        // Shuffle / repeat belong to our own queue; the outside app keeps its own.
                        if (ext == null && c != null)
                            RoundIcon(Icons.Filled.Shuffle, 56.dp, if (now.shuffle) "Đang trộn bài" else "Trộn bài",
                                active = now.shuffle) { c.shuffleModeEnabled = !c.shuffleModeEnabled }
                        RoundIcon(Icons.Filled.SkipPrevious, controlsSize, "Bài trước") { sh?.prev?.invoke() }
                        if (sh != null) PlayPause(sh, controlsSize + 10.dp)
                        RoundIcon(Icons.Filled.SkipNext, controlsSize, "Bài tiếp theo") { sh?.next?.invoke() }
                        if (ext == null && c != null)
                            RoundIcon(if (now.repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                56.dp, repeatLabel, active = now.repeat != Player.REPEAT_MODE_OFF) {
                                c.repeatMode = when (c.repeatMode) {
                                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                    Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                                    else -> Player.REPEAT_MODE_ALL
                                }
                            }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (ext != null) {
                            Text("Phát trong app $ext (tài khoản của mày), điều khiển ngay tại đây.",
                                color = Dim, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f))
                            Btn("Mở $ext", primary = false, icon = Icons.Filled.OpenInNew) { ExtNow.openApp(act) }
                        } else {
                            Text("${now.count} bài trong hàng đợi",
                                color = Dim, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f))
                            Btn("Thêm file", primary = false, icon = Icons.Filled.Add) { act.pickAudioFile() }
                        }
                    }
                }
            }
        }
    }
}
