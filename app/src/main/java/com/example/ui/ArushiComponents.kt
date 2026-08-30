package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AssistantState
import com.example.model.ChatMessage
import com.example.model.ContactInfo
import com.example.model.MessageSender
import com.example.model.ToolExecutionResult
import com.example.ui.theme.ArushiAccent
import com.example.ui.theme.ArushiPrimary
import com.example.ui.theme.ArushiSecondary
import com.example.ui.theme.ArushiTertiary
import com.example.ui.theme.VoiceOrbGlowEnd
import com.example.ui.theme.VoiceOrbGlowMid
import com.example.ui.theme.VoiceOrbGlowStart
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ArushiVoiceOrb(
    assistantState: AssistantState,
    inputAmplitude: Float,
    outputAmplitude: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val infiniteTransition = rememberInfiniteTransition(label = "OrbTransition")

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Pulse"
    )

    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "Rotation"
    )

    val activeAmplitude = when (assistantState) {
        AssistantState.LISTENING -> inputAmplitude
        AssistantState.SPEAKING -> outputAmplitude
        else -> 0.05f
    }

    val dynamicMultiplier = 1f + (activeAmplitude * 0.45f)

    Box(
        modifier = modifier
            .size(160.dp)
            .clip(CircleShape)
            .clickable { onClick() }
            .testTag("voice_orb_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = (size.minDimension / 2f) * 0.72f * pulseScale * dynamicMultiplier

            // Outer ambient glow ring
            val outerGlowBrush = Brush.radialGradient(
                colors = listOf(
                    VoiceOrbGlowStart.copy(alpha = 0.35f + (activeAmplitude * 0.4f)),
                    VoiceOrbGlowMid.copy(alpha = 0.15f),
                    Color.Transparent
                ),
                center = center,
                radius = baseRadius * 1.35f
            )
            drawCircle(brush = outerGlowBrush, radius = baseRadius * 1.35f, center = center)

            // Dynamic waveform orbit rings
            drawCircle(
                color = VoiceOrbGlowMid.copy(alpha = 0.4f + (activeAmplitude * 0.5f)),
                radius = baseRadius * 1.12f,
                center = center,
                style = Stroke(width = 2.5.dp.toPx())
            )

            drawCircle(
                color = VoiceOrbGlowEnd.copy(alpha = 0.3f + (activeAmplitude * 0.4f)),
                radius = baseRadius * 0.95f,
                center = center,
                style = Stroke(width = 1.8.dp.toPx())
            )

            // Inner core sphere with rich gradient
            val coreGradient = Brush.linearGradient(
                colors = when (assistantState) {
                    AssistantState.LISTENING -> listOf(ArushiSecondary, ArushiPrimary, VoiceOrbGlowStart)
                    AssistantState.THINKING -> listOf(ArushiTertiary, ArushiPrimary, ArushiSecondary)
                    AssistantState.SPEAKING -> listOf(VoiceOrbGlowEnd, ArushiPrimary, ArushiSecondary)
                    AssistantState.EXECUTING_ACTION -> listOf(ArushiSecondary, ArushiAccent, ArushiPrimary)
                    else -> listOf(ArushiPrimary, VoiceOrbGlowStart, ArushiSecondary)
                },
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )

            drawCircle(
                brush = coreGradient,
                radius = baseRadius * 0.75f,
                center = center
            )
        }

        // Center status icon or glyph
        Icon(
            imageVector = when (assistantState) {
                AssistantState.LISTENING -> Icons.Default.Mic
                AssistantState.SPEAKING -> Icons.Default.PlayArrow
                AssistantState.THINKING -> Icons.Default.Face
                else -> Icons.Default.Mic
            },
            contentDescription = "Voice State Icon",
            tint = Color.White,
            modifier = Modifier.size(38.dp)
        )
    }
}

