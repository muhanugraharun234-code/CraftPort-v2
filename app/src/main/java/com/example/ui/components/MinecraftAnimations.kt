package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class VoxelMote(
    val xFraction: Float,
    val yOffset: Float,
    val speed: Float,
    val sizeDp: Float,
    val driftAmplitude: Float,
    val phase: Float,
    val colorIndex: Int,
    val isHollow: Boolean
)

/**
 * Ambient drifting pixel & voxel motes inspired by Minecraft XP orbs, emerald shards,
 * and enchantment table sparkles. Runs smoothly in both Dark & Light themes.
 */
@Composable
fun VoxelAmbientBackground(
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val motes = remember {
        listOf(
            VoxelMote(0.08f, 0.15f, 1.0f, 7f, 12f, 0.2f, 0, false),
            VoxelMote(0.18f, 0.68f, 1.3f, 5f, 9f, 1.4f, 2, true),
            VoxelMote(0.28f, 0.35f, 0.85f, 9f, 14f, 2.1f, 1, false),
            VoxelMote(0.42f, 0.82f, 1.15f, 6f, 11f, 3.0f, 0, true),
            VoxelMote(0.55f, 0.22f, 0.95f, 8f, 13f, 0.9f, 2, false),
            VoxelMote(0.67f, 0.58f, 1.25f, 5f, 8f, 4.1f, 1, true),
            VoxelMote(0.79f, 0.12f, 1.05f, 7f, 10f, 2.7f, 0, false),
            VoxelMote(0.88f, 0.74f, 0.9f, 10f, 15f, 5.0f, 2, true),
            VoxelMote(0.94f, 0.44f, 1.2f, 6f, 9f, 1.8f, 1, false),
            VoxelMote(0.34f, 0.92f, 1.1f, 5f, 10f, 3.7f, 2, false),
            VoxelMote(0.73f, 0.88f, 0.8f, 8f, 12f, 4.8f, 0, true)
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "voxel_ambient_bg")
    val tick by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_tick"
    )

    val alphaScale = if (isDarkTheme) 0.24f else 0.16f

    Canvas(modifier = modifier.fillMaxSize()) {
        val colors = listOf(primaryColor, secondaryColor, tertiaryColor)
        motes.forEach { mote ->
            val progress = (mote.yOffset - tick * mote.speed).let { raw ->
                val wrapped = raw % 1f
                if (wrapped < 0f) wrapped + 1f else wrapped
            }
            val y = progress * (size.height + 40.dp.toPx()) - 20.dp.toPx()
            val sway = sin((tick * 2f * PI + mote.phase).toDouble()).toFloat() * mote.driftAmplitude.dp.toPx()
            val x = (mote.xFraction * size.width) + sway
            val squarePx = mote.sizeDp.dp.toPx()

            val edgeFade = sin(progress * PI).toFloat().coerceIn(0f, 1f)
            val color = colors[mote.colorIndex % colors.size].copy(alpha = alphaScale * edgeFade)

            if (mote.isHollow) {
                drawRect(
                    color = color,
                    topLeft = Offset(x, y),
                    size = Size(squarePx, squarePx),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            } else {
                drawRect(
                    color = color,
                    topLeft = Offset(x, y),
                    size = Size(squarePx, squarePx)
                )
            }
        }
    }
}

/**
 * Floating isometric Minecraft-style ore/portal voxel cube with rising enchantment pixels
 * and animated highlight sheen.
 */
@Composable
fun FloatingIsometricBlockCanvas(
    topColor: Color,
    leftColor: Color,
    rightColor: Color,
    sparkleColor: Color,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "isometric_cube")
    val bobPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cube_bob"
    )
    val shimmer by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cube_shimmer"
    )
    val particleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cube_particles"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val unit = size.minDimension * 0.30f
        val bobY = if (isActive) sin(bobPhase.toDouble()).toFloat() * (size.minDimension * 0.055f) else 0f
        val center = Offset(w / 2f, h * 0.54f + bobY)

        val dx = unit * cos(PI / 6.0).toFloat()
        val dy = unit * sin(PI / 6.0).toFloat()

        // Ground shadow shrinks as cube floats higher
        val shadowScale = 1f - ((bobY / (size.minDimension * 0.06f)) * 0.12f)
        drawOval(
            color = Color.Black.copy(alpha = 0.22f),
            topLeft = Offset(
                center.x - (dx * 0.85f * shadowScale),
                h * 0.86f
            ),
            size = Size(dx * 1.7f * shadowScale, dy * 0.65f * shadowScale)
        )

        // Isometric vertices
        val pCenter = center
        val pTop = Offset(center.x, center.y - unit)
        val pTopLeft = Offset(center.x - dx, center.y - dy)
        val pTopRight = Offset(center.x + dx, center.y - dy)
        val pBottomLeft = Offset(center.x - dx, center.y + dy)
        val pBottomRight = Offset(center.x + dx, center.y + dy)
        val pBottom = Offset(center.x, center.y + unit)

        // Top face
        val topPath = Path().apply {
            moveTo(pTop.x, pTop.y)
            lineTo(pTopRight.x, pTopRight.y)
            lineTo(pCenter.x, pCenter.y)
            lineTo(pTopLeft.x, pTopLeft.y)
            close()
        }
        drawPath(path = topPath, color = topColor)

        // Enchanted diagonal sheen across top face
        val sheenAlpha = 0.12f + (shimmer * 0.24f)
        drawPath(
            path = topPath,
            color = sparkleColor.copy(alpha = sheenAlpha)
        )

        // Left face
        val leftPath = Path().apply {
            moveTo(pTopLeft.x, pTopLeft.y)
            lineTo(pCenter.x, pCenter.y)
            lineTo(pBottom.x, pBottom.y)
            lineTo(pBottomLeft.x, pBottomLeft.y)
            close()
        }
        drawPath(path = leftPath, color = leftColor)

        // Right face
        val rightPath = Path().apply {
            moveTo(pCenter.x, pCenter.y)
            lineTo(pTopRight.x, pTopRight.y)
            lineTo(pBottomRight.x, pBottomRight.y)
            lineTo(pBottom.x, pBottom.y)
            close()
        }
        drawPath(path = rightPath, color = rightColor)

        // Pixel ore veins on left and right faces
        val pixelSize = unit * 0.16f
        val oreGlow = sparkleColor.copy(alpha = 0.60f + shimmer * 0.35f)
        drawRect(
            color = oreGlow,
            topLeft = Offset(center.x - dx * 0.62f, center.y + dy * 0.05f),
            size = Size(pixelSize, pixelSize)
        )
        drawRect(
            color = oreGlow,
            topLeft = Offset(center.x - dx * 0.42f, center.y + dy * 0.34f),
            size = Size(pixelSize * 0.85f, pixelSize * 0.85f)
        )
        drawRect(
            color = oreGlow,
            topLeft = Offset(center.x + dx * 0.36f, center.y + dy * 0.12f),
            size = Size(pixelSize, pixelSize)
        )
        drawRect(
            color = oreGlow,
            topLeft = Offset(center.x + dx * 0.56f, center.y - dy * 0.06f),
            size = Size(pixelSize * 0.8f, pixelSize * 0.8f)
        )

        // Crisp isometric outline
        val strokeWidth = 1.4.dp.toPx()
        val edgeColor = Color.White.copy(alpha = 0.25f)
        drawPath(topPath, color = edgeColor, style = Stroke(width = strokeWidth))
        drawPath(leftPath, color = edgeColor.copy(alpha = 0.15f), style = Stroke(width = strokeWidth))
        drawPath(rightPath, color = edgeColor.copy(alpha = 0.15f), style = Stroke(width = strokeWidth))

        // Rising enchantment pixel particles above the block
        if (isActive) {
            for (i in 0 until 5) {
                val offsetP = (particleProgress + i * 0.2f) % 1f
                val px = center.x + sin((offsetP * 4f + i * 1.4f).toDouble()).toFloat() * (dx * 0.75f)
                val py = (center.y - unit * 0.7f) - offsetP * (unit * 1.15f)
                val pAlpha = sin(offsetP * PI).toFloat().coerceIn(0f, 1f) * 0.9f
                val pSize = (3f + (i % 2) * 1.5f).dp.toPx()
                drawRect(
                    color = sparkleColor.copy(alpha = pAlpha),
                    topLeft = Offset(px - pSize / 2f, py - pSize / 2f),
                    size = Size(pSize, pSize)
                )
            }
        }
    }
}

