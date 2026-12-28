package vn.thf.carytandroid

import android.app.AlertDialog
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/** Màn hình trên điện thoại: quản lý danh sách app/trang web sẽ hiện trên xe. */
class MainActivity : AppCompatActivity() {

    private lateinit var statusLabel: TextView
    private lateinit var linkInput: EditText
    private lateinit var videoList: ListView
    private var apps: List<AppLinkItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusLabel = findViewById(R.id.statusLabel)
        linkInput = findViewById(R.id.linkInput)
        videoList = findViewById(R.id.videoList)

        findViewById<Button>(R.id.addButton).setOnClickListener { addCustomLink() }
        findViewById<Button>(R.id.presetButton).setOnClickListener { showPresetPicker() }

        videoList.setOnItemClickListener { _, _, position, _ ->
            VideoStore.setCurrentIndex(this, position)
            Toast.makeText(this, "Đã chọn: ${apps[position].title}", Toast.LENGTH_SHORT).show()
            reload()
        }

        videoList.setOnItemLongClickListener { _, _, position, _ ->
            val mutable = apps.toMutableList()
            mutable.removeAt(position)
            VideoStore.save(this, mutable)
            reload()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun showPresetPicker() {
        val presets = VideoStore.presetApps()
        val names = presets.map { it.title }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chọn app để thêm")
            .setItems(names) { _, which ->
                val chosen = presets[which]
                if (apps.any { it.url == chosen.url }) {
                    Toast.makeText(this, "Đã có trong danh sách rồi.", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                val updated = apps + chosen
                VideoStore.save(this, updated)
                reload()
            }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    private fun addCustomLink() {
        val input = linkInput.text.toString()
        val url = VideoStore.normalizeInput(input)
        if (url == null) {
            Toast.makeText(this, "Dán link hoặc ID video hợp lệ.", Toast.LENGTH_LONG).show()
            return
        }
        val nameField = EditText(this)
        nameField.hint = "Tên hiển thị (tuỳ chọn)"
        AlertDialog.Builder(this)
            .setTitle("Thêm vào danh sách")
            .setView(nameField)
            .setPositiveButton("Lưu") { _, _ ->
                val name = nameField.text.toString().ifBlank { url }
                val updated = apps + AppLinkItem(name, url)
                VideoStore.save(this, updated)
                linkInput.setText("")
                reload()
            }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    private fun reload() {
        apps = VideoStore.load(this)
        val current = VideoStore.currentIndex(this)
        val labels = apps.mapIndexed { i, v ->
            if (i == current) "✓ ${v.title}" else v.title
        }
        videoList.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
    }
}
