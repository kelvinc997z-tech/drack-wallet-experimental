package com.example.moneymanager

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/** Angka rupiah dengan ribuan terakhir lebih tipis/redup, mis. "Rp 48.750" + ".000". */
@Composable
fun RpSplit(value: Long, color: Color, size: TextUnit, modifier: Modifier = Modifier, once: String? = null) {
    val (head, tail) = AccountCards.splitThousands(rememberCountUp(value, once).rp())
    val color = rememberFlashColor(value, color)
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(head) }
            withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = color.copy(alpha = 0.55f))) { append(tail) }
        },
        color = color, fontSize = size, maxLines = 1, softWrap = false, modifier = modifier
    )
}

private val STRIP = 58.dp
private val CARD = 252.dp

/**
 * Rekening sebagai tumpukan kartu (gaya dompet, palet DRACK): kartu lain hanya terlihat strip atasnya (nama + saldo),
 * kartu terpilih terbuka penuh di depan. Ketuk strip → kartu naik ke depan (spring; tanpa
 * animasi bila "kurangi gerakan" aktif). Tanpa gesture geser di tumpukan: geseran vertikal tetap menggulir halaman.
 */
@Composable
fun AccountCardStack(
    accounts: List<Pair<AccountEntity, Long>>,
    stats: Map<Long, CardStats>,
    onRecord: (AccountEntity) -> Unit,
    onTransfer: (AccountEntity) -> Unit,
    onOpen: (AccountEntity, Long) -> Unit,
    modifier: Modifier = Modifier,
    showTransfer: Boolean = true
) {
    if (accounts.isEmpty()) return
    val reduce = rememberReduceMotion()
    var selectedId by rememberSaveable { mutableStateOf(accounts.last().first.id) }
    val selIdx = accounts.indexOfFirst { it.first.id == selectedId }.let { if (it < 0) accounts.lastIndex else it }
    val selected = accounts[selIdx].first.id
    val others = accounts.filter { it.first.id != selected }
    Box(
        modifier.fillMaxWidth().height(STRIP * others.size + CARD).testTag("account_stack")
    ) {
        accounts.forEach { (acc, bal) ->
            val isSel = acc.id == selected
            val slot = if (isSel) others.size else others.indexOfFirst { it.first.id == acc.id }
            val y by animateDpAsState(
                STRIP * slot,
                if (reduce) snap() else spring(dampingRatio = 0.78f, stiffness = if (AppPrefs.animation == "fast") Spring.StiffnessMedium * 2 else Spring.StiffnessMediumLow),
                label = "cardY"
            )
            AccountCard(
                acc, bal, stats[acc.id], open = isSel,
                modifier = Modifier.offset(y = y).zIndex(if (isSel) 100f else slot.toFloat()),
                onSelect = { selectedId = acc.id },
                onRecord = { onRecord(acc) }, onTransfer = { onTransfer(acc) }, onOpen = { onOpen(acc, bal) },
                showTransfer = showTransfer
            )
        }
    }
}

