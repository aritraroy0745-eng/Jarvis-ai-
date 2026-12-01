package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.model.OrbState
import com.example.ui.theme.JarvisPalette
import com.example.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private data class OrbParticle(
    val baseTheta: Float,
    val basePhi: Float,
    val speedMul: Float,
    val radiusMul: Float,
    val sizeDp: Float,
    val isEmerald: Boolean
)

@Composable
fun HolographicOrbRenderer(
    orbState: OrbState,
    audioLevel: Float,
    lowPowerMode: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 520f),
        label = "orb_audio"
    )

    val targetPrimaryColor = when (orbState) {
        OrbState.ERROR -> palette.error
        OrbState.VISION -> palette.particleEmerald
        OrbState.LISTENING -> Color(0xFF00E5FF)
        OrbState.SPEAKING -> palette.glowCore
        OrbState.THINKING -> Color(0xFF5694FF)
        OrbState.PROCESSING -> palette.secondary
        OrbState.WAKE_WORD -> palette.tertiary
        OrbState.IDLE -> palette.primary
    }
    val statePrimaryColor by animateColorAsState(
        targetValue = targetPrimaryColor,
        animationSpec = tween(durationMillis = 320),
        label = "orb_primary_color"
    )

    val targetAperture by animateFloatAsState(
        targetValue = when (orbState) {
            OrbState.SPEAKING -> 0.84f + smoothedAudio * 0.16f
            OrbState.LISTENING -> 0.72f + smoothedAudio * 0.28f
            OrbState.THINKING, OrbState.PROCESSING -> 0.60f
            OrbState.VISION -> 0.92f
            OrbState.ERROR -> 0.25f
            OrbState.WAKE_WORD -> 0.48f
            OrbState.IDLE -> 0.40f
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 260f),
        label = "orb_aperture"
    )

    val transition = rememberInfiniteTransition(label = "jarvis_orb_clock")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )
    val vibPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_vib_phase"
    )
    val breathe by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breathe"
    )

    val particleCount = if (lowPowerMode) 28 else 72
    val particles = remember(particleCount) {
        List(particleCount) { idx ->
            val golden = idx * 2.3999632f
            val phi = ((idx % 17) / 16f - 0.5f) * PI.toFloat() * 0.92f
            OrbParticle(
                baseTheta = golden,
                basePhi = phi,
                speedMul = 0.65f + (idx % 6) * 0.28f,
                radiusMul = 0.58f + (idx % 9) * 0.048f,
                sizeDp = 1.3f + (idx % 3) * 0.75f,
                isEmerald = idx % 4 == 0
            )
        }
    }

    val speedMultiplier by animateFloatAsState(
        targetValue = when (orbState) {
            OrbState.IDLE -> 1.0f
            OrbState.WAKE_WORD -> 1.35f
            OrbState.LISTENING -> 2.1f + smoothedAudio * 1.2f
            OrbState.THINKING -> 3.6f
            OrbState.PROCESSING -> 3.0f
            OrbState.SPEAKING -> 2.5f + smoothedAudio * 1.8f
            OrbState.VISION -> 2.3f
            OrbState.ERROR -> 2.8f
        },
        animationSpec = tween(durationMillis = 280),
        label = "orb_speed"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = false),
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .testTag("jarvis_holographic_orb")
            .semantics { contentDescription = "Jarvis 3D holographic AI orb, state ${orbState.label}" }
            .then(clickModifier)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseCx = size.width * 0.5f
            val baseCy = size.height * 0.5f
            val maxRadius = min(size.width, size.height) * 0.46f
            val isVoiceActive = orbState == OrbState.SPEAKING || orbState == OrbState.LISTENING
            val voiceIntensity = if (isVoiceActive) (0.28f + smoothedAudio * 0.72f) else smoothedAudio * 0.35f

            // Subtle robotic kinetic micro-vibration on active voice output/input
            val vibAmpPx = if (isVoiceActive && !lowPowerMode) (smoothedAudio * 2.8f).dp.toPx() else 0f
            val cx = baseCx + vibAmpPx * cos(vibPhase * 5f)
            val cy = baseCy + vibAmpPx * sin(vibPhase * 7f)

            val breathScale = 0.955f + 0.045f * sin(breathe * PI).toFloat()
            val audioBoost = when (orbState) {
                OrbState.SPEAKING -> smoothedAudio * 0.17f
                OrbState.LISTENING -> smoothedAudio * 0.14f
                OrbState.THINKING -> 0.045f
                else -> 0f
            }
            val sphereRadius = maxRadius * 0.53f * (breathScale + audioBoost)
            val rot = phase * speedMultiplier

            // 1. Deep cybernetic reactor aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        statePrimaryColor.copy(alpha = 0.42f + voiceIntensity * 0.28f),
                        palette.secondary.copy(alpha = 0.22f),
                        palette.backgroundDeep.copy(alpha = 0f)
                    ),
                    center = Offset(cx, cy),
                    radius = maxRadius * (1.10f + audioBoost)
                ),
                radius = maxRadius * (1.10f + audioBoost),
                center = Offset(cx, cy)
            )

            // 2. Audio-reactive expanding sonar pulse rings
            val waveCount = if (lowPowerMode) 2 else 4
            for (w in 0 until waveCount) {
                val waveProgress = ((phase / (2f * PI.toFloat()) * speedMultiplier + w / waveCount.toFloat()) % 1f)
                val waveRadius = sphereRadius * (0.92f + waveProgress * (0.68f + voiceIntensity * 0.45f))
                val waveAlpha = (1f - waveProgress) * (0.25f + voiceIntensity * 0.52f)
                drawCircle(
                    color = statePrimaryColor.copy(alpha = waveAlpha.coerceIn(0f, 0.78f)),
                    radius = waveRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = (1.2f + voiceIntensity * 2.2f).dp.toPx())
                )
            }

            // 3. Dense outer robotic compass bezel + octagonal armor stator + 72-bar audio spectrum
            drawRoboticChassisAndSpectrum(
                cx = baseCx,
                cy = baseCy,
                maxRadius = maxRadius,
                rot = rot,
                vibPhase = vibPhase,
                orbState = orbState,
                audio = smoothedAudio,
                voiceIntensity = voiceIntensity,
                primary = statePrimaryColor,
                secondary = palette.secondary,
                glowCore = palette.glowCore,
                lowPowerMode = lowPowerMode
            )

            // 4. Harmonic voice-vibration waveform ring (vivid kinetic reaction when speaking/listening)
            drawVoiceVibrationRing(
                cx = cx,
                cy = cy,
                baseRadius = maxRadius * 0.74f,
                vibPhase = vibPhase,
                rot = rot,
                intensity = voiceIntensity,
                primary = statePrimaryColor,
                glowCore = palette.glowCore,
                lowPowerMode = lowPowerMode
            )

            // 5. Four multi-tilt 3D orbital gyroscope rings + plasma nodes
            drawOrbitalRing3DWithNode(
                cx = cx,
                cy = cy,
                radius = maxRadius * (0.81f + audioBoost * 0.36f),
                tiltX = 0.98f + 0.16f * sin(rot * 0.5f),
                yaw = rot * 0.85f,
                nodeAngle = rot * 2.0f,
                color = statePrimaryColor.copy(alpha = 0.82f),
                nodeColor = palette.glowCore,
                strokePx = (2.2f + smoothedAudio * 1.8f).dp.toPx(),
                segments = if (lowPowerMode) 28 else 52
            )
            drawOrbitalRing3DWithNode(
                cx = cx,
                cy = cy,
                radius = maxRadius * (0.72f + audioBoost * 0.34f),
                tiltX = -0.86f + 0.14f * cos(rot * 0.7f),
                yaw = -rot * 1.2f,
                nodeAngle = -rot * 2.4f + 1.4f,
                color = palette.secondary.copy(alpha = 0.78f),
                nodeColor = statePrimaryColor,
                strokePx = (1.9f + smoothedAudio * 1.3f).dp.toPx(),
                segments = if (lowPowerMode) 28 else 52
            )
            if (!lowPowerMode) {
                drawOrbitalRing3DWithNode(
                    cx = cx,
                    cy = cy,
                    radius = maxRadius * 0.87f,
                    tiltX = 0.42f * sin(rot * 0.4f),
                    yaw = rot * 0.58f + 1.1f,
                    nodeAngle = rot * 1.5f + 2.8f,
                    color = palette.particleEmerald.copy(alpha = 0.56f),
                    nodeColor = palette.particleEmerald,
                    strokePx = 1.4.dp.toPx(),
                    segments = 48
                )
                drawOrbitalRing3DWithNode(
                    cx = cx,
                    cy = cy,
                    radius = maxRadius * 0.66f,
                    tiltX = 1.12f * cos(rot * 0.35f),
                    yaw = -rot * 0.72f + 2.2f,
                    nodeAngle = -rot * 1.8f,
                    color = palette.glowCore.copy(alpha = 0.45f),
                    nodeColor = Color.White,
                    strokePx = 1.2.dp.toPx(),
                    segments = 42
                )
            }

            // 6. Dense 3D geodesic neural mesh sphere with glowing intersection nodes
            drawGeodesicSphere3D(
                cx = cx,
                cy = cy,
                radius = sphereRadius,
                rotY = rot,
                rotX = 0.45f * sin(rot * 0.5f),
                wireColor = statePrimaryColor,
                secondaryColor = palette.secondary,
                nodeColor = palette.glowCore,
                lowPower = lowPowerMode
            )

            // 7. 8-Blade robotic optical shutter iris & cyber crosshair inside sphere
            drawRoboticIrisShutters(
                cx = cx,
                cy = cy,
                radius = sphereRadius * 0.72f,
                rot = -rot * 0.5f,
                aperture = targetAperture,
                primary = statePrimaryColor,
                secondary = palette.secondary,
                glowCore = palette.glowCore
            )

            // 8. Vision laser sweep (active during Camera Vision scans)
            if (orbState == OrbState.VISION) {
                val scanY = cy + sin(rot * 2.1) * sphereRadius * 0.85f
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, palette.particleEmerald, Color.Transparent),
                        startX = cx - sphereRadius,
                        endX = cx + sphereRadius
                    ),
                    start = Offset(cx - sphereRadius * 1.15f, scanY.toFloat()),
                    end = Offset(cx + sphereRadius * 1.15f, scanY.toFloat()),
                    strokeWidth = 3.0.dp.toPx()
                )
            }

            // 9. Dense depth-sorted orbiting cyber-particles
            val burstBoost = if (isVoiceActive || orbState == OrbState.THINKING) {
                1f + smoothedAudio * 0.28f
            } else {
                1f
            }
            particles.forEach { p ->
                val theta = p.baseTheta + rot * p.speedMul
                val phi = p.basePhi + 0.32f * sin(rot * 0.6f + p.baseTheta)
                val r = maxRadius * p.radiusMul * burstBoost
                val x3 = r * cos(phi) * cos(theta)
                val y3 = r * sin(phi)
                val z3 = r * cos(phi) * sin(theta)
                val depthNorm = (z3 / r + 1f) * 0.5f
                val depthScale = 0.70f + 0.30f * depthNorm
                val px = cx + x3 * depthScale
                val py = cy + y3 * depthScale
                val alpha = (0.28f + 0.68f * depthNorm).coerceIn(0.15f, 0.96f)
                val pColor = if (p.isEmerald) palette.particleEmerald else statePrimaryColor
                val pRadius = p.sizeDp.dp.toPx() * depthScale * (1f + smoothedAudio * 0.55f)
                drawCircle(
                    color = pColor.copy(alpha = alpha),
                    radius = pRadius,
                    center = Offset(px, py)
                )
            }

            // 10. Multi-layered Arc Reactor central energy core
            drawCentralEnergyCore(
                cx = cx,
                cy = cy,
                coreRadius = sphereRadius * (0.37f + smoothedAudio * 0.16f) * (0.85f + 0.22f * targetAperture),
                rot = rot,
                primary = statePrimaryColor,
                palette = palette,
                audio = smoothedAudio
            )
        }
    }
}

