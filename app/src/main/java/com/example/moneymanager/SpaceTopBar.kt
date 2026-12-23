package com.example.moneymanager

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Bilah atas Beranda, satu untuk ruang Pribadi dan Berdua supaya ukuran dan letaknya selalu sama:
 * Pribadi | Pasangan di kiri; terang/gelap, pengingat, profil di kanan.
 * Tombolnya 36dp; area sentuhnya otomatis 48dp tanpa mengubah tata letak.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpaceTopBar(
    couple: Boolean, onPersonal: () -> Unit, onCouple: () -> Unit, spacePosition: State<Float>?,
    isDark: Boolean, onToggleTheme: (Boolean) -> Unit,
    reminders: Int, onOpenReminders: () -> Unit,
    /** Email akun yang masuk; null bila belum masuk. */
    email: String?, onOpenProfile: () -> Unit, onProfileLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.topBarGroup().testTag("top_bar_left")) {
            SpaceSwitch(couple = couple, onPersonal = onPersonal, onCouple = onCouple, compact = true, transitionPosition = spacePosition)
        }
        Row(Modifier.topBarGroup().testTag("top_bar_right"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Ketuk atau geser knobnya (selaras dengan Pengaturan > Tampilan > Mode)
            FlipKnopDayNight(isDark = isDark, onToggle = onToggleTheme)
            Box(Modifier.size(36.dp)) {
                Box(
                    Modifier.matchParentSize().glassSurface(CircleShape).clickable { onOpenReminders() }.testTag("btn_top_reminders"),
                    contentAlignment = Alignment.Center
                ) { AppIcon("🔔", tint = appTextPrimary(), size = 18.dp) }
                // Lencana kecil di sudut supaya loncengnya tetap terlihat: jumlah pengingat aktif
                if (reminders > 0) Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp)
                        .defaultMinSize(minWidth = 14.dp, minHeight = 14.dp)
                        .clip(CircleShape).background(ReminderBadge).padding(horizontal = 3.dp).testTag("reminder_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(reminders.coerceAtMost(9).toString() + if (reminders > 9) "+" else "", color = Color.White,
                        style = TextStyle(fontFamily = dotTextFamily() ?: TextFamily, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold))
                }
            }
            val hint = if (onProfileLongPress != null) tr("Profil. Tekan lama untuk dompet & rekening") else tr("Profil")
            Box(
                Modifier.size(36.dp).glassSurface(CircleShape)
                    .then(if (email != null) Modifier.border(1.dp, Mint, CircleShape) else Modifier)
                    .combinedClickable(onClick = { onOpenProfile() }, onLongClick = onProfileLongPress)
                    .semantics { contentDescription = hint }.testTag("btn_top_profile"),
                contentAlignment = Alignment.Center
            ) {
                if (email != null) Text(email.take(1).uppercase(), color = NavInk.legible(Mint), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                else AppIcon("👤", size = 15.dp)
            }
        }
    }
}
