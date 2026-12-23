package com.example.moneymanager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Lapisan lembar di tema bergambar: tembus pandang secukupnya, warna latar buram masih terasa. */
internal fun sheetVeil(t: ThemeDef): Color = t.card.copy(alpha = if (t.dark) 0.74f else 0.76f)

/**
 * Lembar bawah aplikasi. Di tema bergambar (Thumbelina, Alam Live, Liquid Glass Penuh) alasnya gambar latar yang diburamkan,
 * jadi isi layar di belakang tidak terbaca tetapi lembar tetap tembus pandang. Tema lain dan Efek kaca mati: alas polos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    containerColor: Color = SheetSurface,
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    content: @Composable ColumnScope.() -> Unit
) {
    // Satu susunan untuk semua tema: dulu tema bergambar memakai lembar yang berbeda, jadi memilih tema dari dalam lembar
    // menutup jendelanya, membangun yang baru, dan mengembalikan gulirannya ke atas.
    val plated = LocalSceneryBlur.current != null
    ModalBottomSheet(
        onDismissRequest = onDismissRequest, sheetState = sheetState, containerColor = if (plated) Color.Transparent else containerColor, properties = properties,
        contentColor = Ink, dragHandle = null, contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        // Alas digambar di dalam lembar supaya ikut bergeser dan menutup sampai tepi bawah layar
        Box {
            Column(Modifier.fillMaxWidth().then(if (plated) Modifier.sheetPlate() else Modifier).windowInsetsPadding(BottomSheetDefaults.windowInsets)) {
                BottomSheetDefaults.DragHandle(Modifier.align(Alignment.CenterHorizontally).semantics { dismiss { onDismissRequest(); true } })
                OffScenery { content() }
            }
            ThemeFadeOverlay(Modifier.matchParentSize())
            WindowRefreshRate()
        }
    }
}

/** Lembar dan halaman pengaturan adalah jendela sendiri: kecepatan layar pilihan pengguna diterapkan juga di sana. */
@Composable
internal fun WindowRefreshRate() {
    val view = androidx.compose.ui.platform.LocalView.current
    val rate = AppPrefs.refreshRate
    androidx.compose.runtime.LaunchedEffect(view, rate) {
        val window = ThemeFade.dialogWindow(view) ?: return@LaunchedEffect
        with(ThemeFade) { view.context.activity() }?.let { RefreshRate.apply(it, window, rate) }
    }
}

@Composable
internal fun Modifier.sheetPlate(): Modifier = ThemeState.theme?.let { sceneryPlate(28.dp, sheetVeil(it), topOnly = true, rim = false) } ?: this
