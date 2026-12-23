package com.example.moneymanager

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Set ikon aplikasi: Phosphor duotone (lihat PhosphorIcons.kt), monokrom mengikuti tint.
 *
 * Ikon kategori & rekening tetap DISIMPAN sebagai emoji (data lama dan pilihan pengguna
 * tetap kompatibel); emoji itu hanya dipetakan ke ikon vektor saat ditampilkan.
 * Emoji yang belum punya padanan tetap ditampilkan apa adanya, jadi tidak ada ikon yang hilang.
 */
fun appIconFor(emoji: String): ImageVector? {
    val key = emoji.replace("️", "").replace("‍", "").trim()
    // Set utama: Phosphor duotone (PhosphorIcons.kt). Pemetaan lama di bawah jadi cadangan untuk emoji yang belum dipetakan.
    phIconFor(key)?.let { return it }
    drackIconFor(key)?.let { return it }
    return when (key) {
        // Makanan & minuman
        "🍔" -> Icons.Rounded.Fastfood
        "🍕" -> Icons.Rounded.LocalPizza
        "🍜" -> Icons.Rounded.RamenDining
        "☕" -> Icons.Rounded.LocalCafe
        "🍣" -> Icons.Rounded.SetMeal
        "🥗", "🥑", "🍇", "🍎", "🍏" -> Icons.Rounded.EmojiFoodBeverage
        "🍰", "🎂" -> Icons.Rounded.Cake
        "🥩" -> Icons.Rounded.KebabDining
        "🍩" -> Icons.Rounded.BakeryDining
        "🍹" -> Icons.Rounded.LocalBar
        "🥪" -> Icons.Rounded.LunchDining
        "🍗" -> Icons.Rounded.DinnerDining
        "🍺" -> Icons.Rounded.SportsBar
        "🍦" -> Icons.Rounded.Icecream
        "🍿", "🎬" -> Icons.Rounded.Movie

        // Transportasi
        "🚗", "🏎" -> Icons.Rounded.DirectionsCar
        "🛵" -> Icons.Rounded.TwoWheeler
        "⛽" -> Icons.Rounded.LocalGasStation
        "🚌" -> Icons.Rounded.DirectionsBus
        "🚆" -> Icons.Rounded.Train
        "✈", "🚁" -> Icons.Rounded.Flight
        "🚕" -> Icons.Rounded.LocalTaxi
        "🚲", "🚴" -> Icons.AutoMirrored.Rounded.DirectionsBike
        "🚢" -> Icons.Rounded.DirectionsBoat
        "⛵" -> Icons.Rounded.Sailing
        "🅿" -> Icons.Rounded.LocalParking
        "🎫", "🎟" -> Icons.Rounded.ConfirmationNumber
        "🛠" -> Icons.Rounded.Build
        "🛴" -> Icons.Rounded.ElectricScooter
        "🛞" -> Icons.Rounded.TireRepair
        "🚠" -> Icons.Rounded.Commute

        // Belanja
        "🛍" -> Icons.Rounded.ShoppingBag
        "🛒" -> Icons.Rounded.ShoppingCart
        "👗", "👟", "🧢", "👠" -> Icons.Rounded.Checkroom
        "💄", "🕶" -> Icons.Rounded.Face
        "💍", "💎" -> Icons.Rounded.Diamond
        "📱" -> Icons.Rounded.Smartphone
        "💻" -> Icons.Rounded.Laptop
        "⌚" -> Icons.Rounded.Watch
        "📦" -> Icons.Rounded.Inventory2
        "🎁" -> Icons.Rounded.CardGiftcard
        "🧴" -> Icons.Rounded.Sanitizer
        "🎒" -> Icons.Rounded.Backpack
        "🧼" -> Icons.Rounded.CleanHands

        // Tagihan & rumah
        "⚡" -> Icons.Rounded.Bolt
        "💧" -> Icons.Rounded.WaterDrop
        "🏠" -> Icons.Rounded.Home
        "🌐" -> Icons.Rounded.Language
        "📶" -> Icons.Rounded.Wifi
        "📺" -> Icons.Rounded.Tv
        "📑", "📄", "📋" -> Icons.Rounded.Description
        "💳" -> Icons.Rounded.CreditCard
        "🛡" -> Icons.Rounded.Shield
        "🔑" -> Icons.Rounded.Key
        "🗑" -> Icons.Rounded.Delete
        "🧹" -> Icons.Rounded.CleaningServices
        "🔌" -> Icons.Rounded.Power
        "🛋" -> Icons.Rounded.Chair
        "🪴", "💐" -> Icons.Rounded.LocalFlorist
        "🚿" -> Icons.Rounded.Shower
        "💡" -> Icons.Rounded.Lightbulb
        "🚪" -> Icons.Rounded.DoorFront

        // Hiburan
        "🎮" -> Icons.Rounded.SportsEsports
        "🎵", "🎸" -> Icons.Rounded.MusicNote
        "🏖" -> Icons.Rounded.BeachAccess
        "⚽" -> Icons.Rounded.SportsSoccer
        "📚", "📖", "📗", "📕" -> Icons.AutoMirrored.Rounded.MenuBook
        "🎨" -> Icons.Rounded.Palette
        "🎤" -> Icons.Rounded.Mic
        "⛺" -> Icons.Rounded.Park
        "🎯" -> Icons.Rounded.TrackChanges
        "📷" -> Icons.Rounded.PhotoCamera
        "🎧" -> Icons.Rounded.Headphones
        "🧩" -> Icons.Rounded.Extension
        "🎳" -> Icons.Rounded.SportsBaseball
        "🎣" -> Icons.Rounded.Phishing

        // Kesehatan & olahraga
        "💊" -> Icons.Rounded.Medication
        "🩺", "🦷", "🚑" -> Icons.Rounded.MedicalServices
        "🏋" -> Icons.Rounded.FitnessCenter
        "🧘" -> Icons.Rounded.SelfImprovement
        "🏃" -> Icons.AutoMirrored.Rounded.DirectionsRun
        "🩹" -> Icons.Rounded.Healing
        "🏥" -> Icons.Rounded.LocalHospital
        "💉" -> Icons.Rounded.Vaccines
        "🏊" -> Icons.Rounded.Pool
        "🥊", "🥋" -> Icons.Rounded.SportsMma
        "🏸" -> Icons.Rounded.SportsTennis
        "💆" -> Icons.Rounded.Spa

        // Keuangan
        "💰", "🐖" -> Icons.Rounded.Savings
        "💵", "💸" -> Icons.Rounded.Payments
        "📈" -> Icons.AutoMirrored.Rounded.TrendingUp
        "🏦" -> Icons.Rounded.AccountBalance
        "🪙", "🤑" -> Icons.Rounded.MonetizationOn
        "📊" -> Icons.Rounded.BarChart
        "💼" -> Icons.Rounded.Work
        "🏆" -> Icons.Rounded.EmojiEvents
        "🌟" -> Icons.Rounded.Star
        "🏧" -> Icons.Rounded.LocalAtm
        "🧾" -> Icons.AutoMirrored.Rounded.ReceiptLong
        "💹" -> Icons.AutoMirrored.Rounded.ShowChart
        "👛" -> Icons.Rounded.AccountBalanceWallet

        // Keluarga & hewan
        "👶", "🍼" -> Icons.Rounded.ChildCare
        "🐶", "🐱", "🐾" -> Icons.Rounded.Pets
        "🎓", "🏫" -> Icons.Rounded.School
        "🧸" -> Icons.Rounded.Toys
        "👨👩👧" -> Icons.Rounded.FamilyRestroom
        "🎈", "🎉" -> Icons.Rounded.Celebration
        "🛝" -> Icons.Rounded.Attractions

        // Antarmuka
        "⏰" -> Icons.Rounded.Alarm
        "🔔" -> Icons.Rounded.NotificationsActive
        "🔥" -> Icons.Rounded.LocalFireDepartment
        "💾" -> Icons.Rounded.Save
        "ℹ" -> Icons.Rounded.Info
        "👤" -> Icons.Rounded.Person
        "📅", "🗓" -> Icons.Rounded.CalendarMonth
        "🏷" -> Icons.AutoMirrored.Rounded.Label
        "🔄" -> Icons.Rounded.Autorenew
        "🔒" -> Icons.Rounded.Lock
        "👆" -> Icons.Rounded.Fingerprint
        "🔢" -> Icons.Rounded.Pin
        "🔓" -> Icons.Rounded.LockOpen
        "❤" -> Icons.Rounded.Favorite
        "✨" -> Icons.Rounded.AutoAwesome
        "⚠" -> Icons.Rounded.WarningAmber
        "🔍", "🔎" -> Icons.Rounded.Search
        "🥚" -> Icons.Rounded.Egg
        "✅" -> Icons.Rounded.CheckCircle
        "✓", "✔" -> Icons.Rounded.Check
        "✉", "📧" -> Icons.Rounded.Email
        "📬" -> Icons.Rounded.MarkEmailUnread
        "🧪" -> Icons.Rounded.Science
        "🌙" -> Icons.Rounded.DarkMode
        "☀" -> Icons.Rounded.LightMode
        "☁" -> Icons.Rounded.Cloud
        "♾" -> Icons.Rounded.AllInclusive
        "👁" -> Icons.Rounded.Visibility
        "🙈" -> Icons.Rounded.VisibilityOff
        "✏", "✎" -> Icons.Rounded.Edit
        "🗨", "💬" -> Icons.AutoMirrored.Rounded.Chat
        "↗" -> Icons.Rounded.NorthEast
        "↙" -> Icons.Rounded.SouthWest
        "⇄" -> Icons.Rounded.SwapHoriz
        "↓" -> Icons.Rounded.Download
        "⏏" -> Icons.AutoMirrored.Rounded.Logout
        "📉" -> Icons.AutoMirrored.Rounded.TrendingDown
        else -> null
    }
}

