package com.dudumusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dudumusic.app.MainActivity
import com.dudumusic.app.Prefs
import com.dudumusic.app.ext.ExternalMusic

private val presets = listOf(
    "Nhạc Hoa bất hủ", "Teresa Teng greatest hits", "Bolero trữ tình hay nhất", "Nhạc Trịnh Công Sơn",
    "Nhạc trẻ 9x 2000s", "US-UK hits 2000s", "Nhạc sôi động lái xe", "Nhạc không lời thư giãn",
)

private val YtBrush = Brush.linearGradient(listOf(Color(0xFFFF2D55), Color(0xFFB0124A)))

/**
 * YouTube Music / Zing / YouTube: the official app plays, with the owner's account (Premium) signed in THERE.
 * DUDU Music never asks for a Google/Zing password; it only tells that app what to play.
 */
@Composable
fun YtTab(act: MainActivity) {
    val apps = remember { ExternalMusic.installed(act) }
    var chosen by remember { mutableStateOf(ExternalMusic.preferred(act)) }
    var q by remember { mutableStateOf("") }
    val last by ExternalMusic.last.collectAsState()
    val app = chosen ?: apps.firstOrNull()

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AccountCard(act, apps, app)
        if (app == null) return@Column
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(q, { q = it }, "Bài, ca sĩ hoặc kiểu nhạc trên ${app.label}", Modifier.weight(1f), leading = Icons.Filled.Search)
            Btn("Phát", icon = Icons.Filled.PlayArrow) { if (q.isNotBlank()) ExternalMusic.play(act, app, q.trim()) }
            Btn("Nói", primary = false, icon = Icons.Filled.Mic) { Prefs.setPlaySource(act, "ext"); act.startVoice() }
        }
        if (last.isNotEmpty()) Text(last, color = Accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bấm nhanh", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            apps.forEach { a ->
                Spacer(Modifier.width(8.dp))
                Btn(a.label, primary = a.pkg == app.pkg) { chosen = a; Prefs.setExtApp(act, a.pkg) }
            }
        }
        LazyVerticalGrid(GridCells.Fixed(4), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            items(presets) { p -> Tile(p, app.label, icon = Icons.Filled.SmartDisplay) { ExternalMusic.play(act, app, p) } }
        }
    }
}

@Composable
private fun AccountCard(act: MainActivity, apps: List<ExternalMusic.App>, app: ExternalMusic.App?) {
    val hasYtm = apps.any { it.pkg == ExternalMusic.YT_MUSIC }
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(58.dp).clip(CircleShape).background(YtBrush), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.AccountCircle, null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Tài khoản YouTube Music / Zing", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (app == null) "Màn chưa có YouTube Music hay Zing MP3. Cài 1 cái, đăng nhập trong app đó là xong."
                    else "Tài khoản & Premium nằm trong app ${app.label}. Bấm nút bên phải, chọn tài khoản 1 lần là xong.",
                    color = Dim, fontSize = 15.sp, maxLines = 2
                )
            }
            Spacer(Modifier.width(12.dp))
            if (app != null) Btn("Đăng nhập ${app.label}") { ExternalMusic.open(act, app) }
            if (!hasYtm) { Spacer(Modifier.width(10.dp)); Btn("Cài YouTube Music", primary = app == null) { ExternalMusic.openStore(act, ExternalMusic.YT_MUSIC) } }
            if (apps.none { it.label == "Zing MP3" } && app == null) {
                Spacer(Modifier.width(10.dp)); Btn("Cài Zing MP3", primary = false) { ExternalMusic.openStore(act, ExternalMusic.ZING) }
            }
        }
    }
}

/** Source picker shown on the AI screen. */
@Composable
fun SourceChips(act: MainActivity) {
    var src by remember { mutableStateOf(Prefs.playSource(act)) }
    val ext = remember { ExternalMusic.preferred(act) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Phát từ:", color = Dim, fontSize = 17.sp)
        listOf("auto" to "Tự động", "tg" to "Telegram", "ext" to (ext?.label ?: "YouTube Music")).forEach { (v, label) ->
            Btn(label, primary = src == v) { src = v; Prefs.setPlaySource(act, v) }
        }
    }
}
