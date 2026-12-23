package com.example.moneymanager

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Widget layar utama DRACK Wallet (semua berbasis RemoteViews, tanpa dependensi tambahan):
 * - [DrackWidgetProvider]         Saldo: total kekayaan, pemasukan & pengeluaran bulan ini, tombol cepat.
 * - [DrackQuickWidgetProvider]    Catat Cepat: tombol Pengeluaran / Pemasukan / Transfer (ikon transaksi baru).
 * - [DrackBudgetWidgetProvider]   Batas Pengeluaran: terpakai vs batas bulan ini, sisa, jatah per hari.
 * - [DrackRecentWidgetProvider]   Transaksi Terakhir: 3 transaksi terbaru.
 * - [DrackReminderWidgetProvider] Pengingat Berikutnya: tagihan terdekat dan waktunya.
 * - [DrackTotalWidgetProvider]    Total Aset: rekening + kantong + nilai pasar investasi (harga dari cache).
 * - [DrackMarketWidgetProvider]   Investasi: aset teratas (atau BTC/ETH/Emas/SOL) dengan harga & perubahan 24 jam.
 *
 * Kartu saldo dan daftar mengikuti tema, mode, dan palet yang disimpan aplikasi.
 * Harga pasar tidak pernah diambil di main thread: widget memakai [Holdings.cached], lalu menyegarkan di latar.
 *
 * Privasi: nominal disembunyikan bila "Sembunyikan saldo" atau kunci aplikasi (PIN/sidik jari) aktif; widget Investasi
 * lalu hanya menampilkan harga pasar umum, bukan daftar aset pengguna.
 * Tombol membuka aplikasi seperti biasa, jadi kunci aplikasi tetap berlaku.
 */
abstract class DrackBaseWidgetProvider(private val kind: DrackWidget.Kind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        DrackWidget.scope.launch {
            try { DrackWidget.render(context, manager, mapOf(kind to ids)) } catch (_: Exception) { } finally { pending.finish() }
        }
        if (kind in DrackWidget.MARKET_KINDS) DrackWidget.refreshPrices(context)
    }
}

class DrackWidgetProvider : DrackBaseWidgetProvider(DrackWidget.Kind.BALANCE)
class DrackQuickWidgetProvider : DrackBaseWidgetProvider(DrackWidget.Kind.QUICK)
class DrackBudgetWidgetProvider : DrackBaseWidgetProvider(DrackWidget.Kind.BUDGET)
class DrackRecentWidgetProvider : DrackBaseWidgetProvider(DrackWidget.Kind.RECENT)
class DrackReminderWidgetProvider : DrackBaseWidgetProvider(DrackWidget.Kind.REMINDER)
class DrackTotalWidgetProvider : DrackBaseWidgetProvider(DrackWidget.Kind.TOTAL)
class DrackMarketWidgetProvider : DrackBaseWidgetProvider(DrackWidget.Kind.MARKET)

object DrackWidget {
    enum class Kind { BALANCE, QUICK, BUDGET, RECENT, REMINDER, TOTAL, MARKET }
    /** Widget yang memakai harga pasar. */
    val MARKET_KINDS = setOf(Kind.TOTAL, Kind.MARKET)
    /** Widget paket Gratis (lainnya khusus DRACK Pro). */
    val FREE_KINDS = setOf(Kind.BALANCE, Kind.QUICK)

    const val ACTION_ADD_INCOME = "com.example.drack.widget.ADD_INCOME"
    const val ACTION_ADD_EXPENSE = "com.example.drack.widget.ADD_EXPENSE"
    const val ACTION_ADD_TRANSFER = "com.example.drack.widget.ADD_TRANSFER"
    const val ACTION_OPEN_REMINDERS = "com.example.drack.widget.OPEN_REMINDERS"
    const val ACTION_OPEN = "com.example.drack.widget.OPEN"
    const val ACTION_OPEN_ASSETS = "com.example.drack.widget.OPEN_ASSETS"

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Aksi dari widget yang menunggu ditangani layar utama (diisi oleh MainActivity). */
    var pendingAction by mutableStateOf<String?>(null)

    fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_ADD_INCOME, ACTION_ADD_EXPENSE, ACTION_ADD_TRANSFER, ACTION_OPEN_REMINDERS, ACTION_OPEN_ASSETS -> pendingAction = intent.action
        }
    }

    private fun providerOf(kind: Kind): Class<out AppWidgetProvider> = when (kind) {
        Kind.BALANCE -> DrackWidgetProvider::class.java
        Kind.QUICK -> DrackQuickWidgetProvider::class.java
        Kind.BUDGET -> DrackBudgetWidgetProvider::class.java
        Kind.RECENT -> DrackRecentWidgetProvider::class.java
        Kind.REMINDER -> DrackReminderWidgetProvider::class.java
        Kind.TOTAL -> DrackTotalWidgetProvider::class.java
        Kind.MARKET -> DrackMarketWidgetProvider::class.java
    }

    private var afterTheme: kotlinx.coroutines.Job? = null

    /** Widget ikut warna tema, tetapi digambar setelah animasi ganti tema selesai supaya tidak berebut prosesor dengannya. */
    fun updateAfterTheme(context: Context) {
        val app = context.applicationContext
        afterTheme?.cancel()
        afterTheme = scope.launch { kotlinx.coroutines.delay(1_200); updateAll(app) }
    }

    /** Memperbarui widget yang terpasang (aman dipanggil kapan saja; tanpa widget terpasang tidak melakukan apa pun). */
    fun updateAll(context: Context, kinds: Collection<Kind> = Kind.values().toList()) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val manager = AppWidgetManager.getInstance(app)
                val ids = kinds.associateWith { manager.getAppWidgetIds(ComponentName(app, providerOf(it))) }
                    .filterValues { it.isNotEmpty() }
                if (ids.isNotEmpty()) render(app, manager, ids)
            }
        }
    }

    /** Harga pasar bila belum punya aset (atau saldo disembunyikan): BTC, ETH, emas, SOL. */
    val MARKET_DEFAULT = listOf("c:BTC", "c:ETH", Holdings.GOLD_KEY, "c:SOL")

    /**
     * Ambil harga terbaru di latar (IO) lalu gambar ulang widget harga; gagal/offline → tetap pakai cache.
     * shortcut: hanya saat widget diperbarui sistem (±30 menit) atau aplikasi terbuka; WorkManager bila perlu lebih sering.
     */
    fun refreshPrices(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val hs = AppDb.build(app).dao().holdingsOnce()
                Holdings.fetch(app, (Holdings.homeTickerKeys(hs) + MARKET_DEFAULT).distinct())
                // Logo saham/ETF untuk widget (RemoteViews tidak bisa memuat dari jaringan sendiri)
                hs.filter { it.kind == "ETF" || it.kind == "STOCK" }.forEach { RemoteLogos.load(app, Holdings.priceKey(it.kind, it.symbol)) }
                updateAll(app, MARKET_KINDS)
            }
        }
    }

    /** Rincian Total Nilai Aset (sama dengan kartu Beranda: rekening + kantong + nilai pasar investasi). */
    data class AssetTotals(val accounts: Long, val pockets: Long, val investments: Long) {
        val total: Long get() = accounts + pockets + investments
    }

    fun assetTotals(accounts: List<AccountEntity>, pockets: List<PocketEntity>, txs: List<TxEntity>, holdings: List<HoldingEntity>, quotes: Map<String, Quote>) =
        AssetTotals(
            accounts.sumOf { Ledger.accountBalance(it.initialBalance, it.id, txs) },
            pockets.sumOf { Ledger.pocketBalance(it.id, txs) },
            Holdings.total(holdings, quotes)
        )

    /** Satu baris widget Investasi. */
    data class MarketRow(val key: String, val kind: String, val symbol: String, val name: String, val sub: String, val quote: Quote?)

    /** Aset dengan nilai pasar terbesar (maks. [max]); tanpa aset atau saat disembunyikan → [MARKET_DEFAULT]. */
    fun marketRows(holdings: List<HoldingEntity>, quotes: Map<String, Quote>, hide: Boolean, max: Int = 4): List<MarketRow> {
        if (hide || holdings.isEmpty()) return MARKET_DEFAULT.take(max).map { k ->
            val gold = k == Holdings.GOLD_KEY
            val sym = if (gold) "XAU" else k.substringAfter(':')
            val name = if (gold) tr("Emas") else Holdings.POPULAR["CRYPTO"]?.firstOrNull { it.first == sym }?.second ?: sym
            MarketRow(k, if (gold) "GOLD" else "CRYPTO", sym, name, tickerLabel(k), quotes[k])
        }
        return holdings.groupBy { Holdings.priceKey(it) }
            .map { (k, hs) -> Triple(k, hs.first(), quotes[k]?.let { q -> hs.sumOf { Holdings.value(it.qty, q.price) } } ?: -1L) }
            .sortedByDescending { it.third }
            .take(max)
            .map { (k, h, _) -> MarketRow(k, h.kind, h.symbol, Holdings.displayName(h), h.symbol + " · " + kindLabel(h.kind), quotes[k]) }
    }

    private fun kindLabel(kind: String) = when (kind) { "CRYPTO" -> tr("Kripto"); "ETF" -> tr("ETF"); "GOLD" -> tr("Emas"); else -> tr("Saham") }

    private fun badgeColor(kind: String, symbol: String): Long = when (kind) {
        "CRYPTO" -> Holdings.CRYPTO_BADGE[symbol]?.first ?: CryptoIconData.icons[symbol]?.firstOrNull()?.color ?: 0xFFB45309
        else -> Holdings.TICKER_COLOR[symbol] ?: when (kind) { "ETF" -> 0xFF1D4ED8; "GOLD" -> 0xFFC9A227; else -> 0xFF047857 }
    }

    private fun RemoteViews.textColor(theme: WidgetTheme, id: Int, res: Int) = setTextColor(id, theme.color(res))

    private fun hidden(context: Context): Boolean {
        val hide = context.getSharedPreferences("finease_prefs", Context.MODE_PRIVATE).getBoolean("hide_balance", false)
        val locked = runCatching {
            com.example.security.BiometricAuthManager.isBiometricLockEnabled(context) || com.example.security.AppPinManager.isSet(context)
        }.getOrDefault(false)
        return hide || locked
    }

    private fun launch(context: Context, action: String, request: Int): PendingIntent {
        val intent = Intent(context, com.example.MainActivity::class.java).apply {
            this.action = action
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private val idLocale: Locale get() = I18n.locale

    private val renderLock = Mutex()

    internal suspend fun render(context: Context, manager: AppWidgetManager, targets: Map<Kind, IntArray>) = renderLock.withLock {
        val views = build(context, targets.keys)
        for ((kind, ids) in targets) {
            manager.updateAppWidget(ids, views.getValue(kind))
            if (kind == Kind.MARKET) manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_m_list)
        }
    }

    /** Membangun tampilan widget untuk [kinds] (data dibaca sekali). */
    internal suspend fun build(context: Context, kinds: Set<Kind>): Map<Kind, RemoteViews> {
        val dao = AppDb.build(context).dao()
        val txs = dao.txsOnce()
        val zone = ZoneId.systemDefault()
        val ym = YearMonth.now()
        val start = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val monthTx = txs.filter { it.date in start until end }
        val hide = hidden(context)
        fun money(v: Long) = if (hide) "Rp ••••••" else v.rp()

        val needsPrices = kinds.any { it in MARKET_KINDS }
        val holdings = if (needsPrices) dao.holdingsOnce() else emptyList()
        val (quotes, quotedAt) = if (needsPrices) Holdings.cached(context) else emptyMap<String, Quote>() to 0L
        fun quotedLabel(): String? = quotedAt.takeIf { it > 0 }?.let {
            val dt = Instant.ofEpochMilli(it).atZone(zone)
            dt.format(DateTimeFormatter.ofPattern(if (dt.toLocalDate() == LocalDate.now(zone)) "HH:mm" else "d MMM", idLocale))
        }

        val pro = Pro.cachedPro(context)
        val wt = WidgetTheme.current(context, pro)
        return kinds.associateWith { kind ->
            // Paket Gratis: hanya Saldo & Catat Cepat; widget lain menampilkan ajakan DRACK Pro
            if (!pro && kind !in FREE_KINDS) return@associateWith RemoteViews(context.packageName, R.layout.widget_locked).apply {
                setTextViewText(R.id.widget_lock_sub, tr("Widget ini khusus DRACK Pro"))
                setOnClickPendingIntent(R.id.widget_lock_root, launch(context, ACTION_OPEN, 40))
                wt.applyLocked(this)
            }
            val rv = when (kind) {
                Kind.BALANCE -> {
                    val accounts = dao.accountsOnce().sumOf { Ledger.accountBalance(it.initialBalance, it.id, txs) }
                    val pockets = dao.pocketsOnce().sumOf { Ledger.pocketBalance(it.id, txs) }
                    val walletName = context.getSharedPreferences("drackwallet_profile", Context.MODE_PRIVATE)
                        .getString("wallet_name", null)?.takeIf { it.isNotBlank() } ?: tr("DRACK Wallet")
                    RemoteViews(context.packageName, R.layout.widget_drack).apply {
                        setTextViewText(R.id.widget_title, walletName)
                        setTextViewText(R.id.widget_month, ym.format(DateTimeFormatter.ofPattern("MMMM yyyy", idLocale)))
                        setTextViewText(R.id.widget_balance, money(accounts + pockets))
                        setTextViewText(R.id.widget_income, "↓ " + money(Ledger.monthIncome(monthTx)))
                        setTextViewText(R.id.widget_expense, "↑ " + money(Ledger.monthExpense(monthTx)))
                        setOnClickPendingIntent(R.id.widget_root, launch(context, ACTION_OPEN, 30))
                        setOnClickPendingIntent(R.id.widget_btn_income, launch(context, ACTION_ADD_INCOME, 31))
                        setOnClickPendingIntent(R.id.widget_btn_expense, launch(context, ACTION_ADD_EXPENSE, 32))
                        setTextViewText(R.id.widget_btn_income, "↓ " + tr("Pemasukan"))
                        setTextViewText(R.id.widget_btn_expense, "↑ " + tr("Pengeluaran"))
                    }
                }

                Kind.QUICK -> RemoteViews(context.packageName, R.layout.widget_quick).apply {
                    setOnClickPendingIntent(R.id.widget_q_expense, launch(context, ACTION_ADD_EXPENSE, 40))
                    setOnClickPendingIntent(R.id.widget_q_income, launch(context, ACTION_ADD_INCOME, 41))
                    setOnClickPendingIntent(R.id.widget_q_transfer, launch(context, ACTION_ADD_TRANSFER, 42))
                    setTextViewText(R.id.widget_q_expense_label, tr("Pengeluaran"))
                    setTextViewText(R.id.widget_q_income_label, tr("Pemasukan"))
                    setTextViewText(R.id.widget_q_transfer_label, tr("Transfer"))
                }

                Kind.BUDGET -> {
                    val limit = dao.spendLimitsOnce().firstOrNull { it.categoryId == null }?.monthlyLimit?.takeIf { it > 0 }
                    val spent = Ledger.monthExpense(monthTx)
                    RemoteViews(context.packageName, R.layout.widget_budget).apply {
                        setTextViewText(R.id.widget_b_title, tr("Batas Pengeluaran"))
                        setTextViewText(R.id.widget_b_spent, money(spent))
                        if (limit == null) {
                            setTextViewText(R.id.widget_b_limit, tr("terpakai bulan ini"))
                            setProgressBar(R.id.widget_b_progress, 100, 0, false)
                            setViewVisibility(R.id.widget_b_progress, View.VISIBLE)
                            setViewVisibility(R.id.widget_b_progress_over, View.GONE)
                            setTextViewText(R.id.widget_b_left, tr("Belum ada batas. Atur di Beranda → Batas Pengeluaran."))
                            textColor(wt, R.id.widget_b_left, R.color.widget_text2)
                        } else {
                            val pct = ((spent * 100) / limit).coerceAtLeast(0)
                            val over = spent > limit
                            val today = LocalDate.now(zone)
                            val daysLeft = (ym.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
                            val left = limit - spent
                            setTextViewText(R.id.widget_b_limit, tr("dari batas {0} · {1}%", money(limit), pct))
                            setViewVisibility(R.id.widget_b_progress, if (over) View.GONE else View.VISIBLE)
                            setViewVisibility(R.id.widget_b_progress_over, if (over) View.VISIBLE else View.GONE)
                            setProgressBar(R.id.widget_b_progress, 100, pct.toInt().coerceIn(0, 100), false)
                            setTextViewText(
                                R.id.widget_b_left,
                                if (over) tr("Melewati batas {0}", money(-left))
                                else tr("Sisa {0} · {1}/hari ({2} hari lagi)", money(left), money(left / daysLeft), daysLeft)
                            )
                            textColor(wt, R.id.widget_b_left, if (over) R.color.widget_neg else if (pct >= 80) R.color.widget_warn else R.color.widget_pos)
                        }
                        setOnClickPendingIntent(R.id.widget_b_root, launch(context, ACTION_OPEN, 50))
                    }
                }

                Kind.RECENT -> {
                    val names = dao.categoriesOnce().associate { it.id to it.name }
                    val recent = txs.take(3)
                    val dateFmt = DateTimeFormatter.ofPattern("d MMM", idLocale)
                    val rows = listOf(
                        RecentRow(R.id.widget_r1, R.id.widget_r1_icon, R.id.widget_r1_title, R.id.widget_r1_sub, R.id.widget_r1_amount),
                        RecentRow(R.id.widget_r2, R.id.widget_r2_icon, R.id.widget_r2_title, R.id.widget_r2_sub, R.id.widget_r2_amount),
                        RecentRow(R.id.widget_r3, R.id.widget_r3_icon, R.id.widget_r3_title, R.id.widget_r3_sub, R.id.widget_r3_amount),
                    )
                    RemoteViews(context.packageName, R.layout.widget_recent).apply {
                        setTextViewText(R.id.widget_r_title, tr("Transaksi Terakhir"))
                        setTextViewText(R.id.widget_r_empty, tr("Belum ada transaksi"))
                        setContentDescription(R.id.widget_r_add, tr("Catat pengeluaran"))
                        setViewVisibility(R.id.widget_r_empty, if (recent.isEmpty()) View.VISIBLE else View.GONE)
                        rows.forEachIndexed { i, rr ->
                            val row = rr.row; val icon = rr.icon; val title = rr.title; val sub = rr.sub; val amount = rr.amount
                            val t = recent.getOrNull(i)
                            if (t == null) { setViewVisibility(row, View.GONE); return@forEachIndexed }
                            setViewVisibility(row, View.VISIBLE)
                            val income = t.type == TxType.IN
                            setImageViewResource(icon, when { t.isTransfer -> R.drawable.ic_tx_transfer; income -> R.drawable.ic_tx_income; else -> R.drawable.ic_tx_expense })
                            setInt(icon, "setBackgroundResource", when { t.isTransfer -> R.drawable.widget_tile_tr; income -> R.drawable.widget_tile_in; else -> R.drawable.widget_tile_out })
                            setTextViewText(title, if (t.isTransfer) tr("Transfer") else names[t.categoryId] ?: categoryOf(t.categoryId).name)
                            val date = Instant.ofEpochMilli(t.date).atZone(zone).toLocalDate().format(dateFmt)
                            setTextViewText(sub, listOf(date, t.note.trim()).filter { it.isNotEmpty() }.joinToString(" · "))
                            setTextViewText(amount, (if (income) "+" else "−") + money(t.amount).removePrefix("-"))
                            textColor(wt, amount, when { t.isTransfer -> R.color.widget_accent; income -> R.color.widget_pos; else -> R.color.widget_neg })
                        }
                        setOnClickPendingIntent(R.id.widget_r_root, launch(context, ACTION_OPEN, 60))
                        setOnClickPendingIntent(R.id.widget_r_add, launch(context, ACTION_ADD_EXPENSE, 61))
                    }
                }

                Kind.REMINDER -> {
                    val next = dao.remindersOnce().filter { it.isEnabled }
                        .map { it to runCatching { com.example.notification.ReminderScheduler.calculateNextTriggerTime(it) }.getOrDefault(Long.MAX_VALUE) }
                        .minByOrNull { it.second }
                    RemoteViews(context.packageName, R.layout.widget_reminder).apply {
                        setTextViewText(R.id.widget_p_label, tr("Pengingat Berikutnya"))
                        if (next == null) {
                            setTextViewText(R.id.widget_p_title, tr("Belum ada pengingat"))
                            setTextViewText(R.id.widget_p_when, tr("Ketuk untuk menambahkan"))
                            setTextViewText(R.id.widget_p_amount, "")
                        } else {
                            val r = next.first
                            val at = next.second
                            setTextViewText(R.id.widget_p_title, r.title)
                            setTextViewText(R.id.widget_p_when, whenLabel(at, zone))
                            setTextViewText(R.id.widget_p_amount, if (r.amount > 0) money(r.amount) else "")
                        }
                        setOnClickPendingIntent(R.id.widget_p_root, launch(context, ACTION_OPEN_REMINDERS, 70))
                    }
                }

                Kind.TOTAL -> {
                    val t = assetTotals(dao.accountsOnce(), dao.pocketsOnce(), txs, holdings, quotes)
                    RemoteViews(context.packageName, R.layout.widget_total).apply {
                        setTextViewText(R.id.widget_t_title, tr("Total Nilai Aset"))
                        setTextViewText(R.id.widget_t_total, money(t.total))
                        setTextViewText(R.id.widget_t_acc_label, tr("Rekening"))
                        setTextViewText(R.id.widget_t_pocket_label, tr("Kantong"))
                        setTextViewText(R.id.widget_t_invest_label, tr("Investasi"))
                        setTextViewText(R.id.widget_t_acc, money(t.accounts))
                        setTextViewText(R.id.widget_t_pocket, money(t.pockets))
                        setTextViewText(R.id.widget_t_invest, money(t.investments))
                        val at = quotedLabel()
                        setViewVisibility(R.id.widget_t_updated, if (holdings.isNotEmpty() && at != null) View.VISIBLE else View.GONE)
                        if (at != null) setTextViewText(R.id.widget_t_updated, tr("Harga per {0}", at))
                        setOnClickPendingIntent(R.id.widget_t_root, launch(context, ACTION_OPEN_ASSETS, 80))
                    }
                }

                Kind.MARKET -> {
                    val showSummary = !hide && holdings.isNotEmpty() && quotes.isNotEmpty()
                    RemoteViews(context.packageName, R.layout.widget_market).apply {
                        setTextViewText(R.id.widget_m_title, if (!hide && holdings.isNotEmpty()) tr("Investasi") else tr("Harga Pasar"))
                        val at = quotedLabel()
                        setViewVisibility(R.id.widget_m_updated, if (at != null) View.VISIBLE else View.GONE)
                        if (at != null) setTextViewText(R.id.widget_m_updated, at)
                        setViewVisibility(R.id.widget_m_summary, if (showSummary) View.VISIBLE else View.GONE)
                        if (showSummary) {
                            setTextViewText(R.id.widget_m_total, Holdings.total(holdings, quotes).rp())
                            val pnl = Holdings.totalPnl(holdings, quotes)
                            if (pnl == null) {
                                setTextViewText(R.id.widget_m_pnl, tr("Isi harga beli untuk melihat untung/rugi"))
                                textColor(wt, R.id.widget_m_pnl, R.color.widget_text3)
                            } else {
                                val sign = if (pnl.rp > 0) "+" else if (pnl.rp < 0) "-" else ""
                                setTextViewText(R.id.widget_m_pnl, tr("Untung/rugi {0}", sign + kotlin.math.abs(pnl.rp).rp() + " (" + Holdings.fmtChange(pnl.pct) + ")"))
                                textColor(wt, R.id.widget_m_pnl, when { pnl.rp > 0 -> R.color.widget_pos; pnl.rp < 0 -> R.color.widget_neg; else -> R.color.widget_text3 })
                            }
                        }
                        setRemoteAdapter(R.id.widget_m_list, Intent(context, DrackMarketListService::class.java))
                        setPendingIntentTemplate(R.id.widget_m_list, launch(context, ACTION_OPEN_ASSETS, 91))
                        setOnClickPendingIntent(R.id.widget_m_root, launch(context, ACTION_OPEN_ASSETS, 90))
                    }
                }
            }
            wt.apply(rv, kind)
            rv
        }
    }

    /** Baris daftar widget Investasi (dibaca oleh [DrackMarketListService]); semua aset, urut nilai terbesar. */
    internal fun marketItems(context: Context): List<RemoteViews> = kotlinx.coroutines.runBlocking {
        val holdings = AppDb.build(context).dao().holdingsOnce()
        val (quotes, _) = Holdings.cached(context)
        val hide = hidden(context)
        val wt = WidgetTheme.current(context, Pro.cachedPro(context))
        marketRows(holdings, quotes, hide, max = 100).map { r ->
            RemoteViews(context.packageName, R.layout.widget_market_item).apply {
                val raster = rasterFor(r.kind, r.symbol)
                val logo = if (r.kind == "ETF" || r.kind == "STOCK") RemoteLogos.cached(context, Holdings.priceKey(r.kind, r.symbol)) else null
                if (raster != null || logo != null) {
                    if (raster != null) setImageViewResource(R.id.widget_mi_badge, raster) else setImageViewBitmap(R.id.widget_mi_badge, logo)
                    setInt(R.id.widget_mi_badge, "setColorFilter", 0)
                    setTextViewText(R.id.widget_mi_mono, "")
                } else {
                    val bg = badgeColor(r.kind, r.symbol)
                    setImageViewResource(R.id.widget_mi_badge, R.drawable.widget_circle)
                    setInt(R.id.widget_mi_badge, "setColorFilter", bg.toInt())
                    setTextViewText(R.id.widget_mi_mono, Holdings.CRYPTO_BADGE[r.symbol]?.second?.takeIf { r.kind == "CRYPTO" } ?: Holdings.monogram(r.symbol))
                    setTextColor(R.id.widget_mi_mono, if (BrandLogos.whiteBetter(bg)) 0xFFFFFFFF.toInt() else 0xFF111111.toInt())
                }
                setTextViewText(R.id.widget_mi_name, r.name)
                setTextViewText(R.id.widget_mi_sub, r.sub)
                val q = r.quote
                setTextViewText(R.id.widget_mi_price, if (q == null) "–" else Holdings.fmtPrice(q.price))
                setTextViewText(R.id.widget_mi_chg, Holdings.fmtChange(q?.change24h))
                val c = q?.change24h
                textColor(wt, R.id.widget_mi_chg, when { c == null || c == 0.0 -> R.color.widget_text3; c > 0 -> R.color.widget_pos; else -> R.color.widget_neg })
                textColor(wt, R.id.widget_mi_name, R.color.widget_text)
                textColor(wt, R.id.widget_mi_price, R.color.widget_text)
                textColor(wt, R.id.widget_mi_sub, R.color.widget_text3)
                setOnClickFillInIntent(R.id.widget_mi_root, Intent())
            }
        }
    }

    private class RecentRow(val row: Int, val icon: Int, val title: Int, val sub: Int, val amount: Int)

    private fun whenLabel(millis: Long, zone: ZoneId): String {
        if (millis == Long.MAX_VALUE) return "-"
        val dt = Instant.ofEpochMilli(millis).atZone(zone)
        val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(zone), dt.toLocalDate())
        val time = dt.format(DateTimeFormatter.ofPattern("HH:mm", idLocale))
        return when (days) {
            0L -> tr("Hari ini, {0}", time)
            1L -> tr("Besok, {0}", time)
            in 2L..6L -> dt.format(DateTimeFormatter.ofPattern("EEEE", idLocale)) + ", $time"
            else -> dt.format(DateTimeFormatter.ofPattern("d MMM yyyy", idLocale)) + ", $time"
        }
    }
}

