package com.dudumusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.dudumusic.app.Prefs
import com.dudumusic.app.ai.AiDj
import com.dudumusic.app.ai.Gemini
import com.dudumusic.app.ai.VoiceRecorder
import com.dudumusic.app.library.LibraryDb
import kotlinx.coroutines.launch


@Composable
fun AiTab(act: MainActivity) {
    var showKey by remember { mutableStateOf(!AiDj.hasKey(act)) }
    LaunchedEffect(Unit) { AiDj.loadSavedSuggestions(act) }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        VoicePanel(act, Modifier.weight(1f).fillMaxHeight())
        Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!showKey) SourceChips(act)
            if (showKey) KeyCard(act) { showKey = false } else IdeasPanel(act) { showKey = true }
        }
    }
}

@Composable
private fun VoicePanel(act: MainActivity, modifier: Modifier) {
    val st by AiDj.state.collectAsState()
    val level by VoiceRecorder.level.collectAsState()
    var text by remember { mutableStateOf("") }
    val listening = st == AiDj.State.Listening
    val busy = st is AiDj.State.Thinking
    Card(modifier) {
        SectionTitle("Nói với AI")
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(124.dp).clip(CircleShape)
                        .background(if (listening || busy) Panel2 else RailSelection)
                        .border(1.dp, (if (listening) Red else AccentA).copy(alpha = 0.70f), CircleShape)
                        .clickable(enabled = !busy) { act.startVoice() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (listening) Icons.Filled.Stop else Icons.Filled.Mic,
                        if (listening) "Dừng nghe" else "Bắt đầu nói",
                        tint = if (listening) Red else if (busy) Dim else Accent, modifier = Modifier.size(52.dp))
                }
            }
            if (listening) LinearProgressIndicator(progress = { level.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(), color = Red, trackColor = Panel2)
            val (line, color) = when (val s = st) {
                AiDj.State.Idle -> "Bấm mic và nói tên bài, nghệ sĩ hoặc thể loại." to Dim
                AiDj.State.Listening -> "Đang nghe… nói xong tự dừng" to Red
                is AiDj.State.Thinking -> s.step to Accent
                is AiDj.State.Done -> (if (s.where == "Telegram") "▶ ${s.name} · ${s.count} bài" else "▶ ${s.name} · trên ${s.where}") to Accent
                is AiDj.State.Error -> s.msg to Red
            }
            Text(line, color = color, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            val heard = when (val s = st) { is AiDj.State.Done -> s.heard; is AiDj.State.Error -> s.heard; else -> "" }
            if (heard.isNotBlank()) Text("Nghe được: \"$heard\"", color = Color.White, fontSize = 18.sp)
            (st as? AiDj.State.Done)?.let { d ->
                if (d.reply.isNotBlank()) Text(d.reply, color = Color.White, fontSize = 18.sp)
                if (d.missing.isNotEmpty()) Text("Kho chưa có: " + d.missing.joinToString("; "), color = Dim, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(text, { text = it }, "…hoặc gõ yêu cầu", Modifier.weight(1f))
            Btn("Gửi") { AiDj.ask(act, text) }
        }
    }
}

@Composable
private fun IdeasPanel(act: MainActivity, openKey: () -> Unit) {
    val ideas by AiDj.suggestions.collectAsState()
    val suggesting by AiDj.suggesting.collectAsState()
    val st by AiDj.state.collectAsState()
    val db = remember { LibraryDb.get(act) }
    var tick by remember { mutableIntStateOf(0) }
    val lists = remember(st, tick) { db.playlists() }
    Card(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Gợi ý từ thư viện", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Btn(if (suggesting) "Đang nghĩ…" else "Gợi ý mới", primary = false) { AiDj.suggest(act) }
            Btn("Cài AI", primary = false) { openKey() }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ideas.isEmpty()) item {
                Text("Bấm \"Gợi ý mới\": AI xem kho nhạc rồi đề xuất vài playlist. Bấm 1 cái là phát.", color = Dim, fontSize = 17.sp)
            }
            items(ideas) { i ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel2)
                    .clickable { AiDj.ask(act, i.request) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Art(i.name, 54.dp, corner = 12.dp, icon = androidx.compose.material.icons.Icons.Filled.AutoAwesome)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(i.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(i.desc, color = Dim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(androidx.compose.material.icons.Icons.Filled.PlayArrow, null, tint = Accent, modifier = Modifier.size(34.dp))
                }
            }
            if (lists.isNotEmpty()) item {
                Text("Playlist AI đã tạo", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            }
            items(lists) { p ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel2)
                    .clickable { play(act, db.playlistTracks(p.id), 0, false) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = Color.White, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p.count} bài · \"${p.query}\"", color = Dim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Btn("Xoá", primary = false) { db.deletePlaylist(p.id); tick++ }
                }
            }
        }
    }
}

@Composable
private fun KeyCard(act: MainActivity, done: () -> Unit) {
    var key by remember { mutableStateOf(Prefs.geminiKey(act)) }
    var model by remember { mutableStateOf(Prefs.geminiModel(act)) }
    var msg by remember { mutableStateOf("") }
    var src by remember { mutableIntStateOf(Prefs.micSource(act)) }
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Cài AI (Gemini)", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (AiDj.hasKey(act)) Btn("Huỷ", primary = false) { done() }
            Btn("Lưu") { Prefs.setGemini(act, key, model); Prefs.setMicSource(act, src); done() }
        }
        Text("Key miễn phí ở aistudio.google.com → Get API key", color = Dim, fontSize = 15.sp, maxLines = 1)
        Field(key, { key = it.trim() }, "Gemini API key", Modifier.fillMaxWidth(), password = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(model, { model = it.trim() }, "Model", Modifier.weight(1f))
            Btn("Thử key", primary = false) {
                scope.launch {
                    msg = "Đang thử…"
                    msg = runCatching { Gemini(key, model).listModels() }.fold({ list ->
                        val best = list.firstOrNull { Gemini.score(it) > 0 } ?: list.firstOrNull()
                        if (best != null) model = best
                        "Key dùng được. Chọn model: ${best ?: "?"}"
                    }, { it.message ?: "Lỗi" })
                }
            }
        }
        Text("Nguồn mic (thử ở Cài đặt → Thử mic):", color = Dim, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(6 to "Nhận giọng", 1 to "Mic", 7 to "Gọi thoại").forEach { (v, n) ->
                Btn(n, Modifier.weight(1f), primary = src == v) { src = v }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = if (msg.startsWith("Key dùng")) Accent else Red, fontSize = 16.sp)
    }
}
