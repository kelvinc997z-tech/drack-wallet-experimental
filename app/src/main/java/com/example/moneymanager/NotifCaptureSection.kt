package com.example.moneymanager

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private data class NotifApp(val pkg: String, val label: String)

private fun installedDefaults(ctx: Context): List<NotifApp> {
    val pm = ctx.packageManager
    return NotifSources.DEFAULT.mapNotNull { s ->
        try { pm.getApplicationInfo(s.pkg, 0); NotifApp(s.pkg, s.label) } catch (e: PackageManager.NameNotFoundException) { null }
    }
}

private fun labelOf(ctx: Context, pkg: String): String = try {
    val pm = ctx.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (e: PackageManager.NameNotFoundException) {
    pkg
}

/** Aplikasi peluncur yang terlihat (lewat <queries>, tanpa QUERY_ALL_PACKAGES) untuk pemilih "Tambah aplikasi lain". */
private fun launcherApps(ctx: Context): List<NotifApp> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
            NotifApp(pkg, ri.loadLabel(pm).toString())
        }
        .filter { it.pkg != ctx.packageName }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

private fun listenerGranted(ctx: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

private fun startSafely(ctx: Context, intent: Intent): Boolean = try {
    if (ctx !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
}

/** Baris saklar dengan target ketuk minimal 48dp; seluruh baris bisa diketuk dan dibaca sebagai saklar oleh TalkBack. */
@Composable
private fun SwitchLine(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
        AppSwitch(checked = checked, onCheckedChange = null, colors = appSwitchColors())
    }
}

/**
 * Pengaturan → "Tawaran catat dari notifikasi". Mati bawaan. Penjelasan apa yang dibaca, status akses notifikasi
 * (diberikan di Pengaturan Android, bukan di sini), daftar aplikasi yang dipantau, dan pemilih aplikasi tambahan.
 */
@Composable
fun NotifCaptureSection() {
    val ctx = LocalContext.current
    remember { NotifPrefs.init(ctx); true }

    // Status akses dibaca ulang setiap kembali dari Pengaturan Android
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val granted = remember(tick) { listenerGranted(ctx) }
    val postAllowed = remember(tick) { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val installed = remember(tick) { installedDefaults(ctx) }
    val extras = NotifPrefs.extras
    var askedPostPermission by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    fun openListenerSettings() {
        if (!startSafely(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) {
            GooseyCenter.toast(tr("Pengaturan akses notifikasi tidak bisa dibuka di HP ini."))
        }
    }

    SettingsSection(tr("Tawaran catat dari notifikasi"), Modifier.testTag("notif_capture_section")) {
        Text(
            tr("DRACK bisa menawarkan pencatatan saat aplikasi bank atau e-wallet yang kamu pilih menampilkan notifikasi transaksi. Tidak ada yang tersimpan otomatis: kamu tetap menekan Simpan di formulir."),
            color = Dim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 8.dp).testTag("notif_explain")
        )
        Text(
            tr("Yang dibaca hanya nominal dan nama penerima atau toko dari aplikasi yang dipantau, dan diproses di HP ini tanpa internet. Teks notifikasi tidak disimpan, tidak dicatat ke log, dan tidak dikirim ke mana pun. Kode OTP, promo, dan pengingat tagihan diabaikan."),
            color = Dim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 8.dp).testTag("notif_privacy")
        )

        SwitchLine(tr("Tawarkan catat dari notifikasi"), NotifPrefs.enabled, "notif_enable_switch") { on ->
            NotifPrefs.updateEnabled(on)
            if (on && !granted) openListenerSettings()
        }

        // Status akses notifikasi (kuning hanya untuk peringatan)
        Text(
            if (granted) tr("Akses notifikasi: diberikan") else tr("Akses notifikasi: belum diberikan"),
            color = if (granted) Ink else Warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp).testTag("notif_status")
        )
        if (!granted) {
            Text(
                tr("Android meminta kamu mengaktifkan DRACK Wallet di daftar akses notifikasi. DRACK tidak meminta izin lain untuk fitur ini."),
                color = Dim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        AppSecondaryButton(
            if (granted) tr("Kelola akses notifikasi") else tr("Buka pengaturan akses notifikasi"),
            onClick = { openListenerSettings() },
            modifier = Modifier.fillMaxWidth().testTag("notif_open_settings")
        )

        // Tawaran muncul sebagai notifikasi DRACK; tanpa izin notifikasi, tawaran tidak tampil
        if (!postAllowed) {
            Text(
                tr("Notifikasi DRACK belum diizinkan, jadi tawaran tidak akan muncul."),
                color = NavInk.legible(Warn), fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp).testTag("notif_post_denied")
            )
            AppSecondaryButton(
                tr("Izinkan notifikasi DRACK"),
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedPostPermission) {
                        askedPostPermission = true
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        startSafely(ctx, i)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("notif_allow_post")
            )
        }

        HorizontalDivider(color = Hairline.copy(alpha = 0.07f), modifier = Modifier.padding(vertical = 12.dp))
        Text(tr("Aplikasi yang dipantau"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(
            tr("Dari daftar bawaan, hanya aplikasi yang terpasang di HP ini yang tampil."),
            color = Dim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
        )
        if (installed.isEmpty() && extras.isEmpty()) {
            Text(
                tr("Belum ada aplikasi bank atau e-wallet bawaan yang terpasang. Tambahkan aplikasi lain di bawah."),
                color = Dim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 8.dp).testTag("notif_no_apps")
            )
        }
        installed.forEach { a ->
            SwitchLine(a.label, NotifPrefs.isMonitored(a.pkg), "notif_app_${a.pkg}") { NotifPrefs.setMonitored(a.pkg, it) }
        }
        extras.filter { e -> installed.none { it.pkg == e } }.sorted().forEach { pkg ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("notif_extra_$pkg"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(labelOf(ctx, pkg), color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                AppTextButton(tr("Hapus"), onClick = { NotifPrefs.setMonitored(pkg, false) })
            }
        }
        Spacer(Modifier.height(8.dp))
        AppSecondaryButton(
            tr("Tambah aplikasi lain"),
            onClick = { showPicker = true },
            modifier = Modifier.fillMaxWidth().testTag("notif_add_app")
        )
    }

    if (showPicker) {
        val apps = remember { launcherApps(ctx).filter { !NotifPrefs.isMonitored(it.pkg) } }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Pilih aplikasi")) },
            text = {
                Column {
                    Text(
                        tr("Hanya aplikasi yang kamu pilih yang dipantau. Pilih aplikasi bank atau e-wallet saja."),
                        color = Dim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 8.dp)
                    )
                    LazyColumn(Modifier.heightIn(max = 360.dp).testTag("notif_picker_list"), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        items(apps, key = { it.pkg }) { a ->
                            Text(
                                a.label, color = Ink, fontSize = 15.sp,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .clickable(role = Role.Button) { NotifPrefs.setMonitored(a.pkg, true); showPicker = false }
                                    .padding(horizontal = 8.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = { AppTextButton(tr("Tutup"), onClick = { showPicker = false }) }
        )
    }
}
