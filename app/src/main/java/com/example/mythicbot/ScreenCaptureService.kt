package com.example.mythicbot

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat

class ScreenCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var overlayController: OverlayController? = null

    @Volatile private var running = false
    private var lastTickMs = 0L
    private var lastTapMs = 0L
    private var activeTapCooldownMs = 700L
    private var turnSign = 1f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopBot()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data: Intent? = intent.getParcelableExtra(EXTRA_DATA)
                if (resultCode == Activity.RESULT_OK && data != null) {
                    startForegroundNotification()
                    startProjection(resultCode, data)
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "mythic_bot_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Mythic Bot Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
        val notif: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Mythic Bot активен")
            .setContentText("Захват экрана и расчёт вектора выживания")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(101, notif)
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        stopBot()
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = mgr.getMediaProjection(resultCode, data)

        val metrics = resources.displayMetrics
        val width = (metrics.widthPixels * 0.5f).toInt().coerceAtLeast(360)
        val height = (metrics.heightPixels * 0.5f).toInt().coerceAtLeast(640)

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        workerThread = HandlerThread("BotLoop").also { it.start() }
        workerHandler = Handler(workerThread!!.looper)

        overlayController = OverlayController(this).also {
            it.show(
                onToggleRun = { running = !running; it.setRunning(running) },
                onStop = { stopBot(); stopSelf() }
            )
        }

        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "MythicBotDisplay",
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            workerHandler
        )

        running = true
        overlayController?.setRunning(true)

        imageReader?.setOnImageAvailableListener({ reader ->
            val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            if (!running) {
                img.close()
                return@setOnImageAvailableListener
            }

            val now = System.currentTimeMillis()
            if (now - lastTickMs < 150L) {
                img.close()
                return@setOnImageAvailableListener
            }
            lastTickMs = now

            val bitmap = try {
                FrameAnalyzer.imageToScaledBitmap(img, targetWidth = 270)
            } finally {
                img.close()
            }

            when (val action = FrameAnalyzer.analyze(bitmap, metrics.widthPixels.toFloat(), metrics.heightPixels.toFloat())) {
                is AnalyzerAction.Tap -> {
                    if (now - lastTapMs > activeTapCooldownMs) {
                        lastTapMs = now
                        activeTapCooldownMs = action.cooldownMs
                        BotAccessibilityService.instance?.tap(action.x, action.y)
                    }
                }
                is AnalyzerAction.Move -> {
                    turnSign = -turnSign
                    val antiStuck = Vec2(0.12f * turnSign, 0.04f)
                    val moveVec = VectorEngine.computeMoveVector(action.detections, antiStuck)
                    overlayController?.updateVector(moveVec)

                    val joyX = metrics.widthPixels * 0.5f
                    val joyY = metrics.heightPixels * 0.82f
                    BotAccessibilityService.instance?.swipeJoystick(joyX, joyY, moveVec)
                }
                AnalyzerAction.Wait -> Unit
            }
            bitmap.recycle()
        }, workerHandler)
    }

    private fun stopBot() {
        running = false
        overlayController?.hide()
        overlayController = null
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.stop()
        mediaProjection = null
        workerThread?.quitSafely()
        workerThread = null
    }

    override fun onDestroy() {
        stopBot()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.mythicbot.START"
        const val ACTION_STOP = "com.example.mythicbot.STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
    }
}
