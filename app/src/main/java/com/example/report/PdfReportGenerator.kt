package com.example.report

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.toArgb
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.model.BudgetItem
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import com.example.moneymanager.TxEntity
import com.example.moneymanager.TxType
import com.example.moneymanager.categoryOf
import com.example.moneymanager.idr
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfReportGenerator {

    data class GeneratedPdfResult(
        val file: File,
        val fileName: String,
        val isSavedToDownloads: Boolean,
        val publicUri: Uri? = null
    )

    /** Warna laporan (sama dengan ekspor PDF di website, lihat DESIGN.md). */
    private object PdfColors {
        val ink = Color.rgb(17, 17, 20); val body = Color.rgb(71, 76, 92); val dim = Color.rgb(118, 122, 138)
        val line = Color.rgb(230, 226, 242); val band = Color.rgb(244, 240, 255); val accent = Color.rgb(109, 74, 232)
        val accentSoft = Color.rgb(236, 230, 252); val inc = Color.rgb(4, 120, 87); val exp = Color.rgb(185, 28, 28)
    }

    private val DAYS = arrayOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
    private val TAG = Regex("^\\[([^\\]]+)\\]\\s*(.*)$", RegexOption.DOT_MATCHES_ALL)

    private fun ellipsize(text: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + "…") > maxW) end--
        return text.substring(0, end).trimEnd() + "…"
    }

    private fun signed(v: Long): String = (if (v > 0) "+ " else if (v < 0) "- " else "") + kotlin.math.abs(v).idr()

    /**
     * Membuat laporan PDF (desain sama dengan ekspor PDF website): kop lavender dengan logo, ringkasan,
     * batang pengeluaran per kategori, lalu rincian transaksi per hari beserta subtotalnya.
     * [accountNames] opsional untuk kolom rekening; [periodLabel] dipakai sebagai judul periode.
     */
    fun generateAndDownloadMonthlyReport(
        context: Context,
        monthTitle: String,
        txs: List<TxEntity>,
        totalIncome: Long,
        totalExpense: Long,
        accountNames: Map<Long, String> = emptyMap(),
        periodLabel: String = monthTitle
    ): GeneratedPdfResult {
        // Render dua kali: lintasan pertama menghitung jumlah halaman (untuk "Halaman i dari N"),
        // karena kanvas halaman yang sudah di-finishPage bernilai null dan tak bisa digambar lagi.
        val counter = PdfDocument()
        val pageCount = try {
            renderMonthlyReport(context, counter, 0, monthTitle, txs, totalIncome, totalExpense, accountNames, periodLabel)
        } finally { counter.close() }
        val pdfDocument = PdfDocument()
        renderMonthlyReport(context, pdfDocument, pageCount, monthTitle, txs, totalIncome, totalExpense, accountNames, periodLabel)
        return saveMonthlyReport(context, pdfDocument, monthTitle)
    }

    /** Menggambar laporan ke [pdfDocument]; mengembalikan jumlah halaman. */
    private fun renderMonthlyReport(
        context: Context,
        pdfDocument: PdfDocument,
        totalPages: Int,
        monthTitle: String,
        txs: List<TxEntity>,
        totalIncome: Long,
        totalExpense: Long,
        accountNames: Map<Long, String>,
        periodLabel: String
    ): Int {
        val pageW = 595f
        val pageH = 842f
        val m = 40f
        val net = totalIncome - totalExpense

        val tfRegular = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, com.example.R.font.plusjakarta_regular) }.getOrNull() ?: android.graphics.Typeface.DEFAULT
        val tfSemi = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, com.example.R.font.plusjakarta_semibold) }.getOrNull() ?: android.graphics.Typeface.DEFAULT_BOLD
        val tfBold = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, com.example.R.font.plusjakarta_bold) }.getOrNull() ?: android.graphics.Typeface.DEFAULT_BOLD
        fun text(tf: android.graphics.Typeface, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf; textSize = size; this.color = color; textAlign = align
        }
        fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        val logo = runCatching { android.graphics.BitmapFactory.decodeResource(context.resources, com.example.R.drawable.drack_logo_pdf) }.getOrNull()
        val now = Date()
        val nowLabel = SimpleDateFormat("d MMM yyyy, HH.mm", Locale("id", "ID")).format(now)
        val dayFmt = SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
        val timeFmt = SimpleDateFormat("HH.mm", Locale("id", "ID"))

        val realIncomeCount = txs.count { it.type == TxType.IN && !it.isTransfer && it.pocketId == null }
        val realExpenseCount = txs.count { it.type == TxType.OUT && !it.isTransfer && it.pocketId == null }
        val expenses = txs.filter { it.type == TxType.OUT && !it.isTransfer && it.pocketId == null }
        val slices = expenses.groupBy { it.categoryId }
            .map { (id, list) -> categoryOf(id) to list.sumOf { it.amount } }
            .sortedByDescending { it.second }

        // Baris rincian: kepala hari (dengan subtotal tanpa transfer/kantong) diikuti transaksinya
        data class Line(val dayLabel: String? = null, val dayNet: Long = 0L, val tx: TxEntity? = null)
        val lines = mutableListOf<Line>()
        val cal = java.util.Calendar.getInstance()
        txs.groupBy { dayFmt.format(Date(it.date)) }.forEach { (_, dayTxs) ->
            cal.timeInMillis = dayTxs.first().date
            val dayNet = dayTxs.filter { !it.isTransfer && it.pocketId == null }.sumOf { if (it.type == TxType.IN) it.amount else -it.amount }
            lines += Line(dayLabel = "${DAYS[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1]}, ${dayFmt.format(Date(dayTxs.first().date))}", dayNet = dayNet)
            dayTxs.forEach { lines += Line(tx = it) }
        }

        // Kolom tabel
        val colTime = m + 6f; val colNote = m + 46f; val colCat = m + 200f; val colKind = m + 380f; val colAmt = pageW - m - 6f
        val rowH = 22f; val dayH = 24f; val footerTop = pageH - 52f

        var pageNo = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f

        fun drawTableHead(c: Canvas) {
            val hp = text(tfSemi, 8f, PdfColors.dim)
            c.drawText("Waktu", colTime, y + 12f, hp); c.drawText("Keterangan", colNote, y + 12f, hp)
            c.drawText("Kategori · Rekening", colCat, y + 12f, hp); c.drawText("Jenis", colKind, y + 12f, hp)
            c.drawText("Nominal", colAmt, y + 12f, text(tfSemi, 8f, PdfColors.dim, Paint.Align.RIGHT))
            c.drawRect(m, y + 19f, pageW - m, y + 19.8f, fill(PdfColors.line))
            y += 24f
        }
        val divider = fill(PdfColors.line)
        fun drawFooter(c: Canvas, no: Int) {
            c.drawRect(m, pageH - 36f, pageW - m, pageH - 35.4f, divider)
            c.drawText("DRACK Wallet · drack.site · data yang sama dengan dasbor web", m, pageH - 22f, text(tfRegular, 8f, PdfColors.dim))
            c.drawText("Halaman $no dari $totalPages", pageW - m, pageH - 22f, text(tfRegular, 8f, PdfColors.dim, Paint.Align.RIGHT))
        }
        fun newPage(first: Boolean) {
            page?.let { drawFooter(it.canvas, pageNo); pdfDocument.finishPage(it) }
            pageNo++
            val p = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageW.toInt(), pageH.toInt(), pageNo).create())
            page = p; canvas = p.canvas
            y = if (first) 0f else 44f
            if (!first) {
                canvas!!.drawText(ellipsize("Laporan Transaksi · $periodLabel", text(tfSemi, 8.5f, PdfColors.dim), pageW - 2 * m), m, 30f, text(tfSemi, 8.5f, PdfColors.dim))
                drawTableHead(canvas!!)
            }
        }

        // ---- Halaman pertama: kop ----
        newPage(first = true)
        val c0 = canvas!!
        c0.drawRect(0f, 0f, pageW, 118f, fill(PdfColors.band))
        if (logo != null) c0.drawBitmap(logo, null, RectF(m, 30f, m + 26f, 56f), Paint(Paint.FILTER_BITMAP_FLAG))
        c0.drawText("DRACK Wallet", m + (if (logo != null) 34f else 0f), 47f, text(tfBold, 11f, PdfColors.ink))
        c0.drawText("Dibuat $nowLabel", pageW - m, 41f, text(tfRegular, 8.5f, PdfColors.dim, Paint.Align.RIGHT))
        c0.drawText("Laporan Transaksi", m, 88f, text(tfBold, 22f, PdfColors.ink))
        c0.drawText(ellipsize(periodLabel, text(tfRegular, 10f, PdfColors.body), pageW - 2 * m), m, 105f, text(tfRegular, 10f, PdfColors.body))

        // ---- Ringkasan: tiga kartu ----
        y = 140f
        val gap = 12f
        val tw = (pageW - 2 * m - gap * 2) / 3f
        data class Tile(val label: String, val value: String, val sub: String, val color: Int)
        val tiles = listOf(
            Tile("Pemasukan", totalIncome.idr(), "$realIncomeCount transaksi", PdfColors.inc),
            Tile("Pengeluaran", totalExpense.idr(), if (totalIncome > 0) "${Math.round(totalExpense * 100.0 / totalIncome)}% dari pemasukan" else "$realExpenseCount transaksi", PdfColors.exp),
            Tile("Selisih", signed(net), when { totalIncome > 0 && net > 0 -> "${Math.round(net * 100.0 / totalIncome)}% pemasukan tersisa"; net < 0 -> "Pengeluaran melebihi pemasukan"; else -> "Belum ada pemasukan" }, if (net < 0) PdfColors.exp else PdfColors.accent)
        )
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PdfColors.line; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        tiles.forEachIndexed { i, t ->
            val x = m + i * (tw + gap)
            val r = RectF(x, y, x + tw, y + 66f)
            c0.drawRoundRect(r, 9f, 9f, fill(Color.WHITE)); c0.drawRoundRect(r, 9f, 9f, border)
            c0.drawText(t.label, x + 14f, y + 20f, text(tfSemi, 8.5f, PdfColors.dim))
            c0.drawText(ellipsize(t.value, text(tfBold, 15f, t.color), tw - 28f), x + 14f, y + 40f, text(tfBold, 15f, t.color))
            c0.drawText(ellipsize(t.sub, text(tfRegular, 8f, PdfColors.dim), tw - 28f), x + 14f, y + 55f, text(tfRegular, 8f, PdfColors.dim))
        }
        y += 80f

        // Batang pengeluaran terhadap pemasukan
        if (totalIncome > 0) {
            val bw = pageW - 2 * m
            c0.drawRoundRect(RectF(m, y, m + bw, y + 7f), 3.5f, 3.5f, fill(PdfColors.accentSoft))
            val ratio = (totalExpense.toFloat() / totalIncome).coerceAtMost(1f)
            if (ratio > 0f) c0.drawRoundRect(RectF(m, y, m + maxOf(7f, bw * ratio), y + 7f), 3.5f, 3.5f, fill(if (totalExpense > totalIncome) PdfColors.exp else PdfColors.accent))
            c0.drawText("${txs.size} transaksi dalam periode ini", m, y + 20f, text(tfRegular, 8f, PdfColors.dim))
            c0.drawText("Pengeluaran ${Math.round(totalExpense * 100.0 / totalIncome)}% dari pemasukan", pageW - m, y + 20f, text(tfRegular, 8f, PdfColors.dim, Paint.Align.RIGHT))
            y += 34f
        } else y += 6f

        // ---- Pengeluaran per kategori ----
        if (slices.isNotEmpty()) {
            c0.drawText("Pengeluaran per kategori", m, y + 10f, text(tfBold, 12f, PdfColors.ink))
            y += 24f
            val top = slices.take(8)
            val restSum = slices.drop(8).sumOf { it.second }
            val max = top.first().second.coerceAtLeast(1L)
            val nameW = 130f; val valW = 120f; val barX = m + nameW; val barW = pageW - 2 * m - nameW - valW
            val rows = top.map { Triple(it.first.name, it.second, it.first.color.toArgb()) } +
                (if (restSum > 0) listOf(Triple("${slices.size - 8} kategori lain", restSum, Color.rgb(154, 163, 178))) else emptyList())
            rows.forEach { (name, amount, color) ->
                c0.drawText(ellipsize(name, text(tfSemi, 9f, PdfColors.ink), nameW - 8f), m, y + 8f, text(tfSemi, 9f, PdfColors.ink))
                c0.drawRoundRect(RectF(barX, y + 1f, barX + barW, y + 10f), 4.5f, 4.5f, fill(PdfColors.accentSoft))
                c0.drawRoundRect(RectF(barX, y + 1f, barX + maxOf(9f, barW * amount / max), y + 10f), 4.5f, 4.5f, fill(color))
                c0.drawText(amount.idr(), pageW - m - 34f, y + 8f, text(tfSemi, 9f, PdfColors.ink, Paint.Align.RIGHT))
                c0.drawText("${if (totalExpense > 0) Math.round(amount * 100.0 / totalExpense) else 0}%", pageW - m, y + 8f, text(tfRegular, 8.5f, PdfColors.dim, Paint.Align.RIGHT))
                y += 19f
            }
            y += 10f
        }

        // ---- Rincian transaksi ----
        c0.drawText("Rincian transaksi", m, y + 10f, text(tfBold, 12f, PdfColors.ink))
        y += 18f
        drawTableHead(c0)
        if (lines.isEmpty()) c0.drawText("Tidak ada transaksi pada periode ini.", m, y + 16f, text(tfRegular, 10f, PdfColors.dim))
        lines.forEachIndexed { idx, ln ->
            val h = if (ln.dayLabel != null) dayH else rowH
            // Kepala hari tidak boleh sendirian di bawah halaman
            val need = if (ln.dayLabel != null) dayH + rowH else h
            if (y + need > footerTop) newPage(first = false)
            val c = canvas!!
            if (ln.dayLabel != null) {
                c.drawRect(m, y, pageW - m, y + dayH, fill(PdfColors.band))
                c.drawText(ln.dayLabel, colTime, y + 16f, text(tfBold, 8.5f, PdfColors.ink))
                val nc = if (ln.dayNet < 0) PdfColors.exp else if (ln.dayNet > 0) PdfColors.inc else PdfColors.dim
                c.drawText(signed(ln.dayNet), colAmt, y + 16f, text(tfBold, 8.5f, nc, Paint.Align.RIGHT))
            } else {
                val tx = ln.tx!!
                val cat = categoryOf(tx.categoryId)
                val match = TAG.find(tx.note.trim())
                val sub = match?.groupValues?.get(1).orEmpty()
                val rest = match?.groupValues?.get(2) ?: tx.note
                val title = rest.ifBlank { sub.ifBlank { cat.name } }
                val kind = when { tx.pocketId != null -> "Kantong"; tx.isTransfer -> "Transfer"; tx.type == TxType.IN -> "Pemasukan"; else -> "Pengeluaran" }
                val catLine = cat.name + (if (sub.isNotBlank()) " › $sub" else "") + (accountNames[tx.accountId]?.let { " · $it" } ?: "")
                val amount = if (tx.type == TxType.IN) tx.amount else -tx.amount
                val amtColor = if (tx.isTransfer || tx.pocketId != null) PdfColors.dim else if (amount >= 0) PdfColors.inc else PdfColors.exp
                c.drawText(timeFmt.format(Date(tx.date)), colTime, y + 14.5f, text(tfRegular, 8.5f, PdfColors.body))
                c.drawText(ellipsize(title, text(tfSemi, 8.5f, PdfColors.ink), colCat - colNote - 10f), colNote, y + 14.5f, text(tfSemi, 8.5f, PdfColors.ink))
                c.drawText(ellipsize(catLine, text(tfRegular, 8f, PdfColors.dim), colKind - colCat - 10f), colCat, y + 14.5f, text(tfRegular, 8f, PdfColors.dim))
                c.drawText(kind, colKind, y + 14.5f, text(tfRegular, 8.5f, PdfColors.body))
                c.drawText(signed(amount), colAmt, y + 14.5f, text(tfSemi, 8.5f, amtColor, Paint.Align.RIGHT))
                val nextIsTx = lines.getOrNull(idx + 1)?.tx != null
                if (nextIsTx) c.drawRect(m, y + rowH - 0.4f, pageW - m, y + rowH, divider)
            }
            y += h
        }
        // Baris selisih akhir (tanpa transfer & kantong)
        if (lines.isNotEmpty()) {
            if (y + 26f > footerTop) newPage(first = false)
            val c = canvas!!
            c.drawRect(m, y, pageW - m, y + 26f, fill(PdfColors.band))
            c.drawText("Selisih ${txs.size} transaksi (tanpa transfer & kantong)", colTime, y + 17f, text(tfBold, 9f, PdfColors.ink))
            c.drawText(signed(net), colAmt, y + 17f, text(tfBold, 9f, PdfColors.ink, Paint.Align.RIGHT))
        }

        page?.let { drawFooter(it.canvas, pageNo); pdfDocument.finishPage(it) }
        return pageNo
    }

    private fun saveMonthlyReport(context: Context, pdfDocument: PdfDocument, monthTitle: String): GeneratedPdfResult {
        // Save internal file
        val reportsDir = File(context.filesDir, "reports")
        if (!reportsDir.exists()) reportsDir.mkdirs()

        val safeMonth = monthTitle.replace(" ", "_").replace("/", "-")
        val fileName = "Laporan_Pengeluaran_DRACK_$safeMonth.pdf"
        val outputFile = File(reportsDir, fileName)
        val fos = FileOutputStream(outputFile)
        pdfDocument.writeTo(fos)
        fos.flush()
        fos.close()
        pdfDocument.close()

        // Also copy/download to public Downloads directory
        var isDownloaded = false
        var publicUri: Uri? = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                publicUri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                if (publicUri != null) {
                    context.contentResolver.openOutputStream(publicUri)?.use { out ->
                        outputFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                    }
                    isDownloaded = true
                }
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val destFile = File(downloadsDir, fileName)
                outputFile.copyTo(destFile, overwrite = true)
                isDownloaded = true
            }
        } catch (e: Exception) {
            Log.e("PdfReportGenerator", "Failed to save to public Downloads", e)
        }

        return GeneratedPdfResult(
            file = outputFile,
            fileName = fileName,
            isSavedToDownloads = isDownloaded,
            publicUri = publicUri
        )
    }

    fun generateMonthlyReport(
        context: Context,
        monthYearTitle: String,
        transactions: List<TransactionItem>,
        budgets: List<BudgetItem>
    ): File {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID"))
        val timeFormat = SimpleDateFormat("dd MMMM yyyy HH:mm", Locale("id", "ID"))

        val totalIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val netBalance = totalIncome - totalExpense

        val primaryPaint = Paint().apply {
            color = Color.parseColor("#0F63AE")
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val cardBgPaint = Paint().apply {
            color = Color.parseColor("#F4F7F4")
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val textTitlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 18f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val textSubtitlePaint = Paint().apply {
            color = Color.parseColor("#E0EFE6")
            textSize = 10f
            isAntiAlias = true
        }
        val textHeaderPaint = Paint().apply {
            color = Color.parseColor("#1A1C1A")
            textSize = 12f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val textBodyPaint = Paint().apply {
            color = Color.parseColor("#2E332F")
            textSize = 9f
            isAntiAlias = true
        }
        val textBoldPaint = Paint().apply {
            color = Color.parseColor("#1A1C1A")
            textSize = 9f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val textIncomePaint = Paint().apply {
            color = Color.parseColor("#16A34A")
            textSize = 9f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val textExpensePaint = Paint().apply {
            color = Color.parseColor("#DC2626")
            textSize = 9f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val rowDividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8E3")
            strokeWidth = 0.5f
        }
        val tableHeaderPaint = Paint().apply {
            color = Color.parseColor("#0F63AE")
            style = Paint.Style.FILL
        }
        val tableHeaderWhiteText = Paint().apply {
            color = Color.WHITE
            textSize = 9f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val rowsPerPage = 22
        val totalTransactions = transactions.size
        val totalPages = if (totalTransactions == 0) 1 else ((totalTransactions - 1) / rowsPerPage) + 1

        var currentTxIndex = 0

        for (currentPage in 1..totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPage).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            var y = 0f

            if (currentPage == 1) {
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 95f, primaryPaint)
                canvas.drawText("DRACK WALLET - LAPORAN KEUANGAN BULANAN", 30f, 38f, textTitlePaint)
                canvas.drawText("Periode: $monthYearTitle | Dicetak: ${timeFormat.format(Date())}", 30f, 56f, textSubtitlePaint)
                canvas.drawText("Ringkasan pemasukan, pengeluaran, dan riwayat transaksi pribadi", 30f, 72f, textSubtitlePaint)

                y = 115f

                val cardWidth = (pageWidth - 60f - 20f) / 3f
                val cardHeight = 62f

                drawKpiCard(
                    canvas, 30f, y, cardWidth, cardHeight,
                    "Total Pemasukan", formatRupiah(totalIncome),
                    Color.parseColor("#E8F8EE"), Color.parseColor("#16A34A")
                )
                drawKpiCard(
                    canvas, 30f + cardWidth + 10f, y, cardWidth, cardHeight,
                    "Total Pengeluaran", formatRupiah(totalExpense),
                    Color.parseColor("#FDECEC"), Color.parseColor("#DC2626")
                )
                val netColor = if (netBalance >= 0) Color.parseColor("#0F63AE") else Color.parseColor("#DC2626")
                val netBg = if (netBalance >= 0) Color.parseColor("#EBF3FA") else Color.parseColor("#FDECEC")
                drawKpiCard(
                    canvas, 30f + (cardWidth * 2) + 20f, y, cardWidth, cardHeight,
                    "Saldo Bersih (Net)", formatRupiah(netBalance),
                    netBg, netColor
                )

                y += cardHeight + 25f
                canvas.drawText("Daftar Transaksi Bulanan (${transactions.size} transaksi)", 30f, y, textHeaderPaint)
                y += 15f
            } else {
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 40f, primaryPaint)
                canvas.drawText("DRACK Wallet - Laporan Keuangan ($monthYearTitle)", 30f, 25f, textTitlePaint.apply { textSize = 12f })
                y = 60f
            }

            val tableLeft = 30f
            val tableRight = pageWidth - 30f
            val headerHeight = 22f

            canvas.drawRoundRect(RectF(tableLeft, y, tableRight, y + headerHeight), 4f, 4f, tableHeaderPaint)
            canvas.drawText("No", 36f, y + 14f, tableHeaderWhiteText)
            canvas.drawText("Tanggal", 60f, y + 14f, tableHeaderWhiteText)
            canvas.drawText("Keterangan", 125f, y + 14f, tableHeaderWhiteText)
            canvas.drawText("Kategori", 280f, y + 14f, tableHeaderWhiteText)
            canvas.drawText("Metode", 390f, y + 14f, tableHeaderWhiteText)
            canvas.drawText("Jenis", 465f, y + 14f, tableHeaderWhiteText)
            canvas.drawText("Jumlah (Rp)", 505f, y + 14f, tableHeaderWhiteText)

            y += headerHeight + 5f

            val endIdx = minOf(currentTxIndex + rowsPerPage, transactions.size)
            if (transactions.isEmpty()) {
                canvas.drawText("Belum ada catatan transaksi pada bulan ini.", 36f, y + 20f, textBodyPaint)
                y += 30f
            } else {
                for (i in currentTxIndex until endIdx) {
                    val tx = transactions[i]
                    val rowY = y + 13f

                    if ((i % 2) == 1) {
                        canvas.drawRect(tableLeft, y - 2f, tableRight, y + 18f, cardBgPaint)
                    }

                    canvas.drawText("${i + 1}", 36f, rowY, textBodyPaint)
                    canvas.drawText(dateFormat.format(Date(tx.dateMillis)), 60f, rowY, textBodyPaint)

                    val cleanTitle = if (tx.title.length > 26) tx.title.take(24) + ".." else tx.title
                    canvas.drawText(cleanTitle, 125f, rowY, textBoldPaint)

                    val cleanCat = if (tx.category.length > 18) tx.category.take(16) + ".." else tx.category
                    canvas.drawText(cleanCat, 280f, rowY, textBodyPaint)

                    val cleanMethod = if (tx.paymentMethod.length > 13) tx.paymentMethod.take(11) + ".." else tx.paymentMethod
                    canvas.drawText(cleanMethod, 390f, rowY, textBodyPaint)

                    if (tx.type == TransactionType.INCOME) {
                        canvas.drawText("Masuk", 465f, rowY, textIncomePaint)
                        canvas.drawText("+${formatRupiah(tx.amount)}", 505f, rowY, textIncomePaint)
                    } else {
                        canvas.drawText("Keluar", 465f, rowY, textExpensePaint)
                        canvas.drawText("-${formatRupiah(tx.amount)}", 505f, rowY, textExpensePaint)
                    }

                    canvas.drawLine(tableLeft, y + 18f, tableRight, y + 18f, rowDividerPaint)
                    y += 20f
                }
                currentTxIndex = endIdx
            }

            val footerY = pageHeight - 30f
            canvas.drawLine(30f, footerY - 10f, pageWidth - 30f, footerY - 10f, rowDividerPaint)
            canvas.drawText("DRACK Wallet © PT DRACK THINGS INDONESIA | Catatan Keuangan Pribadi | Dokumen ini sah dan dihasilkan secara otomatis.", 30f, footerY + 5f, textBodyPaint.apply { textSize = 8f })
            canvas.drawText("Halaman $currentPage dari $totalPages", pageWidth - 100f, footerY + 5f, textBodyPaint)

            pdfDocument.finishPage(page)
        }

        val reportsDir = File(context.filesDir, "reports")
        if (!reportsDir.exists()) reportsDir.mkdirs()

        val safeMonth = monthYearTitle.replace(" ", "_").replace("/", "-")
        val outputFile = File(reportsDir, "Laporan_Keuangan_DRACK_$safeMonth.pdf")
        val outputStream = FileOutputStream(outputFile)
        pdfDocument.writeTo(outputStream)
        outputStream.flush()
        outputStream.close()
        pdfDocument.close()

        return outputFile
    }

    private fun drawKpiCard(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        label: String,
        amount: String,
        bgColor: Int,
        textColor: Int
    ) {
        val rect = RectF(x, y, x + w, y + h)
        val bgPaint = Paint().apply {
            color = bgColor
            isAntiAlias = true
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#E0E6E0")
            style = Paint.Style.STROKE
            strokeWidth = 1f
            isAntiAlias = true
        }
        val labelPaint = Paint().apply {
            color = Color.parseColor("#4B5563")
            textSize = 8.5f
            isAntiAlias = true
        }
        val valuePaint = Paint().apply {
            color = textColor
            textSize = 11f
            isFakeBoldText = true
            isAntiAlias = true
        }

        canvas.drawRoundRect(rect, 8f, 8f, bgPaint)
        canvas.drawRoundRect(rect, 8f, 8f, borderPaint)

        canvas.drawText(label, x + 10f, y + 18f, labelPaint)
        canvas.drawText(amount, x + 10f, y + 40f, valuePaint)
    }

    fun formatRupiah(amount: Double): String {
        val formatter = NumberFormat.getNumberInstance(Locale("id", "ID"))
        return "Rp " + formatter.format(amount.toLong())
    }

    fun openPdf(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val chooser = Intent.createChooser(intent, "Buka Laporan PDF")
        chooser.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(chooser)
    }

    fun sharePdf(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Laporan Keuangan Bulanan DRACK Wallet")
            putExtra(Intent.EXTRA_TEXT, "Berikut adalah lampiran dokumen Laporan Keuangan Bulanan dari aplikasi DRACK Wallet.")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val chooser = Intent.createChooser(intent, "Bagikan Laporan PDF")
        chooser.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(chooser)
    }
}
