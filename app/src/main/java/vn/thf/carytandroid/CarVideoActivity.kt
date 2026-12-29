package vn.thf.carytandroid

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Màn hình phát video/web toàn màn hình. Dùng theo 2 cách:
 *
 * 1) Qua Android Auto: hệ thống tự gọi Activity này lên MÀN HÌNH XE
 *    (nhờ khai báo loại "video" trong automotive_app_desc.xml).
 * 2) "Trình chiếu" độc lập: mở thẳng từ điện thoại (nút trên MainActivity),
 *    dùng cho xe KHÔNG hỗ trợ Android Auto/CarPlay — chiếu màn hình điện
 *    thoại lên xe bằng cách khác (chiếu không dây Miracast/Smart View,
 *    cáp USB-C ra HDMI, hoặc đơn giản là gắn điện thoại lên xe làm màn
 *    hình phụ). Khi mở kiểu này, app tự ẩn thanh trạng thái/điều hướng để
 *    giống một màn hình xe thật.
 *
 * Phát bất kỳ app/trang web nào người dùng đã chọn — giống cách CarBridge
 * cho chọn app tuỳ ý để đưa lên CarPlay.
 *
 * v0.3: thêm
 *  - Nút "Đổi app" nổi ngay trên màn hình xe, không cần cầm điện thoại.
 *  - Chia đôi màn hình: xem 2 app cùng lúc (trái/phải). Giữ nút để bật/tắt.
 * v0.4: thêm
 *  - Chế độ trình chiếu toàn màn hình, mở trực tiếp từ điện thoại, không
 *    cần xe hỗ trợ Android Auto/CarPlay.
 * v0.7: sửa lỗi nút "⋮ App" không bấm được khi ở chế độ trình chiếu toàn
 *  màn hình — nút nằm sát mép màn hình nên bị vùng vuốt cử chỉ hệ thống
 *  (system gesture navigation) của một số máy nuốt mất thao tác chạm. Đã
 *  dời nút lên góc trên, tăng lề, tăng vùng chạm, và loại trừ vùng nút ra
 *  khỏi cử chỉ hệ thống (systemGestureExclusionRects, Android 10+).
 * v0.9: sửa lỗi "header" của màn hình xe đè lên nội dung đang xem.
 *  ĐÃ XÁC NHẬN trên xe thật: Open Headunit (app khác, code khác) cũng bị
 *  đè y hệt → thanh đó do chính firmware xe vẽ đè lên MỌI app ở tầng hệ
 *  thống, không phải thanh trạng thái Android chuẩn, nên KHÔNG app nào
 *  (kể cả app này) có thể ẨN nó đi được. Vì vậy đổi hướng: không cố ẩn
 *  nữa, mà tự CO nội dung lại đúng bằng khoảng trống còn lại quanh thanh
 *  đó (window insets), để video/web luôn nằm trong vùng xem được, không
 *  bị cắt mất 1 phần — xem adaptToSystemBarInsets(). Vẫn giữ lệnh ẩn
 *  thanh hệ thống Android chuẩn (status/navigation bar) cho các màn hình
 *  xe khác không có thanh riêng kiểu này.
 *  Thêm: chia màn hình nhiều tỉ lệ (1:1, 1:2, 2:1, 1:3, 3:1), không chỉ
 *  50/50 như trước — giữ nút "⋮ App" để chuyển vòng qua các tỉ lệ.
 *
 * CHƯA kiểm tra trên xe thật. Nếu màn hình xe không hiện app, hoặc hiện
 * nhưng đứng hình, báo lại để chỉnh.
 */
class CarVideoActivity : AppCompatActivity() {

    private lateinit var root: FrameLayout
    private lateinit var splitContainer: LinearLayout
    private lateinit var webViewLeft: WebView
    private var webViewRight: WebView? = null
    private lateinit var gestureDetector: GestureDetector
    private lateinit var switchButton: Button
    private var locked = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        hideSystemBars()

        // v0.19: máy chưa được "kích hoạt từ xa" thì không cho xem video trên màn hình xe.
        ActivationGate.refreshAsync(this)
        if (!ActivationGate.isAllowedCached(this)) {
            locked = true
            showActivationLockedScreen()
            return
        }

        root = FrameLayout(this)

        splitContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        webViewLeft = makeWebView()
        splitContainer.addView(
            webViewLeft,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        )
        root.addView(splitContainer, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Nút nổi: chạm = mở danh sách đổi app. Giữ = bật/tắt chia đôi màn hình.
        // Đặt ở góc TRÊN-phải (không phải dưới) và lề rộng để tránh vùng vuốt
        // cử chỉ hệ thống (quay lại/về màn hình chính) ở các cạnh màn hình.
        val density = resources.displayMetrics.density
        val marginPx = (16 * density).toInt()
        val paddingH = (24 * density).toInt()
        val paddingV = (16 * density).toInt()
        switchButton = Button(this).apply {
            text = "⋮ App"
            alpha = 0.7f
            setBackgroundColor(Color.parseColor("#1A1A1A"))
            setTextColor(Color.WHITE)
            setPadding(paddingH, paddingV, paddingH, paddingV)
            setOnClickListener { showSwitcherDialog() }
            setOnLongClickListener {
                cycleSplitRatio()
                true
            }
        }
        val btnParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.TOP or Gravity.END; setMargins(0, marginPx, marginPx, 0) }
        root.addView(switchButton, btnParams)
        excludeSwitchButtonFromSystemGestures()
        adaptToSystemBarInsets()

        setContentView(root)

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                reloadAll()
                return true
            }
        })

        rebuildLayout()
    }

    /** v0.19: màn hình khoá khi thiết bị chưa được kích hoạt — hiện Mã thiết bị để báo quản trị. */
    private fun showActivationLockedScreen() {
        val id = ActivationGate.deviceId(this)
        val text = android.widget.TextView(this).apply {
            text = "Thiết bị chưa được kích hoạt\n\nMã thiết bị: $id"
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        val lockRoot = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(
                text,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ).apply { gravity = Gravity.CENTER }
            )
        }
        setContentView(lockRoot)
    }

    /**
     * Ẩn thanh trạng thái + thanh điều hướng để toàn màn hình giống một
     * màn hình xe thật. Vô hại khi chạy qua Android Auto (màn hình xe vốn
     * không có mấy thanh này); hữu ích khi mở "trình chiếu" trực tiếp từ
     * điện thoại (chiếu không dây / cáp HDMI ra màn hình xe không có
     * Android Auto/CarPlay).
     */
    private fun hideSystemBars() {
        // Cho layout vẽ tràn ra sau cả status bar lẫn navigation bar
        // (bắt buộc để WindowInsetsControllerCompat ẩn được chúng).
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        // Giữ thêm cờ cũ để tương thích ngược — vô hại trên máy mới, nhưng
        // trên vài bản Android/OEM cũ chỉ cờ cũ này mới có tác dụng.
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            excludeSwitchButtonFromSystemGestures()
        }
    }

    /**
     * Báo cho Android biết vùng nút "⋮ App" KHÔNG phải để vuốt cử chỉ hệ
     * thống (quay lại/về màn hình chính), để chạm vào đó luôn tới được
     * nút thay vì bị hệ thống nuốt mất — lỗi thường gặp với nút nổi nằm
     * gần mép màn hình trên máy dùng điều hướng cử chỉ (Android 10+).
     */
    private fun excludeSwitchButtonFromSystemGestures() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (!::switchButton.isInitialized) return
        switchButton.post {
            if (switchButton.width > 0 && switchButton.height > 0) {
                switchButton.systemGestureExclusionRects =
                    listOf(Rect(0, 0, switchButton.width, switchButton.height))
            }
        }
    }

    /**
     * v0.9: thay vì CỐ ẨN thanh header của xe (nhiều màn hình xe vẽ thanh
     * đó đè lên MỌI app ở tầng firmware — không app nào, kể cả Open
     * Headunit, gỡ được), chuyển sang hướng THỰC TẾ hơn: hỏi hệ thống còn
     * chừa lại bao nhiêu khoảng trống (insets) quanh thanh đó, rồi CO nội
     * dung (đệm padding) lại đúng bằng khoảng đó — để video/web luôn nằm
     * trọn trong phần màn hình KHÔNG bị che, thay vì bị cắt mất một phần.
     * Nếu xe không có thanh che gì cả thì insets = 0, coi như không đổi.
     */
    private fun adaptToSystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    /** Giữ nút ⋮ App: chạm = đổi app, giữ = chuyển vòng qua các tỉ lệ chia màn (tắt → 1:1 → 1:2 → 2:1 → 1:3 → 3:1 → tắt). */
    private fun cycleSplitRatio() {
        val current = VideoStore.splitRatio(this)
        val idx = VideoStore.SPLIT_RATIOS.indexOf(current).let { if (it < 0) 0 else it }
        val next = VideoStore.SPLIT_RATIOS[(idx + 1) % VideoStore.SPLIT_RATIOS.size]
        VideoStore.setSplitRatio(this, next)
        rebuildLayout()
        android.widget.Toast.makeText(
            this,
            if (next == "OFF") "Tắt chia màn hình" else "Chia màn hình tỉ lệ $next",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun makeWebView(): WebView = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.userAgentString = settings.userAgentString + " CarYT/0.19"
        webViewClient = WebViewClient()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (locked) return super.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return super.onTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
        if (locked) {
            // Thử kiểm tra lại — nếu vừa được kích hoạt thì mở lại màn hình bình thường.
            if (ActivationGate.isAllowedCached(this)) {
                recreate()
            }
            return
        }
        hideSystemBars()
        rebuildLayout()
    }

    /**
     * Dựng lại layout 1 khung hoặc 2 khung theo tỉ lệ (1:1, 1:2, 2:1, 1:3,
     * 3:1...) VÀ hướng chia (ngang: trái/phải — hoặc dọc: trên/dưới), rồi
     * tải app tương ứng.
     */
    private fun rebuildLayout() {
        val ratio = VideoStore.splitRatio(this)
        val split = ratio != "OFF"
        val vertical = VideoStore.isSplitVertical(this)

        splitContainer.orientation =
            if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL

        if (split && webViewRight == null) {
            webViewRight = makeWebView()
            splitContainer.addView(webViewRight, weightedParams(1f, vertical))
        } else if (!split && webViewRight != null) {
            splitContainer.removeView(webViewRight)
            webViewRight = null
        }

        if (split) {
            val (wl, wr) = VideoStore.splitWeights(ratio)
            webViewLeft.layoutParams = weightedParams(wl, vertical)
            webViewRight?.layoutParams = weightedParams(wr, vertical)
        } else {
            webViewLeft.layoutParams = weightedParams(1f, vertical)
        }
        splitContainer.requestLayout()
        reloadAll()
    }

    /** LayoutParams cho 1 khung trong splitContainer: chia theo chiều rộng (ngang) hoặc chiều cao (dọc), còn lại MATCH_PARENT. */
    private fun weightedParams(weight: Float, vertical: Boolean): LinearLayout.LayoutParams =
        if (vertical) {
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, weight)
        } else {
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight)
        }

    /** Tải lại app đang chọn cho từng khung. YouTube link thường → embed tự phát toàn khung. Còn lại → mở thẳng trang. */
    private fun reloadAll() {
        val apps = VideoStore.load(this)
        if (apps.isEmpty()) return

        val i1 = VideoStore.currentIndex(this).coerceIn(0, apps.size - 1)
        loadInto(webViewLeft, apps[i1].url)

        val right = webViewRight
        if (right != null) {
            val i2 = VideoStore.currentIndex2(this).coerceIn(0, apps.size - 1)
            loadInto(right, apps[i2].url)
        }
    }

    private fun loadInto(webView: WebView, url: String) {
        val embed = VideoStore.youtubeEmbedHtml(url)
        if (embed != null) {
            webView.loadDataWithBaseURL("https://www.youtube.com", embed, "text/html", "utf-8", null)
        } else {
            webView.loadUrl(url)
        }
    }

    /** Danh sách đổi app ngay trên màn hình xe — không cần cầm điện thoại. */
    private fun showSwitcherDialog() {
        val apps = VideoStore.load(this)
        if (apps.isEmpty()) return
        val titles = apps.map { it.title }.toTypedArray()
        val split = VideoStore.isSplitMode(this)

        if (!split) {
            AlertDialog.Builder(this)
                .setTitle("Chọn app")
                .setItems(titles) { _, which ->
                    VideoStore.setCurrentIndex(this, which)
                    reloadAll()
                }
                .setNegativeButton("Đóng", null)
                .show()
        } else {
            val vertical = VideoStore.isSplitVertical(this)
            val frameNames = if (vertical) arrayOf("Khung trên", "Khung dưới") else arrayOf("Khung trái", "Khung phải")
            AlertDialog.Builder(this)
                .setTitle("Đổi app cho khung nào?")
                .setItems(frameNames) { _, which ->
                    AlertDialog.Builder(this)
                        .setTitle("Chọn app — ${frameNames[which]}")
                        .setItems(titles) { _, idx ->
                            if (which == 0) VideoStore.setCurrentIndex(this, idx)
                            else VideoStore.setCurrentIndex2(this, idx)
                            reloadAll()
                        }
                        .show()
                }
                .setNegativeButton("Đóng", null)
                .show()
        }
    }
}
