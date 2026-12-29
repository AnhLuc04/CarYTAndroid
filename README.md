# CarYT Android 0.9

## Có gì mới trong 0.9

- **Sửa lỗi "header" của màn hình xe đè lên nội dung** đang xem (ở cả chế
  độ 1 khung lẫn chia đôi) — đổi cách ẩn thanh hệ thống sang API mới
  (`WindowInsetsControllerCompat`) để ẩn triệt để hơn. Lưu ý: nếu màn
  hình xe có thanh riêng do chính hãng xe vẽ đè (không phải thanh hệ
  thống Android chuẩn), đó là giới hạn phần cứng/firmware mà app không
  gỡ được — cần thử trên xe thật để biết chắc.
- **Nút "+ Thêm TẤT CẢ app có sẵn cùng lúc"** — thêm một lần toàn bộ
  YouTube, Google Maps, TikTok, Facebook, Zing MP3, VnExpress và **Sảnh
  game (Giải trí)**, thay vì phải thêm từng cái một.
- **Màn hình chính chia rõ 3 mục**: 📱 Ứng dụng, 🖥 Chia màn hình, 🔗 Kết
  nối — mục Kết nối có nút "Chọn kiểu kết nối tới xe" để chọn 1 trong 2
  cách khi xe không có Android Auto/CarPlay thật: xe phát/dùng chung
  Wi-Fi (điện thoại bắt, xem qua trình duyệt) hoặc chỉ dùng Bluetooth
  (tự mở trình chiếu khi kết nối).


App Android Auto tự code — **chọn bất kỳ app/trang web nào** để đưa lên
màn hình xe khi đỗ (YouTube, Google Maps, TikTok, Facebook, Zing MP3,
VnExpress, hoặc dán link bất kỳ), giống cách CarBridge cho chọn app tuỳ ý
để đưa lên CarPlay.

## Tính năng mới trong 0.8

- Thêm mục chọn nhanh **"Giải trí (Sảnh game)"** trỏ tới
  `https://thfgroup.ddns.net/game` — hub Tiến Lên/cờ vua/cờ tướng/Tài Xỉu/
  nông trại... vào danh sách app gợi ý sẵn, bấm là thêm vào list video/app
  trên xe, dùng y như thêm YouTube/TikTok.

## Sửa lỗi trong 0.7

- **Nút "⋮ App" không bấm được khi ở chế độ "Trình chiếu toàn màn hình"**:
  nút nổi trước đây nằm sát góc dưới-phải, lề chỉ vài pixel — ở nhiều máy
  dùng điều hướng cử chỉ (vuốt để quay lại/về màn hình chính, phổ biến từ
  Android 10 trở lên), đúng vùng đó bị hệ thống "nuốt" mất thao tác chạm
  trước khi tới được nút, nên bấm không ăn dù video vẫn phát bình thường.
  Đã sửa: dời nút lên góc TRÊN-phải, tăng lề và vùng chạm, đồng thời báo
  cho Android loại trừ vùng nút ra khỏi cử chỉ hệ thống
  (`systemGestureExclusionRects`). Cài bản mới rồi thử lại nút "⋮ App".

## Tính năng mới trong 0.6

- **Chiếu màn hình qua Wi-Fi (không cần Android Auto/CarPlay/Miracast)**:
  bấm "📡 Chiếu không dây qua Wi-Fi" → cho phép chia sẻ màn hình (hộp
  thoại hệ thống của Android) → app hiện ra địa chỉ IP, ví dụ
  `http://192.168.1.5:8080`. Trên MÀN HÌNH XE (hoặc bất kỳ thiết bị nào —
  máy tính, máy tính bảng), chỉ cần **mở trình duyệt** và gõ đúng địa chỉ
  đó vào là xem được màn hình điện thoại trực tiếp, không cần cài thêm gì
  bên xe. Bấm lại nút đó để dừng chiếu.
  - Điều kiện: điện thoại và màn hình xe phải **cùng một mạng Wi-Fi** —
    cách dễ nhất là bật phát Wi-Fi (hotspot) trên điện thoại rồi cho màn
    hình xe/thiết bị kia kết nối vào đúng mạng đó.
  - Đây là code tự viết (dùng `MediaProjection` của Android để bắt màn
    hình, nén JPEG, phát qua HTTP dạng MJPEG) — không phải Miracast hệ
    thống, nên hầu như trình duyệt nào cũng xem được, kể cả màn hình xe
    đời cũ không hỗ trợ gì đặc biệt. Đổi lại độ trễ sẽ cao hơn Miracast/
    Android Auto thật một chút (ảnh chụp theo chu kỳ, không phải video
    nén chuẩn).
  - **CHƯA kiểm tra trên xe thật** — đặc biệt là xem màn hình xe có trình
    duyệt để gõ địa chỉ IP hay không. Nếu màn hình xe không có trình
    duyệt, tính năng này sẽ không dùng được, báo lại để tìm cách khác.

