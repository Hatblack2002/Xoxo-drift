package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.TrackDefinition
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XoxoCoralRed
import com.example.ui.theme.XoxoCyan
import com.example.ui.theme.XoxoOrange
import com.example.ui.theme.XoxoOrangeBright
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Slanted motorsport chamfer shape matching the reference buttons & cards. */
fun chamferShape(cutPx: Float = 16f) = GenericShape { size, _ ->
    val c = cutPx.coerceAtMost(size.minDimension * 0.35f)
    moveTo(c, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - c, size.height)
    lineTo(0f, size.height)
    close()
}

/**
 * Custom vector XOXO STUDIO™ brand lockup (angular blazing-orange 'X' + bold slanted wordmark)
 * modeled directly after the user's visual reference.
 */
@Composable
fun XoxoStudioLogo(
    modifier: Modifier = Modifier,
    markSize: Dp = 32.dp,
    showBadgeBg: Boolean = false
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(modifier = Modifier.size(markSize)) {
                val w = size.width
                val h = size.height
                val grad = Brush.linearGradient(
                    listOf(Color(0xFFFFB700), XoxoOrange, Color(0xFFE63E00)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
                // Main aggressive angled X stroke (upper-left to lower-right)
                val p1 = Path().apply {
                    moveTo(w * 0.06f, h * 0.14f)
                    lineTo(w * 0.30f, h * 0.14f)
                    lineTo(w * 0.94f, h * 0.86f)
                    lineTo(w * 0.70f, h * 0.86f)
                    close()
                }
                // Cross stroke (lower-left to upper-right)
                val p2 = Path().apply {
                    moveTo(w * 0.06f, h * 0.86f)
                    lineTo(w * 0.30f, h * 0.86f)
                    lineTo(w * 0.94f, h * 0.14f)
                    lineTo(w * 0.70f, h * 0.14f)
                    close()
                }
                drawPath(p1, brush = grad)
                drawPath(p2, brush = grad)
                // Sharp center slash highlight
                drawLine(
                    color = Color(0xFFFFE59A),
                    start = Offset(w * 0.16f, h * 0.17f),
                    end = Offset(w * 0.46f, h * 0.50f),
                    strokeWidth = w * 0.045f,
                    cap = StrokeCap.Round
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy((-3).dp)) {
                Text(
                    text = "XOXO",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = (markSize.value * 0.56f).sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.6.sp
                    ),
                    color = Color.White
                )
                Text(
                    text = "STUDIO™",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = (markSize.value * 0.28f).sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 2.2.sp
                    ),
                    color = Color(0xFFE6ECF5)
                )
            }
        }
    }

    if (showBadgeBg) {
        Box(
            modifier = Modifier
                .clip(chamferShape(20f))
                .background(ObsidianBg.copy(alpha = 0.88f))
                .border(1.5.dp, XoxoOrange, chamferShape(20f))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            content()
        }
    } else {
        content()
    }
}

/**
 * 6-segment slanted glowing amber-orange bar matching the reference Garage stats widget.
 */
@Composable
fun SegmentedStatBar(
    label: String,
    value: Float,
    totalSegments: Int = 6,
    activeColor: Color = XoxoOrange,
    modifier: Modifier = Modifier
) {
    val anim by animateFloatAsState(targetValue = value.coerceIn(0f, 1f), animationSpec = spring(), label = "seg")
    val filledExact = anim * totalSegments
    val filledCount = ceil(filledExact.toDouble() - 0.15).toInt().coerceIn(0, totalSegments)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                letterSpacing = 0.8.sp
            ),
            color = TextSecondary,
            maxLines = 1
        )
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 0 until totalSegments) {
                val filled = i < filledCount
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(8.dp)
                        .clip(chamferShape(3f))
                        .background(
                            if (filled) {
                                Brush.horizontalGradient(listOf(XoxoOrange, XoxoOrangeBright))
                            } else {
                                Brush.horizontalGradient(listOf(Color(0x55394252), Color(0x552B3340)))
                            }
                        )
                )
            }
        }
    }
}

