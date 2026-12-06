package com.dudumusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
        LazyVerticalGrid(GridCells.Adaptive(192.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            items(presets) { p -> Tile(p, app.label, icon = Icons.Filled.SmartDisplay) { ExternalMusic.play(act, app, p) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountCard(act: MainActivity, apps: List<ExternalMusic.App>, app: ExternalMusic.App?) {
    val hasYtm = apps.any { it.pkg == ExternalMusic.YT_MUSIC }
    val google = app?.pkg == ExternalMusic.YT_MUSIC || app?.pkg == ExternalMusic.YOUTUBE
    var launchError by remember(app?.pkg) { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(58.dp).clip(CircleShape).background(RailSelection), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.AccountCircle, null, tint = Accent, modifier = Modifier.size(34.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(app?.let { "Tài khoản ${it.label}" } ?: "Tài khoản YouTube Music / Zing",
                    color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                val instructions = when {
                    app == null -> "Cài YouTube Music hoặc Zing MP3 trước khi đăng nhập."
                    google -> "Đã có tài khoản Google? Mở ${app.label}, bấm ảnh hồ sơ và chọn tài khoản. Chỉ thêm Google khi tài khoản chưa có trên màn xe."
                    else -> "Trong Zing MP3, chọn Tiếp tục bằng tài khoản Zalo → Đăng nhập qua mã QR. Dùng Zalo trên điện thoại để quét."
                }
                Text(instructions, color = Dim, fontSize = 16.sp)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (app != null) {
                if (google) {
                    Btn("Mở ${app.label}") {
                        launchError = if (ExternalMusic.open(act, app)) "" else "Không mở được ${app.label}."
                    }
                    Btn("Thêm tài khoản Google", primary = false) {
                        launchError = if (ExternalMusic.addGoogleAccount(act)) "" else
                            "Màn xe không mở được mục thêm tài khoản. Hãy mở ${app.label} và bấm ảnh hồ sơ."
                    }
                } else {
                    Btn("Đăng nhập bằng Zalo") {
                        launchError = if (ExternalMusic.openZingLogin(act, app)) "" else "Không mở được ${app.label}."
                    }
                }
            }
            if (!hasYtm) {
                Btn("Cài YouTube Music", primary = app == null) { ExternalMusic.openStore(act, ExternalMusic.YT_MUSIC) }
            }
            if (app == null) {
                Btn("Cài Zing MP3", primary = false) { ExternalMusic.openStore(act, ExternalMusic.ZING) }
            }
        }
        if (launchError.isNotEmpty()) Text(launchError, color = Red, fontSize = 16.sp)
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
