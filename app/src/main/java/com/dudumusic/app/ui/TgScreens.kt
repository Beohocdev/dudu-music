package com.dudumusic.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.dudumusic.app.AppScope
import com.dudumusic.app.MainActivity
import com.dudumusic.app.library.LibraryDb
import com.dudumusic.app.tg.Tg
import com.dudumusic.app.tg.TgLibrary
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ============================ Telegram tab ============================

@Composable
fun TelegramTab(act: MainActivity) {
    val auth by Tg.auth.collectAsState()
    val err by Tg.lastError.collectAsState()
    Column(Modifier.fillMaxSize()) {
        if (err.isNotEmpty()) Text(err, color = Red, fontSize = 18.sp, modifier = Modifier.padding(bottom = 8.dp))
        when (val a = auth) {
            Tg.Auth.NoKeys -> KeysForm()
            Tg.Auth.Starting -> Card { Text("Đang khởi động Telegram…", color = Color.White, fontSize = 22.sp) }
            Tg.Auth.WaitPhone -> LoginChoice(null)
            is Tg.Auth.WaitQr -> LoginChoice(a.link)
            is Tg.Auth.WaitCode -> CodeForm(a.where)
            is Tg.Auth.WaitPassword -> PasswordForm(a.hint)
            Tg.Auth.Ready -> SourcesPanel(act)
            is Tg.Auth.Other -> Card { Text(a.what, color = Color.White, fontSize = 20.sp) }
        }
    }
}

@Composable
private fun KeysForm() {
    var id by remember { mutableStateOf("") }
    var hash by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Text("Bước 1: khoá API Telegram của mày", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Lấy ở my.telegram.org → API development tools (tạo 1 app bất kỳ), chỉ nhập 1 lần. Lưu xong là tới bước quét QR bằng điện thoại.",
            color = Dim, fontSize = 17.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(id, { id = it.filter(Char::isDigit) }, "api_id", Modifier.weight(1f), number = true)
            Field(hash, { hash = it.trim() }, "api_hash", Modifier.weight(2f))
            Btn("Lưu") { id.toIntOrNull()?.let { if (hash.length >= 10) Tg.saveKeysAndStart(it, hash) } }
        }
    }
}

@Composable
private fun LoginChoice(qrLink: String?) {
    var phone by remember { mutableStateOf("+84") }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.weight(1f).fillMaxHeight()) {
            Text("Cách 1 (nhanh): quét mã QR", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            if (qrLink == null) {
                Text("Điện thoại đang đăng nhập Telegram sẽ quét mã để cho màn xe đăng nhập. Không cần gõ mã.",
                    color = Dim, fontSize = 17.sp)
                Btn("Hiện mã QR") { Tg.requestQr() }
            } else {
                val bmp = remember(qrLink) { qr(qrLink, 600) }
                Text("Trên điện thoại: Telegram → Cài đặt → Thiết bị → Liên kết thiết bị máy tính → quét mã này.",
                    color = Color.White, fontSize = 18.sp)
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Image(bmp.asImageBitmap(), null, Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(12.dp)))
                }
            }
        }
        Card(Modifier.weight(1f).fillMaxHeight()) {
            Text("Cách 2: số điện thoại", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Field(phone, { phone = it }, "Số điện thoại (+84…)", Modifier.fillMaxWidth(), number = true)
            Btn("Gửi mã", Modifier.fillMaxWidth()) { Tg.sendPhone(phone) }
            Spacer(Modifier.weight(1f))
            Btn("Đổi khoá API", primary = false) { Tg.resetKeys() }
        }
    }
}

@Composable
private fun CodeForm(where: String) {
    var code by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Text(where, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(code, { code = it.filter(Char::isDigit) }, "Mã", Modifier.weight(1f), number = true)
            Btn("Đăng nhập") { Tg.sendCode(code) }
        }
    }
}

@Composable
private fun PasswordForm(hint: String) {
    var pw by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Text("Tài khoản có mật khẩu 2 lớp", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (hint.isNotBlank()) Text("Gợi ý: $hint", color = Dim, fontSize = 17.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(pw, { pw = it }, "Mật khẩu", Modifier.weight(1f), password = true)
            Btn("Xác nhận") { Tg.sendPassword(pw) }
        }
    }
}

private fun qr(text: String, px: Int): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, px, px)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.RGB_565)
    for (x in 0 until px) for (y in 0 until px) bmp.setPixel(x, y, if (m[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    return bmp
}

@Composable
private fun SourcesPanel(act: MainActivity) {
    val db = remember { LibraryDb.get(act) }
    val progress by TgLibrary.progress.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val sources = remember(tick, progress) { db.sources() }
    var chats by remember { mutableStateOf<List<TgLibrary.ChatRow>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var add by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun use(c: TgLibrary.ChatRow) {
        db.setSource(c.id, c.title, true); tick++
        AppScope.launch { TgLibrary.index(act, c.id, c.title) }
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.weight(1f).fillMaxHeight()) {
            Text("Nguồn nhạc (${sources.sumOf { it.count }} bài)", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            if (sources.isEmpty()) Text("Chưa chọn channel nào. Chọn ở cột bên phải →", color = Dim, fontSize = 18.sp)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sources) { s ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel2).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.title, color = Color.White, fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(progress[s.chatId] ?: "${s.count} bài", color = Accent, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Btn("Quét lại", primary = false) { AppScope.launch { TgLibrary.index(act, s.chatId, s.title) } }
                            Btn("Bỏ", primary = false) { db.removeSource(s.chatId); tick++ }
                        }
                    }
                }
            }
            Btn("Đăng xuất Telegram", primary = false) { Tg.logOut() }
        }
        Card(Modifier.weight(1.2f).fillMaxHeight()) {
            Text("Thêm channel", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(add, { add = it }, "@tên hoặc link t.me/…", Modifier.weight(1f))
                Btn("Thêm") {
                    scope.launch {
                        msg = runCatching { TgLibrary.findPublic(add) }.fold({ use(it); "Đã thêm ${it.title}" }, { "Không tìm thấy: ${it.message}" })
                    }
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = Dim, fontSize = 16.sp)
            Btn(if (loading) "Đang tải…" else "Hiện các channel/nhóm của tao", Modifier.fillMaxWidth(), primary = false) {
                if (!loading) scope.launch {
                    loading = true
                    chats = runCatching { withContext(Dispatchers.IO) { TgLibrary.myChats() } }.getOrElse { msg = "Lỗi: ${it.message}"; emptyList() }
                    loading = false
                }
            }
            val used = sources.map { it.chatId }.toSet()
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(chats) { c ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel2)
                        .clickable(enabled = c.id !in used) { use(c) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.title, color = Color.White, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.kind, color = Dim, fontSize = 14.sp)
                        }
                        Text(if (c.id in used) "✓ Đã chọn" else "+ Dùng", color = Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ============================ Library tab ============================

internal fun LibraryDb.Track.toItem() = MediaItem.Builder()
    .setUri(mediaId).setMediaId(mediaId)
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(chatTitle).build())
    .build()

internal fun play(act: MainActivity, list: List<LibraryDb.Track>, index: Int, shuffle: Boolean) {
    val c = act.controller.value ?: return
    if (list.isEmpty()) return
    c.shuffleModeEnabled = shuffle
    c.setMediaItems(list.map { it.toItem() }, if (shuffle) list.indices.random() else index, 0)
    c.prepare()
    c.play()
}