/**
 * Sleek tinted vector coupe thumbnail representing each real metallic clearcoat CarSpec inside
 * the bottom Garage carousel (zero placeholder grey boxes or fake stock photos).
 */
@Composable
fun CarSilhouetteThumbnail(
    paintColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Floor contact shadow glow
        drawOval(
            color = accentColor.copy(alpha = 0.25f),
            topLeft = Offset(w * 0.08f, h * 0.72f),
            size = Size(w * 0.84f, h * 0.18f)
        )
        // Lower sculpted body profile (sleek mid-engine supercar silhouette)
        val body = Path().apply {
            moveTo(w * 0.08f, h * 0.68f)
            lineTo(w * 0.14f, h * 0.48f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.56f, h * 0.26f)
            lineTo(w * 0.76f, h * 0.30f)
            lineTo(w * 0.89f, h * 0.46f)
            lineTo(w * 0.93f, h * 0.66f)
            close()
        }
        drawPath(
            body,
            brush = Brush.verticalGradient(
                listOf(paintColor.copy(alpha = 1f), Color(paintColor.red * 0.45f, paintColor.green * 0.45f, paintColor.blue * 0.45f, 1f))
            )
        )
        drawPath(body, color = Color.White.copy(alpha = 0.35f), style = Stroke(width = 1.4f))
        // Tinted canopy glass
        val glass = Path().apply {
            moveTo(w * 0.36f, h * 0.40f)
            lineTo(w * 0.55f, h * 0.29f)
            lineTo(w * 0.72f, h * 0.32f)
            lineTo(w * 0.74f, h * 0.43f)
            close()
        }
        drawPath(glass, color = Color(0xFF0A101A))
        // Headlight blade + rear wing
        drawLine(
            color = Color(0xFFD6F3FF),
            start = Offset(w * 0.15f, h * 0.52f),
            end = Offset(w * 0.27f, h * 0.49f),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = accentColor,
            start = Offset(w * 0.82f, h * 0.27f),
            end = Offset(w * 0.92f, h * 0.27f),
            strokeWidth = 2.5f,
            cap = StrokeCap.Round
        )
        // Alloy wheels
        listOf(w * 0.28f, w * 0.74f).forEach { wx ->
            drawCircle(color = Color(0xFF0B0D12), radius = h * 0.15f, center = Offset(wx, h * 0.69f))
            drawCircle(color = Color(0xFFAAB4C4), radius = h * 0.085f, center = Offset(wx, h * 0.69f), style = Stroke(width = 2.2f))
        }
    }
}

/**
 * Real-time vector circuit minimap driven by TrackDefinition.centerlinePoints and live car positions.
 */
