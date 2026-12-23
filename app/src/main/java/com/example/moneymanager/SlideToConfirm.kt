package com.example.moneymanager

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Tombol geser untuk menyimpan: tarik kenop ke ujung kanan (>= 85%) untuk mengonfirmasi, kalau dilepas lebih awal kenop kembali.
 * Pembaca layar memakai aksi klik biasa, jadi tidak perlu menggeser. Nonaktif = abu-abu dan tidak bisa ditarik.
 */
@Composable
fun SlideToConfirm(label: String, enabled: Boolean, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val knob = 52.dp
    val pad = 4.dp
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableFloatStateOf(0f) }
    var raw by remember { mutableFloatStateOf(0f) }
    val maxPx = (width - with(density) { (knob + pad * 2).toPx() }).coerceAtLeast(1f)
    val progress = (offset.value / maxPx).coerceIn(0f, 1f)
    val track = if (enabled) ButtonFill else Hairline.copy(alpha = 0.14f)
    val onTrack = if (enabled) OnButton else Dim
    Box(
        modifier.fillMaxWidth().height(knob + pad * 2).then(if (enabled) Modifier.clip(RoundedCornerShape(50)).background(track) else Modifier.controlBase(RoundedCornerShape(50), track))
            .onSizeChanged { width = it.width.toFloat() }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
                if (enabled) onClick(label) { onConfirm(); true } else disabled()
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Text(label, color = onTrack.copy(alpha = (1f - progress * 1.4f).coerceIn(0f, 1f)), fontSize = 15.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center))
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt() + with(density) { pad.roundToPx() }, 0) }
                .size(knob).clip(CircleShape).background(if (enabled) Color.White else Color.White.copy(alpha = 0.6f))
                .draggable(
                    enabled = enabled, orientation = Orientation.Horizontal,
                    onDragStarted = { raw = offset.value },
                    state = rememberDraggableState { d -> raw = (raw + d).coerceIn(0f, maxPx); val to = raw; scope.launch { offset.snapTo(to) } },
                    onDragStopped = {
                        if (offset.value >= maxPx * 0.85f) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onConfirm()
                        }
                        offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 400f))
                    }
                ),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = if (enabled) (ThemeState.theme?.let { it.ctaInk.takeIf { c -> c.luminance() < 0.4f } ?: it.cta } ?: Sky) else Color(0xFF4A4A50), modifier = Modifier.size(22.dp)) }
    }
}
