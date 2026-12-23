package com.example.moneymanager

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.report.PdfReportGenerator
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ExpenseAnalyticsScreen(
    s: UiState,
    vm: MainViewModel,
    onNavigateToAddTx: () -> Unit = {}
) {
    val context = LocalContext.current
    val monthName = s.month.month.getDisplayName(TextStyle.FULL, I18n.locale)
        .replaceFirstChar { it.uppercase() } + " " + s.month.year

    val categoryExpenses = remember(s.monthTx) {
        vm.getCategoryExpenses(s.monthTx)
    }

    val aiState by vm.aiState.collectAsState()
    val trend30Days by vm.expenseTrend30Days.collectAsState()
    var selectedCategory by remember { mutableStateOf<CategoryExpenseItem?>(null) }

    var isGeneratingPdf by remember { mutableStateOf(false) }
    var pdfResult by remember { mutableStateOf<PdfReportGenerator.GeneratedPdfResult?>(null) }
    var pdfError by remember { mutableStateOf<String?>(null) }

    // Clear selected category if month changes or not found in new data
    LaunchedEffect(s.month) {
        selectedCategory = null
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("expense_analytics_screen"),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .themeScrim()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ScreenTitle(
                    title = tr("Analisis Pengeluaran"),
                    subtitle = tr("Visualisasi Kategori & AI Insights"), subtitleOneLine = true,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Sky.copy(alpha = 0.15f))
                            .border(1.dp, Sky.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable {
                                isGeneratingPdf = true
                                try {
                                    val res = PdfReportGenerator.generateAndDownloadMonthlyReport(
                                        context = context,
                                        monthTitle = monthName,
                                        accountNames = (s.accounts + s.archivedAccounts).associate { it.first.id to it.first.name },
                                        periodLabel = monthName,
                                        txs = s.monthTx,
                                        totalIncome = s.income,
                                        totalExpense = s.expense
                                    )
                                    pdfResult = res
                                } catch (e: Exception) {
                                    pdfError = e.localizedMessage ?: tr("Gagal membuat dokumen PDF.")
                                } finally {
                                    isGeneratingPdf = false
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("btn_quick_pdf_report"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AppIcon("📄", size = 14.dp)
                            Text("PDF", color = NavInk.legible(Sky, 0.15f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Sky.copy(alpha = 0.15f))
                            .border(1.dp, Sky.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable { onNavigateToAddTx() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tr("+ Catat"), color = NavInk.legible(Sky, 0.15f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Month Selector
        item {
            MonthNav(s, vm)
        }

        // Ringkasan bulan: tiga kartu sebaris; ukuran huruf nominal mengecil otomatis agar tidak terpotong
        item {
            val net = s.income - s.expense
            Row(Modifier.fillMaxWidth().testTag("analytics_month_summary"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(modifier = Modifier.weight(1f)) {
                    Text(tr("Pemasukan"), color = appTextDim(), fontSize = 11.sp, maxLines = 1)
                    FitAmount("+ " + s.income.rp(), appIncomeColor())
                }
                GlassCard(modifier = Modifier.weight(1f)) {
                    Text(tr("Pengeluaran"), color = appTextDim(), fontSize = 11.sp, maxLines = 1)
                    FitAmount("- " + s.expense.rp(), appExpenseColor())
                }
                GlassCard(modifier = Modifier.weight(1f)) {
                    Text(tr("Arus Kas"), color = appTextDim(), fontSize = 11.sp, maxLines = 1)
                    FitAmount((if (net >= 0) "+ " else "- ") + kotlin.math.abs(net).rp(), if (net >= 0) appIncomeColor() else appExpenseColor())
                }
            }
        }

        // Feature: Generate & Download PDF Report Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(DialogSurface.copy(alpha = 0.85f))
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(Sky.copy(alpha = 0.5f), Color(0xFF10B981).copy(alpha = 0.35f))
                        ),
                        RoundedCornerShape(20.dp)
                    )
                    .padding(16.dp)
                    .testTag("card_pdf_report_export")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Sky.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIcon("📄", size = 23.dp)
                        }
                        Column {
                            Text(
                                text = tr("Laporan PDF Bulanan"),
                                color = Ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr("Ekspor seluruh catatan mutasi {0} ke file PDF & unduh ke folder Download", monthName),
                                color = Dim,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Button(
                        onClick = {
                            isGeneratingPdf = true
                            try {
                                val res = PdfReportGenerator.generateAndDownloadMonthlyReport(
                                    context = context,
                                    monthTitle = monthName,
                                    accountNames = (s.accounts + s.archivedAccounts).associate { it.first.id to it.first.name },
                                    periodLabel = monthName,
                                    txs = s.monthTx,
                                    totalIncome = s.income,
                                    totalExpense = s.expense
                                )
                                pdfResult = res
                            } catch (e: Exception) {
                                pdfError = e.localizedMessage ?: tr("Gagal membuat dokumen PDF.")
                            } finally {
                                isGeneratingPdf = false
                            }
                        },
                        modifier = Modifier.testTag("btn_download_pdf_report"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ButtonFill,
                            contentColor = OnButton
                        ),
                        shape = AppButtonShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        if (isGeneratingPdf) {
                            CircularProgressIndicator(
                                color = OnButton,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(tr("Unduh"), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                AppIcon("↓", size = 16.dp)
                            }
                        }
                    }
                }
            }
        }

        // Data Visualization: Interactive Donut Chart
        item {
            GlassCard(modifier = Modifier.fillMaxWidth().testTag("expense_donut_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = tr("Proporsi Pengeluaran"),
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (selectedCategory != null) {
                        Text(
                            text = tr("Reset pilihan"),
                            color = Sky,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clickable { selectedCategory = null }
                                .padding(4.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (categoryExpenses.isEmpty()) {
                    // Empty state for chart
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Hairline.copy(alpha = 0.04f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            AppIcon("📊", size = 37.dp)
                            Text(
                                tr("Belum ada pengeluaran di {0}", monthName),
                                color = Ink,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                tr("Tambahkan transaksi baru untuk melihat visualisasi grafik donat kategori."),
                                color = Dim,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    // Interactive Canvas Donut Chart
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        DonutChartCanvas(
                            categoryExpenses = categoryExpenses,
                            selected = selectedCategory,
                            onSelect = { selectedCategory = if (selectedCategory == it) null else it }
                        )

                        // Center Data Display
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 48.dp)
                        ) {
                            if (selectedCategory != null) {
                                val item = selectedCategory!!
                                Text(
                                    text = item.category.name,
                                    color = item.category.color,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f%%", item.percentage),
                                    color = Ink,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = item.totalAmount.rp(),
                                    color = Dim,
                                    fontSize = 12.sp
                                )
                            } else {
                                Text(
                                    text = tr("Total Pengeluaran"),
                                    color = Dim,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = s.expense.rp(),
                                    color = Ink,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = tr("{0} kategori", categoryExpenses.size),
                                    color = Sky,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                val propItems = categoryExpenses.map {
                    FinancialProportionItem(
                        categoryId = it.category.id,
                        categoryName = it.category.name,
                        icon = it.category.icon.ifBlank { "🏷️" },
                        color = it.category.color,
                        amount = it.totalAmount,
                        // CategoryExpenseItem.percentage berskala 0..100, bar memakai 0..1
                        percentage = it.percentage / 100f
                    )
                }
                Spacer(Modifier.height(14.dp))
                MultiSegmentLiquidBar(
                    items = propItems,
                    isDark = LocalIsDark.current,
                    onItemClick = { clicked ->
                        val hit = categoryExpenses.firstOrNull { it.category.id == clicked.categoryId }
                        selectedCategory = if (hit == selectedCategory) null else hit
                    },
                    selectedId = selectedCategory?.category?.id
                )
            }
        }

        // Category Breakdown Bars & Progress List
        if (categoryExpenses.isNotEmpty()) {
            item {
                Text(
                    text = tr("Rincian Kategori ({0})", categoryExpenses.size),
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = if (isPictureTheme()) Modifier.padding(top = 4.dp).themeScrim(10.dp, 3.dp) else Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }

            items(categoryExpenses, key = { it.category.id }) { item ->
                val isSelected = selectedCategory == item
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryExpenseBarCard(
                        item = item,
                        isSelected = isSelected,
                        onClick = {
                            selectedCategory = if (isSelected) null else item
                        }
                    )
                    // Ketuk kategori: tampilkan transaksi apa saja dan kapan dilakukan
                    if (isSelected) {
                        val accountNames = remember(s.accounts, s.archivedAccounts) { (s.accounts + s.archivedAccounts).associate { it.first.id to it.first.name } }
                        CategoryTxList(
                            txs = s.monthTx.filter { it.type == TxType.OUT && !it.isTransfer && it.categoryId == item.category.id }.sortedByDescending { it.date },
                            accountNames = accountNames,
                            color = item.category.color
                        )
                    }
                }
            }
        }

        // 30-Day Expense Trend Line Chart (Recharts / D3 Style)
        item {
            ExpenseTrendLineChart(trends = trend30Days)
        }

        // AI Financial Analysis Feature (Powered by Gemini via Firebase AI Logic)
        item {
            AiFinancialAnalysisCard(
                s = s,
                monthName = monthName,
                categoryExpenses = categoryExpenses,
                aiState = aiState,
                onAnalyze = {
                    vm.analyzeFinancialHealth(
                        monthName = monthName,
                        income = s.income,
                        expense = s.expense,
                        breakdown = categoryExpenses
                    )
                },
                onReset = {
                    vm.resetAiState()
                }
            )
        }
    }
    KleponFab(vm, monthName, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 96.dp))
    }

    // PDF Export Success Dialog
    pdfResult?.let { result ->
        AlertDialog(
            onDismissRequest = { pdfResult = null },
            containerColor = DialogSurface,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppIcon("📄", size = 23.dp)
                    Text(tr("Laporan PDF Selesai"), color = Ink, fontSize = AppType.dialogTitle, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr("Dokumen PDF pengeluaran {0} berhasil dibuat.", monthName),
                        color = Ink.copy(alpha = 0.9f),
                        fontSize = 13.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Hairline.copy(alpha = 0.08f))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(tr("Nama File:"), color = Dim, fontSize = 11.sp)
                            Text(result.fileName, color = Sky, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            if (result.isSavedToDownloads) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    AppIcon("✓", tint = appIncomeColor(), size = 13.dp)
                                    Text(tr("Tersimpan di folder Download perangkat"), color = appIncomeColor(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        PdfReportGenerator.openPdf(context, result.file)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton),
                    shape = AppButtonShape
                ) {
                    Text(tr("Buka PDF"), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            PdfReportGenerator.sharePdf(context, result.file)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
                        shape = AppButtonShape
                    ) {
                        Text(tr("Bagikan"), fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = { pdfResult = null }
                    ) {
                        Text(tr("Tutup"), color = Dim, fontSize = 12.sp)
                    }
                }
            }
        )
    }

    // PDF Error Dialog
    pdfError?.let { err ->
        AlertDialog(
            onDismissRequest = { pdfError = null },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Gagal Membuat PDF"), color = NavInk.legible(Coral)) },
            text = { Text(err, color = Ink) },
            confirmButton = {
                TextButton(onClick = { pdfError = null }) {
                    Text(tr("Tutup"), color = Sky)
                }
            }
        )
    }
}

/**
 * Donut "Proporsi Pengeluaran" — memakai [LiquidDonut]:
 * ring tergambar melingkar saat muncul, potongan bisa diketuk (menonjol & bercahaya),
 * dan cairan di tengah naik setinggi persentase kategori terpilih.
 * Ketuk lubang tengah untuk melepas pilihan (perilaku lama tetap ada).
 */
@Composable
fun DonutChartCanvas(
    categoryExpenses: List<CategoryExpenseItem>,
    selected: CategoryExpenseItem?,
    onSelect: (CategoryExpenseItem) -> Unit
) {
    LiquidDonut(
        slices = categoryExpenses.map { DonutSlice(it.category.id, it.category.color, it.percentage / 100f) },
        selectedKey = selected?.category?.id,
        onTap = { key ->
            if (key == null) {
                if (selected != null) onSelect(selected)
            } else {
                categoryExpenses.firstOrNull { it.category.id == key }?.let(onSelect)
            }
        },
        modifier = Modifier
            .size(220.dp)
            .testTag("donut_chart_canvas"),
        ringWidth = 30.dp,
        centerFill = (selected?.percentage ?: 0f) / 100f,
        centerColor = selected?.category?.color ?: Sky
    )
}

/**
 * Breakdown Bar Row for a single category
 */
@Composable
fun CategoryExpenseBarCard(
    item: CategoryExpenseItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val animatedProgress by animateFloatAsState(
        targetValue = (item.percentage / 100f).coerceIn(0.01f, 1f),
        animationSpec = tween(durationMillis = 600),
        label = "bar_progress"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .cardBase(shape)
            .clip(shape)
            .background(
                if (isSelected) item.category.color.copy(alpha = 0.12f)
                else Hairline.copy(alpha = 0.06f)
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) item.category.color.copy(alpha = 0.7f)
                else Hairline.copy(alpha = 0.12f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("category_bar_${item.category.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Circle badge
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(item.category.color.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.category.name.take(1),
                        color = NavInk.legible(item.category.color, 0.22f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.category.name,
                        color = Ink,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = tr("{0} transaksi", item.count),
                        color = Dim,
                        fontSize = 11.sp
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = item.totalAmount.rp(),
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(item.category.color.copy(alpha = 0.18f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f%%", item.percentage),
                            color = NavInk.legible(item.category.color, 0.18f),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Progress Bar Track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Hairline.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(item.category.color)
                )
            }
        }
    }
}

/**
 * AI Financial Analysis Glass Card powered by Gemini via Firebase AI Logic
 */
@Composable
fun AiFinancialAnalysisCard(
    s: UiState,
    monthName: String,
    categoryExpenses: List<CategoryExpenseItem>,
    aiState: AiAnalysisState,
    onAnalyze: () -> Unit,
    onReset: () -> Unit
) {
    val aiShape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(aiShape)
            .background(DialogSurface.copy(alpha = 0.85f))
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Sky.copy(alpha = 0.6f),
                        Color(0xFF8B5CF6).copy(alpha = 0.4f),
                        Hairline.copy(alpha = 0.1f)
                    )
                ),
                aiShape
            )
            .padding(18.dp)
            .testTag("ai_analysis_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Header with AI Sparkle badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Sky, Color(0xFF8B5CF6))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = tr("AI Klepon"),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column {
                        Text(
                            text = tr("AI Analisis Keuangan"),
                            color = Ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr("Powered by Klepon 2.0"),
                            color = Sky,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (aiState is AiAnalysisState.Success) {
                    IconButton(
                        onClick = onAnalyze,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = tr("Analisis Ulang"),
                            tint = Sky,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Divider(color = Hairline.copy(alpha = 0.1f))

            // Body based on state
            when (aiState) {
                is AiAnalysisState.Idle -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = tr("Dapatkan ringkasan cerdas pola pengeluaran {0}, evaluasi arus kas, dan tips penghematan personal yang disesuaikan dengan data riil Anda.", monthName),
                            color = Dim,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )

                        Button(
                            onClick = onAnalyze,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(AppButtonHeight)
                                .testTag("btn_ai_analyze"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ButtonFill,
                                contentColor = OnButton
                            ),
                            shape = AppButtonShape
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = tr("Analisis Keuangan Bulan Ini"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                is AiAnalysisState.Loading -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BouncingBallThinking(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            title = tr("Klepon sedang berpikir..."),
                            subtitle = tr("Menganalisis rasio pengeluaran per kategori, arus kas, dan menyusun rekomendasi hemat...")
                        )
                        AiAnalysisSkeletonCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_skeleton_screen")
                        )
                    }
                }

                is AiAnalysisState.Success -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Badges Row: Health status & savings rate
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val statusColor = when {
                                aiState.healthStatus.contains("Sangat", true) || aiState.healthStatus.contains("Baik", true) -> Mint
                                aiState.healthStatus.contains("Sehat", true) -> Mint
                                aiState.healthStatus.contains("Perlu", true) || aiState.healthStatus.contains("Stabil", true) -> Warn
                                else -> Coral
                            }

                            // Health Status Badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(statusColor.copy(alpha = 0.15f))
                                    .border(1.dp, statusColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = tr("Status: {0}", tr(aiState.healthStatus)),
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            // Savings Rate Badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Sky.copy(alpha = 0.15f))
                                    .border(1.dp, Sky.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = aiState.savingsRate,
                                    color = Sky,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // Executive Summary
                        Text(
                            text = aiState.summary,
                            color = Ink,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )

                        // Observations Section
                        if (aiState.topCategoryObservations.isNotEmpty()) {
                            Text(
                                text = tr("Sorotan Pengeluaran:"),
                                color = Sky,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            aiState.topCategoryObservations.forEach { obs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text("•", color = Sky, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = obs,
                                        color = Dim,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }

                        // Recommendations Section
                        if (aiState.recommendations.isNotEmpty()) {
                            Text(
                                text = tr("Saran Penghematan & Tindakan:"),
                                color = NavInk.legible(Mint),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            aiState.recommendations.forEachIndexed { idx, rec ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Hairline.copy(alpha = 0.05f))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Mint.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            color = NavInk.legible(Mint),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = rec,
                                        color = Ink,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                        aiState.v2?.let { KleponV2Sections(it) }
                    }
                }

                is AiAnalysisState.Error -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Error",
                                tint = Coral,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tr("Analisis Tidak Dapat Dimuat"),
                                color = NavInk.legible(Coral),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }

                        Text(
                            text = aiState.message,
                            color = Dim,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            OutlinedButton(
                                onClick = onAnalyze,
                                shape = AppButtonShape,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Sky),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr("Coba Lagi"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = onReset,
                                shape = AppButtonShape,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Dim),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr("Tutup"), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shimmer skeleton card for AI Financial Analysis loading state
 */
@Composable
fun AiAnalysisSkeletonCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ai_shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.06f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_shimmer_alpha"
    )

    val shimmerColor = Hairline.copy(alpha = alpha)
    val highlightColor = Sky.copy(alpha = alpha * 0.9f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Hairline.copy(alpha = 0.04f))
            .border(1.dp, Hairline.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Badges Skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(130.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(highlightColor)
            )
            Box(
                modifier = Modifier
                    .width(90.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(shimmerColor)
            )
        }

        // Summary Lines Skeleton
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.60f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerColor)
            )
        }

        // Section header skeleton
        Box(
            modifier = Modifier
                .width(140.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(highlightColor)
        )

        // Observation Skeleton Cards
        repeat(2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Hairline.copy(alpha = 0.05f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(highlightColor)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerColor)
                )
            }
        }

        // Recommendation Skeleton Cards
        repeat(2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Hairline.copy(alpha = 0.05f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Mint.copy(alpha = alpha))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerColor)
                )
            }
        }
    }
}


/** Bagian Klepon 2.0: tren beberapa bulan, pola belanja, rencana aksi, utang/piutang & aset. */
@Composable
private fun KleponV2Sections(v: KleponV2Ui) {
    @Composable fun Head(t: String, c: Color = Sky) = Text(t, color = c, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    @Composable fun Note(t: String) { if (t.isNotBlank()) Text(t, color = Dim, fontSize = 12.sp, lineHeight = 17.sp) }
    @Composable fun Line(label: String, value: String, valueColor: Color = Ink) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(value, color = valueColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
    @Composable fun Bars(values: List<Long>, color: Color, labels: List<String>, height: Int = 44) {
        val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
        Row(Modifier.fillMaxWidth().height((height + 16).dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, x ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth(0.6f).height((height * x / max).toInt().coerceAtLeast(2).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(color))
                    Text(labels.getOrElse(i) { "" }, color = Dim, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth().testTag("klepon_v2"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Tren
        Head(tr("Tren {0} bulan", v.months.size.toString()))
        Note(v.trendNote)
        Bars(v.months.map { it.third }, Coral.copy(alpha = 0.8f), v.months.map { it.first.substringBefore(' ') })
        v.trends.take(6).forEach { t ->
            val c = t.changePct
            Line(t.name, (if (c == null) tr("baru") else "${if (c > 0) "↑" else if (c < 0) "↓" else "·"} ${kotlin.math.abs(c)}%") + " · " + t.now.rpShort(),
                if (c == null) Dim else if (c > 10) Coral else if (c < -10) Mint else Ink)
        }
        // Pola
        Head(tr("Pola belanja"))
        Note(v.patternNote)
        if (v.weekday.any { it > 0 }) Bars(v.weekday, Amber.copy(alpha = 0.85f), listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min").map { tr(it) }, 36)
        v.peakDay?.let { Line(tr("Hari paling boros"), tr(it) + (v.weekendSharePct?.let { p -> " · " + tr("akhir pekan {0}%", p.toString()) } ?: "")) }
        v.topSubs.take(4).forEach { (n, c, a) -> Line("$n · $c", a.rpShort()) }
        v.unusual.forEach { Note("• $it") }
        if (v.recurring.isNotEmpty()) Line(tr("Tagihan berulang"), "±" + v.recurringMonthly.rpShort() + tr("/bulan"))
        // Rencana aksi
        Head(tr("Rencana aksi"), Mint)
        v.weeklyPlan.forEach { Note("• $it") }
        v.targets.forEach { (c, cap, save) -> Line(c, cap.rpShort() + tr("/minggu") + " · " + tr("hemat ±{0}", save.rpShort()), Mint) }
        if (v.savingTarget > 0) Line(tr("Target tabungan"), v.savingTarget.rpShort() + tr("/bulan"))
        v.safeDaily?.let { Line(tr("Jatah aman per hari"), it.rpShort()) }
        // Utang, piutang & aset
        if (v.debtRemaining > 0 || v.lendRemaining > 0 || v.liquid != 0L || v.pockets.isNotEmpty()) {
            Head(tr("Utang, piutang & aset"))
            Note(v.debtNote)
            if (v.debtRemaining > 0) Line(tr("Debt aktif") + (if (v.overdueDebt > 0) " · " + tr("{0} lewat jatuh tempo", v.overdueDebt.toString()) else ""), v.debtRemaining.rpShort() + (v.debtToIncomePct?.let { " · $it%" } ?: ""), appIncomeColor())
            if (v.lendRemaining > 0) Line(tr("Lend aktif") + (if (v.overdueLend > 0) " · " + tr("{0} lewat jatuh tempo", v.overdueLend.toString()) else ""), v.lendRemaining.rpShort(), appExpenseColor())
            Line(tr("Dana darurat"), v.emergencyMonths?.let { tr("{0} bulan", it.toString()) } ?: "-", if ((v.emergencyMonths ?: 0.0) >= 3) Mint else Coral)
            v.pockets.filter { it.third > 0 }.forEach { (n, b, g) -> Line(n, "${b.rpShort()} / ${g.rpShort()}") }
        }
    }
}

/** Nominal satu baris: mulai 14sp lalu mengecil sampai muat (minimal 8sp). */
@Composable
private fun FitAmount(text: String, color: androidx.compose.ui.graphics.Color) {
    var size by remember(text) { mutableStateOf(14f) }
    Text(
        text, color = color, fontWeight = FontWeight.Bold, fontSize = size.sp, maxLines = 1, softWrap = false,
        onTextLayout = { if (it.hasVisualOverflow && size > 8f) size -= 0.5f }
    )
}


/** Daftar transaksi satu kategori di bulan terpilih: tanggal, catatan, rekening, dan jumlah. */
@Composable
private fun CategoryTxList(txs: List<TxEntity>, accountNames: Map<Long, String>, color: Color) {
    val shape = RoundedCornerShape(16.dp)
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", I18n.locale) }
    val zone = remember { java.time.ZoneId.systemDefault() }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Hairline.copy(alpha = 0.05f)).border(1.dp, color.copy(alpha = 0.25f), shape).padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("category_tx_list")
    ) {
        txs.forEachIndexed { i, t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.note.ifBlank { tr("Tanpa catatan") }, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        java.time.Instant.ofEpochMilli(t.date).atZone(zone).format(fmt) + (accountNames[t.accountId]?.let { " · $it" } ?: ""),
                        color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text("- " + t.amount.idr(), color = appExpenseColor(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            if (i < txs.lastIndex) HorizontalDivider(color = Hairline.copy(alpha = 0.12f))
        }
    }
}
