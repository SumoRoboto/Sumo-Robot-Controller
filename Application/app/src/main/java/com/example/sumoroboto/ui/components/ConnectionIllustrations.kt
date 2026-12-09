package com.example.sumoroboto.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sumoroboto.R
import com.example.sumoroboto.data.bluetooth.BluetoothDeviceModel
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Floating Sumo Robot app logo hero with subtle breathing motion and ground shadow.
 */
@Composable
fun FloatingSumoLogoHero(
    modifier: Modifier = Modifier,
    logoSize: Dp = 148.dp,
    showPulseHalo: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "LogoFloat")
    val floatProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "FloatOffset"
    )
    val haloProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "PulseHalo"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val yOffsetDp = (-6f * floatProgress).dp
    val shadowScale = 1f - (0.12f * floatProgress)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(logoSize + 44.dp),
            contentAlignment = Alignment.Center
        ) {
            if (showPulseHalo) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val maxRadius = size.minDimension * 0.48f
                    val minRadius = size.minDimension * 0.34f
                    val r = minRadius + (maxRadius - minRadius) * haloProgress
                    val alpha = (1f - haloProgress) * 0.28f
                    drawCircle(
                        color = primaryColor.copy(alpha = alpha),
                        radius = r
                    )
                }
            } else {
                // Soft ambient radial glow behind logo
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = 0.18f),
                                Color.Transparent
                            )
                        ),
                        radius = size.minDimension * 0.48f
                    )
                }
            }

            Box(
                modifier = Modifier
                    .offset(y = yOffsetDp)
                    .size(logoSize)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(34.dp),
                        ambientColor = primaryColor.copy(alpha = 0.25f),
                        spotColor = Color.Black.copy(alpha = 0.35f)
                    )
                    .clip(RoundedCornerShape(34.dp))
                    .background(Color(0xFF2B3948))
                    .border(
                        width = 1.5.dp,
                        color = primaryColor.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(34.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_sumo_logo),
                    contentDescription = "Sumo Robot Logo",
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.16f),
                    contentScale = ContentScale.Crop
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Soft elliptical drop shadow underneath the floating logo
        Canvas(
            modifier = Modifier
                .size(width = logoSize * 0.72f * shadowScale, height = 14.dp)
        ) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.18f),
                        Color.Transparent
                    )
                )
            )
        }
    }
}

/**
 * Animated concentric Bluetooth radar visualization displaying discovered robots
 * floating along the outer rings.
 */