@Composable
fun ToolExecutionBadge(
    result: ToolExecutionResult,
    modifier: Modifier = Modifier
) {
    val isSuccess = result.isSuccess
    val (icon, bgCol, borderCol) = when (result.toolName) {
        "openWhatsApp" -> Triple(
            Icons.Default.CheckCircle,
            Color(0xFF0F382E),
            Color(0xFF25D366)
        )
        "makeCall", "callContact" -> Triple(
            Icons.Default.Phone,
            Color(0xFF1E2845),
            Color(0xFF4B7BEC)
        )
        "openSettings" -> Triple(
            Icons.Default.Settings,
            Color(0xFF2D223B),
            Color(0xFFA55EEA)
        )
        else -> Triple(
            if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Warning,
            if (isSuccess) Color(0xFF1A332C) else Color(0xFF381D23),
            if (isSuccess) Color(0xFF20BF6B) else Color(0xFFEB3B5A)
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bgCol),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderCol.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = borderCol,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (result.toolName) {
                        "openWhatsApp" -> "📱 WhatsApp Bridge"
                        "callContact" -> "📞 Call Contact Action"
                        "makeCall" -> "📞 Direct Phone Dialer"
                        "openApp" -> "🚀 App Launcher"
                        "openSettings" -> "⚙️ System Settings"
                        "openUrl" -> "🌐 Web Browser Link"
                        else -> "⚡ Action Executed"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = borderCol
                )
                Text(
                    text = result.summary,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.95f),
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
fun ContactDisambiguationCard(
    contacts: List<ContactInfo>,
    onContactSelected: (ContactInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E2138)),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, ArushiSecondary.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = ArushiSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Multiple Contacts Found — Tap to Call",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ArushiSecondary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            contacts.forEach { contact ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onContactSelected(contact) }
                        .testTag("contact_item_${contact.name}"),
                    color = Color(0xFF292C4A),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = contact.name,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                            Text(
                                text = "${contact.type}: ${contact.phoneNumber}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                        IconButton(
                            onClick = { onContactSelected(contact) },
                            modifier = Modifier
                                .size(36.dp)
                                .background(ArushiSecondary, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Phone,
                                contentDescription = "Call ${contact.name}",
                                tint = Color(0xFF0D0E1A),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessageBubble(
    message: ChatMessage,
    onContactSelected: (ContactInfo) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isUser = message.sender == MessageSender.USER
    val isSystem = message.sender == MessageSender.SYSTEM
    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = 8.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            modifier = Modifier.padding(bottom = 2.dp)
        ) {
            Text(
                text = when (message.sender) {
                    MessageSender.USER -> "You"
                    MessageSender.ARUSHI -> "Arushi"
                    MessageSender.SYSTEM -> "System"
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isUser) ArushiSecondary else ArushiTertiary
            )
            if (message.language != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = ArushiPrimary.copy(alpha = 0.25f)
                ) {
                    Text(
                        text = message.language,
                        fontSize = 9.sp,
                        color = ArushiSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = timeFormat.format(Date(message.timestamp)),
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.5f)
            )
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = when {
                isUser -> Color(0xFF2C2556)
                isSystem -> Color(0xFF1E2433)
                else -> Color(0xFF1E1E34)
            },
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (isUser) ArushiPrimary.copy(alpha = 0.4f) else ArushiSecondary.copy(alpha = 0.25f)
            ),
            modifier = Modifier.testTag("chat_bubble_${message.id}")
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = message.text,
                    fontSize = 14.sp,
                    color = Color.White,
                    lineHeight = 20.sp
                )

                // If a tool was executed as part of this turn
                if (message.toolExecution != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ToolExecutionBadge(result = message.toolExecution)

                    if (message.toolExecution.multipleContacts.isNotEmpty()) {
                        ContactDisambiguationCard(
                            contacts = message.toolExecution.multipleContacts,
                            onContactSelected = onContactSelected
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WakeWordStatusCard(
    isEnabled: Boolean,
    statusText: String,
    lastDetectedWakeWord: String?,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "WakeWordPulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Glow"
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isEnabled) Color(0xFF1B1B36) else Color(0xFF161622)
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isEnabled) ArushiSecondary.copy(alpha = glowAlpha) else Color.White.copy(alpha = 0.1f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("wakeword_status_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            if (isEnabled) ArushiSecondary.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Wake Word",
                        tint = if (isEnabled) ArushiSecondary else Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "“Hey Aarushi” Wake Word",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        if (isEnabled) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(ArushiSecondary, CircleShape)
                            )
                        }
                    }

                    Text(
                        text = if (isEnabled) statusText else "Tap switch to enable background voice detection",
                        fontSize = 11.sp,
                        color = if (isEnabled) ArushiSecondary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.5f),
                        maxLines = 1
                    )
                }
            }

            androidx.compose.material3.Switch(
                checked = isEnabled,
                onCheckedChange = onToggle,
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ArushiSecondary,
                    uncheckedThumbColor = Color.Gray,
                    uncheckedTrackColor = Color(0xFF2C2D3A)
                ),
                modifier = Modifier.testTag("wakeword_toggle_switch")
            )
        }
    }
}

