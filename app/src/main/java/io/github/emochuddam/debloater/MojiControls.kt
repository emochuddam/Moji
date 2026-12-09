package io.github.emochuddam.debloater

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun RiskCards(selected: Int, root: Boolean, motion: Boolean, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val animated = motion && ValueAnimator.areAnimatorsEnabled()
    Row(Modifier.fillMaxWidth().selectableGroup().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Low", "Medium", "High").forEachIndexed { index, label ->
            val enabled = index != 2 || root
            val picked = selected == index && enabled
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val target = if (pressed) .94f else if (picked) 1f else .98f
            val zoom by animateFloatAsState(if (animated) target else 1f, spring(dampingRatio = .62f), label = "Risk card scale")
            val edge by animateColorAsState(if (picked) colors.primary else colors.outlineVariant, label = "Risk card border")
            val fill by animateColorAsState(if (picked) colors.secondaryContainer else colors.surface, label = "Risk card fill")
            val shape = RoundedCornerShape(20.dp)
            Surface(
                modifier = Modifier.weight(1f).heightIn(min = 128.dp)
                    .graphicsLayer { scaleX = if (animated) zoom else 1f; scaleY = scaleX }
                    .clip(shape)
                    .border(if (picked) 2.dp else 1.dp, if (animated) edge else if (picked) colors.primary else colors.outlineVariant, shape)
                    .selectable(picked, interaction, null, enabled = enabled, role = Role.Tab) { onSelect(index) },
                shape = shape,
                color = if (animated) fill else if (picked) colors.secondaryContainer else colors.surface
            ) {
                Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Shield(index, enabled)
                    Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                        color = colors.onSurface.copy(alpha = if (enabled) 1f else .68f))
                    if (!enabled) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.semantics { contentDescription = "Root required" }) {
                        Canvas(Modifier.size(12.dp)) {
                            val stroke = Stroke(size.width * .12f, cap = StrokeCap.Round)
                            drawArc(colors.onSurface, 180f, 180f, false,
                                Offset(size.width * .30f, size.height * .12f), Size(size.width * .4f, size.height * .5f), style = stroke)
                            drawRoundRect(colors.onSurface, Offset(size.width * .2f, size.height * .46f),
                                Size(size.width * .6f, size.height * .48f), CornerRadius(2f), style = stroke)
                        }
                        Text("Locked", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun Shield(index: Int, enabled: Boolean) {
    Canvas(Modifier.size(32.dp)) {
        val u = size.width / 32f
        fun point(x: Float, y: Float) = Offset(x * u, y * u)
        val shape = Path().apply {
            moveTo(16 * u, 2 * u); quadraticTo(21 * u, 6 * u, 28 * u, 7 * u)
            lineTo(28 * u, 15 * u); cubicTo(28 * u, 22 * u, 22 * u, 27 * u, 16 * u, 30 * u)
            cubicTo(10 * u, 27 * u, 4 * u, 22 * u, 4 * u, 15 * u)
            lineTo(4 * u, 7 * u); quadraticTo(11 * u, 6 * u, 16 * u, 2 * u); close()
        }
        val shield = when (index) { 0 -> Color(0xFF25734E); 1 -> Color(0xFF905400); else -> Color(0xFFAD3D52) }
        drawPath(shape, shield.copy(alpha = if (enabled) 1f else .58f))
        fun mark(x: Float, y: Float, endX: Float, endY: Float) =
            drawLine(Color.White, point(x, y), point(endX, endY), 2.4f * u, StrokeCap.Round)
        when (index) {
            0 -> { mark(10f, 16f, 14f, 20f); mark(14f, 20f, 22f, 12f) }
            1 -> { mark(16f, 10f, 16f, 17f); drawCircle(Color.White, 1.3f * u, point(16f, 22f)) }
            else -> { mark(12f, 12f, 20f, 20f); mark(20f, 12f, 12f, 20f) }
        }
    }
}

@Composable
internal fun MojiNavigation(labels: List<String>, selected: Int, motion: Boolean, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val animated = motion && ValueAnimator.areAnimatorsEnabled()
    NavigationBar(containerColor = colors.surface) {
        labels.forEachIndexed { index, label ->
            val picked = selected == index
            val scale by animateFloatAsState(if (picked && animated) 1.10f else 1f,
                spring(dampingRatio = .48f, stiffness = 510f), label = "Navigation icon bounce")
            val targetColor = if (picked) colors.primary else colors.onSurfaceVariant
            val tint by animateColorAsState(targetColor, label = "Navigation icon tint")
            NavigationBarItem(picked, { onSelect(index) }, icon = {
                NavigationGlyph(index, if (animated) tint else targetColor,
                    Modifier.size(26.dp).graphicsLayer {
                        scaleX = if (animated) scale else 1f
                        scaleY = scaleX
                    })
            }, label = { Text(label, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(indicatorColor = colors.secondaryContainer,
                    selectedTextColor = colors.onSurface, unselectedTextColor = colors.onSurfaceVariant))
        }
    }
}

@Composable
private fun NavigationGlyph(index: Int, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val u = size.width / 26f
        val outline = Stroke(1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun pt(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x: Float, y: Float, ex: Float, ey: Float) =
            drawLine(color, pt(x, y), pt(ex, ey), outline.width, StrokeCap.Round)
        fun rounded(x: Float, y: Float, w: Float, h: Float, r: Float) =
            drawRoundRect(color, pt(x, y), Size(w * u, h * u), CornerRadius(r * u), style = outline)
        when (index) {
            0 -> for (x in listOf(3f, 15f)) for (y in listOf(3f, 15f)) rounded(x, y, 8f, 8f, 2f)
            1 -> { rounded(6.5f, 2.5f, 13f, 21f, 3f); line(11f, 6f, 15f, 6f); line(11f, 20.5f, 15f, 20.5f) }
            2 -> {
                rounded(3f, 6f, 18f, 16f, 3f)
                line(3.5f, 11f, 10f, 11f); line(8f, 6f, 8f, 11f)
                val arrow = Path().apply {
                    moveTo(12f * u, 19f * u)
                    cubicTo(17f * u, 19f * u, 20f * u, 15f * u, 17f * u, 13f * u)
                    quadraticTo(15.5f * u, 12f * u, 12f * u, 12.5f * u)
                }
                drawPath(arrow, color, style = outline)
                line(12f, 12.5f, 14f, 10.5f); line(12f, 12.5f, 14f, 14.5f)
            }
            else -> {
                val gear = Path()
                for (i in 0 until 48) {
                    val angle = i * Math.PI.toFloat() / 24f
                    val radius = if (i % 6 in 1..3) 10.5f else 8.3f
                    val p = pt(13f + radius * cos(angle), 13f + radius * sin(angle))
                    if (i == 0) gear.moveTo(p.x, p.y) else gear.lineTo(p.x, p.y)
                }
                gear.close()
                drawPath(gear, color, style = outline)
                drawCircle(color, 3.3f * u, pt(13f, 13f), style = outline)
            }
        }
    }
}
