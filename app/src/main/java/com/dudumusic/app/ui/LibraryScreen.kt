package com.dudumusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import java.util.Calendar

private fun dur(s: Int) = if (s <= 0) "" else "%d:%02d".format(s / 60, s % 60)

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 4..10 -> "Chào buổi sáng"
    in 11..13 -> "Chào buổi trưa"
    in 14..17 -> "Chào buổi chiều"
    else -> "Chào buổi tối"
}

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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.padding(end = 18.dp)) {
                Text(greeting(), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(if (total > 0) "$total bài · ${sources.size} nguồn" else "Kho nhạc trống", color = Dim, fontSize = 16.sp)
            }
            Field(q, { q = it }, "Tìm bài, ca sĩ (không dấu cũng được)", Modifier.weight(1f), leading = Icons.Filled.Search)
            if (q.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                RoundIcon(Icons.Filled.Close, 56.dp) { q = "" }
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(64.dp).clip(CircleShape).background(AccentBrush)
                .clickable { act.tab.value = Tab.AI; act.startVoice() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Mic, "Nói", tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        if (sources.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                SectionTitle("Chưa có bài nào")
                Text("Vào Telegram để đăng nhập và chọn channel nhạc, hoặc dùng YouTube / Zing.", color = Dim, fontSize = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Mở Telegram") { act.tab.value = Tab.TG }
                    Btn("YouTube / Zing", primary = false) { act.tab.value = Tab.YT }
                }
            }
            return@Column
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            if (q.isEmpty()) {
                Column(Modifier.weight(1.05f).fillMaxHeight()) {
                    Text("Playlist", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(12.dp),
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
private fun SongList(act: MainActivity, list: List<LibraryDb.Track>) {
    val now = LocalNow.current
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(list) { i, t ->
            val current = t.mediaId == now.mediaId
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (current) Panel2 else Color.Transparent)
                .clickable { play(act, list, i, false) }.padding(horizontal = 10.dp, vertical = 8.dp),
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
