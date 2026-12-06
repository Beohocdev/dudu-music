package com.dudumusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dudumusic.app.MainActivity
import com.dudumusic.app.library.LibraryDb
import com.dudumusic.app.tg.TgLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun dur(s: Int) = if (s <= 0) "" else "%d:%02d".format(s / 60, s % 60)

@Composable
fun LibraryTab(act: MainActivity) {
    val db = remember { LibraryDb.get(act) }
    val progress by TgLibrary.progress.collectAsState()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<LibraryDb.Track>>(emptyList()) }
    val sources = remember(progress) { db.sources().filter { it.enabled && it.count > 0 } }
    val aiState by com.dudumusic.app.ai.AiDj.state.collectAsState()
    val aiLists = remember(progress, aiState) { db.playlists().filter { it.count > 0 }.take(12) }
    val total = remember(progress) { db.count() }
    LaunchedEffect(q, progress) { results = withContext(Dispatchers.IO) { db.search(q) } }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 660.dp
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Thư viện", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        if (total > 0) Text("$total bài · ${sources.size} nguồn", color = Dim, fontSize = 17.sp)
                    }
                    if (wide && sources.isNotEmpty()) SearchLibrary(q, { q = it }, Modifier.weight(1.2f))
                    RoundIcon(Icons.Filled.Mic, 76.dp, "Nói với AI", filled = true) {
                        act.tab.value = Tab.AI
                        act.startVoice()
                    }
                }
                if (!wide && sources.isNotEmpty()) SearchLibrary(q, { q = it }, Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(14.dp))
        if (sources.isEmpty()) {
            EmptyLibrary(act, Modifier.weight(1f))
            return@Column
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            if (q.isEmpty()) {
                Column(Modifier.weight(1.05f).fillMaxHeight()) {
                    Text("Playlist", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(GridCells.Adaptive(212.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                        item { Tile("Trộn tất cả", "$total bài", icon = Icons.Filled.Shuffle) { play(act, db.search("", 2000), 0, true) } }
                        items(aiLists) { p ->
                            Tile(p.name, "${p.count} bài · AI", icon = Icons.Filled.AutoAwesome) { play(act, db.playlistTracks(p.id), 0, false) }
                        }
                        items(sources) { s ->
                            Tile(s.title, "${s.count} bài", icon = Icons.Filled.Cloud) { play(act, db.byChat(s.chatId), 0, true) }
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Text(if (q.isEmpty()) "Mới thêm" else "${results.size} kết quả", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                SongList(act, results)
            }
        }
    }
}

@Composable
private fun SearchLibrary(q: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(q, onChange, "Tìm bài, ca sĩ", Modifier.weight(1f), leading = Icons.Filled.Search)
        if (q.isNotEmpty()) RoundIcon(Icons.Filled.Close, 56.dp, "Xoá tìm kiếm") { onChange("") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyLibrary(act: MainActivity, modifier: Modifier) {
    val shape = RoundedCornerShape(24.dp)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp
        val bannerHeight = minOf(maxHeight, 360.dp)
        Box(Modifier.fillMaxWidth().height(bannerHeight).clip(shape).background(Panel).border(1.dp, Line, shape)) {
            if (wide) {
                RecordArtwork("DUDU", Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.62f).fillMaxHeight())
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    0f to Panel, 0.40f to Panel, 0.68f to Panel.copy(alpha = 0.35f), 1f to Color.Transparent,
                )))
            }
            val contentWidth = if (wide) 0.64f else 1f
            Column(
                Modifier.align(Alignment.CenterStart).fillMaxWidth(contentWidth)
                    .verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Chưa có bài nào", color = Color.White, fontSize = if (wide) 36.sp else 27.sp,
                    fontWeight = FontWeight.Bold)
                Text("Thêm kênh nhạc từ Telegram hoặc phát qua YouTube Music và Zing MP3.",
                    color = Dim, fontSize = 18.sp, lineHeight = 24.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Mở Telegram", icon = Icons.Filled.Cloud) { act.tab.value = Tab.TG }
                    Btn("YouTube / Zing", primary = false) { act.tab.value = Tab.YT }
                }
            }
        }
    }
}

@Composable
private fun SongList(act: MainActivity, list: List<LibraryDb.Track>) {
    val now = LocalNow.current
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(list) { i, t ->
            val current = t.mediaId == now.mediaId
            val shape = RoundedCornerShape(14.dp)
            Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(shape)
                .background(if (current) RailSelection else Panel)
                .border(1.dp, if (current) AccentA.copy(alpha = 0.50f) else Line, shape)
                .clickable { play(act, list, i, false) }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Art(t.title, 54.dp, corner = 12.dp, icon = if (current) Icons.Filled.GraphicEq else Icons.Filled.MusicNote)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, color = if (current) Accent else Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(t.artist, t.chatTitle).filter { it.isNotBlank() }.joinToString(" · "),
                        color = Dim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(dur(t.durationS), color = Dim, fontSize = 15.sp)
            }
        }
    }
}
