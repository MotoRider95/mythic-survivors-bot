package com.example.mythicbot

import kotlin.math.hypot

data class Vec2(val x: Float, val y: Float) {
    fun length(): Float = hypot(x, y)
    fun normalized(): Vec2 {
        val len = length()
        return if (len < 1e-5f) Vec2(0f, 0f) else Vec2(x / len, y / len)
    }
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
}

data class FrameDetections(
    val dangerVectorsRepel: List<Pair<Vec2, Float>>,
    val heartOrBomb: Vec2?,
    val chestArrow: Vec2?,
    val flameOrBuffCircle: Vec2?,
    val isInsideBuffCircle: Boolean = false
)

object VectorEngine {
    // Порог Survival-First: при опасности выше порога любой дроп и алтари игнорируются
    private const val SURVIVAL_THRESHOLD = 1.35f

    fun computeMoveVector(d: FrameDetections, antiStuckTurn: Vec2?): Vec2 {
        var repel = Vec2(0f, 0f)
        var maxDanger = 0f

        for ((dir, weight) in d.dangerVectorsRepel) {
            val n = dir.normalized()
            repel = repel + (n * weight)
            if (weight > maxDanger) maxDanger = weight
        }

        val repelMag = repel.length()
        if (repelMag >= SURVIVAL_THRESHOLD || maxDanger >= 1.2f) {
            val safe = repel.normalized()
            return if (antiStuckTurn != null) (safe + antiStuckTurn).normalized() else safe
        }

        val target = when {
            d.heartOrBomb != null -> d.heartOrBomb.normalized() * 0.9f
            d.chestArrow != null -> d.chestArrow.normalized() * 0.75f
            d.isInsideBuffCircle -> Vec2(0f, 0f)
            d.flameOrBuffCircle != null -> d.flameOrBuffCircle.normalized() * 0.65f
            else -> Vec2(0f, 0f)
        }

        val combined = target - (repel * 0.6f)
        val out = combined.normalized()
        return if (antiStuckTurn != null) (out + antiStuckTurn).normalized() else out
    }
}
