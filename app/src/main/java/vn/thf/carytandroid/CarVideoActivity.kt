package vn.thf.carytandroid

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity

/**
 * Activity được Android Auto gọi và hiện trực tiếp lên MÀN HÌNH XE
 * (nhờ khai báo loại "video" trong automotive_app_desc.xml).
 *
 * Phát bất kỳ app/trang web nào người dùng đã chọn — giống cách CarBridge
 * cho chọn app tuỳ ý để đưa lên CarPlay.
 *
 * v0.3: thêm
 *  - Nút "Đổi app" nổi ngay trên màn hình xe, không cần cầm điện thoại.
 *  - Chia đôi màn hình: xem 2 app cùng lúc (trái/phải). Giữ nút để bật/tắt.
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

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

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
        switchButton = Button(this).apply {
            text = "⋮ App"
            alpha = 0.55f
            setBackgroundColor(Color.parseColor("#1A1A1A"))
            setTextColor(Color.WHITE)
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
        ).apply { gravity = Gravity.BOTTOM or Gravity.END; setMargins(0, 0, 24, 24) }
        root.addView(switchButton, btnParams)

        setContentView(root)

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                reloadAll()
                return true
            }
        })

        rebuildLayout()
    }

    private fun makeWebView(): WebView = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.userAgentString = settings.userAgentString + " CarYT/0.3"
        webViewClient = WebViewClient()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        return super.onTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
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
