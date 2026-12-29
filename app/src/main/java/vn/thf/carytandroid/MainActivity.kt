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
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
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
    private lateinit var linkInput: EditText
    private lateinit var videoList: ListView
    private lateinit var splitRatioButton: Button
    private lateinit var splitOrientationButton: Button
    private var apps: List<AppLinkItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusLabel = findViewById(R.id.statusLabel)
        linkInput = findViewById(R.id.linkInput)
        videoList = findViewById(R.id.videoList)
        splitRatioButton = findViewById(R.id.splitRatioButton)
        splitOrientationButton = findViewById(R.id.splitOrientationButton)

        findViewById<Button>(R.id.addButton).setOnClickListener { addCustomLink() }
        findViewById<Button>(R.id.presetButton).setOnClickListener { showPresetPicker() }
        findViewById<Button>(R.id.addAllPresetButton).setOnClickListener { addAllPresets() }
        findViewById<Button>(R.id.splitRightButton).setOnClickListener { showRightPicker() }
        splitRatioButton.setOnClickListener { showSplitRatioPicker() }
        splitOrientationButton.setOnClickListener {
            VideoStore.setSplitVertical(this, !VideoStore.isSplitVertical(this))
            reload()
        }
        findViewById<Button>(R.id.connectionButton).setOnClickListener { showConnectionPicker() }
        findViewById<Button>(R.id.projectButton).setOnClickListener {
            startActivity(Intent(this, CarVideoActivity::class.java))
        }
        findViewById<Button>(R.id.bluetoothButton).setOnClickListener { pickCarBluetoothDevice() }
        findViewById<Button>(R.id.overlayPermissionButton).setOnClickListener { requestOverlayPermission() }
        findViewById<Button>(R.id.wirelessCastButton).setOnClickListener { toggleWirelessCast() }

        videoList.setOnItemClickListener { _, _, position, _ ->
            VideoStore.setCurrentIndex(this, position)
            Toast.makeText(this, "Khung trái: ${apps[position].title}", Toast.LENGTH_SHORT).show()
            reload()
        }

        videoList.setOnItemLongClickListener { _, _, position, _ ->
            val mutable = apps.toMutableList()
            mutable.removeAt(position)
            VideoStore.save(this, mutable)
            reload()
            true
        }

        checkForUpdate()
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

    private fun showPresetPicker() {
        val presets = VideoStore.presetApps()
        val names = presets.map { it.title }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chọn app để thêm")
            .setItems(names) { _, which ->
                val chosen = presets[which]
                if (apps.any { it.url == chosen.url }) {
                    Toast.makeText(this, "Đã có trong danh sách rồi.", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                val updated = apps + chosen
                VideoStore.save(this, updated)
                reload()
            }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    /** Thêm toàn bộ app gợi ý (YouTube, Maps, Sảnh game...) cùng lúc, bỏ qua cái nào đã có sẵn. */
    private fun addAllPresets() {
        val presets = VideoStore.presetApps()
        val existingUrls = apps.map { it.url }.toSet()
        val toAdd = presets.filter { it.url !in existingUrls }
        if (toAdd.isEmpty()) {
            Toast.makeText(this, "Đã có đủ tất cả app gợi ý rồi.", Toast.LENGTH_SHORT).show()
            return
        }
        VideoStore.save(this, apps + toAdd)
        reload()
        Toast.makeText(this, "Đã thêm ${toAdd.size} app: ${toAdd.joinToString(", ") { it.title }}", Toast.LENGTH_LONG).show()
    }

    /**
     * Chọn cách đưa app lên màn hình xe. Android Auto/Apple CarPlay thật
     * (nếu xe hỗ trợ) do hệ điều hành xử lý — app chỉ cần cắm dây/kết nối
     * là tự hiện, không cần chọn gì thêm ở đây. Hai lựa chọn dưới đây dành
     * cho xe KHÔNG có Android Auto/CarPlay, dùng tính năng tự xây của app:
     */
    /**
     * v0.11: tách rõ thành 2 bước hỏi — vì gộp chung vào 1 màn hình vẫn bị
     * phản hồi là khó hiểu. Bước 1 hỏi xe CÓ Android Auto/CarPlay thật hay
     * không (CarYT không tự kiểm tra được việc này). Chỉ khi KHÔNG có mới
     * hỏi tiếp cách kết nối Wi-Fi hay Bluetooth do app tự xây.
     */
    private fun showConnectionPicker() {
        AlertDialog.Builder(this)
            .setTitle("Bước 1/2 — Xe có Android Auto / Apple CarPlay không?")
            .setMessage(
                "Tức là: cắm dây USB vào xe, màn hình xe TỰ hiện sẵn Android Auto hoặc CarPlay (không cần cài gì)."
            )
            .setPositiveButton("Có, xe có sẵn") { _, _ -> showRealAutoInstructions() }
            .setNegativeButton("Không có / không chắc") { _, _ -> showManualConnectionPicker() }
            .show()
    }

    private fun showRealAutoInstructions() {
        AlertDialog.Builder(this)
            .setTitle("Dùng Android Auto / CarPlay có sẵn của xe")
            .setMessage(
                "Không cần làm gì trong CarYT cả.\n\n" +
                    "1. Cắm cáp USB (dây gốc, chất lượng tốt) từ điện thoại vào xe.\n" +
                    "2. Màn hình xe tự hiện giao diện Android Auto/CarPlay.\n" +
                    "3. Mở app CarYT từ MÀN HÌNH XE (trong danh sách app của Android Auto), không phải mở từ điện thoại.\n\n" +
                    "Nếu cắm dây mà xe không nhận gì cả → xe không hỗ trợ Android Auto/CarPlay thật, quay lại chọn \"Không có\" để dùng cách thủ công."
            )
            .setPositiveButton("Đã hiểu", null)
            .show()
    }

    private fun showManualConnectionPicker() {
        AlertDialog.Builder(this)
            .setTitle("Bước 2/2 — Chọn cách kết nối thủ công")
            .setMessage(
                "Dùng khi xe KHÔNG có Android Auto/CarPlay thật. Chọn 1 trong 2 cách xe sẽ xem được màn hình CarYT:\n\n" +
                    "📡 WI-FI — dùng khi màn hình xe có trình duyệt web (vào được Internet/web). Điện thoại và xe phải chung 1 mạng Wi-Fi.\n\n" +
                    "🔵 BLUETOOTH — dùng khi điện thoại được gắn/nối vào màn hình xe bằng cáp HDMI hoặc giá đỡ (không cần trình duyệt trên xe), chỉ Bluetooth để app TỰ mở khi lên xe."
            )
            .setPositiveButton("📡 Chọn Wi-Fi") { _, _ -> toggleWirelessCast() }
            .setNegativeButton("🔵 Chọn Bluetooth") { _, _ -> pickCarBluetoothDevice() }
            .setNeutralButton("Huỷ", null)
            .show()
    }

    private fun addCustomLink() {
        val input = linkInput.text.toString()
        val url = VideoStore.normalizeInput(input)
        if (url == null) {
            Toast.makeText(this, "Dán link hoặc ID video hợp lệ.", Toast.LENGTH_LONG).show()
            return
        }
        val nameField = EditText(this)
        nameField.hint = "Tên hiển thị (tuỳ chọn)"
        AlertDialog.Builder(this)
            .setTitle("Thêm vào danh sách")
            .setView(nameField)
            .setPositiveButton("Lưu") { _, _ ->
                val name = nameField.text.toString().ifBlank { url }
                val updated = apps + AppLinkItem(name, url)
                VideoStore.save(this, updated)
                linkInput.setText("")
                reload()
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
        val labels = apps.mapIndexed { i, v ->
            when {
                i == current && i == current2 -> "✓trái+phải ${v.title}"
                i == current -> if (split) "✓trái ${v.title}" else "✓ ${v.title}"
                i == current2 -> "✓phải ${v.title}"
                else -> v.title
            }
        }
        videoList.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
    }
}
