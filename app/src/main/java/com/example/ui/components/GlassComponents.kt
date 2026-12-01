package com.example.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ActionConfirmation
import com.example.model.OrbState
import com.example.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.sin

/**
 * Animated subtle robotic HUD circuit grid + horizontal scanline sweep background.
 */
@Composable
fun RoboticHudBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    val inf = rememberInfiniteTransition(label = "hud_bg")
    val scanY by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(6200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hud_scanline"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        palette.backgroundDeep,
                        palette.backgroundSurface.copy(alpha = 0.92f),
                        palette.backgroundDeep
                    )
                )
            )
            .drawBehind {
                val gridStep = 44.dp.toPx()
                val gridColor = palette.primary.copy(alpha = 0.045f)
                var x = 0f
                while (x <= size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += gridStep
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += gridStep
                }
                // Faint sweeping HUD scanline
                val sweepY = size.height * scanY
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            palette.primary.copy(alpha = 0.06f),
                            palette.secondary.copy(alpha = 0.02f),
                            Color.Transparent
                        ),
                        startY = (sweepY - 40.dp.toPx()).coerceAtLeast(0f),
                        endY = (sweepY + 40.dp.toPx()).coerceAtMost(size.height)
                    )
                )
            },
        content = content
    )
}

@Composable
fun JarvisGlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    chamfered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    val cardShape = if (chamfered) CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp, topEnd = 6.dp, bottomStart = 6.dp)
    else RoundedCornerShape(18.dp)
    val accent = borderColor ?: palette.primary

    Surface(
        modifier = modifier
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        borderColor ?: palette.glassBorder,
                        palette.secondary.copy(alpha = 0.30f)
                    )
                ),
                shape = cardShape
            )
            .drawBehind {
                // Crisp subtle HUD corner bracket accents
                val tick = 10.dp.toPx()
                val stroke = 1.6.dp.toPx()
                val c = accent.copy(alpha = 0.55f)
                drawLine(c, Offset(0f, tick), Offset(0f, 0f), stroke)
                drawLine(c, Offset(0f, 0f), Offset(tick, 0f), stroke)
                drawLine(c, Offset(size.width - tick, size.height), Offset(size.width, size.height), stroke)
                drawLine(c, Offset(size.width, size.height - tick), Offset(size.width, size.height), stroke)
            },
        shape = cardShape,
        color = palette.glassSurface,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            content = content
        )
    }
}

@Composable
fun GeminiApiStatusBanner(
    isKeyConfigured: Boolean,
    modifier: Modifier = Modifier,
    providerLabel: String = "AI Core"
) {
    val palette = LocalJarvisPalette.current
    val accent = if (isKeyConfigured) palette.success else palette.warning
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gemini_status_banner"),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.48f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "AI provider status",
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (isKeyConfigured) {
                    "$providerLabel Online • " + stringResource(R.string.gemini_notice_connected)
                } else {
                    stringResource(R.string.gemini_notice_missing_key)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary
            )
        }
    }
}

/**
 * Real-time robotic Voice Flow kinetic equalizer & live transcript readout.
 */
