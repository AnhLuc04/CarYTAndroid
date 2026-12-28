package vn.thf.carytandroid

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Tự mở "trình chiếu toàn màn hình" khi điện thoại kết nối Bluetooth với
 * đúng xe đã chọn trong màn hình chính — giống cách Android Auto không dây
 * dùng Bluetooth để tự bật kết nối hiển thị màn hình xe (Bluetooth chỉ để
 * NHẬN BIẾT đã lên xe, không dùng để truyền hình ảnh vì quá chậm).
 *
 * Yêu cầu: đã chọn Bluetooth xe trong màn hình chính, và đã cấp quyền
 * "Hiển thị trên ứng dụng khác" cho app (nếu không, Android có thể chặn
 * việc tự mở app từ nền và sẽ không thấy gì xảy ra).
 */
class CarBluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return

        val savedName = VideoStore.carBluetoothName(context)
        if (savedName.isNullOrBlank()) return

        val hasPermission = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return

        val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        val name = try {
            device?.name
        } catch (e: SecurityException) {
            null
        } ?: return

        if (name != savedName) return

        val launch = Intent(context, CarVideoActivity::class.java)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        context.startActivity(launch)
    }
}
