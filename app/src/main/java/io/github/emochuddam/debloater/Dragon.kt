package io.github.emochuddam.debloater

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.sin

@Composable
internal fun Dragon(modifier: Modifier, motion: Boolean, busy: String, connected: Boolean, selected: Int, coffee: Boolean = false) {
    var time by remember { mutableFloatStateOf(0f) }
    var touched by remember { mutableFloatStateOf(-10f) }
    var glance by remember { mutableFloatStateOf(0f) }
    val animated = motion && ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(animated) {
        if (!animated) { time = 0f; return@LaunchedEffect }
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1_000_000_000f }
    }
    Canvas(modifier.semantics { contentDescription = if (coffee) "Lavender dragon with a cup of coffee" else "Lavender baby dragon" }.pointerInput(Unit) {
        detectTapGestures { point ->
            glance = (point.x / size.width - 0.5f) * 8f
            touched = time
        }
    }) {
        val t = time
        val touch = animated && t - touched < 1.5f
        val active = touch || selected > 1 || busy == "Connecting"
        val pace = if (active) 7f else 2.2f
        val phase = if (animated) t * pace else 0f
        val purple = Color(0xFFBEA0F3)
        val deep = Color(0xFF9A73D6)
        val light = Color(0xFFEAD6FF)
        val pink = Color(0xFFF2A8CB)
        val eye = Color(0xFF30204E)
        val cream = Color(0xFFFFEDC4)
        scale(size.width / 150f, size.height / 150f, Offset.Zero) {
            fun oval(color: Color, x: Float, y: Float, w: Float, h: Float) =
                drawOval(color, topLeft = Offset(x, y), size = Size(w, h))
            oval(Color(0x248D62C3), 27f, 129f, 103f, 11f)
            val bob = if (active) -5f * (1f + sin(phase)) else 2.5f * sin(phase)
            translate(top = bob) {
                val tail = Path().apply {
                    moveTo(83f, 112f)
                    cubicTo(116f, 137f, 142f, 111f + 7 * sin(phase + 0.9f), 126f, 96f + 7 * sin(phase + 0.9f))
                    cubicTo(147f, 109f, 143f, 144f, 101f, 128f)
                    close()
                }
                drawPath(tail, deep)
                for (side in listOf(-1, 1)) {
                    val root = Offset(76f + side * 17, 99f)
                    rotate(side * (if (connected) 3f else 15f) + side * (if (active) 19f else 7f) * sin(phase + side * .65f), root) {
                        val wing = Path().apply {
                            moveTo(root.x, root.y)
                            quadraticTo(root.x + side * 18, 60f, root.x + side * 46, 73f)
                            quadraticTo(root.x + side * 30, 84f, root.x + side * 37, 103f)
                            quadraticTo(root.x + side * 20, 92f, root.x + side * 16, 113f)
                            close()
                        }
                        drawPath(wing, deep)
                        scale(.78f, .77f, root) { drawPath(wing, pink) }
                    }
                }
                oval(purple, 48f, 79f, 57f, 50f)
                oval(light, 59f, 91f, 34f, 33f)
                for (side in listOf(-1, 1)) {
                    val x = 76f + side * 21
                    rotate(side * sin(phase + side) * (if (active) 19f else 6f), Offset(x, 112f)) {
                        oval(deep, x - 11, 115f, 22f, 16f)
                        for (toe in -1..1) drawCircle(light, 1.6f, Offset(x + toe * 4f, 126f))
                    }
                    val arm = Offset(76f + side * 20f, 94f)
                    rotate(side * sin(phase + side * .8f) * (if (active) 45f else 14f), arm) {
                        drawLine(deep, arm, Offset(arm.x + side * 10f, 108f), strokeWidth = 9f, cap = StrokeCap.Round)
                        drawCircle(purple, 6f, Offset(arm.x + side * 10f, 108f))
                    }
                }
                rotate(sin(phase * .63f) * (if (busy == "Scanning") 8f else 3f) + if (touch) glance else 0f, Offset(76f, 72f)) {
                    for (side in listOf(-1, 1)) {
                        val x = 76f + side * 28
                        rotate(side * (if (connected) -6f else 12f) + side * 7f * sin(phase + side), Offset(x, 48f)) {
                            oval(deep, x - 10, 34f, 20f, 22f)
                            oval(pink, x - 6, 39f, 12f, 13f)
                        }
                        drawPath(Path().apply {
                            moveTo(x - 8, 38f)
                            quadraticTo(x - 9, 13f, x - side * 4, 13f)
                            quadraticTo(x + 9, 21f, x + 8, 37f)
                            close()
                        }, cream)
                    }
                    drawOval(Brush.verticalGradient(listOf(light, purple), 22f, 94f), Offset(39f, 25f), Size(74f, 67f))
                    for (side in listOf(-1, 1)) {
                        val x = 76f + side * 15f
                        val blink = animated && ((t + side * .025f) % 4.9f) < .12f
                        val pupil = if (touch) glance else (if (busy == "Scanning") 4f else 1.5f) * sin(phase * .9f)
                        drawLine(deep, Offset(x - 5f, 43f + side * sin(phase)), Offset(x + 5f, 42f), 2.3f, StrokeCap.Round)
                        if (blink) drawLine(eye, Offset(x - 8f, 58f), Offset(x + 8f, 58f), 2.5f, StrokeCap.Round)
                        else {
                            oval(eye, x - 11f, 47f, 22f, 25f)
                            oval(Color(0xFF7455A4), x - 7f + pupil, 55f, 14f, 15f)
                            drawCircle(Color.White, 4.3f, Offset(x - 3f + pupil, 54f))
                            drawCircle(light, 1.8f, Offset(x + 4f + pupil, 64f))
                        }
                        oval(pink, x + side * 9f - 5f, 72f, 10f, 5.5f)
                    }
                    val mouthHeight = if (touch || selected > 0) 10f else 6f
                    oval(eye, 69f, 74f, 14f, mouthHeight)
                    oval(pink, 73f, 76f + mouthHeight * .35f, 7f, mouthHeight * .38f)
                    oval(Color.White, 71f, 74f, 3f, 3f)
                    oval(Color.White, 78f, 74f, 3f, 3f)
                }
                if (coffee) {
                    drawCircle(cream, 8f, Offset(94f, 111f), style = Stroke(3f))
                    drawRoundRect(cream, Offset(63f, 101f), Size(28f, 24f), CornerRadius(6f))
                    oval(Color(0xFF81503D), 65f, 100f, 24f, 7f)
                    for (index in 0..1) {
                        val x = 73f + index * 8f
                        val sway = sin(phase + index) * 2f
                        drawPath(Path().apply {
                            moveTo(x, 98f)
                            quadraticTo(x + 5f + sway, 94f, x + sway, 89f)
                        }, Color(0xFFFAE7D7), style = Stroke(2f, cap = StrokeCap.Round))
                    }
                }
            }
        }
    }
}
