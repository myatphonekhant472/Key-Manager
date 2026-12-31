package me.gcworld.keymanager

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Whole-theme palette (fixed Outline green). */
data class Palette(
    val bgTop: Color,
    val bgBottom: Color,
    val button: Color,
    val accent: Color,      // mint / sky — borders, progress, highlights
    val accent2: Color,     // second gradient stop for liquid glass
    val glow: Color,        // aurora background glow
    val text: Color,
    val muted: Color
)

val OutlinePalette = Palette(
    bgTop = Color(0xFF063F35),
    bgBottom = Color(0xFF010806),
    button = Color(0xFF0EA5A4),
    accent = Color(0xFF2EE6A8),
    accent2 = Color(0xFF14B8A6),
    glow = Color(0xFF10B981),
    text = Color(0xFFFFFFFF),
    muted = Color(0xFFBFE9DC)
)

fun Palette.backgroundBrush(): Brush = Brush.linearGradient(
    listOf(bgTop, bgBottom),
    start = Offset.Zero,
    end = Offset(900f, 1600f)
)

/**
 * Flat card surface: solid dark fill, thin subtle border, no shadow
 * and no glass gradient, so nothing shows through behind the text.
 */
fun Modifier.glass(
    palette: Palette,
    shape: Shape = RoundedCornerShape(27.dp),
    strong: Boolean = false
): Modifier = this
    .clip(shape)
    .background(
        androidx.compose.ui.graphics.lerp(
            palette.bgTop, palette.bgBottom,
            if (strong) 0.45f else 0.55f
        )
    )
    .border(
        1.dp,
        Color.White.copy(alpha = if (strong) 0.14f else 0.10f),
        shape
    )

/** Aurora glow background behind every screen; blobs drift slowly. */
@Composable
fun LiquidBackground(palette: Palette, plain: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "liquid")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(16000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )
    val drift2 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(21000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift2"
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(palette.backgroundBrush())
    ) {
        if (plain) return@Box
        Canvas(
            Modifier
                .fillMaxSize()
                .blur(60.dp)
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(palette.accent.copy(alpha = 0.38f), Color.Transparent)
                ),
                radius = size.minDimension * (0.58f + drift * 0.10f),
                center = Offset(
                    size.width * (0.02f + drift * 0.14f),
                    size.height * (0.00f + drift2 * 0.07f)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(palette.accent2.copy(alpha = 0.30f), Color.Transparent)
                ),
                radius = size.minDimension * (0.54f + drift2 * 0.10f),
                center = Offset(
                    size.width * (1.04f - drift2 * 0.13f),
                    size.height * (0.16f + drift * 0.12f)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(palette.glow.copy(alpha = 0.28f), Color.Transparent)
                ),
                radius = size.minDimension * (0.62f + drift * 0.08f),
                center = Offset(
                    size.width * (0.46f + drift2 * 0.16f),
                    size.height * (1.06f - drift * 0.06f)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFA78BFA).copy(alpha = 0.14f), Color.Transparent)
                ),
                radius = size.minDimension * (0.38f + drift2 * 0.08f),
                center = Offset(
                    size.width * (0.78f - drift * 0.16f),
                    size.height * (0.56f + drift2 * 0.14f)
                )
            )
        }
        // Gentle top sheen so glass edges catch the light.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.07f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.18f)
                        )
                    )
                )
        )
    }
}

/**
 * Primary liquid button: gradient glass fill,
 * tinted ripple + light haptic.
 */
@Composable
fun PressButton(
    text: String,
    palette: Palette,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.98f else 1f, tween(130), label = "btnFeedback"
    )
    val haptic = LocalHapticFeedback.current
    val brush = when {
        !enabled -> Brush.linearGradient(
            listOf(palette.button.copy(alpha = 0.35f), palette.accent2.copy(alpha = 0.25f))
        )
        danger -> Brush.linearGradient(
            listOf(Color(0xFFB91C1C).copy(alpha = 0.85f), Color(0xFF7F1D1D).copy(alpha = 0.8f))
        )
        else -> Brush.linearGradient(
            listOf(
                palette.accent.copy(alpha = 0.88f),
                palette.button.copy(alpha = 0.82f),
                palette.accent2.copy(alpha = 0.78f)
            )
        )
    }
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (enabled) 16.dp else 4.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.3f),
                spotColor = palette.glow.copy(alpha = 0.45f)
            )
            .clip(shape)
            .background(brush)
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (enabled) 0.65f else 0.25f),
                        Color.White.copy(alpha = 0.18f)
                    )
                ),
                shape
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = palette.accent),
                enabled = enabled
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 18.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) Color.White else palette.muted,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Small selectable chip (plan / GB / months). */
@Composable
fun Chip(
    text: String,
    selected: Boolean,
    palette: Palette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.96f else 1f, tween(130), label = "chipFeedback"
    )
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .scale(scale)
            .then(
                if (selected) {
                    Modifier
                        .shadow(12.dp, shape, spotColor = palette.glow.copy(alpha = 0.45f))
                        .clip(shape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    palette.accent.copy(alpha = 0.85f),
                                    palette.accent2.copy(alpha = 0.75f)
                                )
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.42f), shape)
                } else {
                    Modifier.glass(palette, shape)
                }
            )
            .clickable(interactionSource = interaction, indication = ripple(color = palette.accent)) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) Color.White else palette.muted,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    palette: Palette,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    password: Boolean = false,
    number: Boolean = false,
    placeholder: String = "",
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder, color = palette.muted.copy(alpha = 0.6f)) }
        } else null,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        visualTransformation = if (password) PasswordVisualTransformation()
                               else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Number else KeyboardType.Text
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.text,
            unfocusedTextColor = palette.text,
            focusedBorderColor = Color.White.copy(alpha = 0.65f),
            unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
            cursorColor = palette.accent,
            focusedLabelColor = palette.accent,
            unfocusedLabelColor = palette.muted,
            focusedContainerColor = palette.bgTop.copy(alpha = 0.62f),
            unfocusedContainerColor = palette.bgTop.copy(alpha = 0.54f)
        ),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = palette.glow.copy(alpha = 0.25f)
            )
    )
}