/** Warna default yang bermakna untuk ikon antarmuka tertentu. */
private fun semanticTint(emoji: String): Color? = when (emoji.replace("️", "").trim()) {
    "💧", "⚠", "📉" -> Coral
    "✅", "✓", "✔", "↙" -> Mint
    "⏰", "🔔", "⚡", "🌟", "⭐", "🏆" -> Amber
    "🔥" -> Color(0xFFFF7A2F)
    "✨", "📈", "🔄", "📅", "🗓", "📊", "📄", "📋" -> Sky
    else -> null
}

/**
 * Menampilkan ikon aplikasi untuk sebuah emoji.
 * @param tint warna ikon; bila [Color.Unspecified] dipakai warna semantik atau [Ink].
 * @param size ukuran ikon vektor. Emoji tanpa padanan dirender dengan ukuran font setara.
 */
@Composable
fun AppIcon(
    emoji: String,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    size: Dp = 20.dp,
    contentDescription: String? = null
) {
    val vector = appIconFor(emoji)
    if (vector != null) {
        val resolved = if (tint != Color.Unspecified) tint else (semanticTint(emoji) ?: Ink)
        Icon(
            imageVector = vector,
            contentDescription = contentDescription,
            tint = resolved,
            modifier = modifier.size(size)
        )
    } else {
        Text(text = emoji, fontSize = (size.value * 0.85f).sp, modifier = modifier)
    }
}
