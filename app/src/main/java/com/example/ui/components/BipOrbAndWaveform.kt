package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.MemoryCategory
import com.example.ui.OrbVisualPhase
import com.example.ui.PendingActionPrompt
import com.example.ui.TypingFootstepsState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepViolet
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.NeonLavender
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PlasmaPurple
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PulsingPlasmaOrb(
    phase: OrbVisualPhase,
    rmsLevel: Float,
    size: Dp = 210.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orb_transition")
    val spinAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    OrbVisualPhase.THINKING -> 2200
                    OrbVisualPhase.LISTENING -> 4200
                    OrbVisualPhase.SPEAKING -> 3400
                    else -> 8500
                },
                easing = LinearEasing
            )
        ),
        label = "orb_spin"
    )

    val breath by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    OrbVisualPhase.SPEAKING -> 750
                    OrbVisualPhase.LISTENING -> 900
                    OrbVisualPhase.THINKING -> 1100
                    else -> 2600
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    val animatedRms by animateFloatAsState(
        targetValue = if (phase == OrbVisualPhase.LISTENING) rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = 300f),
        label = "orb_rms"
    )

    val primaryAccent = when (phase) {
        OrbVisualPhase.ERROR -> CoralError
        OrbVisualPhase.AWAITING_CONFIRMATION -> AmberWarning
        OrbVisualPhase.LISTENING -> ElectricBlue
        OrbVisualPhase.SPEAKING -> ElectricBlue
        else -> ElectricBlue
    }
    val secondaryAccent = when (phase) {
        OrbVisualPhase.ERROR -> Color(0xFF991B1B)
        OrbVisualPhase.AWAITING_CONFIRMATION -> Color(0xFFD97706)
        OrbVisualPhase.WAKE_STANDBY -> DeepViolet
        else -> PlasmaPurple
    }

    val interactionSource = remember { MutableInteractionSource() }
    val desc = when (phase) {
        OrbVisualPhase.SPEAKING -> "BIP is speaking. Tap to interrupt and talk."
        OrbVisualPhase.LISTENING -> "BIP is listening. Tap to stop."
        OrbVisualPhase.THINKING -> "BIP is thinking."
        else -> "Activate BIP voice assistant."
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = ElectricBlue),
                onClick = onClick
            )
            .testTag("bip_plasma_orb")
            .semantics { contentDescription = desc }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.minDimension * 0.30f
            val dynamicRadius = baseRadius * breath + (baseRadius * 0.18f * animatedRms)

            // Outer ambient nebula halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryAccent.copy(alpha = 0.28f),
                        secondaryAccent.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = this.size.minDimension * 0.50f
                ),
                radius = this.size.minDimension * 0.50f,
                center = center
            )

            // Listening ripple rings
            if (phase == OrbVisualPhase.LISTENING || phase == OrbVisualPhase.SPEAKING) {
                val ringRadius = dynamicRadius * 1.38f
                drawCircle(
                    color = primaryAccent.copy(alpha = 0.35f),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = secondaryAccent.copy(alpha = 0.24f),
                    radius = dynamicRadius * 1.56f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // Rotating plasma orbital arc 1
            rotate(degrees = spinAngle, pivot = center) {
                val arcRadius = dynamicRadius * 1.24f
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            primaryAccent.copy(alpha = 0.85f),
                            secondaryAccent.copy(alpha = 0.9f),
                            Color.Transparent
                        )
                    ),
                    startAngle = 0f,
                    sweepAngle = 220f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Counter-rotating orbital arc 2
            rotate(degrees = -spinAngle * 1.35f, pivot = center) {
                val arcRadius = dynamicRadius * 1.10f
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            NeonLavender.copy(alpha = 0.8f),
                            primaryAccent.copy(alpha = 0.6f),
                            Color.Transparent
                        )
                    ),
                    startAngle = 90f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Core plasma sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        primaryAccent.copy(alpha = 0.90f),
                        secondaryAccent.copy(alpha = 0.85f),
                        ObsidianBlack
                    ),
                    center = Offset(center.x - dynamicRadius * 0.22f, center.y - dynamicRadius * 0.22f),
                    radius = dynamicRadius * 1.15f
                ),
                radius = dynamicRadius,
                center = center
            )

            // Orbital energy nodes
            for (i in 0 until 4) {
                val theta = ((spinAngle + i * 90f) * PI / 180.0)
                val orbitR = dynamicRadius * 1.24f
                val nodePos = Offset(
                    center.x + (orbitR * cos(theta)).toFloat(),
                    center.y + (orbitR * sin(theta)).toFloat()
                )
                drawCircle(
                    color = if (i % 2 == 0) primaryAccent else NeonLavender,
                    radius = 3.dp.toPx(),
                    center = nodePos
                )
            }
        }

        // Center subtle icon indicator for listening / speaking
        if (phase == OrbVisualPhase.LISTENING) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = null,
                tint = ObsidianBlack,
                modifier = Modifier.size(30.dp)
            )
        } else if (phase == OrbVisualPhase.SPEAKING) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = ObsidianBlack,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
