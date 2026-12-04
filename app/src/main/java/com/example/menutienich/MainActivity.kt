package com.example.menutienich

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.app.Activity

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var etMessages: EditText
    private lateinit var tvCount: TextView
    private lateinit var etMin: EditText
    private lateinit var etMax: EditText
    private lateinit var etBanned: EditText
    private lateinit var etReminder: EditText

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val scroll = ScrollView(this).apply { addView(col) }
        setContentView(scroll)

        fun label(t: String) = TextView(this).apply {
            text = t; textSize = 14f; setPadding(0, dp(12), 0, dp(4))
        }

        col.addView(TextView(this).apply { text = "Menu tiện ích"; textSize = 22f })

        // ---- Chat ----
        col.addView(label("Tin nhắn (mỗi dòng một tin)"))
        etMessages = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 6; gravity = Gravity.TOP
            setText(prefs.messages)
        }
        col.addView(etMessages)
        tvCount = TextView(this)
        col.addView(tvCount)
        etMessages.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = updateCount()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        updateCount()

        col.addView(Button(this).apply {
            text = "Xóa hết nội dung"; isAllCaps = false
            setOnClickListener { etMessages.setText("") }
        })

        col.addView(label("Chờ tối thiểu / tối đa (giây)"))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        etMin = numberField(prefs.minSec)
        etMax = numberField(prefs.maxSec)
        row.addView(etMin, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(etMax, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(row)

        col.addView(label("Từ khóa cấm (phân cách bằng dấu phẩy) - dòng nào chứa từ này sẽ bị bỏ qua"))
        etBanned = EditText(this).apply { setText(prefs.banned) }
        col.addView(etBanned)

        // ---- Nhắc giờ ----
        col.addView(label("Nhắc giờ thu hoạch (phút)"))
        etReminder = numberField(prefs.reminderMin)
        col.addView(etReminder)

        // ---- Nút ----
        col.addView(Button(this).apply {
            text = "Lưu cài đặt"; isAllCaps = false
            setOnClickListener { save(); toast("Đã lưu") }
        })
        col.addView(Button(this).apply {
            text = "Bật cửa sổ nổi"; isAllCaps = false
            setOnClickListener { startOverlay() }
        })
        col.addView(Button(this).apply {
            text = "Tắt cửa sổ nổi"; isAllCaps = false
            setOnClickListener { stopService(Intent(this@MainActivity, OverlayService::class.java)) }
        })

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun numberField(v: Int) = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        setText(v.toString())
    }

    private fun updateCount() {
        val n = etMessages.text.lines().count { it.isNotBlank() }
        tvCount.text = "Số tin: $n"
    }

    private fun save() {
        prefs.messages = etMessages.text.toString()
        prefs.minSec = etMin.text.toString().toIntOrNull() ?: 9
        prefs.maxSec = etMax.text.toString().toIntOrNull() ?: 15
        prefs.banned = etBanned.text.toString()
        prefs.reminderMin = etReminder.text.toString().toIntOrNull() ?: 3
    }

    private fun startOverlay() {
        save()
        if (!Settings.canDrawOverlays(this)) {
            toast("Hãy cấp quyền hiển thị trên ứng dụng khác rồi bấm lại")
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        val i = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    override fun onPause() {
        super.onPause()
        save()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
