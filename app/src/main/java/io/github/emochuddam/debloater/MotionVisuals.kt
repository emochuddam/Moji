package io.github.emochuddam.debloater

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

internal const val SCAN_STEP_COUNT = 9
internal fun scanPercent(steps: Int?): Int = (steps ?: 0) * 100 / SCAN_STEP_COUNT

@Composable
private fun visibleMotion(enabled: Boolean): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsState()
    return enabled && state.isAtLeast(Lifecycle.State.RESUMED) && android.animation.ValueAnimator.areAnimatorsEnabled()
}

@Composable
private fun sweep(enabled: Boolean, duration: Int, rest: Long = 0): Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val owner = LocalLifecycleOwner.current
    val phase = remember { Animatable(0f) }
    val running = visibleMotion(enabled)
    LaunchedEffect(owner, running) {
        phase.snapTo(0f)
        if (running) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    delay(1000)
                    continue
                }
                phase.animateTo(1f, tween(duration, easing = LinearEasing))
                if (rest > 0) delay(rest)
                phase.snapTo(0f)
                // Avoid a tight loop if the system changes its duration scale to zero.
                withFrameNanos { }
            }
        }
    }
    return phase
}

@Composable
internal fun ScanWater(steps: Int?, motion: Boolean, modifier: Modifier = Modifier) {
    val progress = (steps ?: 0) / SCAN_STEP_COUNT.toFloat()
    val scanning = steps != null && steps < SCAN_STEP_COUNT
    val complete = steps == SCAN_STEP_COUNT
    val state = when {
        scanning -> "SCANNING"
        complete -> "COMPLETE"
        else -> "READY"
    }
    val percent = scanPercent(steps)
    val animated = visibleMotion(motion)
    val level = if (animated) animateFloatAsState(progress, tween(360), label = "Scan water level")
        else rememberUpdatedState(progress)
    val wave = sweep(motion && scanning, 2400)
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.clearAndSetSemantics { contentDescription = "$state, $percent percent" },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * .45f
            val fill = if (animated) level.value else progress
            val bounds = Rect(center.x - r, center.y - r, center.x + r, center.y + r)
            val circle = Path().apply { addOval(bounds) }
            if (complete) drawCircle(Brush.radialGradient(
                listOf(Color(0x667965EF), Color.Transparent), center, r * 1.12f), r * 1.12f)
            drawCircle(Color(0xFF211938), r)
            clipPath(circle) {
                if (fill > 0f) {
                    val angle = wave.value * (2f * PI.toFloat())
                    val surface = bounds.bottom - bounds.height * fill
                    val amplitude = r * .10f * minOf(1f, fill * 8f, (1f - fill) * 8f)
                    repeat(2) { layer ->
                        val path = Path()
                        for (i in 0..32) {
                            val x = bounds.left + bounds.width * i / 32f
                            val y = surface + amplitude * sin(i / 32f * 2f * PI.toFloat() +
                                if (layer == 0) angle else -angle + 1.7f)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.lineTo(bounds.right, bounds.bottom)
                        path.lineTo(bounds.left, bounds.bottom)
                        path.close()
                        val colors = if (layer == 0) listOf(Color(0xFF8568DF), Color(0xFF654FDB))
                            else listOf(Color(0xFF6748BB), Color(0xFF3D51A3))
                        drawPath(path, Brush.verticalGradient(colors, bounds.top, bounds.bottom))
                    }
                    if (scanning && fill > .15f) repeat(4) { i ->
                        val drift = (wave.value + i * .24f) % 1f
                        val x = bounds.left + bounds.width * (.22f + i * .18f)
                        val y = bounds.bottom - drift * (bounds.bottom - surface - r * .09f)
                        drawCircle(Color.White.copy(alpha = .24f * sin(drift * PI.toFloat())), r * (.025f + i * .006f), Offset(x, y))
                    }
                }
            }
            drawCircle(if (complete) Color(0xFFC6B7FF) else accent.copy(alpha = .65f), r, style = Stroke(1.5.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$percent%", color = Color.White, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, maxLines = 1)
            Text(state, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
internal fun PhoneIllustration(motion: Boolean) {
    val glare = sweep(motion, 1000, rest = 3000)
    Canvas(Modifier.size(60.dp, 82.dp)) {
        drawRoundRect(Color(0xFF332445), Offset(size.width * .15f, 0f), Size(size.width * .7f, size.height), CornerRadius(12f))
        val screen = Offset(size.width * .19f, size.height * .032f)
        val screenSize = Size(size.width * .62f, size.height * .94f)
        val corner = CornerRadius(9f)
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF0DBFF), Color(0xFF9675DD))), screen, screenSize, corner)
        val phase = glare.value
        if (phase > 0f && phase < 1f) {
            val diagonal = Offset(screen.x + screenSize.width * phase, screen.y + screenSize.height * phase)
            val span = Offset(size.width * .23f, size.height * .23f)
            val clip = Path().apply { addRoundRect(RoundRect(Rect(screen, screenSize), corner)) }
            clipPath(clip) {
                drawRect(Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = .30f * sin(phase * PI.toFloat())), Color.Transparent),
                    diagonal - span, diagonal + span
                ))
            }
        }
        drawCircle(Color(0xFF332445), 3f, Offset(size.width / 2, size.height * .09f))
    }
}
