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
    operator fun times(s: Float) = Vec2(x * s, y * s)
}
