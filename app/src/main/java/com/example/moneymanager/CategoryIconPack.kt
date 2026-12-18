package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class IconPackGroup(
    val title: String,
    val icon: String,
    val icons: List<String>
)

val CATEGORY_ICON_PACK = listOf(
    IconPackGroup(
        title = tr("Makanan & Minuman"),
        icon = "🍔",
        icons = listOf("🍔", "🍕", "🍜", "☕", "🍣", "🥗", "🍰", "🥩", "🍩", "🍹", "🥪", "🍎", "🍗", "🍿", "🥑", "🍺", "🍦", "🍇")
    ),
    IconPackGroup(
        title = tr("Transportasi & Jalan"),
        icon = "🚗",
        icons = listOf("🚗", "🛵", "⛽", "🚌", "🚆", "✈️", "🚕", "🚲", "🚢", "🅿️", "🎫", "🛠️", "🛴", "🚁", "⛵", "🛞", "🏎️", "🚠")
    ),
    IconPackGroup(
        title = tr("Belanja & Kebutuhan"),
        icon = "🛍️",
        icons = listOf("🛍️", "🛒", "👗", "👟", "💄", "💍", "📱", "💻", "⌚", "📦", "🎁", "🧴", "🕶️", "🎒", "🧼", "🛒", "🧢", "👠")
    ),
    IconPackGroup(
        title = tr("Tagihan & Rumah"),
        icon = "⚡",
        icons = listOf("⚡", "💧", "🏠", "🌐", "📶", "📺", "📑", "💳", "🛡️", "🔑", "🗑️", "🧹", "🔌", "🛋️", "🪴", "🚿", "💡", "🚪")
    ),
    IconPackGroup(
        title = tr("Hiburan & Hobi"),
        icon = "🎮",
        icons = listOf("🎮", "🎬", "🎵", "🏖️", "⚽", "📚", "🎨", "🎤", "🎟️", "⛺", "🎯", "📷", "🎧", "🧩", "🎸", "🎳", "🎣", "🍿")
    ),
    IconPackGroup(
        title = tr("Kesehatan & Olahraga"),
        icon = "💊",
        icons = listOf("💊", "🩺", "🏋️", "🧘", "🚴", "🏃", "🩹", "🦷", "🏥", "💉", "🏊", "🍏", "🥊", "🏸", "🚑", "💆", "🥋", "🧴")
    ),
    IconPackGroup(
        title = tr("Gaji, Bisnis & Investasi"),
        icon = "💰",
        icons = listOf("💰", "💵", "📈", "🏦", "💎", "🪙", "📊", "💼", "🤑", "💸", "🏆", "🌟", "🏧", "🧾", "🪙", "💳", "💹", "🪙")
    ),
    IconPackGroup(
        title = tr("Keluarga, Anak & Edukasi"),
        icon = "👶",
        icons = listOf("👶", "🐶", "🐱", "🍼", "🎓", "🎒", "🧸", "🐾", "💐", "👨‍👩‍👧", "📖", "✏️", "🏫", "🎂", "🎈", "🩺", "🛝", "🍼")
    )
)

val EXTENDED_CATEGORY_PALETTE: List<Long> = listOf(
    0xFFF87171, // Coral / Merah
    0xFFFB923C, // Oranye Cerah
    0xFFFBBF24, // Emas / Kuning
    0xFFA3E635, // Limau
    0xFF34D399, // Mint / Hijau Emerald
    0xFF10B981, // Hijau Tua
    0xFF2DD4BF, // Teal
    0xFF06B6D4, // Cyan
    0xFF38BDF8, // Sky Blue
    0xFF5AA9F0, // Biru Klasik
    0xFF6366F1, // Indigo
    0xFF818CF8, // Ungu Muda
    0xFFA78BFA, // Lavender
    0xFFC084FC, // Violet
    0xFFE879F9, // Fuchsia
    0xFFF472B6, // Pink
    0xFFFB7185, // Rose
    0xFF94A3B8  // Slate / Abu netral
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryIconPickerSheet(
    selectedIcon: String,
    onSelectIcon: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedGroupIndex by remember { mutableIntStateOf(0) }
    val currentGroup = CATEGORY_ICON_PACK.getOrElse(selectedGroupIndex) { CATEGORY_ICON_PACK.first() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SheetSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = tr("Pilih Logo & Ikon Kategori"),
                        color = appTextPrimary(),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr("Koleksi ikon tematik lengkap untuk kategori Anda"),
                        color = appTextDim(),
                        fontSize = 12.sp
                    )
                }

                TextButton(onClick = onDismiss) {
                    Text(tr("Selesai"), color = Sky, fontWeight = FontWeight.Bold)
                }
            }

            // Group Tabs Scroll
            ScrollableTabRow(
                selectedTabIndex = selectedGroupIndex,
                edgePadding = 0.dp,
                containerColor = Color.Transparent,
                divider = {}
            ) {
                CATEGORY_ICON_PACK.forEachIndexed { index, group ->
                    Tab(
                        selected = selectedGroupIndex == index,
                        onClick = { selectedGroupIndex = index },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AppIcon(group.icon, tint = if (selectedGroupIndex == index) Sky else appTextDim(), size = 16.dp)
                                Text(
                                    text = group.title,
                                    fontSize = 12.sp,
                                    fontWeight = if (selectedGroupIndex == index) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedGroupIndex == index) Sky else appTextDim()
                                )
                            }
                        }
                    )
                }
            }

            // Grid of Icons in Selected Group
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(currentGroup.icons) { iconStr ->
                    val isPicked = iconStr == selectedIcon
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isPicked) Sky.copy(alpha = 0.25f)
                                else if (LocalIsDark.current) Color.White.copy(alpha = 0.08f)
                                else Fresh.LightSubtle
                            )
                            .border(
                                width = if (isPicked) 2.dp else 1.dp,
                                color = if (isPicked) Sky else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                onSelectIcon(iconStr)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AppIcon(iconStr, tint = if (isPicked) Sky else Ink, size = 22.dp)
                    }
                }
            }
        }
    }
}

/**
 * Baris "Ikon" di dialog rekening/kantong: menampilkan ikon saat ini, tombol "Pilih ikon" (membuka
 * [CategoryIconPickerSheet]) dan "Bawaan" untuk kembali ke ikon default ([fallbackIcon]).
 */
@Composable
fun IconChoiceRow(
    icon: String,
    fallbackIcon: String,
    tint: Color,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var picking by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.18f))
                .border(1.dp, tint.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .clickable { picking = true },
            contentAlignment = Alignment.Center
        ) { AppIcon(icon.ifBlank { fallbackIcon }, tint = tint, size = 22.dp) }
        Column(Modifier.weight(1f)) {
            Text(tr("Ikon"), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(if (icon.isBlank()) tr("Bawaan") else tr("Pilihan sendiri"), color = Dim, fontSize = 11.sp)
        }
        TextButton(onClick = { picking = true }) { Text(tr("Pilih ikon"), color = Sky, fontSize = 12.sp) }
        if (icon.isNotBlank()) TextButton(onClick = { onChange("") }) { Text(tr("Bawaan"), color = Dim, fontSize = 12.sp) }
    }
    if (picking) {
        CategoryIconPickerSheet(
            selectedIcon = icon.ifBlank { fallbackIcon },
            onSelectIcon = { onChange(it); picking = false },
            onDismiss = { picking = false }
        )
    }
}