fun SpeakingAudioWaveform(
    onInterrupt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val phaseShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing)
        ),
        label = "wave_phase"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(44.dp)
        ) {
            val barCount = 24
            val gap = size.width / (barCount * 2f)
            val barWidth = gap
            for (i in 0 until barCount) {
                val normalizedX = i.toFloat() / barCount
                val envelope = sin(normalizedX * PI).toFloat().coerceAtLeast(0.25f)
                val wave = (0.35f + 0.65f * ((sin(phaseShift + i * 0.65f) + 1f) / 2f)) * envelope
                val barHeight = (size.height * wave).coerceAtLeast(6.dp.toPx())
                val x = i * (barWidth + gap) + gap / 2f
                val y = (size.height - barHeight) / 2f
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(ElectricBlue, PlasmaPurple)),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onInterrupt,
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricBlue),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("interrupt_speaking_button")
        ) {
            Icon(Icons.Filled.Stop, contentDescription = "Interrupt BIP", modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Tap to Interrupt & Speak")
        }
    }
}

@Composable
fun ActionConfirmationCard(
    pending: PendingActionPrompt,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightElevated),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = AmberWarning.copy(alpha = 0.16f),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = AmberWarning,
                        modifier = Modifier.padding(8.dp).size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Confirm Action",
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberWarning
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = pending.action.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("cancel_action_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel action", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = ObsidianBlack
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_action_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "Confirm action", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Confirm", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun MemorySuggestionBanner(
    suggestion: Pair<MemoryCategory, String>?,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = suggestion != null, modifier = modifier) {
        suggestion?.let { (category, content) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, PlasmaPurple.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = NeonLavender,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Remember ${category.label}?",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonLavender
                        )
                        Text(
                            text = content,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("dismiss_memory_suggestion")
                    ) {
                        Text("Skip", color = TextSecondary)
                    }
                    Button(
                        onClick = onAccept,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PlasmaPurple,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("accept_memory_suggestion")
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BipTypingFootstepsIndicator(
    footsteps: TypingFootstepsState,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = footsteps.active, modifier = modifier) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MidnightSurface),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = 4.dp,
                bottomEnd = 18.dp
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bip_typing_footsteps_indicator")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AnimatedFootstepsTrail(
                        modifier = Modifier
                            .width(96.dp)
                            .height(26.dp)
                    )
                    Text(
                        text = footsteps.currentStep.ifBlank { "BIP is typing..." },
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricBlue,
                        modifier = Modifier.weight(1f)
                    )
                    BlinkingTypingCursor()
                }

                if (footsteps.trail.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        footsteps.trail.forEach { completedStep ->
                            Surface(
                                color = PlasmaPurple.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, PlasmaPurple.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = EmeraldSuccess,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = completedStep.removeSuffix("..."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeonLavender
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedFootstepsTrail(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "bip_footsteps")
    val strideProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "footstep_stride"
    )

    Canvas(modifier = modifier) {
        val stepsCount = 6
        val stepSpacing = size.width / (stepsCount + 0.6f)
        val centerY = size.height / 2f

        for (i in 0 until stepsCount) {
            val isRightFoot = i % 2 == 1
            val x = stepSpacing * (i + 0.65f)
            val y = centerY + if (isRightFoot) 4.dp.toPx() else -4.dp.toPx()

            // Distance behind current leading step wraps smoothly across 6 steps
            val distance = (strideProgress - i + stepsCount) % stepsCount
            val alpha = when {
                distance < 0.7f -> (distance / 0.7f).coerceIn(0.25f, 1f)
                distance < 3.5f -> (1f - (distance - 0.7f) / 2.8f).coerceIn(0.14f, 1f)
                else -> 0.12f
            }
            val color = if (isRightFoot) ElectricBlue else PlasmaPurple

            // Soft glow halo around active footstep
            if (distance < 1.3f) {
                drawCircle(
                    color = color.copy(alpha = alpha * 0.28f),
                    radius = 9.dp.toPx(),
                    center = Offset(x, y)
                )
            }

            // Stylized futuristic footprint: oval sole + heel + tiny toe dot
            val soleW = 7.dp.toPx()
            val soleH = 4.5.dp.toPx()
            drawOval(
                color = color.copy(alpha = alpha),
                topLeft = Offset(x - soleW * 0.4f, y - soleH / 2f),
                size = Size(soleW, soleH)
            )
            // Heel print behind sole
            drawCircle(
                color = color.copy(alpha = alpha * 0.9f),
                radius = 1.9.dp.toPx(),
                center = Offset(x - soleW * 0.55f, y)
            )
            // Leading toe dots
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = 1.2.dp.toPx(),
                center = Offset(x + soleW * 0.72f, y - 1.2.dp.toPx())
            )
            drawCircle(
                color = color.copy(alpha = alpha * 0.85f),
                radius = 1.0.dp.toPx(),
                center = Offset(x + soleW * 0.72f, y + 1.3.dp.toPx())
            )
        }
    }
}

@Composable
fun BlinkingTypingCursor(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "typing_cursor")
    val cursorAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursor_alpha"
    )
    Box(
        modifier = modifier
            .width(8.dp)
            .height(16.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(ElectricBlue.copy(alpha = cursorAlpha))
    )
}