@Composable
fun VoiceFlowVisualizer(
    orbState: OrbState,
    audioAmplitude: Float,
    partialTranscript: String,
    activeProviderLabel: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val inf = rememberInfiniteTransition(label = "voice_flow")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "voice_phase"
    )
    val smoothAmp by animateFloatAsState(
        targetValue = when (orbState) {
            OrbState.LISTENING -> (0.28f + audioAmplitude * 0.72f).coerceIn(0.15f, 1f)
            OrbState.SPEAKING -> 0.58f
            OrbState.THINKING, OrbState.PROCESSING -> 0.42f
            OrbState.WAKE_WORD -> 0.18f
            else -> 0.10f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "voice_amp"
    )
    val accent by animateColorAsState(
        targetValue = when (orbState) {
            OrbState.LISTENING -> palette.success
            OrbState.SPEAKING -> palette.primary
            OrbState.THINKING, OrbState.PROCESSING -> palette.secondary
            OrbState.ERROR -> palette.error
            OrbState.WAKE_WORD -> palette.tertiary
            else -> palette.primary.copy(alpha = 0.75f)
        },
        label = "voice_accent"
    )

    JarvisGlassCard(
        borderColor = accent.copy(alpha = 0.55f),
        chamfered = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_flow_visualizer")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Voice flow telemetry",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            partialTranscript.isNotBlank() -> "\"$partialTranscript\""
                            orbState == OrbState.LISTENING -> "VOICE STREAM ACTIVE — SPEAK NOW"
                            orbState == OrbState.SPEAKING -> "ROBOTIC VOICE SYNTHESIS ACTIVE"
                            orbState == OrbState.THINKING -> "NEURAL ENGINE THINKING ($activeProviderLabel)"
                            orbState == OrbState.WAKE_WORD -> "HELLO JARVIS STANDBY ARMED"
                            else -> "READY • $activeProviderLabel"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (partialTranscript.isNotBlank()) palette.textPrimary else accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = orbState.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                ) {
                    val barCount = 28
                    val slotW = size.width / barCount
                    val barW = slotW * 0.54f
                    val centerY = size.height / 2f
                    for (i in 0 until barCount) {
                        val normDist = kotlin.math.abs((i - barCount / 2f) / (barCount / 2f))
                        val envelope = (1f - normDist * 0.55f).coerceIn(0.25f, 1f)
                        val wave = (0.5f + 0.5f * sin(phase + i * 0.45f)).coerceIn(0.1f, 1f)
                        val barH = (size.height * (0.14f + 0.86f * smoothAmp * wave * envelope))
                            .coerceIn(3.dp.toPx(), size.height)
                        val x = i * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = accent.copy(alpha = (0.45f + 0.55f * wave).coerceIn(0f, 1f)),
                            topLeft = Offset(x, centerY - barH / 2f),
                            size = androidx.compose.ui.geometry.Size(barW, barH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

/**
 * Press-and-Hold enrollment button: user holds down while saying "Hello JARVIS",
 * then releases to capture & save their personalized acoustic voiceprint (up to 5 samples).
 */
@Composable
fun HoldToEnrollWakeButton(
    voiceprintCount: Int,
    isEnrolling: Boolean,
    onPressStart: () -> Unit,
    onPressRelease: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val haptics = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed || isEnrolling) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "hold_enroll_scale"
    )
    val bgColor = if (pressed || isEnrolling) {
        palette.success.copy(alpha = 0.24f)
    } else {
        palette.primary.copy(alpha = 0.14f)
    }
    val borderCol = if (pressed || isEnrolling) palette.success else palette.primary

    Surface(
        modifier = modifier
            .scale(scale)
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPressStart()
                        val released = try {
                            tryAwaitRelease()
                        } catch (_: Exception) {
                            false
                        }
                        pressed = false
                        if (released) onPressRelease() else onCancel()
                    }
                )
            }
            .testTag("hold_enroll_wake_button"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.2.dp, borderCol)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = "Hold and say Hello JARVIS",
                tint = borderCol,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (pressed || isEnrolling) {
                    "Recording... Release after \"Hello JARVIS\""
                } else {
                    "Hold & Say \"Hello JARVIS\" ($voiceprintCount/5)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LiveSensorStatusPill(
    label: String,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(activeColor.copy(alpha = 0.16f))
            .border(1.dp, activeColor.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(activeColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textPrimary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun ActionConfirmationDialog(
    confirmation: ActionConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val (title, message) = when (confirmation) {
        is ActionConfirmation.MakeCall -> {
            val simText = if (confirmation.simSlot >= 0) " via SIM ${confirmation.simSlot + 1}" else ""
            "Confirm Outgoing Call" to "Place call to ${confirmation.contactName ?: confirmation.phoneNumber} (${confirmation.phoneNumber})$simText?"
        }
        is ActionConfirmation.SendSms ->
            "Confirm SMS Message" to "Open SMS composer for ${confirmation.recipient}?"
        is ActionConfirmation.SendWhatsApp ->
            "Confirm WhatsApp Message" to "Open WhatsApp for ${confirmation.recipientName ?: confirmation.phoneOrQuery}?"
        is ActionConfirmation.AccessibilityAction ->
            "Confirm Automation Action" to confirmation.summary
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.backgroundSurface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = "Security confirmation",
                tint = palette.primary
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_action_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primary,
                    contentColor = palette.backgroundDeep
                )
            ) {
                Text("Confirm")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_action_button")
            ) {
                Text("Cancel", color = palette.textPrimary)
            }
        }
    )
}
