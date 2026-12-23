package com.example.moneymanager

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Satu kartu di menu tab bawah. [tab] = nomor layar di MainActivity. */
data class DealMenuItem(val label: String, val hint: String, val icon: String, val accent: Color, val tab: Int)

/** Layar yang dibuka dari tombol Menu (tidak tampil sebagai tab di bilah bawah). */
val DEAL_MENU_ITEMS: List<DealMenuItem>
    get() = listOf(
        DealMenuItem(tr("Utang & Piutang"), tr("Cicilan & jatuh tempo"), "🤝", Color(0xFFA78BFA), 10)
    )

private val DealOvershoot = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/**
 * Menu kartu dengan efek "card deal": kartu berangkat dari tumpukan di atas tombol Menu (kanan bawah)
 * dalam posisi miring, lalu mendarat lurus di tempatnya satu per satu. Saat ditutup, urutannya terbalik.
 * Sama dengan menu tab bawah di website.
 */
@Composable
fun CardDealMenu(
    visible: Boolean,
    currentTab: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    items: List<DealMenuItem> = DEAL_MENU_ITEMS
) {
    val dark = LocalIsDark.current
    val n = items.size
    val reduce = rememberReduceMotion()
    val scrim by animateFloatAsState(if (visible) 1f else 0f, tween(180), label = "dealScrim")
    val progress = items.mapIndexed { i, _ ->
        val p by animateFloatAsState(
            targetValue = if (visible) 1f else 0f,
            animationSpec = when {
                reduce -> tween(120)
                visible -> tween(durationMillis = 340, delayMillis = i * 65, easing = DealOvershoot)
                else -> tween(durationMillis = 170, delayMillis = (n - 1 - i) * 35)
            },
            label = "dealCard$i"
        )
        p
    }
    // Tidak menggambar (dan tidak menangkap sentuhan) saat tertutup sepenuhnya
    if (!visible && scrim <= 0.01f && progress.all { it <= 0.01f }) return

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrim }
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 104.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag("card_deal_menu"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val rows = items.chunked(2)
            rows.forEachIndexed { r, rowItems ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // baris ganjil terakhir: kartu di kanan, dekat tombol Menu
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                    rowItems.forEachIndexed { c0, item ->
                        val c = if (rowItems.size == 1) 1 else c0
                        val i = r * 2 + c0
                        val p = progress[i]
                        val selected = item.tab == currentTab
                        Column(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 108.dp)
                                .graphicsLayer {
                                    val rest = 1f - p
                                    alpha = p.coerceIn(0f, 1f)
                                    if (!reduce) {
                                        // Kolom kiri menempuh jarak lebih jauh dari tombol Menu di kanan bawah
                                        translationX = rest * (if (c == 0) 150.dp.toPx() else 24.dp.toPx())
                                        translationY = rest * (120.dp.toPx() + (rows.size - 1 - r) * 60.dp.toPx())
                                        rotationZ = rest * (16f - i * 6f)
                                        val s = 0.55f + 0.45f * p
                                        scaleX = s
                                        scaleY = s
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                    }
                                }
                                .clip(RoundedCornerShape(22.dp))
                                // Tema bergambar: alas blur seperti lembar bawah, supaya teks layar di belakang menu tidak ikut terbaca
                                .then(
                                    if (isPictureTheme() && LocalSceneryBlur.current != null) Modifier.sceneryPlate(0.dp, sheetVeil(ThemeState.theme!!), rim = false, cover = true)
                                    else Modifier.background(if (dark) Color(0xFF241B27).copy(alpha = 0.78f) else DialogSurface.copy(alpha = 0.80f))
                                )
                                .glassSurface(RoundedCornerShape(22.dp), tint = item.accent, tintAlpha = 0.08f)
                                .border(
                                    1.dp,
                                    if (selected) item.accent.copy(alpha = 0.8f) else if (dark) Color.White.copy(alpha = 0.14f) else Hairline.copy(alpha = 0.14f),
                                    RoundedCornerShape(22.dp)
                                )
                                .pressScale(targetScale = 0.96f, enabled = visible) { onSelect(item.tab) }
                                .padding(16.dp)
                                .testTag("deal_card_${item.tab}")
                        ) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(item.accent.copy(alpha = if (selected) 0.30f else 0.16f)),
                                contentAlignment = Alignment.Center
                            ) { if (item.tab == 7) CoupleThumb(Modifier.size(30.dp)) else AppIcon(item.icon, tint = item.accent, size = 22.dp) }
                            Spacer(Modifier.height(10.dp))
                            Text(item.label, color = if (dark) Color(0xFFF4EEF3) else Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.hint, color = if (dark) Color(0xFFB9AFBB) else Dim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}


/** Gambar mungil Ruang Pasangan: dua wajah ramah yang bersebelahan dengan hati kecil di atasnya. */
@Composable
fun CoupleThumb(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        fun face(cx: Float, skin: Color, hair: Color) {
            val r = w * 0.27f; val c = androidx.compose.ui.geometry.Offset(cx, h * 0.62f)
            drawCircle(hair, r * 1.08f, androidx.compose.ui.geometry.Offset(c.x, c.y - r * 0.12f))
            drawCircle(skin, r, c)
            drawCircle(Color(0xFF3A2A33), r * 0.09f, androidx.compose.ui.geometry.Offset(c.x - r * 0.34f, c.y - r * 0.05f))
            drawCircle(Color(0xFF3A2A33), r * 0.09f, androidx.compose.ui.geometry.Offset(c.x + r * 0.34f, c.y - r * 0.05f))
            drawArc(Color(0xFF3A2A33), 20f, 140f, false, androidx.compose.ui.geometry.Offset(c.x - r * 0.3f, c.y + r * 0.02f),
                androidx.compose.ui.geometry.Size(r * 0.6f, r * 0.45f), style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.1f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            drawCircle(Color(0xFFFF9EB5).copy(alpha = 0.7f), r * 0.14f, androidx.compose.ui.geometry.Offset(c.x - r * 0.62f, c.y + r * 0.3f))
            drawCircle(Color(0xFFFF9EB5).copy(alpha = 0.7f), r * 0.14f, androidx.compose.ui.geometry.Offset(c.x + r * 0.62f, c.y + r * 0.3f))
        }
        face(w * 0.33f, Color(0xFFFFD9B8), Color(0xFF6B4A3A))
        face(w * 0.67f, Color(0xFFF6C9A6), Color(0xFFE08A4F))
        // hati kecil di tengah atas
        val hc = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.2f); val hr = w * 0.09f
        drawCircle(Color(0xFFFF5C7C), hr, androidx.compose.ui.geometry.Offset(hc.x - hr * 0.8f, hc.y))
        drawCircle(Color(0xFFFF5C7C), hr, androidx.compose.ui.geometry.Offset(hc.x + hr * 0.8f, hc.y))
        val tri = androidx.compose.ui.graphics.Path().apply {
            moveTo(hc.x - hr * 1.7f, hc.y + hr * 0.25f); lineTo(hc.x + hr * 1.7f, hc.y + hr * 0.25f); lineTo(hc.x, hc.y + hr * 2.1f); close()
        }
        drawPath(tri, Color(0xFFFF5C7C))
    }
}
