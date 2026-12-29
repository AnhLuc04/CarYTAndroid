package vn.thf.carytandroid

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * v0.19: "Kích hoạt từ xa" — chỉ anh (chủ app) mới bật/tắt được máy nào
 * dùng được CarYT, phòng trường hợp người khác lấy file APK cài lên xe
 * khác, hoặc bên phân phối tự ý cài tràn lan mà anh không biết.
 *
 * Cách hoạt động (không cần dựng server riêng, dùng ngay file JSON trong
 * chính repo GitHub của CarYT — anh đã có quyền sửa file đó):
 * - Mỗi máy cài CarYT tự sinh 1 "Mã thiết bị" ngẫu nhiên, lưu cố định.
 * - Mỗi lần mở app, CarYT tải file activation.json (công khai, đọc được
 *   từ GitHub) để biết máy này có được phép dùng không.
 * - Mặc định ("allowed_devices" rỗng) = MỞ, ai cài cũng dùng được — để
 *   không khoá nhầm máy đang dùng. Khi nào anh muốn khoá lại thì thêm
 *   đúng Mã thiết bị của (các) máy anh cho phép vào danh sách đó; máy
 *   nào không có trong danh sách sẽ tự động bị khoá ở lần mở kế tiếp.
 * - "global_enabled": false = khoá TẤT CẢ ngay lập tức (công tắc tổng,
 *   dùng khi cần ngắt khẩn cấp).
 * - Có mạng thì tự kiểm tra lại mỗi lần mở; mất mạng thì dùng kết quả
 *   lần kiểm tra gần nhất đã lưu sẵn trong máy (không bắt buộc phải có
 *   Internet mọi lúc mới xem được video).
 */
object ActivationGate {

    private const val ACTIVATION_URL =
        "https://raw.githubusercontent.com/AnhLuc04/CarYTAndroid/main/activation.json"
    private const val PREFS = "activation_prefs"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_LAST_ALLOWED = "last_allowed"
    private const val KEY_LAST_CHECK_OK = "last_check_ok"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Mã thiết bị cố định, sinh 1 lần duy nhất, hiện cho anh biết để thêm vào danh sách cho phép. */
    fun deviceId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_DEVICE_ID, null)
        if (existing != null) return existing
        val fresh = UUID.randomUUID().toString().take(8).uppercase()
        p.edit().putString(KEY_DEVICE_ID, fresh).apply()
        return fresh
    }

    /** Kết quả đã biết gần nhất (dùng được ngay cả khi không có mạng lúc mở app). Mặc định true cho máy mới cài, chưa kịp kiểm tra lần nào. */
    fun isAllowedCached(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LAST_ALLOWED, true)

    /** Có đã từng kiểm tra thành công qua mạng ít nhất 1 lần chưa (để phân biệt "chưa kiểm tra" với "đã kiểm tra, cho phép"). */
    fun hasCheckedOnce(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LAST_CHECK_OK, false)

    /**
     * Kiểm tra qua mạng trong luồng nền, cập nhật cache, rồi gọi lại
     * [onResult] trên luồng nền (người gọi tự đưa kết quả về UI thread
     * nếu cần đổi giao diện).
     */
    fun refreshAsync(context: Context, onResult: ((allowed: Boolean) -> Unit)? = null) {
        Thread {
            try {
                val conn = URL(ACTIVATION_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                val text = conn.inputStream.bufferedReader().readText()
                conn.disconnect()
                val json = JSONObject(text)
                val globalEnabled = json.optBoolean("global_enabled", true)
                val allowedList = json.optJSONArray("allowed_devices")
                val myId = deviceId(context)
                val allowed = when {
                    !globalEnabled -> false
                    allowedList == null || allowedList.length() == 0 -> true // danh sách rỗng = mở cho mọi máy
                    else -> (0 until allowedList.length()).any { allowedList.optString(it) == myId }
                }
                prefs(context).edit()
                    .putBoolean(KEY_LAST_ALLOWED, allowed)
                    .putBoolean(KEY_LAST_CHECK_OK, true)
                    .apply()
                onResult?.invoke(allowed)
            } catch (e: Exception) {
                // Không có mạng / lỗi tải — giữ nguyên kết quả cũ đã lưu, không làm phiền người dùng.
                onResult?.invoke(isAllowedCached(context))
            }
        }.start()
    }
}
