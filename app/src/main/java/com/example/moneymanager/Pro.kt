package com.example.moneymanager

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Status DRACK Pro akun aktif (RPC my_pro, migrasi 0010) + batas paket Gratis. Sama dengan web/src/data/pro.ts.
 * Pembelian hanya di drack.site (Saweria); aplikasi Play Store tidak menautkan ke pembayaran luar.
 */
object Pro {
    const val FREE_ACCOUNTS = 3
    const val FREE_POCKETS = 2
    const val FREE_REMINDERS = 3
    /** Promo Rp 99.000 s.d. 27 Des 2026 23:59 WIB, lalu Rp 129.000 (sama dengan web/src/data/pro.ts & migrasi 0011). */
    private val PROMO_END = java.time.OffsetDateTime.parse("2026-12-28T00:00:00+07:00").toInstant().toEpochMilli()
    fun isPromo(now: Long = System.currentTimeMillis()) = now < PROMO_END
    fun price(now: Long = System.currentTimeMillis()) = if (isPromo(now)) "Rp 99.000" else "Rp 129.000"
    private const val PREFS = "drack_pro"

    var isPro by mutableStateOf(true)
        private set
    var loaded by mutableStateOf(false)
        private set
    var source by mutableStateOf<String?>(null)
        private set
    var code by mutableStateOf("")
        private set
    /** Fitur yang memicu dialog upgrade; "" = sambutan akun Gratis; null = tertutup. */
    var upgrade by mutableStateOf<String?>(null)
    private var uid: String? = null

    /** Dipakai widget (proses tanpa UI): status terakhir tersimpan; belum pernah dimuat → dianggap Pro. */
    fun cachedPro(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("pro", true)

    /** Pemeriksaan di satu titik: Pro → true; Gratis → buka dialog upgrade untuk [feature] dan false. */
    fun allow(feature: String): Boolean {
        if (isPro) return true
        upgrade = feature
        return false
    }

    suspend fun load(ctx: Context, userId: String?) {
        if (userId == null) { uid = null; return }
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (userId != uid) {
            uid = userId
            if (p.getString("uid", null) == userId) {
                isPro = p.getBoolean("pro", true); source = p.getString("source", null); code = p.getString("code", "").orEmpty(); loaded = true
            } else { isPro = true; loaded = false }
        }
        runCatching {
            val o = Json.parseToJsonElement(Supa.client.postgrest.rpc("my_pro").data).jsonObject
            Triple(o["pro"]?.jsonPrimitive?.booleanOrNull == true, o["source"]?.jsonPrimitive?.contentOrNull, o["code"]?.jsonPrimitive?.contentOrNull.orEmpty())
        }.onSuccess { (pro, src, c) ->
            if (userId != uid) return@onSuccess
            isPro = pro; source = src; code = c; loaded = true
            p.edit().putString("uid", userId).putBoolean("pro", pro).putString("source", src).putString("code", c).apply()
            DrackWidget.updateAll(ctx) // widget Pro terkunci/terbuka mengikuti status
            // Sambutan sekali per akun Gratis
            if (!pro && !p.getBoolean("intro_$userId", false)) { p.edit().putBoolean("intro_$userId", true).apply(); upgrade = "" }
        }
        // shortcut: gagal memuat & belum ada cache → tetap Pro (fail-open) agar early adopter tidak terkunci saat offline;
        // penguncian hanya di klien (kuota Klepon dijaga server). Upgrade: validasi di server bila ada fitur Pro berbiaya.
    }

    val BENEFITS = listOf(
        "Rekening & kantong tanpa batas",
        "Anggaran per kategori & subkategori",
        "Planner, Ruang Pasangan, dan Investasi (kripto, ETF, saham, emas)",
        "Ekspor Excel, PDF, CSV",
        "Klepon AI 60× per hari",
        "Semua widget HP",
    )
}

/** Dialog upgrade (tanpa tautan pembelian: kebijakan Play). */
@Composable
fun ProUpgradeDialog() {
    val f = Pro.upgrade ?: return
    val clip = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = { Pro.upgrade = null },
        title = { Text(tr("Upgrade ke DRACK Pro"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (f.isEmpty()) tr("Selamat datang! Akun Anda memakai paket Gratis. Buka semua fitur dengan sekali bayar.") else tr("{f} khusus DRACK Pro.").replace("{f}", tr(f)))
                Pro.BENEFITS.forEach { Text("• " + tr(it), fontSize = 13.sp) }
                Text(Pro.price() + (if (Pro.isPromo()) " (" + tr("Promo s.d. 27 Des 2026") + ", " + tr("normal") + " Rp 129.000)" else "") + " · " + tr("sekali bayar, selamanya"), fontWeight = FontWeight.Bold)
                if (Pro.code.isNotEmpty()) Text(tr("Kode akun") + ": " + Pro.code, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            if (Pro.code.isNotEmpty()) TextButton(onClick = { clip.setText(AnnotatedString(Pro.code)) }) { Text(tr("Salin")) }
        },
        dismissButton = { TextButton(onClick = { Pro.upgrade = null }) { Text(tr("Nanti")) } },
    )
}

/** Pengganti layar Pro untuk akun Gratis. */
@Composable
fun ProLockedScreen(feature: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppIcon("⭐", tint = Amber, size = 40.dp)
            Text(tr("{f} khusus DRACK Pro").replace("{f}", tr(feature)), fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center, color = appTextPrimary())
            Text(tr("Buka semua fitur dengan sekali bayar {p}.").replace("{p}", Pro.price()), textAlign = TextAlign.Center, color = appTextDim())
            Button(onClick = { Pro.upgrade = feature }) { Text(tr("Upgrade ke Pro")) }
        }
    }
}
