package com.example.mythicbot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout

class OverlayController(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var panelView: View? = null
    private var arrowView: VectorArrowView? = null
    private var btnToggle: Button? = null

    fun show(onToggleRun: () -> Unit, onStop: () -> Unit) {
        hide()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 220
        }

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#CC141821"))
            setPadding(12, 8, 12, 8)
        }

        btnToggle = Button(context).apply {
            text = "Пауза"
            setOnClickListener { onToggleRun() }
        }
        val btnStop = Button(context).apply {
            text = "Стоп"
            setOnClickListener { onStop() }
        }
        layout.addView(btnToggle)
        layout.addView(btnStop)

        val arrowParams = WindowManager.LayoutParams(
            320,
            320,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 260
        }

        val arrow = VectorArrowView(context)

        panelView = layout
        arrowView = arrow
        wm.addView(panelView, panelParams)
        wm.addView(arrowView, arrowParams)
    }

    fun setRunning(running: Boolean) {
        btnToggle?.post { btnToggle?.text = if (running) "Пауза" else "Старт" }
    }

    fun updateVector(vec: Vec2) {
        arrowView?.setVector(vec)
    }

    fun hide() {
        panelView?.let { runCatching { wm.removeView(it) } }
        arrowView?.let { runCatching { wm.removeView(it) } }
        panelView = null
        arrowView = null
        btnToggle = null
    }

    private class VectorArrowView(ctx: Context) : View(ctx) {
        private var vec = Vec2(0f, 0f)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF00E5FF")
            strokeWidth = 10f
            style = Paint.Style.STROKE
        }

        fun setVector(v: Vec2) {
            vec = v
            postInvalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawCircle(cx, cy, 24f, paint)
            val n = vec.normalized()
            canvas.drawLine(cx, cy, cx + n.x * 110f, cy + n.y * 110f, paint)
        }
    }
}
