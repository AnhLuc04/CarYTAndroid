package vn.thf.carytandroid

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity

/**
 * Activity được Android Auto gọi và hiện trực tiếp lên MÀN HÌNH XE
 * (nhờ khai báo loại "video" trong automotive_app_desc.xml).
 *
 * Phát bất kỳ app/trang web nào người dùng đã chọn trên điện thoại —
 * giống cách CarBridge cho chọn app tuỳ ý để đưa lên CarPlay.
 *
 * CHƯA kiểm tra trên xe thật. Nếu màn hình xe không hiện app, hoặc hiện
 * nhưng đứng hình, báo lại để chỉnh.
 */
class CarVideoActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var gestureDetector: GestureDetector

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.settings.userAgentString = webView.settings.userAgentString + " CarYT/0.2"
        webView.webViewClient = WebViewClient()
        setContentView(webView)

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                loadCurrentApp()
                return true
            }
        })

        loadCurrentApp()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        return super.onTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
        loadCurrentApp()
    }

    /** Tải app/trang hiện đang chọn. YouTube link thường → dùng embed tự phát toàn màn hình. Còn lại → mở thẳng trang. */
    private fun loadCurrentApp() {
        val apps = VideoStore.load(this)
        if (apps.isEmpty()) return
        val index = VideoStore.currentIndex(this).coerceIn(0, apps.size - 1)
        val url = apps[index].url
        val embed = VideoStore.youtubeEmbedHtml(url)
        if (embed != null) {
            webView.loadDataWithBaseURL("https://www.youtube.com", embed, "text/html", "utf-8", null)
        } else {
            webView.loadUrl(url)
        }
    }
}
