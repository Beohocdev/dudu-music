# DUDU Music

App nghe nhạc bằng AI cho màn Android DUDUOS (FYT, Android 10, UMS512, 1920x720) trên Mazda CX-5.
Dùng cá nhân, cài APK thẳng lên màn. Độc lập hoàn toàn với DUDU Cast.

Nguồn nhạc: Telegram (phát ngay trong app) + YouTube Music / Zing / YouTube (app chính chủ phát; tài khoản và
Premium đăng nhập trong app đó, DUDU Music chỉ bảo nó phát bài gì). AI tự chọn nguồn: "Tự động" = kho Telegram
trước, dưới 5 bài hợp thì chuyển sang YouTube Music.

Bản 1.1: giao diện mới, thanh đang phát ở dưới, màn phát lớn (kéo tua, trộn bài, lặp), tự cập nhật qua GitHub.

## Cài và cập nhật

- **Lần đầu**: cài `apk/DuduMusic-<bản>.apk` (bản có khoá, build trên Mac) qua USB. Khoá Telegram/Gemini được
  lưu vào app ngay lần mở đầu tiên.
- **Về sau**: app tự kiểm tra GitHub Releases mỗi 6 giờ. Có bản mới thì hiện thanh "Có bản mới" → bấm **Cập nhật**
  → màn hỏi xác nhận cài. Lần đầu Android sẽ bắt bật "Cho phép cài ứng dụng" cho DUDU Music.
- Bản trên GitHub **không chứa khoá nào**; khoá đã lưu trên màn vẫn giữ nguyên sau khi cập nhật.
  Android chỉ nhận bản cập nhật ký cùng khoá với bản đang cài, nên người lạ không đẩy bản giả được.

Phát hành bản mới (trên Mac): tăng `versionCode` + `versionName` trong `app/build.gradle.kts`, rồi

```bash
tools/release.sh "Ghi chú bản mới"
```

Script build bản công khai (không khoá, tự kiểm tra không lọt khoá) đăng lên GitHub Releases, và bản có khoá
ở `apk/` để cài USB.

## Khoá riêng (không bao giờ vào git)

Thư mục `../dudu-music-keys/` cạnh repo:
- `release.jks` + `keystore.properties`: khoá ký APK. **Mất là không cập nhật đè được nữa** → nhớ sao lưu.
- `telegram.properties`: `api_id=...`, `api_hash=...` (my.telegram.org → API development tools).
- `gemini.properties` (tuỳ chọn): `api_key=...` (aistudio.google.com). Hoặc nhập key trong app.

## Nói với AI (M3)

1. Lấy key Gemini miễn phí ở aistudio.google.com → Get API key.
2. Tab **Nói với AI** → Cài AI → dán key → **Thử key** (tự chọn model "flash" mới nhất key dùng được) → chọn nguồn mic → Lưu.
3. Bấm nút mic to (hoặc nút 🎤 ở Thư viện, hoặc nút giọng nói/tìm kiếm trên vô lăng nếu màn gửi phím đó), nói yêu cầu.
   Nói xong tự dừng (~1,3 giây im). Nhạc đang phát được vặn nhỏ lúc nghe.
4. AI làm 2 lượt: (1) nghe hiểu + nghĩ ra ~40 bài hợp + từ khoá; app tìm các bài đó trong kho (gần đúng, bỏ dấu);
   (2) AI chọn và xếp thứ tự từ những bài CÓ THẬT trong kho → phát ngay, lưu thành playlist "✨" ở Thư viện.
   Bài AI nghĩ ra mà kho không có sẽ được liệt kê ("Kho chưa có: …") để biết nên thêm channel nào.
5. **Gợi ý mới**: AI xem kho rồi đề xuất ~8 playlist; bấm 1 cái là tạo và phát.

Mỗi yêu cầu tốn 2 lượt gọi Gemini; bản miễn phí có giới hạn lượt/phút — hết thì app báo chờ 1 phút.

## Dùng Telegram (M1)

1. Có `telegram.properties` thì bỏ qua bước nhập khoá. Không thì lấy `api_id` / `api_hash` ở my.telegram.org
   → API development tools, nhập ở tab **Telegram**.
2. Đăng nhập: **Hiện mã QR** rồi quét bằng điện thoại (Telegram → Cài đặt → Thiết bị → Liên kết thiết bị máy tính),
   hoặc nhập số điện thoại → mã → mật khẩu 2 lớp nếu có. Nhập sai khoá thì bấm **Đổi khoá API**.
