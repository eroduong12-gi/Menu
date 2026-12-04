package com.example.menutienich

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.CountDownTimer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var lp: WindowManager.LayoutParams
    private var root: View? = null
    private val handler = Handler(Looper.getMainLooper())

    // chat state
    private var chatRunning = false
    private var sent = 0
    private var nextIdx = 0
    private var chatTask: Runnable? = null
    private lateinit var chatStatus: TextView
    private lateinit var chatToggle: Button

    // reminder state
    private var timer: CountDownTimer? = null
    private lateinit var timerText: TextView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        startAsForeground()
        buildPanel()
    }

    private fun startAsForeground() {
        val chId = "overlay"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(chId, "Cửa sổ nổi", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val n = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, chId) else Notification.Builder(this)
        val notif = n.setContentTitle("Menu tiện ích đang chạy")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notif)
        }
    }

    private fun btn(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 12f
        setOnClickListener { onClick() }
    }

    private fun buildPanel() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                setColor(0xEE1B2A49.toInt())
                cornerRadius = dp(10).toFloat()
            }
        }

        // header (drag handle + collapse + close)
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val title = TextView(this).apply {
            text = "☰ Menu tiện ích (kéo để di chuyển)"
            setTextColor(Color.WHITE); textSize = 12f
        }
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val collapse = btn("—") {}
        collapse.setOnClickListener {
            body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        val close = btn("✕") { stopSelf() }
        header.addView(collapse, LinearLayout.LayoutParams(dp(44), dp(40)))
        header.addView(close, LinearLayout.LayoutParams(dp(44), dp(40)))
        panel.addView(header)
        panel.addView(body)

        // tabs
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chatTab = buildChatTab()
        val reminderTab = buildReminderTab()
        reminderTab.visibility = View.GONE
        val tabChat = btn("Chat") { chatTab.visibility = View.VISIBLE; reminderTab.visibility = View.GONE }
        val tabRem = btn("Nhắc giờ") { chatTab.visibility = View.GONE; reminderTab.visibility = View.VISIBLE }
        tabs.addView(tabChat, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tabs.addView(tabRem, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        body.addView(tabs)
        body.addView(chatTab)
        body.addView(reminderTab)

        lp = WindowManager.LayoutParams(
            dp(300),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(20); y = dp(40) }

        title.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY }
                    MotionEvent.ACTION_MOVE -> {
                        lp.x = sx + (e.rawX - tx).toInt()
                        lp.y = sy + (e.rawY - ty).toInt()
                        wm.updateViewLayout(panel, lp)
                    }
                }
                return true
            }
        })

        root = panel
        wm.addView(panel, lp)
    }

    // ------------------------------------------------------------ Chat tab
    private fun buildChatTab(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val info = TextView(this).apply {
            text = "Cứ đến giờ, app copy câu tiếp theo vào bộ nhớ tạm và rung. Bạn dán vào ô chat trong game rồi gửi."
            setTextColor(Color.LTGRAY); textSize = 11f
        }
        chatStatus = TextView(this).apply { setTextColor(Color.WHITE); textSize = 12f }
        chatToggle = btn("Bắt đầu") { toggleChat() }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(chatToggle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(btn("Copy ngay") { copyNext() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(btn("Bỏ qua") { skip() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(info); box.addView(chatStatus); box.addView(row)
        updateChatStatus()
        return box
    }

    private fun messages(): List<String> {
        val banned = prefs.banned.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return prefs.messages.lines().map { it.trim() }
            .filter { l -> l.isNotEmpty() && banned.none { l.lowercase().contains(it) } }
    }

    private fun toggleChat() {
        chatRunning = !chatRunning
        chatToggle.text = if (chatRunning) "Dừng" else "Bắt đầu"
        if (chatRunning) scheduleNext() else chatTask?.let { handler.removeCallbacks(it) }
        updateChatStatus()
    }

    private fun scheduleNext() {
        val lo = prefs.minSec.coerceAtLeast(1)
        val hi = maxOf(lo, prefs.maxSec)
        val delay = (lo..hi).random() * 1000L
        val r = Runnable { if (chatRunning) { copyNext(); scheduleNext() } }
        chatTask = r
        handler.postDelayed(r, delay)
    }

    private fun skip() {
        val n = messages().size
        if (n > 0) nextIdx = (nextIdx + 1) % n
        updateChatStatus()
    }

    private fun copyNext() {
        val list = messages()
        if (list.isEmpty()) {
            toast("Chưa có tin nhắn nào hợp lệ")
            if (chatRunning) toggleChat()
            return
        }
        if (nextIdx >= list.size) nextIdx = 0
        val text = list[nextIdx]
        nextIdx++
        sent++
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("msg", text))
        vibrate()
        toast("Đã copy: $text")
        updateChatStatus()
    }

    private fun updateChatStatus() {
        val n = messages().size
        val next = if (n == 0) 0 else (nextIdx % n) + 1
        chatStatus.text = "Đã copy: $sent | Câu tiếp: $next/$n"
    }

    // ------------------------------------------------------- Reminder tab
    private fun buildReminderTab(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        timerText = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 20f; gravity = Gravity.CENTER
            text = fmt(prefs.reminderMin * 60_000L)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("Bắt đầu đếm") { startTimer() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(btn("Đặt lại") { resetTimer() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(timerText); box.addView(row)
        return box
    }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        return "%02d:%02d".format(s / 60, s % 60)
    }

    private fun startTimer() {
        timer?.cancel()
        timer = object : CountDownTimer(prefs.reminderMin * 60_000L, 1000) {
            override fun onTick(left: Long) { timerText.text = fmt(left) }
            override fun onFinish() {
                timerText.text = "Đến giờ thu hoạch!"
                vibrate(); toast("Đến giờ thu hoạch!")
            }
        }.start()
    }

    private fun resetTimer() {
        timer?.cancel()
        timerText.text = fmt(prefs.reminderMin * 60_000L)
    }

    // ------------------------------------------------------------ helpers
    @Suppress("DEPRECATION")
    private fun vibrate() {
        val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= 26)
            v.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
        else v.vibrate(200)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        chatTask?.let { handler.removeCallbacks(it) }
        timer?.cancel()
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }
}
