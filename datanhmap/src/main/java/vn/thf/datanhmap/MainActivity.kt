package vn.thf.datanhmap

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Đạt Anh Map — mở sẵn chỉ đường tới VinFast Đạt Anh Thanh Hóa.
 *
 * Dùng WebView + trang chỉ đường của Google Maps (không cần API key).
 * Nếu người dùng cho phép định vị, Google Maps sẽ tự lấy vị trí hiện tại
 * làm điểm xuất phát; nếu không, người dùng có thể tự nhập điểm đi.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    private val requestLocationPermission =
        registerForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) { loadDirections() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        setupWebView()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestLocationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            loadDirections()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.setGeolocationEnabled(true)
        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, true, false)
            }
        }
    }

    private fun loadDirections() {
        val diaChi = getString(R.string.dia_chi_dai_ly)
        val url = "https://www.google.com/maps/dir/?api=1" +
            "&destination=" + Uri.encode(diaChi) +
            "&travelmode=driving"
        webView.loadUrl(url)
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }
}
