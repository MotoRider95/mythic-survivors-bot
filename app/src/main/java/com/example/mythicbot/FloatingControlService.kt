package com.example.mythicbot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat

class FloatingControlService : Service() {

    private lateinit var wm: WindowManager
    private var bubbleView: View? = null
    private var btnToggle: Button? = null
    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var botRunning = false
    private var angleRad = 0f
    private var tickCount = 0

    private val botLoop = object : Runnable {
        override fun run() {
            if (botRunning) {
                val metrics = resources.displayMetrics
                val joyX = metrics.widthPixels * 0.5f
                val joyY = metrics.heightPixels * 0.82f

                // Базовый режим кайта/уклонения по кругу + периодический тап по центру карточек при зависании
                angleRad += 0.42f
                val dir = Vec2(1f, -0.25f).rotated(angleRad).normalized()
                BotAccessibilityService.instance?.swipeJoystick(joyX, joyY, dir, radiusPx = 145f, durationMs = 280L)

                tickCount++
                if (tickCount % 35 == 0) {
                    BotAccessibilityService.instance?.tap(metrics.widthPixels * 0.22f, metrics.heightPixels * 0.50f)
                }
            }
            handler.postDelayed(this, 300L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
        showBubble()
        handler.post(botLoop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                setBotRunning(!botRunning)
            }
        }
        return START_STICKY
    }

    private fun setBotRunning(enabled: Boolean) {
        botRunning = enabled
        btnToggle?.text = if (botRunning) "СТОП" else "СТАРТ"
        btnToggle?.setBackgroundColor(
            if (botRunning) Color.parseColor("#C62828") else Color.parseColor("#2E7D32")
        )
    }

    private fun startForegroundNotification() {
        val channelId = "mythic_bot_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                channelId,
                "Mythic Bot Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(ch)
        }
        val notif: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Mythic Bot")
            .setContentText("Кнопка СТАРТ/СТОП готова поверх игры")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        startForeground(202, notif)
    }

    private fun showBubble() {
        hideBubble()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 320
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12, 12, 12, 12)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DD12161F"))
                cornerRadius = 36f
            }
        }

        val toggle = Button(this).apply {
            text = "СТАРТ"
            setTextColor(Color.WHITE)
            textSize = 15f
            setBackgroundColor(Color.parseColor("#2E7D32"))
            setPadding(28, 14, 28, 14)
            setOnClickListener { setBotRunning(!botRunning) }
        }

        val closeBtn = Button(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 15f
            setBackgroundColor(Color.parseColor("#424242"))
            setPadding(18, 14, 18, 14)
            setOnClickListener { stopSelf() }
        }

        // Перетаскивание плавающей кнопки за контейнер
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        val dragListener = View.OnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) {
                        params.x = (startX + dx).coerceAtLeast(0)
                        params.y = (startY + dy).coerceAtLeast(0)
                        runCatching { wm.updateViewLayout(container, params) }
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
        container.setOnTouchListener(dragListener)

        container.addView(toggle)
        container.addView(closeBtn)

        btnToggle = toggle
        bubbleView = container
        wm.addView(bubbleView, params)
    }

    private fun hideBubble() {
        bubbleView?.let { runCatching { wm.removeView(it) } }
        bubbleView = null
        btnToggle = null
    }

    override fun onDestroy() {
        botRunning = false
        handler.removeCallbacks(botLoop)
        hideBubble()
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE = "com.example.mythicbot.TOGGLE"
        const val ACTION_STOP = "com.example.mythicbot.STOP"
    }
}
