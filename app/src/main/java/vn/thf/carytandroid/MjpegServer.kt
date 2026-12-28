package vn.thf.carytandroid

import java.io.BufferedOutputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket

/**
 * Máy chủ HTTP cực nhẹ, tự viết bằng ServerSocket (không phụ thuộc thư
 * viện ngoài), phát khung hình mới nhất dưới dạng luồng MJPEG
 * (multipart/x-mixed-replace) — mọi trình duyệt thường đều xem được bằng
 * cách mở địa chỉ IP điện thoại, không cần cài gì thêm bên màn hình xe.
 */
class MjpegServer(private val port: Int, private val frameProvider: () -> ByteArray?) {

    private var serverSocket: ServerSocket? = null
    @Volatile private var running = false
    private val boundary = "carytframe"

    fun start() {
        running = true
        Thread {
            try {
                val socket = ServerSocket(port)
                serverSocket = socket
                while (running) {
                    val client = try {
                        socket.accept()
                    } catch (e: Exception) {
                        break
                    }
                    Thread { handleClient(client) }.start()
                }
            } catch (e: Exception) {
                // Không mở được cổng (đang dùng?) — bỏ qua, coi như dừng.
            }
        }.start()
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            // bỏ qua
        }
    }

    private fun handleClient(client: Socket) {
        try {
            val input = client.getInputStream().bufferedReader()
            val requestLine = input.readLine() ?: ""
            while (true) {
                val line = input.readLine() ?: break
                if (line.isBlank()) break
            }

            val out = BufferedOutputStream(client.getOutputStream())
            if (requestLine.contains("/stream")) {
                serveStream(out)
            } else {
                serveIndex(out)
            }
        } catch (e: Exception) {
            // Thiết bị xem đóng kết nối giữa chừng — bình thường, bỏ qua.
        } finally {
            try {
                client.close()
            } catch (e: Exception) {
                // bỏ qua
            }
        }
    }

    private fun serveIndex(out: OutputStream) {
        val body = """
            <!DOCTYPE html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>CarYT - Chiếu màn hình</title>
            <style>html,body{margin:0;background:#000;height:100%;overflow:hidden}
            img{width:100%;height:100%;object-fit:contain}</style>
            </head><body><img src="/stream" alt="man hinh dien thoai"></body></html>
        """.trimIndent()
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${bodyBytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bodyBytes)
        out.flush()
    }

    private fun serveStream(out: OutputStream) {
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: multipart/x-mixed-replace; boundary=$boundary\r\n" +
            "Cache-Control: no-cache\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.flush()

        while (running) {
            val frame = frameProvider()
            if (frame != null) {
                val part = "--$boundary\r\nContent-Type: image/jpeg\r\nContent-Length: ${frame.size}\r\n\r\n"
                out.write(part.toByteArray(Charsets.UTF_8))
                out.write(frame)
                out.write("\r\n".toByteArray(Charsets.UTF_8))
                out.flush()
            }
            Thread.sleep(150)
        }
    }
}