@Composable
private fun AccountCard(
    acc: AccountEntity, bal: Long, st: CardStats?, open: Boolean, modifier: Modifier,
    onSelect: () -> Unit, onRecord: () -> Unit, onTransfer: () -> Unit, onOpen: () -> Unit, showTransfer: Boolean = true
) {
    // Warna pilihan pengguna dulu; bila belum ada dan rekening memakai logo bank/dompet digital, kartu berwarna merek itu
    val brand = BrandLogos.find(acc.icon)
    // Kartu bank: rekening berlogo bank/dompet digital selalu memakai desain kartu bank itu; warna pilihan untuk rekening lain
    val variant = BankSkins.variantsOf(brand?.key).firstOrNull { it.id == AppPrefs.cardTemplates[acc.id] }
    val skin = BankSkins.of(brand, variant?.id)
    val cardColor = if (skin != null) skin.colors[1].toArgb().toLong() and 0xFFFFFFFFL else AppPrefs.cardColors[acc.id]
    val (top0, bottom) = AccountCards.gradient(acc.type, open, cardColor)
    val top = skin?.colors?.get(1)?.let { it.toArgb().toLong() and 0xFFFFFFFFL } ?: top0
    val fg = Color(AccountCards.textOn(top))
    // Warna latar tombol terisi (kontras dengan teks fg)
    val bg = Color(if (cardColor != null) top else AccountCards.CARD_BASE)
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().height(CARD).shadow(if (open) 14.dp else 4.dp, shape).clip(shape)
            .background(if (skin != null) Brush.linearGradient(skin.colors) else Brush.verticalGradient(listOf(Color(top), Color(bottom))))
            .then(if (skin != null) Modifier.drawBehind { drawBankPattern(skin) } else Modifier)
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .then(if (open) Modifier else Modifier.clickable(onClickLabel = tr("Buka kartu"), onClick = onSelect))
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("account_card_${acc.id}")
    ) {
        // Strip atas (selalu terlihat): logo, nama, saldo
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(fg.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                AccountLogo(acc, size = if (BrandLogos.find(acc.icon) != null) 28.dp else 16.dp, tint = fg)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(acc.name, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (open) Text(variant?.name ?: tr(AccountType.from(acc.type).title), color = fg, fontSize = 11.sp, maxLines = 1)
            }
            if (!open) Text(bal.rp(), color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            else if (skin != null) ContactlessMark(fg)
        }
        if (open) {
            Spacer(Modifier.height(14.dp))
            Text(tr("Saldo"), color = fg, fontSize = 11.sp)
            RpSplit(bal, fg, 28.sp, once = "card_${acc.id}")
            if (skin != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                CardChip()
                Spacer(Modifier.width(10.dp))
                Text("•••• •••• •••• " + BankSkins.last4(acc.id), color = fg.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
                Spacer(Modifier.weight(1f))
                Text("GPN", color = fg.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
            }
            Text(tr("Keluar minggu ini {0}", (st?.weekOut ?: 0L).rp()), color = fg, fontSize = 12.sp)
            Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                val pts = st?.spark.orEmpty()
                if (pts.size >= 2) Sparkline(pts, fg, Modifier.fillMaxSize().semantics { contentDescription = tr("Grafik saldo 30 hari") })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CardPill("+ " + tr("Catat"), fg, bg, filled = true, onClick = onRecord, tag = "card_record_${acc.id}")
                if (showTransfer) CardPill(tr("Transfer"), fg, bg, filled = false, onClick = onTransfer, tag = "card_transfer_${acc.id}")
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape).background(fg).clickable(onClickLabel = tr("Detail rekening"), onClick = onOpen).testTag("card_open_${acc.id}"),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = tr("Detail rekening"), tint = bg, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
private fun CardPill(text: String, fg: Color, bg: Color, filled: Boolean, onClick: () -> Unit, tag: String) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.height(40.dp).clip(shape).background(if (filled) fg else Color.Transparent).border(1.5.dp, fg, shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp).testTag(tag),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (filled) bg else fg, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}

@Composable
private fun Sparkline(points: List<Long>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val min = points.min(); val max = points.max()
        val span = (max - min).coerceAtLeast(1).toFloat()
        val step = size.width / (points.size - 1)
        val p = Path()
        points.forEachIndexed { i, v ->
            val o = Offset(i * step, size.height - (v - min) / span * size.height * 0.9f - size.height * 0.05f)
            if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
        }
        drawPath(p, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Header tumpukan kartu: "N dompet · total saldo", angka besar, tombol filter & tambah. */
@Composable
fun AccountStackHeader(count: Int, total: Long, filterOn: Boolean, onFilter: () -> Unit, onAdd: () -> Unit, filterLabel: String) {
    // FlowRow: bila angka panjang tidak muat di samping tombol, tombol turun satu baris (bukan memotong angka)
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        // Teks di atas wallpaper bermotif: dialasi panel tema supaya terbaca
        Column(Modifier.themeScrim(14.dp, 10.dp)) {
            Text(tr("{0} dompet · total saldo", count), color = appTextPrimary().copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            RpSplit(total, appTextPrimary(), 32.sp, Modifier.testTag("stack_total"), once = "stack_total")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeaderBtn(filterLabel, filterOn, onFilter, "btn_stack_filter")
            HeaderBtn("+ " + tr("Tambah"), true, onAdd, "btn_stack_add")
        }
    }
}

@Composable
private fun HeaderBtn(text: String, strong: Boolean, onClick: () -> Unit, tag: String, minH: Dp = 40.dp) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.heightIn(min = minH).glassSurface(shape, tint = if (strong) appTextPrimary() else null, tintAlpha = if (solidTheme()) 1f else 0.82f)
            .clickable(onClick = onClick).padding(horizontal = 14.dp).testTag(tag),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (strong) (com.example.moneymanager.inverseOnInk()) else appTextPrimary(), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}
