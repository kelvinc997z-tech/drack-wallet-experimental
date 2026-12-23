package com.example.moneymanager.lg

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp

/**
 * Tampilan polos dari [LiquidBottomTabs] untuk Efek kaca mati: kapsul padat dan pil padat di tab aktif.
 * Gerakannya bukan animasi kedua: posisi, regangan, dan pembesaran saat ditekan dibaca dari [DampedDragAnimation]
 * yang sama dengan versi kaca. Semuanya dibaca saat menggambar, jadi bilah tidak disusun ulang tiap frame.
 */
@Composable
internal fun BoxScope.SolidTabs(
    motion: DampedDragAnimation,
    panelOffset: () -> Float,
    tabWidth: Float,
    tabsCount: Int,
    isLtr: Boolean,
    container: Color,
    pill: Color,
    edge: Color,
    selected: Color,
    isLight: Boolean,
    content: @Composable RowScope.() -> Unit
) {
    // Kapsul dengan ikon semua tab dalam warna tidak aktif
    Row(
        Modifier
            .graphicsLayer {
                translationX = panelOffset()
                val s = lerp(1f, 1f + 16f.dp.toPx() / size.width, motion.pressProgress)
                scaleX = s
                scaleY = s
            }
            .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = if (isLight) 0.18f else 0.5f), spotColor = Color.Black.copy(alpha = if (isLight) 0.22f else 0.6f))
            .drawWithContent {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(container, cornerRadius = r)
                drawContent()
                val w = 1.dp.toPx()
                drawRoundRect(edge, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), r, style = Stroke(w))
            }
            .height(64f.dp)
            .fillMaxWidth()
            .padding(4f.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )

    // Pil padat; isi tab yang sama dalam warna aktif hanya tampak di dalam batas pil
    CompositionLocalProvider(LocalLiquidBottomTabScale provides { lerp(1f, 1.2f, motion.pressProgress) }) {
        val path = remember { Path() }
        Row(
            Modifier
                .clearAndSetSemantics {}
                .graphicsLayer { translationX = panelOffset() }
                .drawWithContent {
                    val inset = 4f.dp.toPx()
                    val at = if (isLtr) motion.value else tabsCount - 1 - motion.value
                    val v = motion.velocity / 10f
                    val w = tabWidth * motion.scaleX / (1f - (v * 0.75f).fastCoerceIn(-0.2f, 0.2f))
                    val h = 56f.dp.toPx() * motion.scaleY * (1f - (v * 0.25f).fastCoerceIn(-0.2f, 0.2f))
                    val cx = inset + (at + 0.5f) * tabWidth
                    val cy = size.height / 2
                    val r = CornerRadius(minOf(w, h) / 2)
                    path.rewind()
                    path.addRoundRect(RoundRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, r))
                    drawPath(path, pill)
                    clipPath(path) { this@drawWithContent.drawContent() }
                }
                .height(64f.dp)
                .fillMaxWidth()
                .padding(4f.dp)
                .graphicsLayer(colorFilter = ColorFilter.tint(selected)),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }

    // Pegangan seret di atas pil, sama seperti lensa versi kaca
    Box(
        Modifier
            .padding(horizontal = 4f.dp)
            .graphicsLayer { translationX = (if (isLtr) motion.value * tabWidth else size.width * (tabsCount - 1) - motion.value * tabWidth) + panelOffset() }
            .then(motion.modifier)
            .height(56f.dp)
            .fillMaxWidth(1f / tabsCount)
    )
}
