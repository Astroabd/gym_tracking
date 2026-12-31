package com.astroabd.gymtracking

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.core.graphics.withSave
import kotlin.math.roundToInt

// The rows illustrate relative load. Real machines differ in stack capacity and increments.
private const val ROWS = 11
private const val FIRST_Y = -29f
private const val PITCH = 7.7f

@Composable
fun rememberSelector(kind: String, load: Float, unit: String, simple: Boolean): SelectorTower {
    val kg = if (unit == "lb") load * .45359237f else load
    val target = ((ROWS - 1) * kg / (kg + 60f)).roundToInt().toFloat()
    val tower = remember(kind, simple) { SelectorTower(target) }
    LaunchedEffect(tower, load, unit) {
        tower.select(target, simple)
    }
    return tower
}

class SelectorTower(initial: Float) {
    private val row = Animatable(initial)
    private val withdrawal = Animatable(0f)
    private var started = false

    suspend fun select(target: Float, simple: Boolean) {
        if (simple || !started) {
            row.snapTo(target)
            withdrawal.snapTo(0f)
            started = true
            return
        }
        // Interrupted adjustments continue from the current position. Never drag a seated pin.
        withdrawal.animateTo(1f, tween(80))
        row.animateTo(target, tween(135))
        withdrawal.animateTo(0f, tween(95))
    }

    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dark = 0xff040b16.toInt()
    private val steel = 0xffabbfda.toInt()
    private val white = 0xffecfaff.toInt()
    private val amber = 0xffffb728.toInt()
    private val plate = LinearGradient(0f, -3.6f, 0f, 3.6f,
        intArrayOf(0xff8096af.toInt(), 0xff273b54.toInt(), 0xff102034.toInt(), dark), null, Shader.TileMode.CLAMP)
    private fun ink(color: Int, width: Float = 0f) = pen.apply {
        shader = null
        this.color = color
        strokeWidth = width
    }

    private fun Canvas.beam(x: Float, y: Float, endX: Float, endY: Float, width: Float) {
        drawLine(x, y, endX, endY, ink(dark, width + 3f))
        drawLine(x, y, endX, endY, ink(steel, width))
        drawLine(x, y, endX, endY, ink(0xff344964.toInt(), width * .7f))
        drawLine(x - 1, y - 1, endX - 1, endY - 1, ink(white, 1f))
    }

    private fun Canvas.wheel(x: Float, y: Float, tint: Int) {
        drawCircle(x, y, 11f, ink(dark))
        drawCircle(x, y, 9.5f, ink(steel))
        drawCircle(x, y, 8f, ink(dark))
        drawCircle(x, y, 5f, ink(0xff334b67.toInt()))
        drawCircle(x, y, 2.5f, ink(tint))
    }

    fun draw(canvas: Canvas, cable: Boolean, tint: Int, contrast: Boolean) = with(canvas) {
        beam(-138f, 59f, 135f, 59f, 8f)
        beam(-123f, 55f, -123f, -52f, 9f)
        beam(-128f, -53f, 82f, -53f, 9f)
        beam(-76f, -51f, -76f, -29f, 3f)
        for (x in listOf(-107f, -45f)) beam(x, -49f, x, 55f, 4f)
        drawRoundRect(-117f, 51f, -34f, 56f, 2f, 2f, ink(dark))
        // Two fixed sheaves connect the top plate to the handle or press arm.
        drawLine(-66f, -60f, 78f, -60f, ink(white, 2f))
        wheel(-66f, -50f, tint)
        wheel(78f, -50f, tint)
        if (cable) {
            drawLine(88f, -50f, 88f, -8f, ink(white, 2.5f))
            drawCircle(88f, -11f, 5f, ink(steel))
            drawCircle(88f, -11f, 3f, ink(dark))
            beam(88f, -6f, 54f, 24f, 4f)
            beam(88f, -6f, 122f, 24f, 4f)
            beam(51f, 24f, 125f, 24f, 8f)
            drawRoundRect(61f, 18f, 115f, 30f, 4f, 4f, ink(dark))
            drawLine(64f, 20f, 112f, 20f, ink(tint, 1.5f))
        } else {
            // Inclined back pad, seat and pivoting press arm with a horizontal grip.
            beam(50f, -39f, 75f, 54f, 9f)
            beam(89f, 31f, 89f, 54f, 8f)
            beam(59f, 30f, 115f, 30f, 12f)
            beam(78f, -48f, 125f, -14f, 8f)
            beam(125f, -16f, 125f, 2f, 7f)
            beam(104f, 2f, 129f, 2f, 7f)
            withSave {
                translate(61f, -3f)
                rotate(-15f)
                drawRoundRect(-8f, -30f, 10f, 30f, 5f, 5f, ink(0xff20344e.toInt()))
                drawLine(8f, -26f, 8f, 25f, ink(tint, 2f))
            }
            drawRoundRect(65f, 20f, 116f, 32f, 5f, 5f, ink(0xff20344e.toInt()))
            drawLine(70f, 21f, 112f, 21f, ink(tint, 2f))
        }
        val position = row.value
        val out = withdrawal.value
        repeat(ROWS) { index ->
            withSave {
                translate(-76f, FIRST_Y + index * PITCH)
                drawRoundRect(-42f, -3.55f, 42f, 3.55f, 2f, 2f,
                    ink(dark).apply { if (!contrast) shader = plate })
                val attached = out < .2f && index <= position.roundToInt()
                drawLine(-40f, -3f, 40f, -3f, ink(if (attached) tint else steel, 1f))
                if (attached) drawLine(-37f, 0f, -29f, 0f, ink(tint, 2f))
                drawCircle(0f, 0f, 2.75f, ink(steel))
                drawCircle(0f, 0f, 2f, ink(dark))
            }
        }
        // Side cutaway. The pin passes through the chosen plate into the central stem.
        withSave {
            translate(-76f + 46f * out, FIRST_Y + position * PITCH)
            drawRoundRect(-1f, -3f, 48f, 3f, 2f, 2f, ink(dark))
            drawRoundRect(0f, -2f, 48f, 2f, 2f, 2f, ink(amber))
            drawLine(2f, -1f, 47f, -1f, ink(0xffffeb9b.toInt(), 1f))
            drawRoundRect(44f, -6f, 62f, 6f, 3f, 3f, ink(dark))
            drawRoundRect(45f, -5f, 61f, 5f, 3f, 3f, ink(amber))
            for (x in 49..57 step 4) drawLine(x.toFloat(), -3f, x.toFloat(), 3f, ink(0xff8a460c.toInt(), 1.4f))
        }
    }
}
