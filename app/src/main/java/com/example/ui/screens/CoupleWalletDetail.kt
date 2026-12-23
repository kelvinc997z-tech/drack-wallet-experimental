package com.example.ui.screens

import com.example.moneymanager.AppBottomSheet
import com.example.moneymanager.appExpenseColor
import com.example.moneymanager.appIncomeColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CoupleWallet
import com.example.data.model.SharedTransaction
import com.example.moneymanager.AccountEntity
import com.example.moneymanager.AccountLogo
import com.example.moneymanager.AccountType
import com.example.moneymanager.AppChip
import com.example.moneymanager.AppPrimaryButton
import com.example.moneymanager.Coral
import com.example.moneymanager.Dim
import com.example.moneymanager.EmptyState
import com.example.moneymanager.GlassCard
import com.example.moneymanager.Hairline
import com.example.moneymanager.I18n
import com.example.moneymanager.Ink
import com.example.moneymanager.Mint
import com.example.moneymanager.SectionTitle
import com.example.moneymanager.SheetSurface
import com.example.moneymanager.Sky
import com.example.moneymanager.rp
import com.example.moneymanager.tr
import java.util.Calendar

/** Rincian satu rekening bersama, sama dengan rincian rekening di ruang pribadi: saldo, saldo awal, total masuk/keluar, riwayat. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoupleWalletDetailSheet(
    wallet: CoupleWallet,
    transactions: List<SharedTransaction>,
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    var allTime by remember { mutableStateOf(false) }
    val mine = remember(transactions, wallet.name) { transactions.filter { it.wallet == wallet.name }.sortedByDescending { it.dateMillis } }
    val shown = remember(mine, allTime) {
        if (allTime) mine else {
            val c = Calendar.getInstance()
            mine.filter { Calendar.getInstance().apply { timeInMillis = it.dateMillis }.let { d -> d.get(Calendar.YEAR) == c.get(Calendar.YEAR) && d.get(Calendar.MONTH) == c.get(Calendar.MONTH) } }
        }
    }
    fun signed(t: SharedTransaction) = if (t.type == "INCOME") t.amount.toLong() else -t.amount.toLong()
    val balance = wallet.initialBalance + mine.sumOf { signed(it) }
    val totalIn = shown.filter { it.type == "INCOME" }.sumOf { it.amount.toLong() }
    val totalOut = shown.filter { it.type != "INCOME" }.sumOf { it.amount.toLong() }
    val entity = AccountEntity(walletKey(wallet.id), wallet.name, wallet.initialBalance, wallet.archived, wallet.type, wallet.icon)
    val accType = AccountType.from(wallet.type)
    val fmt = remember { java.text.SimpleDateFormat("d MMM yyyy HH.mm", I18n.locale) }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetSurface
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccountLogo(entity, size = 22.dp)
                        Text(wallet.name, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.padding(top = 2.dp).clip(RoundedCornerShape(6.dp)).background(Sky.copy(alpha = 0.2f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(tr("Jenis: {0}", accType.title), color = Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Hairline.copy(alpha = 0.08f))
                        .border(1.dp, Hairline.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                        .clickable { onEdit() }.padding(horizontal = 10.dp, vertical = 6.dp)
                ) { Text(tr("Ubah Rekening"), color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Text(tr("Saldo Saat Ini"), color = Dim, fontSize = 11.sp)
                Text(balance.rp(), color = if (balance >= 0) appIncomeColor() else appExpenseColor(), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(tr("Saldo Awal"), color = Dim, fontSize = 11.sp)
                        Text(wallet.initialBalance.rp(), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(tr("Tercatat di Database"), color = Dim, fontSize = 11.sp)
                        Text(tr("{0} transaksi total", mine.size), color = Sky, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(tr("Total Masuk: + {0}", totalIn.rp()), color = appIncomeColor(), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text(tr("Total Keluar: - {0}", totalOut.rp()), color = appExpenseColor(), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }

            com.example.moneymanager.HistoryHeader(tr("Riwayat"), allTime = allTime) { allTime = it }

            if (shown.isEmpty()) {
                EmptyState(
                    icon = "🧾",
                    title = if (allTime) tr("Belum ada transaksi bersama di rekening ini")
                            else tr("Belum ada transaksi di bulan ini. Pilih 'Semua waktu' di kanan atas untuk melihat riwayat lengkap.")
                )
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.take(30).forEach { t ->
                        GlassCard(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.title.ifBlank { t.category }, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(fmt.format(java.util.Date(t.dateMillis)) + (if (t.paidByName.isNotBlank()) " · " + t.paidByName else ""), color = Dim, fontSize = 11.sp, maxLines = 1)
                                }
                                val inc = t.type == "INCOME"
                                Text((if (inc) "+ " else "- ") + t.amount.toLong().rp(), color = if (inc) appIncomeColor() else appExpenseColor(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            AppPrimaryButton(text = tr("Tutup"), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}
