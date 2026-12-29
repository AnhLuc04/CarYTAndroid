package vn.thf.carytandroid

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.util.UUID

/**
 * v0.20: "Kích hoạt bằng OTP" — hoàn toàn offline, chỉ ANH (người biết
 * chuỗi bí mật SECRET) mới tính ra đúng mã OTP cho 1 máy cụ thể.
 *
 * Luồng hoạt động:
 * 1. Máy chưa kích hoạt hiện "Mã thiết bị" (sinh ngẫu nhiên, cố định).
 * 2. Người cần dùng gửi Mã thiết bị đó cho anh.
 * 3. Anh dùng công cụ tính OTP riêng (Claude đã làm cho anh dạng trang
 *    web) để tính ra mã OTP 6 số từ Mã thiết bị đó.
 * 4. Anh đưa mã OTP cho họ, họ nhập vào CarYT → máy được kích hoạt VĨNH
 *    VIỄN (lưu trong máy, không cần mạng để kiểm tra lại mỗi lần mở).
 * 5. Nếu ai đó copy file CarYT sang xe/máy khác → máy đó có Mã thiết bị
 *    KHÁC → mã OTP cũ không dùng được → lại phải xin anh mã OTP mới.
 *
 * Giới hạn cần biết thẳng: SECRET nằm trong chính file APK, ai rã file ra
 * đọc được thì lấy được chuỗi này — đây là cách ngăn người bình thường
 * copy bừa bãi, không phải khoá chống hack chuyên nghiệp cấp doanh nghiệp.
 */
object ActivationGate {

    // Chuỗi bí mật — chỉ xuất hiện ở đây và trong công cụ tính OTP riêng của anh.
    private const val SECRET = "THF-CarYT-7f3a9c1e-ChiAnhBietMaNay"

    private const val PREFS = "activation_prefs"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_LOCAL_ACTIVATED = "local_activated"
    private const val KEY_LEGACY_ALLOWED = "last_allowed" // từ bản 0.19 trở xuống (mặc định mở)
    private const val LEGACY_APPS_PREFS = "caryt_prefs"
    private const val LEGACY_APPS_KEY = "apps"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Mã thiết bị cố định, sinh 1 lần duy nhất. */
    fun deviceId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_DEVICE_ID, null)
        if (existing != null) return existing
        val fresh = UUID.randomUUID().toString().take(8).uppercase()
        p.edit().putString(KEY_DEVICE_ID, fresh).apply()
        return fresh
    }

    /** Tính mã OTP 6 số từ Mã thiết bị — dùng công cụ riêng có cùng SECRET để tính ra đúng. */
    fun computeOtp(deviceId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$deviceId:$SECRET".toByteArray(Charsets.UTF_8))
        var n = 0L
        for (i in 0 until 4) {
            n = (n shl 8) or (digest[i].toLong() and 0xFF)
        }
        val code = ((n % 1_000_000L) + 1_000_000L) % 1_000_000L
        return code.toString().padStart(6, '0')
    }

    /** Nhập OTP để kích hoạt máy này ngay. Trả về true nếu đúng. */
    fun activateWithOtp(context: Context, enteredOtp: String): Boolean {
        val expected = computeOtp(deviceId(context))
        val ok = expected == enteredOtp.trim()
        if (ok) prefs(context).edit().putBoolean(KEY_LOCAL_ACTIVATED, true).apply()
        return ok
    }

    /**
     * Máy này đã được phép dùng CarYT chưa. Máy đã dùng CarYT từ trước khi
     * có tính năng này (đã có sẵn danh sách app, hoặc từng ở chế độ "mở
     * mặc định" của bản 0.19) được coi là đã kích hoạt sẵn, không bị khoá
     * ngược.
     */
    fun isAllowed(context: Context): Boolean {
        val p = prefs(context)
        if (p.getBoolean(KEY_LOCAL_ACTIVATED, false)) return true

        val legacyAllowed = p.getBoolean(KEY_LEGACY_ALLOWED, false)
        val hasExistingAppData = context
            .getSharedPreferences(LEGACY_APPS_PREFS, Context.MODE_PRIVATE)
            .contains(LEGACY_APPS_KEY)
        if (legacyAllowed || hasExistingAppData) {
            p.edit().putBoolean(KEY_LOCAL_ACTIVATED, true).apply()
            return true
        }
        return false
    }
}
