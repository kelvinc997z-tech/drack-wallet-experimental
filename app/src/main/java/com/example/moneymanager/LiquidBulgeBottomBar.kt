package com.example.moneymanager

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.min

/** Penanda tombol Menu di bilah bawah (bukan nomor layar). */
const val NAV_MENU_TAB = -1

data class NavBulgeItem(
    val label: String,
    val icon: ImageVector,
    val iconSelected: ImageVector,
    val targetTab: Int
)

/**
 * Bentuk bar dengan tonjolan cairan di tepi atas.
 * Semua ukuran dalam px. [bulgeCenterX] mengikuti posisi tab aktif (teranimasi).
 */
private class LiquidBulgeShape(
    private val bulgeCenterX: Float,
    private val bulgeHalfWidth: Float,
    private val bulgeHeight: Float,
    private val topInset: Float,
    private val topCorner: Float,
    private val bottomCorner: Float
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val top = topInset
        val rt = topCorner

        val body = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f, top = top, right = w, bottom = size.height,
                    topLeftCornerRadius = CornerRadius(rt, rt),
                    topRightCornerRadius = CornerRadius(rt, rt),
                    bottomRightCornerRadius = CornerRadius(bottomCorner, bottomCorner),
                    bottomLeftCornerRadius = CornerRadius(bottomCorner, bottomCorner)
                )
            )
        }

        // Tonjolan hanya berdiri di bagian tepi atas yang lurus (di luar lengkung sudut),
        // sehingga menyempit di dekat dinding — seperti cairan yang terhimpit.
        val cx = bulgeCenterX.coerceIn(rt * 2f, w - rt * 2f)
        val hw = min(bulgeHalfWidth, min(cx - rt, w - cx - rt)).coerceAtLeast(rt)
        val bh = bulgeHeight

        val bulge = Path().apply {
            moveTo(cx - hw, top + 2f)
            lineTo(cx - hw, top)
            cubicTo(cx - hw * 0.5f, top, cx - hw * 0.55f, top - bh, cx, top - bh)
            cubicTo(cx + hw * 0.55f, top - bh, cx + hw * 0.5f, top, cx + hw, top)
            lineTo(cx + hw, top + 2f)
            close()
        }

        return Outline.Generic(Path.combine(PathOperation.Union, body, bulge))
    }
}

/**
 * Bottom navigation "Liquid Bulge".
 * - Tepi atas bar menggembung (liquid crest) tepat di atas tab aktif.
 * - Saat berpindah tab, tonjolan mengalir dengan pegas: melebar & memipih selama bergerak,
 *   lalu kembali membulat ketika berhenti — layaknya tetesan cairan.
 * - Gelembung aktif mengangkat ikon ke dalam tonjolan.
 */