## Tính năng mới trong 0.5

- **Tự mở trình chiếu khi kết nối Bluetooth xe**: trong app bấm "🔵 Chọn
  Bluetooth xe" → chọn đúng Bluetooth của xe trong danh sách đã ghép đôi.
  Lần sau lên xe, điện thoại tự kết nối Bluetooth là app **tự mở trình
  chiếu toàn màn hình** luôn, không cần bấm tay — giống cách Android Auto
  không dây dùng Bluetooth để tự bật kết nối hiển thị.
  **Bắt buộc** phải bấm thêm "⚠️ Cấp quyền hiển thị trên ứng dụng khác" và
  bật quyền đó thì tính năng tự mở này mới chạy (Android mặc định chặn app
  tự mở màn hình từ nền nếu không có quyền này).
  Lưu ý: Bluetooth chỉ dùng để NHẬN BIẾT đã lên xe (không truyền được hình
  ảnh vì quá chậm) — hình ảnh vẫn hiện trên màn hình điện thoại, muốn lên
  màn hình xe thật thì vẫn cần chiếu không dây (Miracast/Smart View), cáp
  HDMI, hoặc gắn điện thoại làm màn hình phụ như mục "Trình chiếu toàn màn
  hình" bên dưới. Âm thanh thì tự phát qua loa xe nếu xe đã ghép đôi
  Bluetooth nghe nhạc (Android tự định tuyến, không cần làm gì thêm).

## Tính năng mới trong 0.3

- **Chia đôi màn hình xe**: xem 2 app cùng lúc (trái/phải). Bật ở màn hình
  điện thoại (ô "Chia đôi màn hình xe") hoặc **giữ nút "⋮ App" ngay trên
  màn hình xe** để bật/tắt nhanh.
- **Đổi app ngay trên màn hình xe**: chạm nút nổi "⋮ App" ở góc màn hình xe
  để hiện danh sách app và chọn, không cần cầm điện thoại nữa. Nếu đang
  chia đôi, nó sẽ hỏi đổi app cho khung trái hay khung phải.

## Đã kiểm tra, chưa kiểm tra

- ✅ Cú pháp Kotlin, XML, Gradle — đã chạy kiểm tra tự động, "ALL OK".
- ✅ Build qua GitHub Actions ra APK cài được, đã build thành công thật
  (không chỉ kiểm tra cú pháp).
- ❌ Tính năng chia đôi màn hình + nút đổi app trên màn hình xe trong bản
  0.3 **CHƯA cắm thử vào xe thật** để xem Android Auto có chấp nhận layout
  2 khung và nút nổi (overlay) hay không — một số đầu xe có thể giới hạn
  kích thước/loại view được phép hiện. Cài thử rồi báo lại nếu màn hình xe
  không lên đúng như mong đợi.
- ⚠️ Phần quan trọng nhất — khai báo app loại `"video"` trong
  `automotive_app_desc.xml` để được hiện Activity tự do (WebView) lên màn
  hình xe thay vì bị ép dùng khung giao diện có sẵn — là kỹ thuật được các
  app mã nguồn mở như AAMirror/CarStream dùng, dựa trên tài liệu chính thức
  của Google về chế độ nhà phát triển Android Auto. Không đảm bảo mọi hãng
  xe/đầu Android Auto đều chấp nhận loại "video" giống nhau — một số đầu xe
  lọc chặt hơn Google cho phép. Nếu màn hình xe không hiện app, hoặc hiện
  tên app nhưng bấm vào không có gì, báo lại để chỉnh.

## Vì sao cách này không cần "bẻ khoá" gì cả

Khác hẳn với iPhone/CarPlay: Android Auto có sẵn một công tắc dành cho nhà
phát triển cho phép chạy app không cài từ Google Play — đây là tính năng
chính thức của Google, không phải lỗ hổng, không có rủi ro mất bảo hành hay
"gạch máy".

## Chuẩn bị trên điện thoại Android

1. Bật Developer Mode trên máy: Cài đặt → Giới thiệu điện thoại → bấm vào
   "Số bản dựng" (Build number) 7 lần.
