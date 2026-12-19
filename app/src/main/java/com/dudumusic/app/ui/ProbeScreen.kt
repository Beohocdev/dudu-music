package com.dudumusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dudumusic.app.AppScope
import com.dudumusic.app.BuildConfig
import com.dudumusic.app.MainActivity
import com.dudumusic.app.Prefs
import com.dudumusic.app.probe.DeviceInfo
import com.dudumusic.app.probe.EventLog
import com.dudumusic.app.probe.MicProbe
import com.dudumusic.app.probe.MusicApps
import com.dudumusic.app.update.Updater
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.dudumusic.app.ext.ExtNow

enum class Tab(val label: String, val icon: ImageVector, val inNav: Boolean = true) {
    LIB("Thư viện", Icons.Filled.LibraryMusic),
    AI("Nói với AI", Icons.Filled.Mic),
    YT("YouTube / Zing", Icons.Filled.SmartDisplay),
    TG("Telegram", Icons.Filled.Cloud),
    PROBE("Cài đặt", Icons.Filled.Settings),
    PLAY("Đang phát", Icons.Filled.MusicNote, inNav = false),   // opened from the bottom bar
}

@Composable
fun AppScreen(act: MainActivity) {
    DuduTheme {
        var tab by act.tab
        LaunchedEffect(tab) { if (tab != Tab.PLAY) act.lastTab = tab }
        val now = rememberNow(act.controller.value)
        CompositionLocalProvider(LocalNow provides now) {
            BoxWithConstraints(Modifier.fillMaxSize().background(SceneBrush)) {
                val compactRail = maxWidth < 930.dp || maxHeight < 490.dp
                Row(Modifier.fillMaxSize()) {
                    NavRail(if (tab == Tab.PLAY) act.lastTab else tab, compactRail) { tab = it }
                    Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 20.dp, vertical = 16.dp)) {
                        UpdateBanner(act)
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when (tab) {
                                Tab.LIB -> LibraryTab(act)
                                Tab.AI -> AiTab(act)
                                Tab.TG -> TelegramTab(act)
                                Tab.YT -> YtTab(act)
                                Tab.PLAY -> NowPlayingScreen(act)
                                Tab.PROBE -> SettingsTabs(act)
                            }
                        }
                        if (tab != Tab.PLAY) {
                            Spacer(Modifier.height(12.dp))
                            MiniPlayer(act)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavRail(tab: Tab, compact: Boolean, onPick: (Tab) -> Unit) {
    Row(Modifier.fillMaxHeight().background(Bg)) {
        Column(
            Modifier.width(if (compact) 90.dp else 218.dp).fillMaxHeight()
                .verticalScroll(rememberScrollState()).padding(horizontal = 9.dp, vertical = 14.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp, start = if (compact) 0.dp else 7.dp),
                horizontalArrangement = if (compact) Arrangement.Center else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically) {
                val mark = RoundedCornerShape(12.dp)
                Box(Modifier.size(44.dp).clip(mark).background(RailSelection)
                    .border(1.dp, AccentA.copy(alpha = 0.50f), mark), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.GraphicEq, if (compact) "DUDU Music" else null,
                        tint = Accent, modifier = Modifier.size(26.dp))
                }
                if (!compact) {
                    Spacer(Modifier.width(10.dp))
                    Text("DUDU Music", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                }
            }
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Tab.entries.filter { it.inNav }.forEach { item ->
                    val selected = item == tab
                    val shape = RoundedCornerShape(13.dp)
                    Row(
                        Modifier.fillMaxWidth().height(if (compact) 58.dp else 76.dp).clip(shape)
                            .then(if (selected) Modifier.background(RailSelection).border(1.dp, Line, shape) else Modifier)
                            .selectable(selected = selected, role = Role.Tab, onClick = { onPick(item) })
                            .padding(horizontal = if (compact) 0.dp else 12.dp),
                        horizontalArrangement = if (compact) Arrangement.Center else Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(item.icon, if (compact) item.label else null, tint = if (selected) Accent else Dim,
                            modifier = Modifier.size(25.dp))
                        if (!compact) {
                            Spacer(Modifier.width(11.dp))
                            Text(item.label, color = if (selected) Accent else Color.White, fontSize = 18.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
    }
}

/** Shown on every screen when GitHub has a newer version. */
@Composable
private fun UpdateBanner(act: MainActivity) {
    val st by Updater.state.collectAsState()
    val text = when (val s = st) {
        is Updater.State.Available -> "Có bản mới ${s.r.version}"
        is Updater.State.Downloading -> "Đang tải bản ${s.r.version}… ${s.pct}%"
        Updater.State.Installing -> "Đang cài bản mới…"
        else -> return
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(18.dp)).background(Panel2)
        .border(1.dp, AccentA.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.SystemUpdate, null, tint = Accent, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        (st as? Updater.State.Available)?.let { a ->
            Btn("Cập nhật") { AppScope.launch { Updater.install(act, a.r) } }
        }
    }
}

// ============================ Settings ============================

private enum class SetTab(val label: String) { GENERAL("Chung & cập nhật"), EXT("YouTube / Zing"), KEYS("Nút & nhật ký"), MIC("Thử mic"), APPS("App nhạc khác") }

@Composable
private fun SettingsTabs(act: MainActivity) {
    var sub by remember { mutableStateOf(SetTab.GENERAL) }
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
            SetTab.entries.forEach { t ->
                val sel = t == sub
                Box(Modifier.height(50.dp).clip(RoundedCornerShape(50))
                    .then(if (sel) Modifier.background(RailSelection).border(1.dp, AccentA.copy(alpha = 0.45f), RoundedCornerShape(50)) else Modifier.background(Panel).border(1.dp, Line, RoundedCornerShape(50)))
                    .clickable { sub = t }.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                    Text(t.label, color = if (sel) Accent else Dim, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            when (sub) {
                SetTab.KEYS -> KeysTab(act)
                SetTab.MIC -> MicTab(act)
                SetTab.APPS -> AppsTab(act)
                SetTab.GENERAL -> GeneralTab(act)
                SetTab.EXT -> ExtSettingsTab(act)
            }
        }
    }
}

@Composable
private fun UpdateCard(act: MainActivity, modifier: Modifier = Modifier) {
    val st by Updater.state.collectAsState()
    Card(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.SystemUpdate, null, tint = Accent, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                SectionTitle("Cập nhật")
                Text("Đang dùng ${BuildConfig.VERSION_NAME} · tự kiểm tra mỗi 6 giờ", color = Dim, fontSize = 15.sp)
            }
        }
        val (line, color) = when (val s = st) {
            Updater.State.Idle -> "" to Dim
            Updater.State.Checking -> "Đang kiểm tra…" to Dim
            Updater.State.UpToDate -> "Đã là bản mới nhất." to Accent
            is Updater.State.Available -> "Có bản ${s.r.version}" + (if (s.r.notes.isNotBlank()) ": ${s.r.notes.take(160)}" else "") to Color.White
            is Updater.State.Downloading -> "Đang tải… ${s.pct}%" to Color.White
            Updater.State.Installing -> "Đang cài, màn sẽ hỏi xác nhận." to Color.White
            is Updater.State.Error -> s.msg to Red
        }
        if (line.isNotEmpty()) Text(line, color = color, fontSize = 16.sp, maxLines = 3)
        (st as? Updater.State.Downloading)?.let {
            LinearProgressIndicator(progress = { it.pct / 100f }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = AccentA, trackColor = Panel2)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val a = st as? Updater.State.Available
            if (a != null) Btn("Cập nhật ngay") { AppScope.launch { Updater.install(act, a.r) } }
            Btn("Kiểm tra", primary = a == null) { AppScope.launch { Updater.check(act) } }
        }
    }
}

@Composable
private fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Btn(text, modifier, primary = enabled) { if (enabled) onClick() }

@Composable
private fun SecondButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Btn(text, modifier, primary = false, onClick = onClick)

@Composable
private fun KeysTab(act: MainActivity) {
    val lines by EventLog.lines.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Card(Modifier.fillMaxWidth()) {
            Text("Nút vừa bấm (khi app đang mở):", color = Dim, fontSize = 17.sp)
            Text(act.lastKey.value, color = Accent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Nút vô lăng khi app chạy nền hiện trong nhật ký dưới dạng \"NUT (MediaSession)\" hoặc \"LENH\".",
                color = Dim, fontSize = 15.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Nhật ký (mới nhất ở trên)")
            Spacer(Modifier.weight(1f))
            SecondButton("Xoá nhật ký") { EventLog.clear() }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Color(0xFF050608)).padding(12.dp)) {
            items(lines) { l ->
                Text(l, color = colorFor(l), fontSize = 15.sp, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(vertical = 3.dp))
            }
        }
    }
}

private fun colorFor(l: String) = when {
    "LOI" in l -> Red
    "NUT" in l || "LENH" in l -> Accent
    "VUA NGU" in l || "KHOI DONG" in l || "SU KIEN" in l -> Color(0xFFFFC857)
    else -> Color(0xFFD0D3DE)
}

@Composable
private fun MicTab(act: MainActivity) {
    val scope = rememberCoroutineScope()
    val level by MicProbe.level.collectAsState()
    val status by MicProbe.status.collectAsState()
    val busy by MicProbe.busy.collectAsState()
    Card(Modifier.fillMaxSize()) {
        SectionTitle("Thử mic của màn: ghi 5 giây rồi phát lại")
        if (!act.hasMic()) BigButton("Cấp quyền mic") { act.askMicPermission() }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            act.micSources.forEach { src ->
                BigButton("Ghi (${MicProbe.sourceName(src)})", Modifier.weight(1f), enabled = !busy && act.hasMic()) {
                    scope.launch { MicProbe.record(src) }
                }
            }
        }
        LinearProgressIndicator(
            progress = { level }, modifier = Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(9.dp)),
            color = AccentA, trackColor = Panel2
        )
        Text(status, color = Color.White, fontSize = 19.sp)
        SecondButton("▶ Nghe lại bản ghi") { scope.launch { MicProbe.playBack() } }
        Text("Thử cả 3 nguồn. Nguồn nào \"CÓ TIẾNG\" và nghe lại rõ nhất thì chọn nguồn đó ở Nói với AI → Cài AI.",
            color = Dim, fontSize = 16.sp)
    }
}

@Composable
private fun AppsTab(act: MainActivity) {
    var query by remember { mutableStateOf("Bad Day Daniel Powter") }
    val apps = remember { MusicApps.find(act) }
    Column(Modifier.fillMaxSize()) {
        Field(query, { query = it }, "Tên bài để thử", Modifier.fillMaxWidth())
        Text("App có dấu ★ nhận lệnh \"tìm & phát\" chuẩn Android. Bấm thử, xem app đó có tự phát không.",
            color = Dim, fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp))
        if (apps.isEmpty()) Text("Không thấy app nhạc nào.", color = Color.White, fontSize = 20.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(apps) { a ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text((if (a.playFromSearch) "★ " else "") + a.label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(a.pkg, color = Dim, fontSize = 14.sp)
                    }
                    SecondButton("Tìm & phát") { MusicApps.playFromSearch(act, a.pkg, query) }
                    Spacer(Modifier.width(8.dp))
                    SecondButton("Trang tìm") { MusicApps.openSearchPage(act, a.pkg, query) }
                    Spacer(Modifier.width(8.dp))
                    SecondButton("Mở") { MusicApps.open(act, a.pkg) }
                }
            }
        }
    }
}

@Composable
private fun GeneralTab(act: MainActivity) {
    val scope = rememberCoroutineScope()
    var autoOpen by remember { mutableStateOf(Prefs.autoOpenOnBoot(act)) }
    var resume by remember { mutableStateOf(Prefs.resumeOnWake(act)) }
    var info by remember { mutableStateOf(DeviceInfo.lines(act)) }
    var logMsg by remember { mutableStateOf("") }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            UpdateCard(act, Modifier.fillMaxWidth())
            Card(Modifier.fillMaxWidth()) {
                ToggleRow("Tự mở app khi màn khởi động", autoOpen) { autoOpen = it; Prefs.setAutoOpenOnBoot(act, it) }
                ToggleRow("Tự phát tiếp khi nổ máy / màn sáng lại", resume) { resume = it; Prefs.setResumeOnWake(act, it) }
                SecondButton("Cấp quyền \"Hiển thị trên app khác\"", Modifier.fillMaxWidth()) { act.openOverlaySettings() }
            }
        }
        Card(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle("Thông tin máy")
            LazyColumn(Modifier.weight(1f)) {
                items(info) { (k, v) ->
                    Column(Modifier.padding(vertical = 5.dp)) {
                        Text(k, color = Dim, fontSize = 14.sp)
                        Text(v, color = Color.White, fontSize = 18.sp)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondButton("Làm mới") { info = DeviceInfo.lines(act) }
                SecondButton("Lưu logcat") { scope.launch { logMsg = DeviceInfo.saveLogcat(act) } }
            }
            if (logMsg.isNotEmpty()) Text(logMsg, color = Dim, fontSize = 14.sp)
        }
    }
}

@Composable
private fun ToggleRow(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel2)
            .clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = AccentA, checkedThumbColor = Color.White))
    }
}