@Composable
fun LiquidBulgeBottomBar(
    currentTab: Int,
    onTabSelected: (Int) -> Unit,
    onFabClick: () -> Unit,
    modifier: Modifier = Modifier,
    fabOpen: Boolean = false,
    /** Menu kartu (Analisis, Utang & Piutang, DeFi, Pasangan, Pengingat, Akun) sedang terbuka. */
    menuOpen: Boolean = false,
    onMenuClick: () -> Unit = {},
    /** Tombol + di samping bilah. Mati secara bawaan: catat transaksi ada di kartu saldo Beranda. */
    showFab: Boolean = false,
    /** Pengaturan → Gaya bilah navigasi: Kaca (tembus pandang + kilau) atau Bawaan (solid). */
    glass: Boolean = AppPrefs.glassFx
) {
    val fabRotation by androidx.compose.animation.core.animateFloatAsState(if (fabOpen) 45f else 0f, label = "fabRotation")
    val items = remember {
        listOf(
            NavBulgeItem(tr("Beranda"), Ph.House, Ph.House, 0),
            NavBulgeItem(tr("Mutasi"), Ph.Receipt, Ph.Receipt, 1),
            NavBulgeItem(tr("Aset"), Ph.Wallet, Ph.Wallet, 3),
            // Menu kartu tinggal satu isi (Utang & Piutang), jadi langsung jadi tab
            NavBulgeItem(tr("Utang"), Ph.Handshake, Ph.Handshake, 10)
        )
    }

    val menuIndex = items.lastIndex
    val tabIndex = items.indexOfFirst { it.targetTab == currentTab }
    // Layar dari menu (mis. Analisis, Pasangan) atau menu yang sedang terbuka → tombol Menu yang menyala
    val selectedIndex = if (menuOpen || tabIndex < 0) menuIndex else tabIndex
    val reduceMotion = rememberReduceMotion()

    val position = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        if (reduceMotion) position.snapTo(selectedIndex.toFloat())
        else position.animateTo(
            selectedIndex.toFloat(),
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        )
    }
    // Seberapa jauh tonjolan masih harus mengalir (0 = diam). Dipakai untuk efek regangan cairan.
    val travel = min(1f, abs(position.value - selectedIndex))

    val isDark = LocalIsDark.current
    val density = LocalDensity.current
    val barBg = if (ThemeState.theme.isAqua) Color(0xFFEAF3FF) else if (isDark) Color(0xFF1A1F1C) else Color.White
    val borderColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFF161A17).copy(alpha = 0.08f)
    val aqua = ThemeState.theme.isAqua
    val liquid = NavInk.bulgeBubble()
    // Ikon di dalam gelembung: gelap di atas gelembung terang, putih di atas gelembung gelap
    val onLiquid = NavInk.bulgeIcon()
    val inactive = if (isDark) Color(0xFF858D87) else Color(0xFF8C948E)

    val topInset = 18.dp
    val barHeight = 64.dp
    val hPad = 14.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp)
            .testTag("liquid_bulge_bar"),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(barHeight + topInset)
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val padPx = with(density) { hPad.toPx() }
            val tabW = (widthPx - padPx * 2) / items.size
            val centerX = padPx + (position.value + 0.5f) * tabW

            val halfW = with(density) { 34.dp.toPx() } * (1f + 0.45f * travel)
            val bulgeH = with(density) { topInset.toPx() } * (1f - 0.35f * travel)
            val shape = LiquidBulgeShape(
                bulgeCenterX = centerX,
                bulgeHalfWidth = halfW,
                bulgeHeight = bulgeH,
                topInset = with(density) { topInset.toPx() },
                topCorner = with(density) { 14.dp.toPx() },
                bottomCorner = with(density) { 26.dp.toPx() }
            )

            // Glassmorphism: konten layar yang digulir di bawah bar terlihat buram (Android 12+).
            // Perangkat lama memakai warna solid sebagai cadangan.
            val haze = LocalHazeState.current
            val canBlur = glass && haze != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            val glassBorder = if (!glass) Brush.linearGradient(listOf(borderColor, borderColor)) else Brush.linearGradient(
                if (isDark) listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.12f))
                else if (aqua) listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.65f))
                else listOf(Color.White, Color(0xFFC6CDC4).copy(alpha = 0.6f))
            )
            Box(
                Modifier
                    .matchParentSize()
                    .shadow(14.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = if (isDark) Color.Black else Color(0xFF8C948E))
                    .clip(shape)
                    .then(
                        if (canBlur) Modifier.hazeEffect(
                            state = haze!!,
                            style = HazeStyle(
                                blurRadius = 24.dp,
                                tint = HazeTint(barBg.copy(alpha = if (isDark) 0.60f else 0.68f))
                            )
                        ) else Modifier.background(if (aqua) barBg.copy(alpha = 0.42f) else if (glass) barBg.copy(alpha = if (isDark) 0.88f else 0.90f) else barBg)
                    )
                    .border(1.dp, glassBorder, shape)
                    .testTag("liquid_bulge_glass")
            )

            // Gelembung cairan di dalam tonjolan
            Canvas(Modifier.matchParentSize()) {
                val bubbleR = 22.dp.toPx() * (1f - 0.18f * travel)
                // Pusat gelembung = pusat ikon aktif yang terangkat (top 34dp + 11dp − lift 16dp)
                val cy = topInset.toPx() + 11.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(liquid.copy(alpha = if (isDark) 0.35f else 0.22f), Color.Transparent),
                        center = Offset(centerX, cy),
                        radius = bubbleR * 1.9f
                    ),
                    radius = bubbleR * 1.9f,
                    center = Offset(centerX, cy)
                )
                // Tetesan sedikit lonjong saat mengalir
                val stretch = 1f + 0.3f * travel
                drawOval(
                    color = liquid,
                    topLeft = Offset(centerX - bubbleR * stretch, cy - bubbleR / stretch),
                    size = Size(bubbleR * 2f * stretch, bubbleR * 2f / stretch)
                )
            }

            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = hPad)
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val lift by animateFloatAsState(
                        targetValue = if (selected) 1f else 0f,
                        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
                        label = "bulgeLift"
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) (if (isDark) Color.White else Color(0xFF161A17)) else inactive,
                        animationSpec = tween(200),
                        label = "bulgeLabel"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                this.selected = selected
                                contentDescription = item.label
                            }
                            .pressScale(targetScale = 0.92f) {
                                if (item.targetTab == NAV_MENU_TAB) onMenuClick()
                                else if (!selected || menuOpen) onTabSelected(item.targetTab)
                            }
                            .testTag("nav_item_${item.label.lowercase()}"),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        // Ikon: naik ke dalam gelembung saat aktif
                        Icon(
                            imageVector = if (item.targetTab == NAV_MENU_TAB && menuOpen) Icons.Filled.Close else if (selected) item.iconSelected else item.icon,
                            contentDescription = null,
                            tint = if (selected) onLiquid else inactive,
                            modifier = Modifier
                                .padding(top = topInset + 16.dp)
                                .size(22.dp)
                                .graphicsLayer {
                                    translationY = -16.dp.toPx() * lift
                                    val s = 1f + 0.1f * lift
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                        Text(
                            text = if (item.targetTab == NAV_MENU_TAB && menuOpen) tr("Tutup") else item.label,
                            color = labelColor,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        )
                    }
                }
            }
        }

        // Tombol tambah transaksi (opsional)
        if (showFab) Box(
            modifier = Modifier
                .padding(bottom = 4.dp)
                .size(56.dp)
                .shadow(12.dp, CircleShape, spotColor = liquid)
                .background(
                    Brush.linearGradient(listOf(liquid, if (isDark) BankBlueMid else Color(0xFF5B3DD6))),
                    CircleShape
                )
                .semantics(mergeDescendants = true) { contentDescription = tr("Catat transaksi") }
                .pressScale(targetScale = 0.9f) { onFabClick() }
                .testTag("fab_add_tx_liquid"),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = if (ThemeState.theme == null) BankOnPrimary else Color.White, modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = fabRotation })
        }
    }
}
