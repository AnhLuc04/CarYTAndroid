package vn.thf.carytandroid

import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL

/** Màn hình trên điện thoại: quản lý danh sách app/trang web sẽ hiện trên xe. */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val APK_URL =
            "https://github.com/AnhLuc04/CarYTAndroid/releases/latest/download/CarYT.apk"
        private const val VERSION_URL =
            "https://github.com/AnhLuc04/CarYTAndroid/releases/latest/download/version.txt"
        private const val REQUEST_BT_CONNECT = 1001
        private const val REQUEST_SCREEN_CAPTURE = 2002
        private const val REQUEST_POST_NOTIF = 2003
    }

    private lateinit var statusLabel: TextView
    private lateinit var appGrid: android.widget.GridLayout
    private lateinit var splitRatioButton: Button
    private lateinit var splitOrientationButton: Button
    private var apps: List<AppLinkItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusLabel = findViewById(R.id.statusLabel)
        appGrid = findViewById(R.id.appGrid)
        splitRatioButton = findViewById(R.id.splitRatioButton)
        splitOrientationButton = findViewById(R.id.splitOrientationButton)

        findViewById<Button>(R.id.addMoreButton).setOnClickListener { showAddMoreDialog() }
        findViewById<Button>(R.id.newPipeButton).setOnClickListener { launchNewPipe() }
        findViewById<Button>(R.id.splitRightButton).setOnClickListener { showRightPicker() }
        splitRatioButton.setOnClickListener { showSplitRatioPicker() }
        splitOrientationButton.setOnClickListener {
            VideoStore.setSplitVertical(this, !VideoStore.isSplitVertical(this))
            reload()
        }
        findViewById<Button>(R.id.projectButton).setOnClickListener {
            startActivity(Intent(this, CarVideoActivity::class.java))
        }
        findViewById<Button>(R.id.overlayPermissionButton).setOnClickListener { requestOverlayPermission() }
        findViewById<Button>(R.id.deviceIdButton).setOnClickListener { showDeviceIdDialog() }

        // Lưới "Kết nối" — 4 ô kiểu app-library giống ảnh anh gửi.
        findViewById<Button>(R.id.androidAutoTile).setOnClickListener { showRealAutoInstructions() }
        findViewById<Button>(R.id.carPlayTile).setOnClickListener { showCarPlayInfo() }
        findViewById<Button>(R.id.wifiTile).setOnClickListener { toggleWirelessCast() }
        findViewById<Button>(R.id.bluetoothTile).setOnClickListener { pickCarBluetoothDevice() }

        checkForUpdate()
        checkActivation()
    }

    /**
     * v0.20: "Kích hoạt bằng OTP" — hoàn toàn offline. Máy chưa được kích
     * hoạt thì bắt nhập OTP (tính từ Mã thiết bị bằng công cụ riêng của
     * anh) trước khi dùng được app.
     */
    private fun checkActivation() {
        if (!ActivationGate.isAllowed(this)) {
            showActivationDialog(forced = true)
        }
    }

    /**
     * forced = true: bắt buộc nhập đúng OTP mới đóng được (chặn dùng app).
     * forced = false: xem Mã thiết bị / trạng thái, có thể đóng tự do
     * (dùng khi bấm nút "Mã thiết bị" chủ động từ menu).
     */
    private fun showActivationDialog(forced: Boolean) {
        if (isFinishing) return
        val id = ActivationGate.deviceId(this)
        val activated = ActivationGate.isAllowed(this)
        val otpField = EditText(this).apply {
            hint = "Nhập mã OTP 6 số"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val builder = AlertDialog.Builder(this)
            .setTitle(if (activated) "Mã thiết bị" else "Thiết bị chưa được kích hoạt")
            .setMessage(
                "Mã thiết bị: $id\n\nTrạng thái: ${if (activated) "Đã kích hoạt" else "CHƯA kích hoạt"}\n\n" +
                    "Gửi Mã thiết bị này cho quản trị để xin mã OTP, rồi nhập OTP bên dưới để kích hoạt."
            )
            .setView(otpField)
            .setPositiveButton("Kích hoạt") { _, _ ->
                val entered = otpField.text.toString()
                if (ActivationGate.activateWithOtp(this, entered)) {
                    Toast.makeText(this, "Kích hoạt thành công!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Mã OTP sai.", Toast.LENGTH_SHORT).show()
                    if (forced) showActivationDialog(true)
                }
            }
            .setNeutralButton("Sao chép mã thiết bị") { _, _ ->
                val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Mã thiết bị CarYT", id))
                Toast.makeText(this, "Đã sao chép mã thiết bị.", Toast.LENGTH_SHORT).show()
                if (forced) showActivationDialog(true)
            }
        if (forced) {
            builder.setCancelable(false)
        } else {
            builder.setNegativeButton("Đóng", null)
        }
        builder.show()
    }

    private fun showDeviceIdDialog() {
        showActivationDialog(forced = false)
    }

    /**
     * Kiểm tra bản mới trên GitHub (từ xa) mỗi lần mở app. Nếu phiên bản
     * trên release mới hơn bản đang cài, hỏi người dùng có muốn tải/cài
     * bản mới không. Không có mạng hoặc lỗi thì bỏ qua âm thầm, không làm
     * phiền người dùng.
     */
    private fun checkForUpdate() {
        Thread {
            try {
                val conn = URL(VERSION_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                val remote = conn.inputStream.bufferedReader().readText().trim()
                conn.disconnect()
                val local = BuildConfig.VERSION_NAME
                if (remote.isNotEmpty() && remote != local) {
                    runOnUiThread { showUpdateDialog(local, remote) }
                }
            } catch (e: Exception) {
                // Không có mạng hoặc máy chủ lỗi — bỏ qua, thử lại lần mở sau.
            }
        }.start()
    }

    private fun showUpdateDialog(local: String, remote: String) {
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setTitle("Có bản cập nhật mới")
            .setMessage("Đang dùng: $local\nBản mới nhất: $remote\n\nTải và cài bản mới ngay?")
            .setPositiveButton("Cập nhật") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(APK_URL)))
            }
            .setNegativeButton("Để sau", null)
            .show()
    }

    /** Chọn app hiện ở khung thứ 2 (phải nếu chia ngang, dưới nếu chia dọc), chỉ dùng khi đã bật chia màn hình. */
    private fun showRightPicker() {
        if (apps.isEmpty()) return
        val label = if (VideoStore.isSplitVertical(this)) "khung dưới" else "khung phải"
        val names = apps.map { it.title }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chọn app cho $label")
            .setItems(names) { _, which ->
                VideoStore.setCurrentIndex2(this, which)
                Toast.makeText(this, "${label.replaceFirstChar { it.uppercase() }}: ${apps[which].title}", Toast.LENGTH_SHORT).show()
                reload()
            }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    /** Chọn tỉ lệ chia màn hình xe (tắt / 1:1 / 1:2 / 2:1 / 1:3 / 3:1). */
    private fun showSplitRatioPicker() {
        val ratios = VideoStore.SPLIT_RATIOS
        val labels = ratios.map { if (it == "OFF") "Tắt (1 app toàn màn hình)" else "Chia tỉ lệ $it" }.toTypedArray()
        val current = ratios.indexOf(VideoStore.splitRatio(this)).let { if (it < 0) 0 else it }
        AlertDialog.Builder(this)
            .setTitle("Tỉ lệ chia màn hình xe")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                VideoStore.setSplitRatio(this, ratios[which])
                reload()
                dialog.dismiss()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    /**
     * Chọn Bluetooth của xe trong danh sách đã ghép đôi. Khi điện thoại kết
     * nối lại đúng thiết bị này (ví dụ lên xe, xe tự bật Bluetooth), app sẽ
     * TỰ ĐỘNG mở trình chiếu toàn màn hình — không cần bấm tay.
     */
    private fun pickCarBluetoothDevice() {
        if (Build.VERSION.SDK_INT >= 31 &&
            ActivityCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), REQUEST_BT_CONNECT
            )
            return
        }

        val adapter = (getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        if (adapter == null) {
            Toast.makeText(this, "Điện thoại không hỗ trợ Bluetooth.", Toast.LENGTH_SHORT).show()
            return
        }

        val bonded = try {
            adapter.bondedDevices
        } catch (e: SecurityException) {
            null
        }
        if (bonded.isNullOrEmpty()) {
            Toast.makeText(
                this,
                "Chưa ghép đôi Bluetooth với xe. Vào Cài đặt > Bluetooth ghép đôi với xe trước đã.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val names = bonded.map { it.name ?: it.address }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chọn Bluetooth của xe")
            .setItems(names) { _, which ->
                VideoStore.setCarBluetoothName(this, names[which])
                Toast.makeText(
                    this,
                    "Đã chọn \"${names[which]}\". Lần sau lên xe, kết nối Bluetooth xong app sẽ tự mở trình chiếu.",
                    Toast.LENGTH_LONG
                ).show()
            }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BT_CONNECT &&
            grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            pickCarBluetoothDevice()
        }
        if (requestCode == REQUEST_POST_NOTIF &&
            grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            toggleWirelessCast()
        }
    }

    /**
     * Mở màn hình cấp quyền "Hiển thị trên ứng dụng khác". Bắt buộc phải
     * cấp quyền này thì tính năng tự mở trình chiếu khi kết nối Bluetooth
     * mới chạy được (Android chặn app tự mở màn hình từ nền nếu không có
     * quyền này).
     */
    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Đã có quyền rồi — tự mở khi kết nối Bluetooth sẽ hoạt động.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    /**
     * Bật/tắt chiếu màn hình điện thoại qua Wi-Fi (không cần Android
     * Auto/CarPlay, không cần Miracast của hệ điều hành). Xem bằng cách
     * mở trình duyệt trên màn hình xe (hoặc máy bất kỳ cùng Wi-Fi) vào
     * địa chỉ IP điện thoại.
     */
    private fun toggleWirelessCast() {
        if (ScreenCastService.isRunning) {
            startService(Intent(this, ScreenCastService::class.java).setAction(ScreenCastService.ACTION_STOP))
            Toast.makeText(this, "Đã dừng chiếu không dây.", Toast.LENGTH_SHORT).show()
            return
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQUEST_POST_NOTIF
            )
            return
        }

        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mpm.createScreenCaptureIntent(), REQUEST_SCREEN_CAPTURE)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SCREEN_CAPTURE) return

        if (resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, ScreenCastService::class.java)
            serviceIntent.putExtra(ScreenCastService.EXTRA_RESULT_CODE, resultCode)
            serviceIntent.putExtra(ScreenCastService.EXTRA_DATA, data)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            showCastAddress()
        } else {
            Toast.makeText(this, "Bạn đã từ chối cấp quyền chia sẻ màn hình.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCastAddress() {
        val ip = localWifiIpAddress()
            ?: "(không lấy được IP — kiểm tra điện thoại đã bật Wi-Fi/hotspot chưa)"
        AlertDialog.Builder(this)
            .setTitle("Đang chiếu không dây")
            .setMessage(
                "Trên màn hình xe (hoặc thiết bị bất kỳ cùng Wi-Fi với điện thoại), " +
                    "mở trình duyệt vào địa chỉ:\n\nhttp://$ip:${ScreenCastService.PORT}\n\n" +
                    "Phải cùng một mạng Wi-Fi (điện thoại phát hotspot, hoặc cùng Wi-Fi với xe)."
            )
            .setPositiveButton("Đã hiểu", null)
            .show()
    }

    private fun localWifiIpAddress(): String? {
        return try {
            java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())
                .flatMap { java.util.Collections.list(it.inetAddresses) }
                .firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address }
                ?.hostAddress
        } catch (e: Exception) {
            null
        }
    }

    /**
     * v0.13: gộp "chọn app có sẵn" + "thêm tất cả" + "dán link tuỳ chỉnh"
     * thành 1 nút "+ Thêm app khác" duy nhất cho đỡ rối màn hình — vì danh
     * sách mặc định giờ đã có sẵn TẤT CẢ app gợi ý rồi, nút này chỉ cần
     * dùng khi muốn thêm app KHÔNG có trong danh sách mặc định.
     */
    private fun showAddMoreDialog() {
        val presets = VideoStore.presetApps()
        val existingUrls = apps.map { it.url }.toSet()
        val missingPresets = presets.filter { it.url !in existingUrls }
        val items = missingPresets.map { it.title } + "✏️ Dán link / trang web khác..."
        AlertDialog.Builder(this)
            .setTitle("Thêm app")
            .setItems(items.toTypedArray()) { _, which ->
                if (which < missingPresets.size) {
                    VideoStore.save(this, apps + missingPresets[which])
                    reload()
                } else {
                    addCustomLink()
                }
            }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    /**
     * Chọn cách đưa app lên màn hình xe. Android Auto/Apple CarPlay thật
     * (nếu xe hỗ trợ) do hệ điều hành xử lý — app chỉ cần cắm dây/kết nối
     * là tự hiện, không cần chọn gì thêm ở đây. Hai lựa chọn dưới đây dành
     * cho xe KHÔNG có Android Auto/CarPlay, dùng tính năng tự xây của app:
     */
    /**
     * v0.12: đổi mục "Kết nối" từ 1 nút mở hộp thoại thành lưới 4 ô kiểu
     * app-library (giống ảnh thư viện ứng dụng của xe anh gửi) — mỗi ô 1
     * cách kết nối riêng, bấm thẳng vào ô muốn dùng thay vì phải trả lời
     * lần lượt từng câu hỏi.
     */
    private fun showRealAutoInstructions() {
        val serviceOn = AutoConnectAccessibilityService.isServiceEnabled(this)
        val autoLine = if (serviceOn)
            "\n\nĐã bật \"Tự bấm hộ\" — CarYT sẽ tự bấm nút kết nối giúp anh, không cần làm bước 2-3 bằng tay nữa."
        else
            "\n\nMuốn CarYT TỰ BẤM giúp các bước 2-3? Bấm nút \"⚡ Bật tự kết nối\" bên dưới (cấp quyền 1 lần)."
        AlertDialog.Builder(this)
            .setTitle("🚗 Android Auto qua Open Headunit")
            .setMessage(
                "Nếu xe không có Android Auto thật, Open Headunit (app riêng, cần cài sẵn) là cách thay thế. " +
                    "Các bước ĐÚNG như chữ sẽ hiện trên màn hình Open Headunit:\n\n" +
                    "1. Mở Open Headunit → bấm biểu tượng bánh răng (⚙ Cài đặt) → tìm mục \"Chế độ kết nối\" " +
                    "→ bật ít nhất 1 trong 2: \"USB\" hoặc \"WiFi\" (bật cả 2 cũng được).\n\n" +
                    "2. Quay về màn hình chính, sẽ thấy nút \"Kết nối qua USB\" hoặc \"Kết nối qua WiFi\" — bấm vào nút đó.\n\n" +
                    "3. Nếu chọn WiFi: bật điểm phát sóng (hotspot) trên điện thoại Android lên, Open Headunit sẽ tự dò và kết nối.\n\n" +
                    "4. Kết nối xong, Android Auto hiện lên — mở CarYT từ danh sách app TRONG Android Auto trên màn hình xe." +
                    autoLine
            )
            .setPositiveButton("↗ Mở (WiFi)") { _, _ ->
                if (serviceOn) {
                    AutoConnectAccessibilityService.setPendingAction(
                        this, AutoConnectAccessibilityService.ACTION_AA_WIFI
                    )
                }
                launchOpenHeadunit("com.andrerinas.openheadunit.aap.AapProjectionActivity")
            }
            .setNeutralButton(if (serviceOn) "✓ Đã bật tự kết nối" else "⚡ Bật tự kết nối") { _, _ ->
                if (!serviceOn) openAccessibilitySettings()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    /** v0.18: mở đúng màn hình Cài đặt > Trợ năng để anh tự bật quyền (bắt buộc, không tự bật được). */
    private fun openAccessibilitySettings() {
        Toast.makeText(
            this,
            "Tìm \"CarYT\" trong danh sách rồi bật lên. Quay lại CarYT sau khi bật.",
            Toast.LENGTH_LONG
        ).show()
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    /**
     * v0.15: mở thẳng Open Headunit (package com.andrerinas.headunitrevived)
     * từ CarYT thay vì bắt tìm icon trong danh sách app của xe.
     * - Android Auto: AapProjectionActivity có android:exported="true" nên
     *   gọi thẳng được bằng ComponentName, vào thẳng màn hình kết nối AA.
     * - CarPlay (CarPlayBoxActivity/CarPlayNativeActivity) khai báo
     *   exported="false" trong Open Headunit → app khác (kể cả CarYT)
     *   KHÔNG được phép mở thẳng màn hình đó, nên chỉ mở được màn hình
     *   chính (MainActivity) rồi người dùng tự bấm vào mục CarPlay.
     * Cả 2 trường hợp: việc chọn Wi-Fi hay Bluetooth vẫn nằm BÊN TRONG
     * Open Headunit, không có cách nào CarYT truyền sẵn lựa chọn đó vào
     * (Open Headunit không công bố tham số/intent-extra nào cho việc này).
     */
    /**
     * v0.16: mở app NewPipe (client YouTube mã nguồn mở, không quảng cáo,
     * phát được nền) nếu máy đã cài — thay cho xem YouTube qua WebView.
     * CarYT KHÔNG nhúng code NewPipe vào bên trong (đó là cả 1 app lớn
     * riêng), chỉ mở app đó lên nếu có sẵn trên máy — giống Limo gộp
     * NewPipe vào, nhưng ở đây là gọi app rời thay vì gộp mã nguồn.
     */
    private fun launchNewPipe() {
        val pkg = "org.schabi.newpipe"
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            startActivity(launchIntent)
        } else {
            AlertDialog.Builder(this)
                .setTitle("Chưa cài NewPipe")
                .setMessage(
                    "Máy chưa cài NewPipe. Đây là app mã nguồn mở, xem YouTube không quảng cáo — " +
                        "không có trên Google Play (Google không cho phép), phải tải từ trang chính thức " +
                        "newpipe.net hoặc kho F-Droid rồi tự cài."
                )
                .setPositiveButton("Đã hiểu", null)
                .show()
        }
    }

    private fun launchOpenHeadunit(preferredActivity: String? = null) {
        val pkg = "com.andrerinas.headunitrevived"
        if (preferredActivity != null) {
            try {
                startActivity(Intent().setClassName(pkg, preferredActivity))
                return
            } catch (e: Exception) {
                // Không mở được màn hình riêng (chưa cài, hoặc bị chặn) — thử mở app chính bên dưới.
            }
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            startActivity(launchIntent)
        } else {
            Toast.makeText(this, "Chưa cài Open Headunit trên máy này.", Toast.LENGTH_LONG).show()
        }
    }

    private fun showCarPlayInfo() {
        val serviceOn = AutoConnectAccessibilityService.isServiceEnabled(this)
        val autoLine = if (serviceOn)
            "\n\nĐã bật \"Tự bấm hộ\" — CarYT sẽ tự bấm bước 2 giúp anh sau khi mở Open Headunit."
        else
            "\n\nMuốn CarYT TỰ BẤM giúp bước 2? Bấm nút \"⚡ Bật tự kết nối\" bên dưới (cấp quyền 1 lần)."
        AlertDialog.Builder(this)
            .setTitle("🍏 Apple CarPlay qua Open Headunit")
            .setMessage(
                "CarYT là app Android nên không tự đưa lên CarPlay được. Nếu dùng iPhone, cách thay thế là qua " +
                    "Open Headunit (app riêng, cần cài sẵn). Các bước ĐÚNG như chữ sẽ hiện trên màn hình Open Headunit:\n\n" +
                    "1. Mở Open Headunit → ⚙ Cài đặt → \"Chế độ kết nối\" → bật mục \"Apple CarPlay\".\n\n" +
                    "2. Quay về màn hình chính, bấm nút \"Bắt đầu CarPlay không dây\".\n\n" +
                    "3. Trên iPhone: vào Cài đặt → Bluetooth, ghép nối với tên thiết bị đang hiện trên màn hình Open Headunit. " +
                    "CarPlay sẽ tự kết nối tiếp qua Wi-Fi, không cần dây.\n\n" +
                    "Lưu ý: Open Headunit còn có mục \"CarPlay gốc qua USB (thử nghiệm)\" bắt tự nhập chứng chỉ/khoá " +
                    "để giả danh tính Apple — đây là cách lách qua xác thực phần cứng (chip MFi) của Apple, " +
                    "CarYT sẽ KHÔNG hướng dẫn dùng mục này." +
                    autoLine
            )
            .setPositiveButton("↗ Mở Open Headunit") { _, _ ->
                if (serviceOn) {
                    AutoConnectAccessibilityService.setPendingAction(
                        this, AutoConnectAccessibilityService.ACTION_CARPLAY_WIRELESS
                    )
                }
                launchOpenHeadunit()
            }
            .setNeutralButton(if (serviceOn) "✓ Đã bật tự kết nối" else "⚡ Bật tự kết nối") { _, _ ->
                if (!serviceOn) openAccessibilitySettings()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun addCustomLink() {
        val linkField = EditText(this)
        linkField.hint = "Dán link hoặc ID video YouTube"
        AlertDialog.Builder(this)
            .setTitle("Dán link / trang web")
            .setView(linkField)
            .setPositiveButton("Tiếp tục") { _, _ ->
                val url = VideoStore.normalizeInput(linkField.text.toString())
                if (url == null) {
                    Toast.makeText(this, "Dán link hoặc ID video hợp lệ.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val nameField = EditText(this)
                nameField.hint = "Tên hiển thị (tuỳ chọn)"
                AlertDialog.Builder(this)
                    .setTitle("Thêm vào danh sách")
                    .setView(nameField)
                    .setPositiveButton("Lưu") { _, _ ->
                        val name = nameField.text.toString().ifBlank { url }
                        VideoStore.save(this, apps + AppLinkItem(name, url))
                        reload()
                    }
                    .setNegativeButton("Huỷ", null)
                    .show()
            }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    private fun reload() {
        apps = VideoStore.load(this)
        val current = VideoStore.currentIndex(this)
        val ratio = VideoStore.splitRatio(this)
        val split = ratio != "OFF"
        splitRatioButton.text =
            if (split) "🖥 Tỉ lệ chia màn hình: $ratio (bấm để đổi)" else "🖥 Chia màn hình: Tắt (bấm để chọn tỉ lệ)"
        val vertical = VideoStore.isSplitVertical(this)
        splitOrientationButton.text =
            if (vertical) "↕️ Hướng chia: Dọc (trên/dưới) — bấm để đổi sang ngang (trái/phải)"
            else "↔️ Hướng chia: Ngang (trái/phải) — bấm để đổi sang dọc (trên/dưới)"
        val current2 = if (split) VideoStore.currentIndex2(this) else -1
        buildAppGrid(current, current2, split)
    }

    /**
     * v0.14: thay danh sách dạng chữ (ListView) bằng LƯỚI Ô VUÔNG — mỗi
     * app (YouTube, Sảnh game, Maps...) là 1 ô ngang hàng nhau, giống kiểu
     * thư viện app của xe và giống lưới "Kết nối" bên dưới, cho đồng bộ
     * và dễ nhìn hơn danh sách chữ cũ.
     */
    private fun buildAppGrid(current: Int, current2: Int, split: Boolean) {
        appGrid.removeAllViews()
        apps.forEachIndexed { i, v ->
            val mark = when {
                i == current && i == current2 -> "✓ trái+phải"
                i == current -> if (split) "✓ trái" else "✓ đang chọn"
                i == current2 -> "✓ phải"
                else -> ""
            }
            val density = resources.displayMetrics.density
            val tile = Button(this).apply {
                text = if (mark.isEmpty()) v.title else "${v.title}\n$mark"
                isAllCaps = false
                minHeight = (64 * density).toInt()
                setOnClickListener {
                    VideoStore.setCurrentIndex(this@MainActivity, i)
                    Toast.makeText(this@MainActivity, "Đã chọn: ${v.title}", Toast.LENGTH_SHORT).show()
                    reload()
                }
                setOnLongClickListener {
                    val mutable = apps.toMutableList()
                    mutable.removeAt(i)
                    VideoStore.save(this@MainActivity, mutable)
                    reload()
                    true
                }
            }
            val params = android.widget.GridLayout.LayoutParams().apply {
                width = 0
                height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                columnSpec = android.widget.GridLayout.spec(i % 2, 1f)
                rowSpec = android.widget.GridLayout.spec(i / 2)
                setMargins(8, 8, 8, 8)
            }
            appGrid.addView(tile, params)
        }
    }
}