/** Liquid usage bar with a slow shine sweep. Amber/red as it fills. */
@Composable
fun ProgressThin(fraction: Float, palette: Palette, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        spring(dampingRatio = 0.82f, stiffness = 90f),
        label = "progress"
    )
    val transition = rememberInfiniteTransition(label = "shine")
    val shine by transition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(3400),
            repeatMode = RepeatMode.Restart
        ),
        label = "shineX"
    )
    val fillBrush = when {
        fraction >= 0.95f -> Brush.horizontalGradient(
            listOf(Color(0xFFFF6B6B), Color(0xFFFCA5A5))
        )
        fraction >= 0.8f -> Brush.horizontalGradient(
            listOf(Color(0xFFFFC24B), Color(0xFFFDE68A))
        )
        else -> Brush.horizontalGradient(listOf(palette.accent, palette.accent2))
    }
    Box(
        modifier = modifier
            .height(9.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .height(9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(fillBrush)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * shine
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.45f),
                            Color.Transparent
                        ),
                        startX = x - size.width * 0.22f,
                        endX = x + size.width * 0.22f
                    )
                )
            }
        }
    }
}

/**
 * Compact key row: avatar initial, name, used/limit, thin progress,
 * % + days left on the right. Expiring soon (<=3 days) highlights amber/red.
 */
@Composable
fun KeyRow(
    name: String,
    subtitle: String,
    usedBytes: Long,
    limitBytes: Long?,
    daysLeft: Int?,
    palette: Palette,
    statusText: String? = null,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.985f else 1f, tween(130), label = "rowFeedback"
    )
    val haptic = LocalHapticFeedback.current
    val urgent = daysLeft != null && daysLeft <= 3
    val shape = RoundedCornerShape(27.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .glass(palette, shape)
            .then(
                if (pressed) Modifier.border(
                    1.dp, palette.accent.copy(alpha = 0.7f), shape
                ) else Modifier
            )
            .then(
                when {
                    daysLeft != null && daysLeft < 0 -> Modifier.border(
                        1.dp, Color(0xFFFF6B6B).copy(alpha = 0.75f), shape
                    )
                    urgent -> Modifier.border(
                        1.dp, Color(0xFFFFC24B).copy(alpha = 0.75f), shape
                    )
                    else -> Modifier
                }
            )
            .clickable(interactionSource = interaction, indication = ripple(color = palette.accent)) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 15.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
                .shadow(10.dp, RoundedCornerShape(17.dp), spotColor = palette.glow.copy(alpha = 0.4f))
                .clip(RoundedCornerShape(17.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.34f),
                            palette.accent.copy(alpha = 0.28f),
                            palette.accent2.copy(alpha = 0.22f)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.42f), RoundedCornerShape(17.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                Util.initialOf(name),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    color = palette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (statusText != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (isActive) Color(0xFF2EE6A8)
                                else Color.White.copy(alpha = 0.35f)
                            )
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        statusText,
                        color = if (isActive) Color(0xFF2EE6A8) else palette.muted,
                        fontSize = 12.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
            Text(
                subtitle,
                color = palette.muted,
                fontSize = 13.sp,
                maxLines = 1
            )
            Spacer(Modifier.height(10.dp))
            ProgressThin(Util.fractionUsed(usedBytes, limitBytes), palette, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            val pct = Util.percentUsed(usedBytes, limitBytes)
            Text(
                if (pct != null) "$pct%" else "∞",
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                when {
                    daysLeft == null -> "သက်တမ်း —"
                    daysLeft < 0 -> "ကုန်ပြီ ${-daysLeft} ရက်"
                    daysLeft == 0 -> "ဒီနေ့ကုန်"
                    else -> "$daysLeft ရက်ကျန်"
                },
                color = when {
                    daysLeft != null && daysLeft < 0 -> Color(0xFFFF6B6B)
                    urgent -> Color(0xFFFFC24B)
                    else -> palette.muted
                },
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun ErrorBox(message: String, palette: Palette, onRetry: (() -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .glass(palette, RoundedCornerShape(24.dp))
            .background(Color(0xFF7D1F1F).copy(alpha = 0.28f))
            .border(1.dp, Color(0xFFFF8A8A).copy(alpha = 0.65f), RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Text(message, color = Color(0xFFFFE3E3), fontSize = 15.sp)
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            PressButton("ပြန်ကြိုးစားမယ် (Retry)", palette) { onRetry() }
        }
    }
}

@Composable
fun InfoText(text: String, palette: Palette) {
    Box(
        Modifier
            .fillMaxWidth()
            .glass(palette, RoundedCornerShape(22.dp))
            .padding(horizontal = 15.dp, vertical = 13.dp)
    ) {
        Text(text, color = palette.muted, fontSize = 14.sp, lineHeight = 20.sp)
    }
}
