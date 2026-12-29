package vn.thf.carytandroid

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * v0.18: Tự bấm giúp nút kết nối bên TRONG Open Headunit, để anh không
 * phải tự tìm/bấm tay nữa. CarYT KHÔNG đụng vào giao thức Android Auto
 * hay CarPlay — chỉ dùng tính năng Accessibility có sẵn của Android để
 * "bấm hộ" đúng cái nút mà Open Headunit đã hiện sẵn trên màn hình,
 * y như anh tự bấm bằng tay. Phải tự bật quyền này 1 lần trong
 * Cài đặt > Trợ năng (Android bắt buộc, không app nào tự bật được).
 *
 * Cách hoạt động:
 * 1. Khi anh bấm "Android Auto" / "Apple CarPlay" trong CarYT, CarYT lưu
 *    1 "hành động đang chờ" (pending action) vào SharedPreferences rồi
 *    mở Open Headunit lên.
 * 2. Service này chỉ được phép nghe sự kiện của riêng app Open Headunit
 *    (xem android:packageNames trong auto_connect_accessibility_config.xml).
 *    Mỗi khi màn hình Open Headunit đổi, nó quét các nút đang hiện,
 *    tìm đúng chữ khớp với hành động đang chờ rồi bấm hộ.
 * 3. Bấm xong thì xoá "hành động đang chờ" để không bấm lặp lại.
 */
class AutoConnectAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AutoConnectA11y"
        const val PREFS_NAME = "auto_connect_prefs"
        const val KEY_PENDING_ACTION = "pending_action"

        // Phải khớp nguyên văn với chữ thật trong Open Headunit (đã kiểm tra
        // từ chính resource chuỗi tiếng Việt của app đó).
        const val ACTION_AA_WIFI = "aa_wifi"
        const val ACTION_AA_USB = "aa_usb"
        const val ACTION_CARPLAY_WIRELESS = "carplay_wireless"

        private val TARGET_TEXTS: Map<String, List<String>> = mapOf(
            ACTION_AA_WIFI to listOf("Kết nối qua WiFi", "Kết nối qua Wi-Fi"),
            ACTION_AA_USB to listOf("Kết nối qua USB"),
            ACTION_CARPLAY_WIRELESS to listOf("Bắt đầu CarPlay không dây")
        )

        fun setPendingAction(context: android.content.Context, action: String) {
            prefs(context).edit().putString(KEY_PENDING_ACTION, action).apply()
        }

        fun isServiceEnabled(context: android.content.Context): Boolean {
            val enabledServices = android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val myId = "${context.packageName}/${AutoConnectAccessibilityService::class.java.name}"
            return enabledServices.split(":").any { it.equals(myId, ignoreCase = true) }
        }

        private fun prefs(context: android.content.Context): SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
    }

    private var attemptsLeft = 0

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return

        val prefs = prefs(applicationContext)
        val pending = prefs.getString(KEY_PENDING_ACTION, null) ?: return
        val targets = TARGET_TEXTS[pending] ?: return

        val root = rootInActiveWindow ?: return
        for (label in targets) {
            val nodes = root.findAccessibilityNodeInfosByText(label)
            for (node in nodes) {
                val clickable = findClickableSelfOrAncestor(node)
                if (clickable != null) {
                    val ok = clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    Log.d(TAG, "Auto-clicked '$label' for action=$pending success=$ok")
                    if (ok) {
                        prefs.edit().remove(KEY_PENDING_ACTION).apply()
                        return
                    }
                }
            }
        }
    }

    private fun findClickableSelfOrAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    override fun onInterrupt() {}
}