3. Thêm channel: gõ `@tên` / link `t.me/...`, hoặc bấm "Hiện các channel/nhóm của tao" rồi chọn. App tự quét hết bài.
4. Tab **Thư viện**: bấm ô playlist (mỗi channel một ô, hoặc "Trộn tất cả"), hoặc tìm bài (gõ không dấu được) rồi bấm bài.

Nhạc phát thẳng từ Telegram (vừa tải vừa phát). Bài đã nghe nằm trong bộ nhớ đệm của TDLib nên lần sau không tốn mạng.
Hàng đợi được lưu lại, nên nổ máy là phát tiếp cả bài Telegram.

TDLib (thư viện Telegram) không nằm trong git: chạy `tools/build_tdlib.sh` để build lại (~10–60 phút).

## Build trên Mac

Cần JDK 17 (`brew install openjdk@17`) và Android SDK ở `~/Library/Android/sdk` (đã có).

```bash
cd ~/"backup XC5"/dudu-music
JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./gradlew assembleRelease
```

APK ra ở `app/build/outputs/apk/release/app-release.apk`.

Khoá ký APK nằm NGOÀI repo: `~/backup XC5/dudu-music-keys/` (release.jks + keystore.properties).
Mất thư mục đó thì bản sau không cài đè được, phải gỡ app rồi cài lại → nhớ sao lưu.
Không có thư mục đó thì Gradle vẫn build, nhưng dùng khoá debug.

## Thử M0 trên xe

Cài: chép APK vào USB rồi mở bằng trình quản lý file trên màn, hoặc qua adb:
`adb install -r app-release.apk`.

1. **Máy & cài đặt** → bấm "Cấp quyền Hiển thị trên app khác" → bật cho DUDU Music
   (Android 10 chặn app tự mở lúc khởi động nếu thiếu quyền này).
2. **Phát thử** → bấm Phát (3 bài nhạc mẫu có sẵn, hoặc "+ Thêm bài nhạc trong máy").
3. **Nút vô lăng**: bấm bài sau / bài trước / tạm dừng, cả khi app đang mở lẫn khi về màn Home.
   Xem tab **Nút & sự kiện**: có dòng `NUT (...)` hoặc `LENH` là nhận được.
4. **Mic**: ghi thử cả 3 nguồn, nghe lại; ghi lại nguồn nào "CÓ TIẾNG" và rõ nhất.
5. **App nhạc**: bấm "Tìm & phát" với YouTube Music / Zing (nếu đã cài), xem app đó có tự phát không.
6. **Chỉ đường**: để nhạc phát, mở chỉ đường cho nó nói → nhạc có nhỏ lại rồi to lên không.
7. **Tắt máy / nổ máy** (đang phát nhạc):
   - tắt máy ~1 phút rồi nổ lại; lần 2 tắt lâu (>30 phút) rồi nổ lại.
   - Sau mỗi lần, xem nhật ký: có `KHOI DONG BOOT_COMPLETED` (máy khởi động lại thật)
     hay chỉ `SCREEN_ON` + `[VUA NGU ...s]` (máy chỉ ngủ), và nhạc có tự phát tiếp không.
8. Gửi lại file nhật ký: `/sdcard/Android/data/com.dudumusic.app/files/m0_log.txt`
   (`adb pull` hoặc chụp màn tab Nút & sự kiện).

Tuỳ chọn, nếu có adb: `adb shell pm grant com.dudumusic.app android.permission.READ_LOGS`
rồi bấm "Lưu log hệ thống" sau khi nổ máy → bắt được cả tín hiệu ACC riêng của máy FYT.

## Cấu trúc

```
app/src/main/java/com/dudumusic/app/
  MainActivity.kt          màn chính, bắt phím khi app đang mở
  Prefs.kt                 cài đặt nhỏ + nhớ bài/vị trí
  playback/PlaybackService Media3 MediaSession (nút vô lăng, Bluetooth, tự phát tiếp)
  playback/ToneTracks      3 bài nhạc mẫu tự sinh
  probe/                   nhật ký, sự kiện hệ thống, khởi động, mic, app nhạc, thông tin máy
  ui/ProbeScreen.kt        giao diện ngang chữ to (Compose)
```

Không có key/bí mật nào trong repo. Key Gemini, api_id/api_hash Telegram sẽ nhập trong app (từ M1).

## Giấy phép

Mã nguồn phát hành theo giấy phép [MIT](LICENSE). Các thư viện đi kèm (TDLib, AndroidX, Media3, ZXing...) giữ giấy phép riêng của chúng.