@Composable
fun BluetoothRadarView(
    devices: List<BluetoothDeviceModel>,
    isScanning: Boolean,
    isConnecting: Boolean,
    onDeviceClick: (BluetoothDeviceModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val infiniteTransition = rememberInfiniteTransition(label = "RadarPulse")
    val pulseA by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "PulseA"
    )
    val pulseB by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "PulseB"
    )

    val radarDiameter = 290.dp

    Box(
        modifier = modifier.size(radarDiameter),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxR = size.minDimension / 2f

            // Layered soft concentric discs matching the minimal radar style
            drawCircle(
                color = primaryColor.copy(alpha = 0.05f),
                radius = maxR
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.07f),
                radius = maxR * 0.72f
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.10f),
                radius = maxR * 0.44f
            )

            // Expanding pulse waves while scanning or connecting
            if (isScanning || isConnecting) {
                listOf(pulseA, pulseB % 1f).forEach { progress ->
                    val r = maxR * (0.22f + 0.78f * progress)
                    val alpha = (1f - progress) * 0.25f
                    drawCircle(
                        color = primaryColor.copy(alpha = alpha),
                        radius = r,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Center Sumo beacon node
        Surface(
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp,
            border = BorderStroke(1.5.dp, primaryColor.copy(alpha = 0.35f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.BluetoothSearching,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Place up to 3 discovered robots cleanly on the radar ring
        // First slot is at upper-right (~ -42 deg) echoing the reference layout
        val nodeAnglesDeg = listOf(-42.0, 148.0, 42.0)
        devices.take(3).forEachIndexed { index, device ->
            val angleRad = Math.toRadians(nodeAnglesDeg[index])
            val radiusFraction = if (index == 0) 0.37f else 0.40f
            RadarDeviceNode(
                device = device,
                angleRad = angleRad,
                radarSize = radarDiameter,
                radiusFraction = radiusFraction,
                onClick = { onDeviceClick(device) }
            )
        }
    }
}

@Composable
private fun RadarDeviceNode(
    device: BluetoothDeviceModel,
    angleRad: Double,
    radarSize: Dp,
    radiusFraction: Float,
    onClick: () -> Unit
) {
    var visible by remember(device.address) { mutableStateOf(false) }
    LaunchedEffect(device.address) { visible = true }

    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.3f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "RadarNodePop"
    )

    val primaryColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .offset {
                val rPx = (radarSize * radiusFraction).toPx()
                IntOffset(
                    x = (rPx * cos(angleRad)).roundToInt(),
                    y = (rPx * sin(angleRad)).roundToInt()
                )
            }
            .scale(scale),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier
                    .size(52.dp)
                    .clickable(onClick = onClick),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                border = BorderStroke(2.dp, primaryColor)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF2B3948).takeIf { device.isVirtual } ?: MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    if (device.isVirtual) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = device.name,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Bluetooth,
                            contentDescription = device.name,
                            tint = primaryColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 2.dp,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = device.name,
                    modifier = Modifier
                        .widthIn(max = 110.dp)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Stylized 3D rounded warning triangle with white exclamation mark and radial
 * alert burst lines, matching the connection failure state aesthetic.
 */
@Composable
fun ExclamationTriangleIllustration(
    modifier: Modifier = Modifier
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    val popScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.82f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "WarningPop"
    )

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val burstColor = if (isDark) Color(0xFF4F6472) else Color(0xFFD5E1E6)

    Box(
        modifier = modifier
            .size(230.dp)
            .scale(popScale),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f

            // Ground shadow ellipse
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = if (isDark) 0.40f else 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(cx, h * 0.88f),
                    radius = w * 0.34f
                ),
                topLeft = Offset(cx - w * 0.34f, h * 0.83f),
                size = Size(w * 0.68f, h * 0.10f)
            )

            // 4 tilted alert burst dashes at top-left & top-right
            drawBurstDash(
                center = Offset(w * 0.21f, h * 0.22f),
                angleDeg = 35f,
                length = w * 0.13f,
                thickness = w * 0.036f,
                color = burstColor
            )
            drawBurstDash(
                center = Offset(w * 0.15f, h * 0.34f),
                angleDeg = 12f,
                length = w * 0.11f,
                thickness = w * 0.034f,
                color = burstColor
            )
            drawBurstDash(
                center = Offset(w * 0.79f, h * 0.22f),
                angleDeg = -35f,
                length = w * 0.13f,
                thickness = w * 0.036f,
                color = burstColor
            )
            drawBurstDash(
                center = Offset(w * 0.85f, h * 0.34f),
                angleDeg = -12f,
                length = w * 0.11f,
                thickness = w * 0.034f,
                color = burstColor
            )

            // Triangle geometry
            val triTopY = h * 0.20f
            val triBottomY = h * 0.74f
            val triHeight = triBottomY - triTopY
            val halfBase = triHeight / sqrt(3f) * 1.06f
            val cornerRadius = w * 0.085f

            val pTop = Offset(cx, triTopY)
            val pBottomRight = Offset(cx + halfBase, triBottomY)
            val pBottomLeft = Offset(cx - halfBase, triBottomY)

            // 3D depth extrusion layer (shifted slightly down-right)
            val depthOffset = Offset(w * 0.032f, h * 0.026f)
            val depthPath = buildRoundedTrianglePath(
                p1 = pTop + depthOffset,
                p2 = pBottomRight + depthOffset,
                p3 = pBottomLeft + depthOffset,
                cornerRadius = cornerRadius
            )
            drawPath(
                path = depthPath,
                color = Color(0xFF476D7C)
            )

            // Main sculpted front triangle face
            val frontPath = buildRoundedTrianglePath(
                p1 = pTop,
                p2 = pBottomRight,
                p3 = pBottomLeft,
                cornerRadius = cornerRadius
            )
            drawPath(
                path = frontPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF8BB7C5),
                        Color(0xFF6B99A9),
                        Color(0xFF5A8797)
                    ),
                    start = Offset(cx - halfBase * 0.5f, triTopY),
                    end = Offset(cx + halfBase * 0.6f, triBottomY)
                )
            )

            // Subtle inner exclamation drop shadow
            val stemWidth = w * 0.068f
            val stemHeight = h * 0.22f
            val stemTop = triTopY + triHeight * 0.25f
            val dotRadius = w * 0.039f
            val dotCenterY = triTopY + triHeight * 0.78f
            val markShadowOffset = Offset(w * 0.012f, h * 0.014f)

            drawRoundRect(
                color = Color(0xFF3E6370).copy(alpha = 0.55f),
                topLeft = Offset(cx - stemWidth / 2f, stemTop) + markShadowOffset,
                size = Size(stemWidth, stemHeight),
                cornerRadius = CornerRadius(stemWidth / 2f, stemWidth / 2f)
            )
            drawCircle(
                color = Color(0xFF3E6370).copy(alpha = 0.55f),
                radius = dotRadius,
                center = Offset(cx, dotCenterY) + markShadowOffset
            )

            // Crisp sculpted white exclamation mark
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White, Color(0xFFEEF5F8))
                ),
                topLeft = Offset(cx - stemWidth / 2f, stemTop),
                size = Size(stemWidth, stemHeight),
                cornerRadius = CornerRadius(stemWidth / 2f, stemWidth / 2f)
            )
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White, Color(0xFFEEF5F8))
                ),
                radius = dotRadius,
                center = Offset(cx, dotCenterY)
            )
        }
    }
}

private fun DrawScope.drawBurstDash(
    center: Offset,
    angleDeg: Float,
    length: Float,
    thickness: Float,
    color: Color
) {
    rotate(degrees = angleDeg, pivot = center) {
        drawLine(
            color = color,
            start = Offset(center.x - length / 2f, center.y),
            end = Offset(center.x + length / 2f, center.y),
            strokeWidth = thickness,
            cap = StrokeCap.Round
        )
    }
}

private fun buildRoundedTrianglePath(
    p1: Offset,
    p2: Offset,
    p3: Offset,
    cornerRadius: Float
): Path {
    val points = listOf(p1, p2, p3)
    val path = Path()

    for (i in points.indices) {
        val prev = points[(i + points.size - 1) % points.size]
        val curr = points[i]
        val next = points[(i + 1) % points.size]

        val vPrev = prev - curr
        val vNext = next - curr
        val lenPrev = vPrev.getDistance()
        val lenNext = vNext.getDistance()

        val start = curr + vPrev * (cornerRadius / lenPrev)
        val end = curr + vNext * (cornerRadius / lenNext)

        if (i == 0) {
            path.moveTo(start.x, start.y)
        } else {
            path.lineTo(start.x, start.y)
        }
        path.quadraticTo(curr.x, curr.y, end.x, end.y)
    }
    path.close()
    return path
}