/**
 * Minecraft Experience / Enchantment segmented bar with glowing active sweep.
 */
@Composable
fun MinecraftXpProgressBar(
    progress: Float,
    accentColor: Color,
    trackColor: Color,
    isConverting: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 14.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    val infiniteTransition = rememberInfiniteTransition(label = "xp_bar_glint")
    val glintPosition by infiniteTransition.animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "xp_glint"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        // Outer dark pixel-styled XP bar frame
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = radius
        )

        val fillWidth = size.width * clamped
        if (fillWidth > 0f) {
            val fillBrush = Brush.horizontalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.85f),
                    accentColor,
                    Color.White.copy(alpha = 0.25f).compositeOverSafe(accentColor)
                ),
                startX = 0f,
                endX = fillWidth.coerceAtLeast(1f)
            )
            drawRoundRect(
                brush = fillBrush,
                size = Size(fillWidth, size.height),
                cornerRadius = radius
            )

            // Travelling enchantment glint along the filled bar while active
            if (isConverting) {
                val glintX = glintPosition * fillWidth
                val glintWidth = (size.width * 0.16f).coerceAtMost(fillWidth)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        startX = glintX - glintWidth / 2f,
                        endX = glintX + glintWidth / 2f
                    ),
                    topLeft = Offset(0f, 0f),
                    size = Size(fillWidth, size.height),
                    cornerRadius = radius
                )
            }
        }

        // Classic Minecraft 10-notch XP bar dividers
        val segments = 10
        val dividerColor = Color.Black.copy(alpha = 0.28f)
        for (i in 1 until segments) {
            val x = (size.width / segments) * i
            drawLine(
                color = dividerColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        // Subtle crisp border
        drawRoundRect(
            color = accentColor.copy(alpha = 0.35f),
            size = size,
            cornerRadius = radius,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

/**
 * Celebratory XP orb / emerald pixel confetti gently floating inside success cards.
 */
@Composable
fun VoxelCelebrationBurst(
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voxel_celebration")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "celebration_phase"
    )

    Canvas(modifier = modifier) {
        val colors = listOf(primaryColor, secondaryColor, tertiaryColor)
        for (i in 0 until 10) {
            val p = (phase + i * 0.1f) % 1f
            val xFrac = ((i * 37 + 13) % 90 + 5) / 100f
            val sway = sin((p * 2f * PI + i).toDouble()).toFloat() * 8.dp.toPx()
            val x = size.width * xFrac + sway
            val y = size.height * (1f - p)
            val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f) * 0.35f
            val sz = (4f + (i % 3) * 2f).dp.toPx()
            drawRect(
                color = colors[i % colors.size].copy(alpha = alpha),
                topLeft = Offset(x, y),
                size = Size(sz, sz)
            )
        }
    }
}

/**
 * Helper to remember animated sweep multiplier (0 -> 1) when an analysis card first enters composition.
 */
@Composable
fun rememberChartRevealProgress(key: Any?): Float {
    var revealed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        revealed = true
    }
    val anim by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "chart_reveal"
    )
    return anim
}

@Composable
fun rememberAnimatedCount(target: Int): Int {
    val anim by animateIntAsState(
        targetValue = target,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "stat_counter"
    )
    return anim
}

private fun Color.compositeOverSafe(background: Color): Color {
    val fgA = alpha
    val bgA = background.alpha
    val outA = fgA + bgA * (1f - fgA)
    if (outA <= 0f) return Color.Transparent
    return Color(
        red = (red * fgA + background.red * bgA * (1f - fgA)) / outA,
        green = (green * fgA + background.green * bgA * (1f - fgA)) / outA,
        blue = (blue * fgA + background.blue * bgA * (1f - fgA)) / outA,
        alpha = outA
    )
}
