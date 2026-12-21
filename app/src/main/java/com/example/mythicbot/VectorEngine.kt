package com.example.mythicbot

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class Vec2(val x: Float, val y: Float) {
    fun length(): Float = hypot(x, y)
    fun normalized(): Vec2 {
        val len = length()
        return if (len < 1e-5f) Vec2(0f, 0f) else Vec2(x / len, y / len)
    }
    fun rotated(angleRad: Float): Vec2 {
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec2(x * c - y * s, x * s + y * c)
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
    private const val SURVIVAL_THRESHOLD = 1.35f

    fun computeMoveVector(d: FrameDetections, antiStuckTurn: Vec2?): Vec2 {
        var repel = Vec2(0f, 0f)
        var maxDanger = 0f

        for ((dir, weight) in d.dangerVectorsRepel) {
            repel += dir.normalized() * weight
            if (weight > maxDanger) maxDanger = weight
        }

        if (repel.length() >= SURVIVAL_THRESHOLD || maxDanger >= 1.2f) {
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

        val out = (target - repel * 0.6f).normalized()
        return if (antiStuckTurn != null) (out + antiStuckTurn).normalized() else out
    }
}