/** Warna widget dibaca dari preferensi agar proses peluncur tidak bergantung pada Activity. */
internal class WidgetTheme private constructor(
    private val ctx: Context, private val t: ThemeDef, private val artworkId: String? = null,
    private val heroText: Color? = null
) {
    private val heroLight = t.hero.luminance() > 0.179f
    private val heroInk = (heroText ?: t.heroInk).toArgb()
    /** Tombol di atas kartu saldo sewarna kartunya: warnanya dibalik supaya tetap tampak sebagai tombol. */
    private val flipCta = t.hero == t.cta
    private val cardDark = t.card.luminance() <= 0.179f
    private val ink = t.ink.toArgb()
    private val dim = t.dim.toArgb()

    private fun rgb(c: Color) = c.toArgb()
    private fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a shl 24)

    fun color(res: Int): Int = when (res) {
        R.color.widget_text -> ink
        R.color.widget_text2, R.color.widget_text3 -> dim
        R.color.widget_pos -> if (cardDark) 0xFF5BE6A8.toInt() else 0xFF12805C.toInt()
        R.color.widget_neg -> if (cardDark) 0xFFFF9B9B.toInt() else 0xFFD92D20.toInt()
        R.color.widget_warn -> if (cardDark) 0xFFFBBF24.toInt() else 0xFFB45309.toInt()
        R.color.widget_accent -> rgb(t.accent)
        else -> ctx.getColor(res)
    }

    private fun RemoteViews.bg(id: Int, part: String) {
        if (part == "cta" && flipCta && id == R.id.widget_btn_expense) {
            if (Build.VERSION.SDK_INT >= 31) {
                setInt(id, "setBackgroundResource", R.drawable.widget_tile_blue)
                setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(heroInk))
            } else setInt(id, "setBackgroundColor", heroInk)
            return
        }
        val themed = artworkId?.let { ctx.resources.getIdentifier("wt_${part}_$it", "drawable", ctx.packageName) } ?: 0
        if (themed != 0) {
            setInt(id, "setBackgroundResource", themed)
            if (Build.VERSION.SDK_INT >= 31) setColorStateList(id, "setBackgroundTintList", null as ColorStateList?)
            return
        }
        val onHero = Color(heroInk)
        val (shape, fill) = when (part) {
            "hero" -> R.drawable.widget_surface to t.hero
            "card" -> R.drawable.widget_surface to t.card
            "cta" -> R.drawable.widget_tile_blue to t.cta
            "chip" -> R.drawable.widget_chip to t.ink.copy(alpha = 0.10f).compositeOver(t.card)
            "pill" -> R.drawable.widget_chip to onHero.copy(alpha = 0.12f).compositeOver(t.hero)
            else -> R.drawable.widget_tile_dark to onHero.copy(alpha = 0.14f).compositeOver(t.hero)
        }
        if (Build.VERSION.SDK_INT >= 31) {
            setInt(id, "setBackgroundResource", shape)
            setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(fill.toArgb()))
        } else {
            setInt(id, "setBackgroundColor", fill.toArgb())
        }
    }

    fun applyLocked(views: RemoteViews) = with(views) {
        bg(R.id.widget_lock_root, "card")
        text(R.id.widget_lock_title, color = ink)
        text(R.id.widget_lock_sub, color = dim)
    }

    private fun RemoteViews.text(vararg ids: Int, color: Int) = ids.forEach { setTextColor(it, color) }
    private fun RemoteViews.tint(id: Int, color: Int) = setInt(id, "setColorFilter", color)

    fun apply(v: RemoteViews, kind: DrackWidget.Kind) = with(v) {
        val pos = if (heroLight) 0xFF0B5A40.toInt() else 0xFF5BE6A8.toInt()
        val neg = if (heroLight) 0xFFA3161B.toInt() else 0xFFFF9B9B.toInt()
        val ctaInk = rgb(t.ctaInk)
        when (kind) {
            DrackWidget.Kind.BALANCE -> {
                bg(R.id.widget_root, "hero"); bg(R.id.widget_month, "pill"); bg(R.id.widget_btn_income, "pill"); bg(R.id.widget_btn_expense, "cta")
                text(R.id.widget_title, color = withAlpha(heroInk, 0xD9))
                text(R.id.widget_month, R.id.widget_balance, R.id.widget_btn_income, color = heroInk)
                text(R.id.widget_income, color = pos); text(R.id.widget_expense, color = neg); text(R.id.widget_btn_expense, color = if (flipCta) rgb(t.hero) else ctaInk)
            }
            DrackWidget.Kind.QUICK -> {
                bg(R.id.widget_q_root, "hero")
                for (i in intArrayOf(R.id.widget_q_expense_icon, R.id.widget_q_income_icon, R.id.widget_q_transfer_icon)) { bg(i, "tile"); tint(i, heroInk) }
                text(R.id.widget_q_expense_label, R.id.widget_q_income_label, R.id.widget_q_transfer_label, color = heroInk)
            }
            DrackWidget.Kind.TOTAL -> {
                bg(R.id.widget_t_root, "hero"); bg(R.id.widget_t_updated, "pill")
                for (i in intArrayOf(R.id.widget_t_tile1, R.id.widget_t_tile2, R.id.widget_t_tile3)) bg(i, "tile")
                text(R.id.widget_t_title, R.id.widget_t_acc_label, R.id.widget_t_pocket_label, R.id.widget_t_invest_label, color = withAlpha(heroInk, 0xB3))
                text(R.id.widget_t_updated, R.id.widget_t_total, R.id.widget_t_acc, R.id.widget_t_pocket, R.id.widget_t_invest, color = heroInk)
            }
            DrackWidget.Kind.BUDGET -> {
                bg(R.id.widget_b_root, "card")
                text(R.id.widget_b_spent, color = ink); text(R.id.widget_b_title, R.id.widget_b_limit, color = dim)
            }
            DrackWidget.Kind.RECENT -> {
                bg(R.id.widget_r_root, "card"); bg(R.id.widget_r_add, "cta"); tint(R.id.widget_r_add, ctaInk)
                text(R.id.widget_r_title, R.id.widget_r1_title, R.id.widget_r2_title, R.id.widget_r3_title, color = ink)
                text(R.id.widget_r_empty, R.id.widget_r1_sub, R.id.widget_r2_sub, R.id.widget_r3_sub, color = dim)
            }
            DrackWidget.Kind.REMINDER -> {
                bg(R.id.widget_p_root, "card")
                text(R.id.widget_p_title, R.id.widget_p_amount, color = ink); text(R.id.widget_p_label, color = dim)
                text(R.id.widget_p_when, color = color(R.color.widget_warn))
            }
            DrackWidget.Kind.MARKET -> {
                bg(R.id.widget_m_root, "card"); bg(R.id.widget_m_updated, "chip")
                text(R.id.widget_m_title, R.id.widget_m_total, color = ink)
                text(R.id.widget_m_updated, color = dim)
            }
        }
    }

    companion object {
        fun current(ctx: Context, pro: Boolean): WidgetTheme {
            val prefs = ThemePreference(ctx)
            val id = prefs.custom
            val dark = if (id == MATRIX_LIGHT_THEME_ID) false else prefs.isDark
            val resolvedId = when (id) {
                MATRIX_THEME_ID, MATRIX_LIGHT_THEME_ID -> matrixThemeId(dark)
                NATURE_DAY_ID, NATURE_NIGHT_ID -> if (dark) NATURE_NIGHT_ID else NATURE_DAY_ID
                else -> id
            }
            val custom = if (id == CUSTOM_THEME_ID && pro) {
                CustomThemeState.read(ctx).let { (accent, background) -> buildCustomTheme(accent, background) }
            } else {
                THEMES.firstOrNull { it.id == resolvedId && it.id in KEPT_THEME_IDS && (it.free || pro) }
            }
            if (custom != null) {
                return if (custom.dark == dark) WidgetTheme(ctx, custom, resolvedId)
                else WidgetTheme(ctx, custom.withMode(dark))
            }

            val palette = ctx.getSharedPreferences("drack_prefs", Context.MODE_PRIVATE).getString("palette", "netral")
            val scheme = if (palette == FreshSchemes.YOU_ID && FreshSchemes.youSupported) {
                FreshSchemes.fromMaterial(dynamicLightColorScheme(ctx), dynamicDarkColorScheme(ctx))
            } else FreshSchemes.all.firstOrNull { it.id == palette } ?: FreshSchemes.Netral
            val card = if (dark) scheme.darkSurface else scheme.lightSurface
            val ink = if (dark) scheme.darkInk else scheme.lightInk
            val dim = if (dark) scheme.darkDim else scheme.lightDim
            val accent = if (dark) scheme.darkAccent else scheme.lightAccent
            val hero = scheme.hero.of(dark)
            val onAccent = if (accent.luminance() > 0.179f) Color.Black else Color.White
            return WidgetTheme(
                ctx, ThemeDef(scheme.id, scheme.name, "", dark, true, null, null, null,
                    if (dark) scheme.darkBg else scheme.lightBg, card, ink, dim, accent, hero, accent, onAccent),
                heroText = scheme.heroText.of(dark)
            )
        }
    }
}

/** Penyedia baris daftar widget Investasi agar bisa di-scroll. */
class DrackMarketListService : android.widget.RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        private var items: List<RemoteViews> = emptyList()
        override fun onCreate() {}
        override fun onDataSetChanged() { items = runCatching { DrackWidget.marketItems(applicationContext) }.getOrDefault(emptyList()) }
        override fun onDestroy() { items = emptyList() }
        override fun getCount() = items.size
        override fun getViewAt(position: Int): RemoteViews? = items.getOrNull(position)
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = true
    }
}
