package com.example.mythicbot

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Mythic Bot v0.4 (Кнопка поверх игры)"
            textSize = 20f
        }
        statusText = TextView(this).apply {
            text = "1. Включи Спец. возможности\n" +
                "2. Разреши Показ поверх окон\n" +
                "3. Нажми Показать кнопку СТАРТ/СТОП"
            setPadding(0, 24, 0, 32)
        }

        val btnAccessibility = Button(this).apply {
            text = "1. Открыть Спец. возможности"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val btnOverlay = Button(this).apply {
            text = "2. Разрешить показ поверх окон"
            setOnClickListener {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        }

        val btnShowBubble = Button(this).apply {
            text = "3. Показать кнопку СТАРТ/СТОП"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    statusText.text = "Сначала разреши показ поверх окон (шаг 2)"
                    return@setOnClickListener
                }
                startService(Intent(this@MainActivity, FloatingControlService::class.java))
                statusText.text = "Кнопка СТАРТ/СТОП запущена поверх экрана"
            }
        }

        val btnHideBubble = Button(this).apply {
            text = "Скрыть кнопку"
            setOnClickListener {
                startService(Intent(this@MainActivity, FloatingControlService::class.java).apply {
                    action = FloatingControlService.ACTION_STOP
                })
                statusText.text = "Кнопка скрыта"
            }
        }

        root.addView(title)
        root.addView(statusText)
        root.addView(btnAccessibility)
        root.addView(btnOverlay)
        root.addView(btnShowBubble)
        root.addView(btnHideBubble)
        setContentView(root)
    }
}