2. Cài app **Android Auto** từ Google Play (nếu máy chưa có sẵn).
3. Mở Android Auto → Cài đặt → (hoặc Ứng dụng → Android Auto → Cài đặt bổ
   sung trong ứng dụng) → bấm vào mục "Phiên bản và quyền" (Version and
   permission info) 10 lần để mở Developer settings.
4. Vào menu 3 chấm góc trên phải → Developer settings → bật **Unknown
   sources**.

## Build APK — không cần cài gì, làm được trên trình duyệt

Project đã có sẵn Gradle Wrapper và GitHub Actions
(`.github/workflows/build.yml`), build ra file `app-debug.apk` **đã tự ký
sẵn, cài được ngay**, không cần bước ký thủ công nào thêm.

**Cách 1 — hoàn toàn trên điện thoại/trình duyệt, không cần máy tính:**

1. Vào github.com, đăng ký/đăng nhập tài khoản (miễn phí).
2. Bấm "+" góc trên phải → "New repository" → đặt tên bất kỳ (vd
   `CarYTAndroid`) → Create repository.
3. Trong repo vừa tạo, bấm "Add file" → "Upload files".
4. Giải nén file zip này ra, kéo thả **toàn bộ nội dung bên trong thư mục
   CarYTAndroid** (không phải kéo cả thư mục CarYTAndroid, mà kéo các file
   `app/`, `gradle/`, `build.gradle`... nằm bên trong nó) vào ô upload của
   GitHub → Commit changes.
5. Vào tab "Actions" ở repo → nếu thấy thông báo bật Actions thì bấm "I
   understand my workflows, go ahead and enable them".
6. Bấm vào workflow "Build CarYT APK" ở cột trái → "Run workflow" → "Run
   workflow" (nút xanh) → chờ khoảng 2-3 phút.
7. Khi thấy dấu ✓ xanh, bấm vào lần chạy đó → kéo xuống mục "Artifacts" →
   tải về `CarYT-debug-apk` (là 1 file .zip chứa file .apk bên trong).

**Cách 2 — nếu có máy tính cài Android Studio:** mở thư mục này bằng
Android Studio → Build > Build Bundle(s)/APK(s) > Build APK(s), lấy file ở
`app/build/outputs/apk/debug/app-debug.apk`.

## Cài lên điện thoại

1. Tải file `.zip` từ GitHub Actions về điện thoại (nếu làm toàn bộ bằng
   điện thoại thì file tải về nằm sẵn trong app "Tệp"/"Files" hoặc mục
   "Download" của trình duyệt).
2. Mở file .zip đó bằng app Files có sẵn trên Android (hoặc tải app "ZArchiver"
   miễn phí nếu máy chưa giải nén được) → giải nén ra được file `app-debug.apk`.
3. Chạm vào file `app-debug.apk` để mở, cho phép "Cài đặt ứng dụng không
   xác định" khi được hỏi (Android sẽ tự dẫn tới đúng mục cài đặt cần bật)
   → Cài đặt.
3. Mở app CarYT → bấm "+ Thêm app có sẵn" để chọn nhanh YouTube, Google
   Maps, TikTok, Facebook... hoặc dán link bất kỳ vào ô phía trên → Thêm.
   Chạm vào 1 app trong danh sách để chọn app đó hiện trên xe (dấu ✓).
4. Cắm điện thoại vào xe (cổng Android Auto, dây hoặc không dây tuỳ xe hỗ
   trợ) → tìm icon CarYT trên màn hình xe, bấm vào.
5. Muốn đổi sang app khác đang chạy trên xe: quay lại màn hình điện thoại,
   chạm chọn app khác trong danh sách, rồi chạm 2 lần vào màn hình xe (hoặc
   mở lại CarYT trên xe) để tải lại.

## Cấu trúc code

- `MainActivity.kt` — giao diện trên điện thoại: thêm app có sẵn, dán link
  tuỳ ý, chọn/xoá app.
- `CarVideoActivity.kt` — Activity hiện lên MÀN HÌNH XE, tải app/trang đang
  chọn trong WebView (YouTube tự nhận diện để phát toàn màn hình, các
  trang khác mở thẳng), chạm 2 lần để tải lại.
- `VideoStore.kt` — lưu/đọc danh sách app (tên + link) bằng
  SharedPreferences, dùng chung hai màn hình, có sẵn danh sách app gợi ý.
- `res/xml/automotive_app_desc.xml` — khai báo loại app Android Auto.
