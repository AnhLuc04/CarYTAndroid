package vn.thf.carytandroid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream

/**
 * Chiếu màn hình điện thoại qua Wi-Fi — KHÔNG cần Android Auto/CarPlay,
 * KHÔNG cần Miracast của hệ điều hành. Bắt màn hình bằng MediaProjection
 * (API chính thức của Android để ghi/chiếu màn hình), nén từng khung hình
 * thành JPEG, rồi phát thành luồng MJPEG qua HTTP ngay trong mạng Wi-Fi.
 *
 * Trên MÀN HÌNH XE (hoặc bất kỳ thiết bị nào cùng Wi-Fi với điện thoại),
 * chỉ cần mở trình duyệt vào địa chỉ http://<ip điện thoại>:8080 là xem
 * được, không cần cài thêm app nào bên xe.
 *
 * CHƯA kiểm tra trên xe thật — cần kiểm tra độ trễ hình ảnh và xem màn
 * hình xe có trình duyệt mở được địa chỉ IP nội bộ hay không.
 */
class ScreenCastService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "vn.thf.carytandroid.STOP_CAST"
        private const val CHANNEL_ID = "screen_cast"
        private const val NOTIF_ID = 42
        const val PORT = 8080

        @Volatile
        var isRunning = false

        private val frameLock = Object()
        private var latestJpeg: ByteArray? = null

        fun latestFrame(): ByteArray? = synchronized(frameLock) { latestJpeg }

        private fun setFrame(bytes: ByteArray) {
            synchronized(frameLock) { latestJpeg = bytes }
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var server: MjpegServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundWithNotification()

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        if (data == null || resultCode == 0) {
            stopSelf()
            return START_NOT_STICKY
        }

        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = projectionManager.getMediaProjection(resultCode, data)
        mediaProjection = projection
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }
        }, null)

        startCapture(projection)
        isRunning = true

        server = MjpegServer(PORT) { latestFrame() }.also { it.start() }

        return START_NOT_STICKY
    }

    private fun startCapture(projection: MediaProjection) {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        reader.setOnImageAvailableListener({ r ->
            val image: Image? = try {
                r.acquireLatestImage()
            } catch (e: Exception) {
                null
            }
            if (image != null) {
                try {
                    val bytes = imageToJpeg(image, width, height)
                    if (bytes != null) setFrame(bytes)
                } catch (e: Exception) {
                    // Khung lỗi — bỏ qua, chờ khung tiếp theo.
                } finally {
                    image.close()
                }
            }
        }, null)

        virtualDisplay = projection.createVirtualDisplay(
            "CarYT-Cast",
            width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, null
        )
    }

    private fun imageToJpeg(image: Image, width: Int, height: Int): ByteArray? {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width

        val bitmap = Bitmap.createBitmap(
            width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888
        )
        bitmap.copyPixelsFromBuffer(buffer)

        val cropped = if (rowPadding == 0) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, 0, 0, width, height)
        }

        val out = ByteArrayOutputStream()
        cropped.compress(Bitmap.CompressFormat.JPEG, 60, out)
        if (cropped !== bitmap) bitmap.recycle()
        cropped.recycle()
        return out.toByteArray()
    }

    private fun startForegroundWithNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Chiếu màn hình", NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, ScreenCastService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("CarYT đang chiếu màn hình qua Wi-Fi")
            .setContentText("Mở trình duyệt trên màn hình xe để xem")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .addAction(0, "Dừng", stopPending)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        try {
            server?.stop()
        } catch (e: Exception) {
        }
        try {
            virtualDisplay?.release()
        } catch (e: Exception) {
        }
        try {
            imageReader?.close()
        } catch (e: Exception) {
        }
        try {
            mediaProjection?.stop()
        } catch (e: Exception) {
        }
        server = null
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        synchronized(frameLock) { latestJpeg = null }
    }
}