@Composable
fun TrackMinimap(
    playerX: Float,
    playerZ: Float,
    playerYawRad: Float,
    rivalPositions: List<Pair<Float, Float>>,
    modifier: Modifier = Modifier
) {
    val pts = TrackDefinition.centerlinePoints
    val minX = -TrackDefinition.HALF_X - 6f
    val maxX = TrackDefinition.HALF_X + 6f
    val minZ = -TrackDefinition.HALF_Z - 6f
    val maxZ = TrackDefinition.HALF_Z + 6f

    Canvas(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(ObsidianBg.copy(alpha = 0.56f))
            .border(1.dp, Color(0x33FFFFFF), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .padding(8.dp)
    ) {
        val spanX = maxX - minX
        val spanZ = maxZ - minZ
        val scale = minOf(size.width / spanX, size.height / spanZ)
        val ox = (size.width - spanX * scale) * 0.5f
        val oz = (size.height - spanZ * scale) * 0.5f
        fun map(x: Float, z: Float) = Offset(ox + (x - minX) * scale, oz + (z - minZ) * scale)

        val loop = Path().apply {
            pts.forEachIndexed { idx, v ->
                val p = map(v.x, v.z)
                if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(loop, color = Color(0x55000000), style = Stroke(width = 10f, join = StrokeJoin.Round))
        drawPath(loop, color = Color(0xFFDDE7F5), style = Stroke(width = 4.5f, join = StrokeJoin.Round))

        // Start/finish cyan tick at (48, 0)
        val st = map(TrackDefinition.HALF_X, 0f)
        drawLine(XoxoCyan, Offset(st.x - 5f, st.y), Offset(st.x + 5f, st.y), strokeWidth = 3.2f)

        // Rival dots
        rivalPositions.forEach { (rx, rz) ->
            val rp = map(rx, rz)
            drawCircle(color = XoxoCyan, radius = 4.2f, center = rp)
            drawCircle(color = Color.White, radius = 4.2f, center = rp, style = Stroke(width = 1.2f))
        }

        // Player directional arrow
        val pp = map(playerX, playerZ)
        val deg = Math.toDegrees(playerYawRad.toDouble()).toFloat()
        rotate(degrees = 180f - deg, pivot = pp) {
            val arrow = Path().apply {
                moveTo(pp.x, pp.y - 6.5f)
                lineTo(pp.x + 5f, pp.y + 5f)
                lineTo(pp.x, pp.y + 2.2f)
                lineTo(pp.x - 5f, pp.y + 5f)
                close()
            }
            drawPath(arrow, color = XoxoCoralRed)
            drawPath(arrow, color = Color.White, style = Stroke(width = 1.2f))
        }
    }
}

/**
 * Translucent ribbed metal automotive pedal (Brake or Gas) matching the reference Race HUD.
 */
@Composable
fun MetalPedalGraphic(
    isGas: Boolean,
    isPressed: Boolean,
    modifier: Modifier = Modifier
) {
    val strokeCol = when {
        isPressed && isGas -> XoxoOrangeBright
        isPressed -> XoxoCoralRed
        else -> Color(0xCCFFFFFF)
    }
    val fillCol = when {
        isPressed && isGas -> XoxoOrange.copy(alpha = 0.55f)
        isPressed -> XoxoCoralRed.copy(alpha = 0.55f)
        else -> ObsidianBg.copy(alpha = 0.42f)
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = fillCol,
            topLeft = Offset(2f, 2f),
            size = Size(w - 4f, h - 4f),
            cornerRadius = CornerRadius(14f, 14f)
        )
        drawRoundRect(
            color = strokeCol,
            topLeft = Offset(2f, 2f),
            size = Size(w - 4f, h - 4f),
            cornerRadius = CornerRadius(14f, 14f),
            style = Stroke(width = if (isPressed) 4f else 2.6f)
        )
        // Metallic grip grooves
        val grooveCount = if (isGas) 6 else 4
        for (i in 0 until grooveCount) {
            val fy = h * (0.18f + (i.toFloat() / (grooveCount - 1).coerceAtLeast(1)) * 0.64f)
            drawRoundRect(
                color = strokeCol.copy(alpha = if (isPressed) 0.95f else 0.72f),
                topLeft = Offset(w * 0.22f, fy - 3f),
                size = Size(w * 0.56f, 6f),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }
    }
}

/** Crisp glowing Nitro bottle icon for the circular radial boost button. */
@Composable
fun NitroBottleIcon(
    tint: Color = XoxoCyan,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        rotate(degrees = 28f, pivot = Offset(w * 0.5f, h * 0.5f)) {
            // Bottle cap / valve
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.40f, h * 0.12f),
                size = Size(w * 0.20f, h * 0.14f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            // Bottle body
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.30f, h * 0.26f),
                size = Size(w * 0.40f, h * 0.58f),
                cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
            )
            // Specular highlight stripe
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(w * 0.40f, h * 0.34f),
                end = Offset(w * 0.40f, h * 0.74f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
    }
}
