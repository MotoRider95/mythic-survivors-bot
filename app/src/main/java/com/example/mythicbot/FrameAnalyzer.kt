package com.example.mythicbot

import android.graphics.Bitmap
import android.graphics.Color
import android.media.Image
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

sealed class AnalyzerAction {
    data class Move(val detections: FrameDetections) : AnalyzerAction()
    data class Tap(val x: Float, val y: Float, val reason: String, val cooldownMs: Long = 700L) : AnalyzerAction()
    object Wait : AnalyzerAction()
}

object FrameAnalyzer {

    fun imageToScaledBitmap(image: Image, targetWidth: Int = 270): Bitmap {
        val plane = image.planes[0]
        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val paddedWidth = (rowStride / max(pixelStride, 1)).coerceAtLeast(width)

        val fullBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
        val buffer: ByteBuffer = plane.buffer
        buffer.rewind()
        val expectedBytes = paddedWidth * height * 4
        if (buffer.remaining() >= expectedBytes) {
            fullBitmap.copyPixelsFromBuffer(buffer)
        } else {
            val tmp = ByteArray(buffer.remaining())
            buffer.get(tmp)
            fullBitmap.copyPixelsFromBuffer(ByteBuffer.wrap(tmp.copyOf(min(tmp.size, expectedBytes))))
        }

        val cropped = if (paddedWidth != width) {
            Bitmap.createBitmap(fullBitmap, 0, 0, width, height)
        } else {
            fullBitmap
        }
        if (fullBitmap != cropped) fullBitmap.recycle()

        val scale = targetWidth.toFloat() / width.toFloat()
        val targetHeight = (height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cropped, targetWidth, targetHeight, true)
        if (cropped != scaled) cropped.recycle()
        return scaled
    }

    fun analyze(bitmap: Bitmap, screenW: Float, screenH: Float): AnalyzerAction {
        val w = bitmap.width
        val h = bitmap.height

        // 1. Экран выбора скиллов (по редкости -> при равенстве самый левый)
        val cards = detectSkillCards(bitmap, screenW, screenH)
        if (cards.size >= 2) {
            val best = SkillSelector.pickBest(cards)
            if (best != null) {
                return AnalyzerAction.Tap(best.centerX, best.centerY, "skill_${best.rarityScore}", 750L)
            }
        }

        // 2. Счастливый слот / модальные окна наград
        val popup = PopupDetector.detectDismissiblePopup(bitmap, screenW, screenH)
        if (popup != null) {
            return AnalyzerAction.Tap(popup.tapX, popup.tapY, popup.state.name, popup.delayMs)
        }

        // 3. Боевой кадр: угрозы, сердце/бомба, сундук, пламя/круг баффа
        val cx = w * 0.5f
        val cy = h * 0.52f

        var repelX = 0f
        var repelY = 0f
        var repelWeight = 0f

        var pickupSumX = 0f
        var pickupSumY = 0f
        var pickupCount = 0

        var yellowSumX = 0f
        var yellowSumY = 0f
        var yellowCount = 0

        var flameSumX = 0f
        var flameSumY = 0f
        var flameCount = 0

        var ringHits = 0
        var ringSamples = 0

        val step = 2
        val yStart = (h * 0.14f).toInt()
        val yEnd = (h * 0.88f).toInt()

        for (y in yStart until yEnd step step) {
            for (x in 0 until w step step) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)

                val dx = x - cx
                val dy = y - cy
                val dist = hypot(dx, dy).coerceAtLeast(1f)

                // Проверка кольца активного баффа вокруг героя
                val ringRadius = w * 0.30f
                if (abs(dist - ringRadius) < w * 0.05f) {
                    ringSamples++
                    val isColoredRing = (r > 190 && b > 150 && g < 150) ||
                        (b > 185 && g > 165 && r < 110) ||
                        (r > 210 && g in 120..190 && b < 70)
                    if (isColoredRing) ringHits++
                }

                // Красные зоны телеграфа / HP-бары мини-боссов
                if (y > h * 0.18f && r > 185 && g < 65 && b < 65) {
                    val weight = if (dist < w * 0.25f) 0.22f else 0.08f
                    repelX += (-dx / dist) * weight
                    repelY += (-dy / dist) * weight
                    repelWeight += weight
                }

                // Красное сердце
                val isHeart = y in (h * 0.22f).toInt()..(h * 0.78f).toInt() &&
                    r > 205 && g in 35..85 && b in 35..85

                // Чёрная бомба
                val isBombCore = y in (h * 0.25f).toInt()..(h * 0.75f).toInt() &&
                    dist in (w * 0.04f)..(w * 0.35f) &&
                    r < 42 && g < 42 && b < 55

                if (isHeart || isBombCore) {
                    val boost = if (isBombCore) 1.2f else 1.0f
                    pickupSumX += x * boost
                    pickupSumY += y * boost
                    pickupCount++
                }

                // Жёлтая стрелка сундука
                if (y > h * 0.20f && y < h * 0.82f && r > 210 && g > 175 && b < 70) {
                    yellowSumX += x
                    yellowSumY += y
                    yellowCount++
                }

                // Значок голубого пламени
                if (y > h * 0.20f && y < h * 0.82f && b > 180 && g > 155 && r < 120) {
                    flameSumX += x
                    flameSumY += y
                    flameCount++
                }
            }
        }

        val aggregatedRepel = if (repelWeight > 0.01f) {
            listOf(Vec2(repelX, repelY).normalized() to min(repelWeight, 2.2f))
        } else {
            emptyList()
        }

        val heartOrBombVec = if (pickupCount >= 4) {
            Vec2(pickupSumX / pickupCount - cx, pickupSumY / pickupCount - cy).normalized()
        } else null

        val chestVec = if (yellowCount >= 18) {
            Vec2(yellowSumX / yellowCount - cx, yellowSumY / yellowCount - cy).normalized()
        } else null

        val flameVec = if (flameCount >= 16) {
            Vec2(flameSumX / flameCount - cx, flameSumY / flameCount - cy).normalized()
        } else null

        val insideCircle = ringSamples > 0 && ringHits.toFloat() / ringSamples >= 0.45f

        val detections = FrameDetections(
            dangerVectorsRepel = aggregatedRepel,
            heartOrBomb = heartOrBombVec,
            chestArrow = chestVec,
            flameOrBuffCircle = flameVec,
            isInsideBuffCircle = insideCircle
        )
        return AnalyzerAction.Move(detections)
    }

    private fun detectSkillCards(bitmap: Bitmap, screenW: Float, screenH: Float): List<SkillCard> {
        val w = bitmap.width
        val h = bitmap.height
        val slotY = (h * 0.50f).toInt()
        val slotXs = listOf(0.22f, 0.50f, 0.78f)
        val found = mutableListOf<SkillCard>()

        slotXs.forEachIndexed { idx, fracX ->
            val sx = (w * fracX).toInt().coerceIn(0, w - 1)
            val px = bitmap.getPixel(sx, slotY)
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)

            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC

            if (sat > 0.35f && maxC > 110) {
                val rarity = when {
                    r > 200 && g in 90..180 && b < 70 -> 4
                    r > 130 && b > 150 -> 3
                    b > 170 && r < 120 -> 2
                    else -> 1
                }
                found.add(
                    SkillCard(
                        indexLeftToRight = idx,
                        rarityScore = rarity,
                        centerX = screenW * fracX,
                        centerY = screenH * 0.50f
                    )
                )
            }
        }
        return found
    }
}