private fun DrawScope.drawRoboticChassisAndSpectrum(
    cx: Float,
    cy: Float,
    maxRadius: Float,
    rot: Float,
    vibPhase: Float,
    orbState: OrbState,
    audio: Float,
    voiceIntensity: Float,
    primary: Color,
    secondary: Color,
    glowCore: Color,
    lowPowerMode: Boolean
) {
    val outerR = maxRadius * 0.99f
    val deg = Math.toDegrees(rot.toDouble()).toFloat()
    val arcStroke = (2.3f + audio * 1.8f).dp.toPx()

    // A. Outer robotic degree compass bezel
    val tickCount = if (lowPowerMode) 36 else 60
    val tickBase = maxRadius * 0.955f
    for (i in 0 until tickCount) {
        val a = rot * 0.18f + i * (2f * PI.toFloat() / tickCount)
        val isCardinal = i % 5 == 0
        val tickLen = if (isCardinal) 5.5.dp.toPx() else 2.5.dp.toPx()
        drawLine(
            color = (if (isCardinal) glowCore else primary).copy(alpha = if (isCardinal) 0.88f else 0.36f),
            start = Offset(cx + tickBase * cos(a), cy + tickBase * sin(a)),
            end = Offset(cx + (tickBase + tickLen) * cos(a), cy + (tickBase + tickLen) * sin(a)),
            strokeWidth = if (isCardinal) 1.9.dp.toPx() else 1.0.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // B. Octagonal robotic armored stator frame
    val octR = maxRadius * 0.93f
    val octSides = 8
    val octPath = Path()
    for (i in 0..octSides) {
        val a = -rot * 0.24f + i * (2f * PI.toFloat() / octSides)
        val px = cx + octR * cos(a)
        val py = cy + octR * sin(a)
        if (i == 0) octPath.moveTo(px, py) else octPath.lineTo(px, py)
    }
    drawPath(
        path = octPath,
        color = primary.copy(alpha = 0.42f + voiceIntensity * 0.3f),
        style = Stroke(width = 1.4.dp.toPx())
    )
    for (i in 0 until octSides) {
        val a = -rot * 0.24f + i * (2f * PI.toFloat() / octSides)
        drawCircle(
            color = glowCore.copy(alpha = 0.85f),
            radius = 2.4.dp.toPx(),
            center = Offset(cx + octR * cos(a), cy + octR * sin(a))
        )
    }

    // C. Segmented outer HUD targeting brackets
    for (i in 0 until 4) {
        drawArc(
            color = primary.copy(alpha = 0.72f),
            startAngle = deg + i * 90f + 8f,
            sweepAngle = 56f,
            useCenter = false,
            topLeft = Offset(cx - outerR, cy - outerR),
            size = Size(outerR * 2f, outerR * 2f),
            style = Stroke(width = arcStroke, cap = StrokeCap.Butt)
        )
    }

    // D. Counter-rotating 6-plate Arc Reactor stator shroud
    val innerHudR = maxRadius * 0.855f
    for (i in 0 until 6) {
        drawArc(
            color = (if (i % 2 == 0) secondary else primary).copy(alpha = 0.70f),
            startAngle = -deg * 1.35f + i * 60f + 5f,
            sweepAngle = 38f,
            useCenter = false,
            topLeft = Offset(cx - innerHudR, cy - innerHudR),
            size = Size(innerHudR * 2f, innerHudR * 2f),
            style = Stroke(width = (1.8f + audio * 1.1f).dp.toPx(), cap = StrokeCap.Butt)
        )
    }

    // E. High-density 72-bar dual-tone radial audio-reactive equalizer
    val barCount = if (lowPowerMode) 36 else 72
    val barBase = maxRadius * 0.875f
    val activeAudioScale = when (orbState) {
        OrbState.SPEAKING -> 0.55f + audio * 1.45f
        OrbState.LISTENING -> 0.50f + audio * 1.35f
        OrbState.THINKING, OrbState.PROCESSING -> 0.62f
        OrbState.WAKE_WORD -> 0.30f
        else -> 0.20f
    }
    for (i in 0 until barCount) {
        val a = rot * 0.28f + i * (2f * PI.toFloat() / barCount)
        val fastWave = 0.45f + 0.55f * sin(vibPhase * 2f + i * 0.55f)
        val subWave = 0.5f + 0.5f * cos(rot * 4.1f - i * 0.35f)
        val combinedWave = 0.65f * fastWave + 0.35f * subWave
        val isMajor = i % 3 == 0
        val barLen = (2.2f + (if (isMajor) 8.5f else 4.5f) * combinedWave * activeAudioScale).dp.toPx()
        val endOffset = Offset(cx + (barBase + barLen) * cos(a), cy + (barBase + barLen) * sin(a))
        drawLine(
            color = (if (isMajor) primary else secondary).copy(alpha = if (isMajor) 0.88f else 0.46f),
            start = Offset(cx + barBase * cos(a), cy + barBase * sin(a)),
            end = endOffset,
            strokeWidth = if (isMajor) 2.0.dp.toPx() else 1.1.dp.toPx(),
            cap = StrokeCap.Round
        )
        if (isMajor && voiceIntensity > 0.25f) {
            drawCircle(
                color = glowCore.copy(alpha = (0.4f + voiceIntensity * 0.5f).coerceAtMost(0.95f)),
                radius = 1.4.dp.toPx(),
                center = endOffset
            )
        }
    }
}

private fun DrawScope.drawVoiceVibrationRing(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    vibPhase: Float,
    rot: Float,
    intensity: Float,
    primary: Color,
    glowCore: Color,
    lowPowerMode: Boolean
) {
    val points = if (lowPowerMode) 48 else 96
    val maxDisp = (2.0f + intensity * 12.0f).dp.toPx()
    val path = Path()
    for (i in 0..points) {
        val a = (i.toFloat() / points) * (2f * PI.toFloat())
        val h1 = sin(a * 6f + vibPhase * 3f)
        val h2 = cos(a * 11f - vibPhase * 4f + rot)
        val h3 = sin(a * 17f + rot * 3f)
        val disp = (0.5f * h1 + 0.35f * h2 + 0.15f * h3) * maxDisp
        val r = baseRadius + disp
        val px = cx + r * cos(a)
        val py = cy + r * sin(a)
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(
        path = path,
        color = glowCore.copy(alpha = (0.35f + intensity * 0.55f).coerceIn(0.25f, 0.92f)),
        style = Stroke(width = (1.3f + intensity * 1.6f).dp.toPx())
    )
    if (!lowPowerMode && intensity > 0.2f) {
        drawCircle(
            color = primary.copy(alpha = 0.22f + intensity * 0.25f),
            radius = baseRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 0.9.dp.toPx())
        )
    }
}

private fun DrawScope.drawOrbitalRing3DWithNode(
    cx: Float,
    cy: Float,
    radius: Float,
    tiltX: Float,
    yaw: Float,
    nodeAngle: Float,
    color: Color,
    nodeColor: Color,
    strokePx: Float,
    segments: Int
) {
    val path = Path()
    val cosTilt = cos(tiltX)
    val sinYaw = sin(yaw)
    val cosYaw = cos(yaw)

    fun mapPoint(a: Float): Offset {
        val x = radius * cos(a)
        val y = radius * sin(a) * cosTilt
        val rx = x * cosYaw - y * sinYaw
        val ry = x * sinYaw + y * cosYaw
        return Offset(cx + rx, cy + ry)
    }

    for (i in 0..segments) {
        val pt = mapPoint((i.toFloat() / segments) * (2f * PI.toFloat()))
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    drawPath(path = path, color = color, style = Stroke(width = strokePx))

    // Dual opposite plasma nodes gliding on the orbital ring
    listOf(nodeAngle, nodeAngle + PI.toFloat()).forEach { angle ->
        val nodePos = mapPoint(angle)
        drawCircle(
            color = nodeColor.copy(alpha = 0.94f),
            radius = strokePx * 1.35f,
            center = nodePos
        )
        drawCircle(
            color = nodeColor.copy(alpha = 0.28f),
            radius = strokePx * 2.8f,
            center = nodePos
        )
    }
}

private fun DrawScope.drawRoboticIrisShutters(
    cx: Float,
    cy: Float,
    radius: Float,
    rot: Float,
    aperture: Float,
    primary: Color,
    secondary: Color,
    glowCore: Color
) {
    val blades = 8
    val outerR = radius * (0.95f + 0.08f * aperture)
    val innerR = radius * (0.26f + 0.36f * aperture)
    for (i in 0 until blades) {
        val a0 = rot + i * (2f * PI.toFloat() / blades)
        val a1 = a0 + (2f * PI.toFloat() / blades) * 0.74f
        val twist = 0.42f * (1f - aperture)
        val bladePath = Path().apply {
            moveTo(cx + innerR * cos(a0 + twist), cy + innerR * sin(a0 + twist))
            lineTo(cx + outerR * cos(a0), cy + outerR * sin(a0))
            lineTo(cx + outerR * cos(a1), cy + outerR * sin(a1))
            lineTo(cx + innerR * cos(a1 + twist), cy + innerR * sin(a1 + twist))
            close()
        }
        drawPath(
            path = bladePath,
            color = secondary.copy(alpha = 0.18f)
        )
        drawPath(
            path = bladePath,
            color = primary.copy(alpha = 0.62f),
            style = Stroke(width = 1.25.dp.toPx())
        )
    }

    // Robotic targeting crosshair ticks around iris aperture
    for (i in 0 until 4) {
        val a = -rot * 1.2f + i * (PI.toFloat() / 2f)
        drawLine(
            color = glowCore.copy(alpha = 0.75f),
            start = Offset(cx + innerR * 0.9f * cos(a), cy + innerR * 0.9f * sin(a)),
            end = Offset(cx + outerR * 1.06f * cos(a), cy + outerR * 1.06f * sin(a)),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawGeodesicSphere3D(
    cx: Float,
    cy: Float,
    radius: Float,
    rotY: Float,
    rotX: Float,
    wireColor: Color,
    secondaryColor: Color,
    nodeColor: Color,
    lowPower: Boolean
) {
    val latCount = if (lowPower) 5 else 8
    val lonCount = if (lowPower) 8 else 14
    val steps = if (lowPower) 20 else 32

    fun project(x: Float, y: Float, z: Float): Triple<Float, Float, Float> {
        val x1 = x * cos(rotY) + z * sin(rotY)
        val z1 = -x * sin(rotY) + z * cos(rotY)
        val y2 = y * cos(rotX) - z1 * sin(rotX)
        val z2 = y * sin(rotX) + z1 * cos(rotX)
        val perspective = 1f / (1f - (z2 / (radius * 4.5f)))
        return Triple(cx + x1 * perspective, cy + y2 * perspective, z2)
    }

    for (i in 1 until latCount) {
        val phi = -PI.toFloat() / 2f + (i.toFloat() / latCount) * PI.toFloat()
        val rLat = radius * cos(phi)
        val yLat = radius * sin(phi)
        var prev: Triple<Float, Float, Float>? = null
        for (s in 0..steps) {
            val theta = (s.toFloat() / steps) * 2f * PI.toFloat()
            val cur = project(rLat * cos(theta), yLat, rLat * sin(theta))
            prev?.let { p ->
                val depth = ((cur.third / radius) + 1f) * 0.5f
                val alpha = (0.16f + 0.58f * depth).coerceIn(0.12f, 0.78f)
                drawLine(
                    color = wireColor.copy(alpha = alpha),
                    start = Offset(p.first, p.second),
                    end = Offset(cur.first, cur.second),
                    strokeWidth = 1.1.dp.toPx()
                )
            }
            prev = cur
        }
    }

    for (j in 0 until lonCount) {
        val theta = (j.toFloat() / lonCount) * 2f * PI.toFloat()
        var prev: Triple<Float, Float, Float>? = null
        for (s in 0..steps) {
            val phi = -PI.toFloat() / 2f + (s.toFloat() / steps) * PI.toFloat()
            val x = radius * cos(phi) * cos(theta)
            val y = radius * sin(phi)
            val z = radius * cos(phi) * sin(theta)
            val cur = project(x, y, z)
            prev?.let { p ->
                val depth = ((cur.third / radius) + 1f) * 0.5f
                val alpha = (0.14f + 0.54f * depth).coerceIn(0.10f, 0.72f)
                drawLine(
                    color = secondaryColor.copy(alpha = alpha),
                    start = Offset(p.first, p.second),
                    end = Offset(cur.first, cur.second),
                    strokeWidth = 1.0.dp.toPx()
                )
            }
            // Glowing cybernetic intersection vertices on front hemisphere
            if (!lowPower && s % 6 == 0 && j % 2 == 0) {
                val depth = ((cur.third / radius) + 1f) * 0.5f
                if (depth > 0.55f) {
                    drawCircle(
                        color = nodeColor.copy(alpha = (depth * 0.85f).coerceIn(0.2f, 0.9f)),
                        radius = 1.6.dp.toPx(),
                        center = Offset(cur.first, cur.second)
                    )
                }
            }
            prev = cur
        }
    }
}

private fun DrawScope.drawCentralEnergyCore(
    cx: Float,
    cy: Float,
    coreRadius: Float,
    rot: Float,
    primary: Color,
    palette: JarvisPalette,
    audio: Float
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                palette.glowCore.copy(alpha = 0.90f),
                primary.copy(alpha = 0.62f + audio * 0.3f),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = coreRadius * 1.55f
        ),
        radius = coreRadius * 1.55f,
        center = Offset(cx, cy)
    )
    // Inner turbine arc ring
    val turbineR = coreRadius * 0.52f
    val deg = Math.toDegrees(rot.toDouble()).toFloat()
    for (i in 0 until 4) {
        drawArc(
            color = palette.glowCore.copy(alpha = 0.92f),
            startAngle = deg * 2.1f + i * 90f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = Offset(cx - turbineR, cy - turbineR),
            size = Size(turbineR * 2f, turbineR * 2f),
            style = Stroke(width = (1.8f + audio * 1.2f).dp.toPx(), cap = StrokeCap.Round)
        )
    }
    drawCircle(
        color = Color.White.copy(alpha = 0.92f),
        radius = coreRadius * 0.24f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.6.dp.toPx())
    )
}
