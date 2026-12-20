package com.example.mythicbot

import android.graphics.Bitmap
import android.graphics.Color

data class PopupDismissAction(
    val state: BotState,
    val tapX: Float,
    val tapY: Float,
    val delayMs: Long = 800L
)

object PopupDetector {

    /**
     * Эвристика для "Счастливого слота" и модальных окон наград:
     * тёмное затемнение по краям + яркий блок в центре + зона закрытия снизу.
     */
    fun detectDismissiblePopup(bitmap: Bitmap, screenW: Float, screenH: Float): PopupDismissAction? {
        val w = bitmap.width
        val h = bitmap.height

        var darkBorderSamples = 0
        var totalBorderSamples = 0

        val borderXs = listOf((w * 0.06f).toInt(), (w * 0.94f).toInt())
        val borderYs = listOf((h * 0.12f).toInt(), (h * 0.35f).toInt(), (h * 0.65f).toInt())

        for (x in borderXs) {
            for (y in borderYs) {
                val px = bitmap.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
                val lum = 0.299f * Color.red(px) + 0.587f * Color.green(px) + 0.114f * Color.blue(px)
                totalBorderSamples++
                if (lum < 75f) darkBorderSamples++
            }
        }

        val isDimmed = totalBorderSamples > 0 && darkBorderSamples.toFloat() / totalBorderSamples >= 0.65f
        if (!isDimmed) return null

        // Исключаем экран 3 карточек скиллов (его обрабатывает SkillSelector)
        val midY = (h * 0.50f).toInt()
        val cardXs = listOf((w * 0.22f).toInt(), (w * 0.50f).toInt(), (w * 0.78f).toInt())
        var brightCards = 0
        for (x in cardXs) {
            val px = bitmap.getPixel(x.coerceIn(0, w - 1), midY.coerceIn(0, h - 1))
            val lum = 0.299f * Color.red(px) + 0.587f * Color.green(px) + 0.114f * Color.blue(px)
            if (lum > 135f) brightCards++
        }
        if (brightCards >= 3) return null

        return PopupDismissAction(
            state = BotState.LUCKY_SLOT,
            tapX = screenW * 0.50f,
            tapY = screenH * 0.84f,
            delayMs = 800L
        )
    }
}
