package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneymanager.lg.LiquidBottomTab
import com.example.moneymanager.lg.LiquidBottomTabs
import com.kyant.backdrop.Backdrop

/**
 * Bilah navigasi bawah gaya Liquid Glass: kapsul kaca buram dengan "lensa" kaca yang bergeser
 * dan membiaskan ikon/label di bawahnya. Lensa bisa diseret dan meluncur dengan pegas antar tab.
 */
@Composable
fun LiquidGlassNav(
    currentTab: Int,
    onTabSelected: (Int) -> Unit,
    menuOpen: Boolean,
    onMenuClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    solid: Boolean = !AppPrefs.glassFx
) {
    data class Item(val label: String, val icon: ImageVector, val target: Int)
    val items = remember {
        listOf(
            Item("Beranda", Ph.House, 0),
            Item("Mutasi", Ph.Receipt, 1),
            Item("Aset", Ph.Wallet, 3),
            Item("Utang", Ph.Handshake, 10)
        )
    }
    val menuIndex = items.lastIndex
    val tabIndex = items.indexOfFirst { it.target == currentTab }
    val selected = if (menuOpen || tabIndex < 0) menuIndex else tabIndex
    val onTab = rememberUpdatedState(onTabSelected)
    val onMenu = rememberUpdatedState(onMenuClick)
    GlassNavBar(
        tabs = remember { items.map { GlassNavTab(it.label, it.icon, "nav_item_${it.label.lowercase()}") } },
        selected = selected,
        onPick = { i -> val t = items[i].target; if (t == NAV_MENU_TAB) onMenu.value() else onTab.value(t) },
        backdrop = backdrop,
        solid = solid,
        modifier = modifier.testTag("liquid_glass_nav")
    )
}

/** Penanda tombol Menu di bilah bawah (bukan nomor layar). */
const val NAV_MENU_TAB = -1

/** Satu tab di bilah kaca: label (belum diterjemahkan), ikon, tag test, dan jumlah lencana (0 = tanpa titik). */
data class GlassNavTab(val label: String, val icon: ImageVector, val tag: String, val badge: Int = 0)

/**
 * Kapsul kaca buram dengan lensa yang meluncur antar tab; dipakai bilah Pribadi dan bilah Berdua.
 * Mode ringan (HP lemah): tanpa blur, kaca dibuat pekat; lensa dan animasi geser tetap ada.
 * [solid] (Efek kaca mati): bentuk, geser, dan swipe sama persis, tetapi kapsul dan pilnya polos tanpa tembus pandang.
 */
@Composable
fun GlassNavBar(
    tabs: List<GlassNavTab>,
    selected: Int,
    onPick: (Int) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    solid: Boolean = !AppPrefs.glassFx
) {
    val isDark = LocalIsDark.current
    // Warna tab aktif diambil dari warna lensa, supaya ikon di bawah lensa selalu terbaca di semua tema
    val colors = NavInk.glass(isDark)
    val flat = if (solid) NavInk.solid(isDark) else null
    val inactive = flat?.inactive ?: colors.inactive
    val strongGlass = ThemeState.theme == null
    // Pilihan Animasi "Cepat" atau animasi sistem mati: pil langsung pindah tanpa meluncur (seret tetap mengikuti jari)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val still = AppPrefs.animChoice == "off" || remember { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val lite = Perf.lite

    // Lambda harus stabil: komponen kaca memantau selectedTabIndex lewat snapshotFlow; lambda baru tiap recompose memutus animasi lensa.
    val selectedState = rememberUpdatedState(selected)
    val onPickState = rememberUpdatedState(onPick)
    val selectedIndexProvider = remember { { selectedState.value } }
    val pick = remember { { i: Int -> if (i != selectedState.value) onPickState.value(i) } }
    LiquidBottomTabs(
        selectedTabIndex = selectedIndexProvider,
        // Dipanggil juga saat pilihan berubah dari luar; abaikan bila sama agar tombol Menu tidak menutup dirinya sendiri.
        onTabSelected = pick,
        backdrop = backdrop,
        tabsCount = tabs.size,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
        accentColor = flat?.selected ?: colors.selected,
        containerColor = flat?.container ?: colors.container,
        solidPill = flat?.pill,
        solidEdge = flat?.edge ?: Color.Transparent,
        still = still,
        isLightTheme = !isDark,
        // Tema bawaan: lensa diberi warna skema aktif (Netral: abu-abu hangat, jadi tab aktif tampak sebagai pil lebih gelap).
        lensTint = colors.lensTint,
        blurRadius = if (lite) 0f else if (strongGlass) 30f else 14f
    ) {
        tabs.forEachIndexed { i, it ->
            LiquidBottomTab(onClick = { pick(i) }, modifier = Modifier.testTag(it.tag)) {
                Box {
                    Icon(it.icon, contentDescription = tr(it.label), tint = inactive, modifier = Modifier.size(24.dp))
                    if (it.badge > 0) Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-2).dp).size(9.dp).clip(CircleShape).background(Coral)
                            .semantics { contentDescription = tr("{0} pesan baru", it.badge) }.testTag("couple_nav_badge")
                    )
                }
                Text(tr(it.label), color = inactive, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** Bilah bawah Ruang Pasangan versi kaca: Beranda, Uang, Akun, Obrolan, dan Menu, dengan lensa yang meluncur. */
@Composable
fun CoupleGlassNav(menuOpen: Boolean, onMenuClick: () -> Unit, onTabPicked: () -> Unit, backdrop: Backdrop, modifier: Modifier = Modifier, solid: Boolean = !AppPrefs.glassFx) {
    val nav = com.example.ui.screens.CoupleNav
    val inMenuDest = nav.dest == com.example.ui.screens.CoupleDest.PLAN ||
        (nav.dest == com.example.ui.screens.CoupleDest.MONEY && nav.moneySub == 1)
    val selected = when {
        menuOpen || inMenuDest -> 4
        nav.dest == com.example.ui.screens.CoupleDest.MONEY -> 1
        nav.dest == com.example.ui.screens.CoupleDest.ACCOUNT -> 2
        nav.dest == com.example.ui.screens.CoupleDest.TALK -> 3
        else -> 0
    }
    val unread = nav.unread
    val tabs = remember(unread) {
        listOf(
            GlassNavTab("Beranda", Ph.House, "couple_bar_home"),
            GlassNavTab("Uang", Ph.Wallet, "couple_bar_money"),
            GlassNavTab("Akun", Ph.Bank, "couple_bar_account"),
            GlassNavTab("Obrolan", Ph.ChatCircle, "couple_bar_talk", unread),
            GlassNavTab("Menu", Icons.Rounded.Menu, "couple_bar_menu"),
        )
    }
    val onMenu = rememberUpdatedState(onMenuClick)
    val onPicked = rememberUpdatedState(onTabPicked)
    GlassNavBar(
        tabs = tabs,
        selected = selected,
        onPick = { i ->
            when (i) {
                0 -> nav.dest = com.example.ui.screens.CoupleDest.HOME
                1 -> { nav.dest = com.example.ui.screens.CoupleDest.MONEY; nav.moneySub = 0 }
                2 -> nav.dest = com.example.ui.screens.CoupleDest.ACCOUNT
                3 -> nav.dest = com.example.ui.screens.CoupleDest.TALK
            }
            if (i == 4) onMenu.value() else onPicked.value()
        },
        backdrop = backdrop,
        solid = solid,
        modifier = modifier.testTag("couple_glass_nav")
    )
}
