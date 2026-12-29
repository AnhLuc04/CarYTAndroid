package vn.thf.carytandroid

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lưu danh sách APP/TRANG WEB (không chỉ YouTube nữa), dùng chung giữa
 * màn hình điện thoại (MainActivity) và màn hình xe (CarVideoActivity)
 * qua SharedPreferences. Giống cách CarBridge cho chọn app tuỳ ý để đưa
 * lên CarPlay — ở đây là chọn trang web tuỳ ý để đưa lên Android Auto.
 */
data class AppLinkItem(val title: String, val url: String)

object VideoStore {

    private const val PREFS = "caryt_prefs"
    private const val KEY_APPS = "apps"
    private const val KEY_CURRENT = "current_index"
    private const val KEY_CURRENT2 = "current_index2"
    private const val KEY_SPLIT = "split_mode"
    private const val KEY_SPLIT_RATIO = "split_ratio"
    private const val KEY_SPLIT_ORIENTATION = "split_orientation"
    private const val KEY_BT_DEVICE = "bt_device_name"

    /** Các tỉ lệ chia màn hình hỗ trợ sẵn (trái:phải). "OFF" = không chia, xem 1 app toàn màn hình. */
    val SPLIT_RATIOS = listOf("OFF", "1:1", "1:2", "2:1", "1:3", "3:1")

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): List<AppLinkItem> {
        val raw = prefs(context).getString(KEY_APPS, null) ?: run {
            val defaults = defaultApps()
            save(context, defaults)
            return defaults
        }
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                AppLinkItem(o.getString("title"), o.getString("url"))
            }
        } catch (e: Exception) {
            defaultApps()
        }
    }

    fun save(context: Context, items: List<AppLinkItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            val o = JSONObject()
            o.put("title", item.title)
            o.put("url", item.url)
            arr.put(o)
        }
        prefs(context).edit().putString(KEY_APPS, arr.toString()).apply()
    }

    fun currentIndex(context: Context): Int =
        prefs(context).getInt(KEY_CURRENT, 0)

    fun setCurrentIndex(context: Context, index: Int) {
        prefs(context).edit().putInt(KEY_CURRENT, index).apply()
    }

    /** App thứ 2, chỉ dùng khi bật chia đôi màn hình (khung bên phải). */
    fun currentIndex2(context: Context): Int =
        prefs(context).getInt(KEY_CURRENT2, 0)

    fun setCurrentIndex2(context: Context, index: Int) {
        prefs(context).edit().putInt(KEY_CURRENT2, index).apply()
    }

    /** Bật/tắt chia đôi màn hình xe (xem 2 app cùng lúc, trái/phải). */
    fun isSplitMode(context: Context): Boolean = splitRatio(context) != "OFF"

    fun setSplitMode(context: Context, enabled: Boolean) {
        // Giữ tương thích ngược: bật = tỉ lệ 1:1 (nếu chưa từng chọn tỉ lệ khác), tắt = OFF.
        if (!enabled) {
            setSplitRatio(context, "OFF")
        } else if (splitRatio(context) == "OFF") {
            setSplitRatio(context, "1:1")
        }
    }

    /** Tỉ lệ chia màn hình hiện tại: "OFF" (không chia) hoặc "trái:phải" vd "1:2". */
    fun splitRatio(context: Context): String =
        prefs(context).getString(KEY_SPLIT_RATIO, "OFF") ?: "OFF"

    fun setSplitRatio(context: Context, ratio: String) {
        prefs(context).edit().putString(KEY_SPLIT_RATIO, ratio).apply()
        // Giữ cờ cũ đồng bộ, phòng khi có chỗ khác còn đọc KEY_SPLIT trực tiếp.
        prefs(context).edit().putBoolean(KEY_SPLIT, ratio != "OFF").apply()
    }

    /** Chuyển "1:2" -> Pair(1f, 2f) để dùng làm layout_weight 2 khung trái/phải (hoặc trên/dưới). */
    fun splitWeights(ratio: String): Pair<Float, Float> {
        val parts = ratio.split(":")
        val l = parts.getOrNull(0)?.toFloatOrNull() ?: 1f
        val r = parts.getOrNull(1)?.toFloatOrNull() ?: 1f
        return l to r
    }

    /**
     * Hướng chia màn hình: true = DỌC (chia trên/dưới), false = NGANG
     * (chia trái/phải, mặc định). Áp dụng cùng với tỉ lệ ở trên.
     */
    fun isSplitVertical(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SPLIT_ORIENTATION, false)

    fun setSplitVertical(context: Context, vertical: Boolean) {
        prefs(context).edit().putBoolean(KEY_SPLIT_ORIENTATION, vertical).apply()
    }

    /** Tên thiết bị Bluetooth của xe — khi điện thoại kết nối đúng tên này sẽ tự mở trình chiếu. */
    fun carBluetoothName(context: Context): String? =
        prefs(context).getString(KEY_BT_DEVICE, null)

    fun setCarBluetoothName(context: Context, name: String?) {
        prefs(context).edit().putString(KEY_BT_DEVICE, name).apply()
    }

    /** Danh sách app gợi ý sẵn — bấm là thêm luôn, không cần gõ link. */
    fun presetApps(): List<AppLinkItem> = listOf(
        AppLinkItem("YouTube", "https://m.youtube.com"),
        AppLinkItem("YouTube Music", "https://music.youtube.com"),
        AppLinkItem("Google Maps", "https://maps.google.com"),
        AppLinkItem("Zing MP3", "https://zingmp3.vn"),
        AppLinkItem("TikTok", "https://www.tiktok.com"),
        AppLinkItem("Facebook", "https://m.facebook.com"),
        AppLinkItem("VnExpress", "https://vnexpress.net"),
        AppLinkItem("Giải trí (Sảnh game)", "https://thfgroup.ddns.net/game"),
    )

    // v0.13: mặc định có sẵn TẤT CẢ app gợi ý luôn (trước đây chỉ có YouTube),
    // theo yêu cầu bớt phải tự thêm tay — người dùng vẫn xoá bớt được nếu không cần.
    private fun defaultApps() = presetApps()

    /** Chuẩn hoá chuỗi người dùng nhập: thêm https:// nếu thiếu, hoặc coi là ID video YouTube 11 ký tự. */
    fun normalizeInput(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.length == 11 && !trimmed.contains("/") && !trimmed.contains(".") && !trimmed.contains(" ")) {
            return "https://www.youtube.com/watch?v=$trimmed"
        }
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    /** Nếu là link YouTube thường (watch?v=... hoặc youtu.be/...), trả về embed HTML tự phát để fullscreen trên xe. */
    fun youtubeEmbedHtml(url: String): String? {
        val uri = try { android.net.Uri.parse(url) } catch (e: Exception) { null } ?: return null
        val host = uri.host ?: return null
        val videoId = when {
            host.contains("youtu.be") -> uri.lastPathSegment
            host.contains("youtube.com") -> uri.getQueryParameter("v") ?: run {
                val segs = uri.pathSegments
                val i = segs.indexOf("embed").takeIf { it >= 0 } ?: segs.indexOf("shorts").takeIf { it >= 0 }
                if (i != null && i + 1 < segs.size) segs[i + 1] else null
            }
            else -> null
        } ?: return null

        return """
            <!DOCTYPE html><html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
            <style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}
            iframe{position:fixed;top:0;left:0;width:100%;height:100%;border:0}</style>
            </head><body>
            <iframe src="https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&playsinline=1&controls=1&rel=0"
                allow="autoplay; encrypted-media; fullscreen" allowfullscreen></iframe>
            </body></html>
        """.trimIndent()
    }
}
