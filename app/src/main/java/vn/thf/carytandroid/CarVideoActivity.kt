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
 * v0.9: sửa lỗi "header"/thanh hệ thống của màn hình xe đè lên nội dung
 *  đang xem (xảy ra cả ở chế độ 1 khung lẫn chia đôi). Cách ẩn fullscreen
 *  cũ (systemUiVisibility) đã lỗi thời và không chắc ẩn được thanh hệ
 *  thống tuỳ biến riêng của một số màn hình xe — đổi sang API mới
 *  (WindowInsetsControllerCompat, cách Google khuyến nghị từ Android 11)
 *  để yêu cầu ẩn toàn bộ thanh hệ thống (status/navigation) một cách
 *  triệt để hơn. Nếu xe có thanh "header" riêng do chính hãng xe vẽ đè
 *  lên trên mọi app (không phải thanh hệ thống Android chuẩn), đây là
 *  giới hạn phần cứng/firmware của xe mà app không thể gỡ được — cần thử
 *  trên xe thật để biết chắc bản này có hết đè hay không.
 *
 * CHƯA kiểm tra trên xe thật. Nếu màn hình xe không hiện app, hoặc hiện
 * nhưng đứng hình, hoặc header vẫn đè sau bản này, báo lại để chỉnh.
 */
class CarVideoActivity : AppCompatActivity() {

    private lateinit var root: FrameLayout
    private lateinit var splitContainer: LinearLayout
    private lateinit var webViewLeft: WebView
    private var webViewRight: WebView? = null
    private lateinit var gestureDetector: GestureDetector
    private lateinit var switchButton: Button

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        hideSystemBars()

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
                val newVal = !VideoStore.isSplitMode(this@CarVideoActivity)
                VideoStore.setSplitMode(this@CarVideoActivity, newVal)
                rebuildLayout()
                true
            }
        }
        val btnParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.TOP or Gravity.END; setMargins(0, marginPx, marginPx, 0) }
        root.addView(switchButton, btnParams)
        excludeSwitchButtonFromSystemGestures()

        setContentView(root)

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                reloadAll()
                return true
            }
        })

        rebuildLayout()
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

    private fun makeWebView(): WebView = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.userAgentString = settings.userAgentString + " CarYT/0.9"
        webViewClient = WebViewClient()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        return super.onTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        rebuildLayout()
    }

    /** Dựng lại layout 1 khung hoặc 2 khung tuỳ cài đặt chia đôi màn hình, rồi tải app tương ứng. */
    private fun rebuildLayout() {
        val split = VideoStore.isSplitMode(this)
        if (split && webViewRight == null) {
            webViewRight = makeWebView()
            splitContainer.addView(
                webViewRight,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            )
        } else if (!split && webViewRight != null) {
            splitContainer.removeView(webViewRight)
            webViewRight = null
        }
        reloadAll()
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
            AlertDialog.Builder(this)
                .setTitle("Đổi app cho khung nào?")
                .setItems(arrayOf("Khung trái", "Khung phải")) { _, which ->
                    AlertDialog.Builder(this)
                        .setTitle(if (which == 0) "Chọn app — khung trái" else "Chọn app — khung phải")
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