/** YouTube Music / YouTube / Zing: show & control them inside DUDU, come back after a hand-off, optional search key. */
@Composable
private fun ExtSettingsTab(act: MainActivity) {
    var access by remember { mutableStateOf(ExtNow.hasAccess(act)) }
    var overlay by remember { mutableStateOf(ExtNow.canReturn(act)) }
    LifecycleResumeEffect(Unit) {
        access = ExtNow.hasAccess(act); overlay = ExtNow.canReturn(act)
        if (access) ExtNow.start(act)
        onPauseOrDispose { }
    }
    var autoBack by remember { mutableStateOf(Prefs.autoReturn(act)) }
    var landscape by remember { mutableStateOf(Prefs.extLandscape(act)) }
    var key by remember { mutableStateOf(Prefs.ytKey(act)) }
    var saved by remember { mutableStateOf("") }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(Modifier.fillMaxWidth()) {
                SectionTitle("Bước 1 · Hiện bài & điều khiển trong DUDU")
                Text("Bật DUDU Music trong \"Truy cập thông báo\". DUDU chỉ đọc bài đang phát của YouTube Music / YouTube / Zing " +
                    "(tên, ca sĩ, ảnh, thời gian) và bấm nút của app đó. Không đọc nội dung thông báo, không đụng tài khoản.",
                    color = Dim, fontSize = 15.sp)
                Text(if (access) "✓ Đã bật" else "Chưa bật", color = if (access) Accent else Red, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                SecondButton(if (access) "Mở lại cài đặt quyền" else "Bật quyền \"Truy cập thông báo\"", Modifier.fillMaxWidth()) {
                    ExtNow.openAccessSettings(act)
                }
            }
            Card(Modifier.fillMaxWidth()) {
                ToggleRow("Gửi bài xong tự quay về DUDU (khi app kia bắt đầu phát)", autoBack) {
                    autoBack = it; Prefs.setAutoReturn(act, it)
                }
                ToggleRow("Giữ màn nằm ngang khi DUDU mở Zing / YouTube", landscape) {
                    landscape = it; Prefs.setExtLandscape(act, it)
                }
                Text(if (overlay) "✓ Đã có quyền \"Hiển thị trên app khác\"" else "Cần quyền \"Hiển thị trên app khác\", không thì không quay về và không giữ ngang được",
                    color = if (overlay) Accent else Red, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                if (!overlay) SecondButton("Cấp quyền \"Hiển thị trên app khác\"", Modifier.fillMaxWidth()) { act.openOverlaySettings() }
                Text("Cần cả bước 1. YT Music chờ tối đa 6 giây; Zing chỉ mở trang tìm nên chờ 45 giây để mày chọn bài. " +
                    "YouTube (không phải YT Music) chỉ phát nền được khi có Premium.", color = Dim, fontSize = 14.sp)
            }
        }
        Card(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle("Bước 2 (tuỳ chọn) · Tìm YouTube ngay trong DUDU")
            Text("Dùng YouTube Data API v3 chính thức với key của mày: Google Cloud → bật \"YouTube Data API v3\" → Credentials → " +
                "tạo API key. Mỗi lần tìm tốn 100/10.000 lượt miễn phí mỗi ngày (~100 lần tìm/ngày); kết quả lưu 7 ngày, " +
                "tìm lại không tốn. Bấm kết quả là phát trong YouTube Music. Zing không có API công khai: chỉ gửi tìm & điều khiển.",
                color = Dim, fontSize = 15.sp)
            Field(key, { key = it; saved = "" }, "YouTube API key", Modifier.fillMaxWidth(), password = true)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Lưu key") { Prefs.setYtKey(act, key); saved = if (key.isBlank()) "Đã xoá key: tắt tìm trong DUDU." else "Đã lưu." }
                if (key.isNotBlank()) SecondButton("Xoá") { key = ""; Prefs.setYtKey(act, ""); saved = "Đã xoá key." }
            }
            if (saved.isNotEmpty()) Text(saved, color = Accent, fontSize = 16.sp)
        }
    }
}
