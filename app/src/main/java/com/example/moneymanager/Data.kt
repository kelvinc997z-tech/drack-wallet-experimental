package com.example.moneymanager

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

enum class TxType {
    OUT, IN
}

enum class AccountType(val id: String, val title: String, val icon: String) {
    TUNAI("TUNAI", "Tunai / Kas", "💵"),
    BANK("BANK", "Bank", "🏦"),
    EWALLET("EWALLET", "E-Wallet", "📱"),
    TABUNGAN("TABUNGAN", "Tabungan", "🐖"),
    INVESTASI("INVESTASI", "Investasi", "📈"),
    KARTU_KREDIT("KARTU_KREDIT", "Kartu Kredit", "💳"),
    LAINNYA("LAINNYA", "Lainnya", "👛");

    companion object {
        fun from(type: String?): AccountType =
            entries.firstOrNull { it.name.equals(type, ignoreCase = true) || it.id.equals(type, ignoreCase = true) } ?: BANK
    }
}

class Converters {
    @TypeConverter
    fun fromTxType(value: TxType): String = value.name

    @TypeConverter
    fun toTxType(value: String?): TxType {
        if (value.isNullOrBlank()) return TxType.OUT
        val normalized = value.trim().uppercase()
        return when {
            normalized == "IN" || normalized == "INCOME" || normalized == "MASUK" ||
                normalized == "PEMASUKAN" || normalized == "1" -> TxType.IN
            else -> TxType.OUT
        }
    }
}

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val name: String,
    val initialBalance: Long,
    @ColumnInfo(defaultValue = "0") val isArchived: Boolean = false,
    @ColumnInfo(defaultValue = "'BANK'") val type: String = "BANK",
    /** Ikon pilihan pengguna; kosong = ikon bawaan jenis rekening. */
    @ColumnInfo(defaultValue = "''") val icon: String = ""
)

/** Ikon emoji yang ditampilkan (kunci logo "bk:…" jatuh ke ikon jenis); untuk UI pakai AccountLogo. */
val AccountEntity.displayIcon: String get() = accountEmoji(icon, type)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: Long,                       // ARGB
    val isIncome: Boolean,
    @ColumnInfo(defaultValue = "0") val isArchived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "''") val icon: String = ""
)

@Entity(tableName = "subcategories")
data class SubcategoryEntity(
    @PrimaryKey val id: String,
    val parentCategoryId: String,
    val name: String,
    @ColumnInfo(defaultValue = "0") val isArchived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val sortOrder: Int = 0,
    /** Ikon pilihan pengguna; kosong = ikon kategori induk. */
    @ColumnInfo(defaultValue = "''") val icon: String = ""
)

/** Ikon subkategori: pilihan pengguna, atau ikon kategori induknya. */
val SubcategoryEntity.displayIcon: String get() = icon.ifBlank { categoryOf(parentCategoryId).icon }

/** Penanda subkategori di catatan transaksi, mis. "[Jajanan & Kopi] Es kopi". */
val SubcategoryEntity.noteTag: String get() = "[$name]"

@Entity(tableName = "pockets")
data class PocketEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val name: String,
    val goal: Long,          // 0 = tanpa target
    val color: Long,         // ARGB
    /** Ikon pilihan pengguna; kosong = celengan. */
    @ColumnInfo(defaultValue = "''") val icon: String = ""
)

val PocketEntity.displayIcon: String get() = icon.ifBlank { "🐖" }

// Setor ke kantong  = OUT dari rekening, pocketId terisi, isTransfer = true
// Tarik dari kantong = IN ke rekening,  pocketId terisi, isTransfer = true
// Saldo kantong = SUM(OUT dengan pocketId) - SUM(IN dengan pocketId)
@Entity(tableName = "transactions", indices = [Index("accountId"), Index("pocketId")])
data class TxEntity(
    @PrimaryKey(autoGenerate = true) override val id: Long = LocalIds.next(),
    override val accountId: Long,
    override val categoryId: String,
    override val amount: Long,        // rupiah, Long
    override val type: TxType,
    override val note: String = "",
    override val date: Long,
    override val pocketId: Long? = null,
    override val isTransfer: Boolean = false,
    // Mengikat dua sisi transfer antar rekening. null untuk transaksi biasa / gerakan kantong.
    override val transferId: String? = null,
    @ColumnInfo(defaultValue = "0") override val isRecurring: Boolean = false,
    @ColumnInfo(defaultValue = "NULL") override val recurringFrequency: String? = null, // "DAILY", "WEEKLY", "MONTHLY"
    @ColumnInfo(defaultValue = "NULL") override val nextRecurringDate: Long? = null,
    @ColumnInfo(defaultValue = "1") override val isUnlimitedRecurring: Boolean = true
) : LedgerTx

@Entity(tableName = "payment_reminders")
data class PaymentReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val title: String,
    val amount: Long,
    val categoryId: String = "bill",
    val frequency: String = "DAILY", // "DAILY", "WEEKLY", "MONTHLY"
    val dayOfWeek: Int = 1,          // 1: Senin, 2: Selasa, ... 7: Minggu (for WEEKLY)
    val dayOfMonth: Int = 1,         // 1..31 (for MONTHLY)
    val timeHour: Int = 9,           // 09:00
    val timeMinute: Int = 0,
    val isEnabled: Boolean = true,
    val linkedTxId: Long? = null,
    val notes: String = ""
)

@Entity(tableName = "spend_limits")
data class SpendLimitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val categoryId: String? = null, // null = Global batas bulanan keseluruhan
    val monthlyLimit: Long,
    val periodMonth: String = ""    // e.g. "2026-11" atau kosong untuk limit bulanan terus-menerus
)

/**
 * Utang & Piutang.
 * - type "DEBT" = saya berutang (uang masuk dari orang lain), "LEND" = saya meminjamkan (uang keluar).
 * - [date] = waktu kejadian (tanggal + jam pilihan pengguna, epoch ms).
 * - Bila [recordToBalance] aktif dan [accountId] diisi, perpindahan uangnya dicatat sebagai transaksi
 *   (isTransfer = true agar tidak dihitung sebagai pemasukan/pengeluaran, tapi mengubah saldo rekening):
 *   DEBT → IN ke rekening, LEND → OUT dari rekening ([linkedTxId]). Saat ditandai lunas dibuat transaksi
 *   kebalikannya ([settleTxId]). Menghapus utang/piutang ikut menghapus kedua transaksi tersebut.
 */
@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val type: String = DEBT_TYPE_DEBT,
    val personName: String,
    val amount: Long,
    val accountId: Long? = null,
    val date: Long,
    val dueDate: Long? = null,
    val note: String = "",
    val isSettled: Boolean = false,
    val settledAt: Long? = null,
    val recordToBalance: Boolean = false,
    val linkedTxId: Long? = null,
    val settleTxId: Long? = null
)

/** Daftar nama orang untuk Utang & Piutang (dipilih cepat saat mencatat). */
@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val name: String,
    val note: String = ""
)

/**
 * Aset kripto/ETF/saham yang dilacak (bukan rekening; tidak memengaruhi saldo). Harga dari Worker /prices.
 * qty = string desimal kanonik ("0.0025") agar presisi aman; avgCost = harga beli rata-rata per unit (rupiah, 0 = kosong).
 */
@Entity(tableName = "holdings")
data class HoldingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val kind: String,
    val symbol: String,
    val name: String = "",
    val qty: String,
    val avgCost: Long = 0,
    val note: String = ""
)

const val DEBT_TYPE_DEBT = "DEBT"
const val DEBT_TYPE_LEND = "LEND"

/** true = saya yang berutang (uang masuk ke saya saat dicatat). */
val DebtEntity.isDebt: Boolean get() = !type.equals(DEBT_TYPE_LEND, ignoreCase = true)

/**
 * Riwayat utang/piutang: pembayaran sebagian (PAY, nominal bebas) atau penambahan pokok (ADD).
 * Sisa = amount + Σ ADD − Σ PAY. Bila [txId] terisi, entri ini juga tercatat ke saldo rekening.
 */
@Entity(tableName = "debt_entries", indices = [Index("debtId")])
data class DebtEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val debtId: Long,
    val kind: String = DEBT_ENTRY_PAY,
    val amount: Long,
    val accountId: Long? = null,
    val date: Long,
    val note: String = "",
    val txId: Long? = null
)

const val DEBT_ENTRY_PAY = "PAY"
const val DEBT_ENTRY_ADD = "ADD"

val DebtEntryEntity.isPayment: Boolean get() = !kind.equals(DEBT_ENTRY_ADD, ignoreCase = true)

/** Pokok awal + semua penambahan. */
fun DebtEntity.totalOf(entries: List<DebtEntryEntity>): Long =
    amount + entries.filter { it.debtId == id && !it.isPayment }.sumOf { it.amount }

/** Total yang sudah dibayar (cicilan). */
fun DebtEntity.paidOf(entries: List<DebtEntryEntity>): Long =
    entries.filter { it.debtId == id && it.isPayment }.sumOf { it.amount }

/** Sisa yang belum dibayar (0 bila lunas). */
fun DebtEntity.remainingOf(entries: List<DebtEntryEntity>): Long =
    if (isSettled) 0L else (totalOf(entries) - paidOf(entries)).coerceAtLeast(0L)

/**
 * ID baris baru yang unik antar perangkat (HP lain & website memakai skema yang sama):
 * waktu (ms) × 1000 + acak 0..999, dijamin naik di perangkat ini. Mencegah dua perangkat
 * yang mencatat offline memakai ID yang sama lalu saling menimpa saat sinkronisasi.
 */
object LocalIds {
    private val last = java.util.concurrent.atomic.AtomicLong(0)
    private val rnd = java.security.SecureRandom()
    fun next(): Long {
        val candidate = System.currentTimeMillis() * 1000 + rnd.nextInt(1000)
        return last.updateAndGet { prev -> if (candidate > prev) candidate else prev + 1 }
    }
}

@Dao
interface AppDao {
    @Query("SELECT * FROM accounts") fun accounts(): Flow<List<AccountEntity>>
    @Query("SELECT * FROM pockets") fun pockets(): Flow<List<PocketEntity>>
    @Query("SELECT * FROM transactions ORDER BY date DESC") fun txs(): Flow<List<TxEntity>>
    /** Tanggal transaksi nyata (bukan sisi transfer) untuk streak pencatatan. */
    @Query("SELECT date FROM transactions WHERE isTransfer = 0 ORDER BY date DESC LIMIT 1500") fun txDates(): Flow<List<Long>>
    @Query("SELECT date FROM transactions WHERE isTransfer = 0 ORDER BY date DESC LIMIT 1500") suspend fun txDatesOnce(): List<Long>
    @Query("SELECT COUNT(*) FROM accounts") suspend fun accountCount(): Int
    @Insert suspend fun insertAccount(a: AccountEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAccounts(a: List<AccountEntity>)
    @Insert suspend fun insertPocket(p: PocketEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPockets(p: List<PocketEntity>)
    @Query("SELECT * FROM pockets") suspend fun pocketsOnce(): List<PocketEntity>
    @Query("DELETE FROM pockets WHERE id = :id") suspend fun deletePocketById(id: Long)
    // Semua subkategori termasuk yang diarsipkan (untuk sinkronisasi cloud)
    @Query("SELECT * FROM subcategories") fun subcategoriesAll(): Flow<List<SubcategoryEntity>>
    @Insert suspend fun insertTx(t: TxEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTxs(t: List<TxEntity>)
    @Delete suspend fun deleteTx(t: TxEntity)
    @Update suspend fun updateAccount(a: AccountEntity)
    @Query("DELETE FROM accounts WHERE id = :id") suspend fun deleteAccountById(id: Long)
    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :id") suspend fun txCountForAccount(id: Long): Int
    @Query("SELECT * FROM categories ORDER BY sortOrder, name") fun categories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories") suspend fun categoriesOnce(): List<CategoryEntity>
    @Query("SELECT COUNT(*) FROM categories") suspend fun categoryCount(): Int
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCategories(c: List<CategoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCategory(c: CategoryEntity)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategoryById(id: String)
    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :id") suspend fun txCountForCategory(id: String): Int
    @Query("SELECT COUNT(*) FROM payment_reminders WHERE categoryId = :id") suspend fun reminderCountForCategory(id: String): Int
    @Query("SELECT * FROM transactions ORDER BY date DESC") suspend fun txsOnce(): List<TxEntity>
    @Query("SELECT * FROM accounts") suspend fun accountsOnce(): List<AccountEntity>
    @Query("DELETE FROM transactions WHERE id IN (:ids)") suspend fun deleteByIds(ids: List<Long>)
    @Update suspend fun updateTx(t: TxEntity)
    @Query("SELECT * FROM transactions WHERE isRecurring = 1 ORDER BY date DESC") fun recurringTxs(): Flow<List<TxEntity>>
    @Query("SELECT * FROM transactions WHERE isRecurring = 1") suspend fun recurringTxsOnce(): List<TxEntity>

    // Reminders
    @Query("SELECT * FROM payment_reminders ORDER BY id DESC") fun reminders(): Flow<List<PaymentReminderEntity>>
    @Insert suspend fun insertReminder(r: PaymentReminderEntity): Long
    @Update suspend fun updateReminder(r: PaymentReminderEntity)
    @Delete suspend fun deleteReminder(r: PaymentReminderEntity)
    @Query("UPDATE payment_reminders SET isEnabled = :enabled WHERE id = :id") suspend fun setReminderEnabled(id: Long, enabled: Boolean)

    @Query("SELECT * FROM payment_reminders") suspend fun remindersOnce(): List<PaymentReminderEntity>
    @Query("SELECT * FROM payment_reminders") fun remindersAll(): Flow<List<PaymentReminderEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertReminders(list: List<PaymentReminderEntity>)
    @Query("DELETE FROM payment_reminders WHERE id = :id") suspend fun deleteReminderById(id: Long)

    // Pembersihan data lokal saat ganti akun / keluar (data tetap aman di cloud)
    @Query("SELECT COUNT(*) FROM transactions") suspend fun txCount(): Int
    @Query("SELECT COUNT(*) FROM pockets") suspend fun pocketCount(): Int
    @Query("SELECT COUNT(*) FROM spend_limits") suspend fun spendLimitCount(): Int
    @Query("SELECT COUNT(*) FROM payment_reminders") suspend fun reminderCount(): Int
    @Query("DELETE FROM transactions") suspend fun clearTxs()
    @Query("DELETE FROM pockets") suspend fun clearPockets()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM subcategories") suspend fun clearSubcategories()
    @Query("DELETE FROM spend_limits") suspend fun clearSpendLimits()
    @Query("DELETE FROM payment_reminders") suspend fun clearReminders()

    // Spend Limits
    @Query("SELECT * FROM spend_limits") fun spendLimits(): Flow<List<SpendLimitEntity>>
    @Query("SELECT * FROM spend_limits") suspend fun spendLimitsOnce(): List<SpendLimitEntity>
    @Query("SELECT * FROM spend_limits WHERE categoryId IS NULL LIMIT 1") fun globalSpendLimit(): Flow<SpendLimitEntity?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertSpendLimit(limit: SpendLimitEntity): Long
    @Query("DELETE FROM spend_limits WHERE id = :id") suspend fun deleteSpendLimitById(id: Long)
    @Query("DELETE FROM spend_limits WHERE categoryId IS NULL") suspend fun deleteGlobalSpendLimit()
    @Query("DELETE FROM spend_limits WHERE categoryId = :catId") suspend fun deleteCategorySpendLimit(catId: String)
    @Query("SELECT * FROM spend_limits WHERE categoryId = :catId LIMIT 1") suspend fun getCategorySpendLimit(catId: String): SpendLimitEntity?

    // Subcategories
    @Query("SELECT * FROM subcategories WHERE isArchived = 0 ORDER BY sortOrder, name") fun subcategories(): Flow<List<SubcategoryEntity>>
    @Query("SELECT * FROM subcategories") suspend fun subcategoriesOnce(): List<SubcategoryEntity>
    @Query("SELECT COUNT(*) FROM subcategories") suspend fun subcategoryCount(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSubcategories(list: List<SubcategoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertSubcategory(s: SubcategoryEntity)
    @Query("DELETE FROM subcategories WHERE id = :id") suspend fun deleteSubcategoryById(id: String)
    @Query("DELETE FROM subcategories WHERE parentCategoryId = :parentId") suspend fun deleteSubcategoriesOf(parentId: String)
    @Query("SELECT * FROM subcategories WHERE parentCategoryId = :parentId AND isArchived = 0 ORDER BY sortOrder, name") fun subcategoriesForCategory(parentId: String): Flow<List<SubcategoryEntity>>
    @Query("DELETE FROM spend_limits WHERE categoryId IN (:ids)") suspend fun deleteSpendLimitsFor(ids: List<String>)
    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1") suspend fun txById(id: Long): TxEntity?

    // Utang & Piutang
    @Query("SELECT * FROM debts ORDER BY date DESC") fun debts(): Flow<List<DebtEntity>>
    @Query("SELECT * FROM debts") suspend fun debtsOnce(): List<DebtEntity>
    @Query("SELECT COUNT(*) FROM debts") suspend fun debtCount(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertDebt(d: DebtEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDebts(list: List<DebtEntity>)
    @Query("DELETE FROM debts WHERE id = :id") suspend fun deleteDebtById(id: Long)
    @Query("SELECT * FROM contacts ORDER BY name COLLATE NOCASE") fun contacts(): Flow<List<ContactEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertContacts(list: List<ContactEntity>)
    @Query("DELETE FROM contacts WHERE id = :id") suspend fun deleteContactById(id: Long)
    @Query("DELETE FROM contacts") suspend fun clearContacts()

    // Pelacak aset kripto/ETF/saham
    @Query("SELECT * FROM holdings ORDER BY kind, symbol") fun holdings(): Flow<List<HoldingEntity>>
    @Query("SELECT * FROM holdings ORDER BY kind, symbol") suspend fun holdingsOnce(): List<HoldingEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertHoldings(list: List<HoldingEntity>)
    @Query("DELETE FROM holdings WHERE id = :id") suspend fun deleteHoldingById(id: Long)
    @Query("DELETE FROM holdings") suspend fun clearHoldings()
    @Query("DELETE FROM debts") suspend fun clearDebts()

    // Kartu kredit & cicilan
    @Query("SELECT * FROM credit_cards") fun creditCards(): Flow<List<CreditCardEntity>>
    @Query("SELECT * FROM credit_cards") suspend fun creditCardsOnce(): List<CreditCardEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCreditCard(c: CreditCardEntity)
    @Query("DELETE FROM credit_cards WHERE accountId = :accountId") suspend fun deleteCreditCard(accountId: Long)
    @Query("SELECT * FROM installments ORDER BY startDate") fun installments(): Flow<List<InstallmentEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertInstallment(i: InstallmentEntity)
    @Query("DELETE FROM installments WHERE id = :id") suspend fun deleteInstallment(id: Long)
    @Query("DELETE FROM installments WHERE accountId = :accountId") suspend fun deleteInstallmentsOf(accountId: Long)

    // Riwayat pembayaran / penambahan utang-piutang
    @Query("SELECT * FROM debt_entries ORDER BY date DESC") fun debtEntries(): Flow<List<DebtEntryEntity>>
    @Query("SELECT * FROM debt_entries") suspend fun debtEntriesOnce(): List<DebtEntryEntity>
    @Query("SELECT COUNT(*) FROM debt_entries") suspend fun debtEntryCount(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertDebtEntry(e: DebtEntryEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDebtEntries(list: List<DebtEntryEntity>)
    @Query("DELETE FROM debt_entries WHERE id = :id") suspend fun deleteDebtEntryById(id: Long)
    @Query("DELETE FROM debt_entries WHERE debtId = :debtId") suspend fun deleteDebtEntriesOf(debtId: Long)
    @Query("DELETE FROM debt_entries") suspend fun clearDebtEntries()
}

/**
 * Pengaturan kartu kredit untuk rekening berjenis KARTU_KREDIT (satu baris per rekening).
 * Pemakaian = -saldo rekening (belanja kartu mencatat pengeluaran), sisa limit = limit - pemakaian.
 * [dueDay] = tanggal jatuh tempo tagihan tiap bulan (1..31, 0 = tidak diatur).
 */
@Entity(tableName = "credit_cards")
data class CreditCardEntity(
    @PrimaryKey val accountId: Long,
    val creditLimit: Long,
    @ColumnInfo(defaultValue = "0") val dueDay: Int = 0
)

/**
 * Cicilan bulanan di kartu kredit. Tagihan ke-i jatuh pada [startDate] + i bulan (i = 0 until [months]).
 * Nilai pokok pembelian sudah tercatat sebagai pengeluaran di kartu; cicilan hanya pelacak tagihan bulanan.
 */
@Entity(tableName = "installments", indices = [Index("accountId")])
data class InstallmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = LocalIds.next(),
    val accountId: Long,
    val name: String,
    val monthlyAmount: Long,
    val months: Int,
    val startDate: Long,
    @ColumnInfo(defaultValue = "''") val note: String = ""
)

@Database(
    entities = [CategoryEntity::class, AccountEntity::class, PocketEntity::class, TxEntity::class, PaymentReminderEntity::class, SpendLimitEntity::class, SubcategoryEntity::class, DebtEntity::class, DebtEntryEntity::class, ContactEntity::class, HoldingEntity::class, CreditCardEntity::class, InstallmentEntity::class],
    version = 14,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao
    abstract fun transactionBudgetDao(): TransactionBudgetDao
    companion object {
        // Migrasi nyata menggantikan fallbackToDestructiveMigration(), yang menghapus SEMUA data
        // keuangan pengguna setiap kali versi skema naik.
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `payment_reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `amount` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `frequency` TEXT NOT NULL, `dayOfWeek` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL, `timeHour` INTEGER NOT NULL, `timeMinute` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `linkedTxId` INTEGER, `notes` TEXT NOT NULL)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN transferId TEXT")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` INTEGER NOT NULL, `isIncome` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL DEFAULT 0, `sortOrder` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
                // Kategori bawaan di-seed oleh ViewModel saat tabel kosong (id sama dengan yang dipakai transaksi lama).
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN isRecurring INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN recurringFrequency TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN nextRecurringDate INTEGER")
                db.execSQL("CREATE TABLE IF NOT EXISTS `spend_limits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `categoryId` TEXT, `monthlyLimit` INTEGER NOT NULL, `periodMonth` TEXT NOT NULL)")
            }
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN type TEXT NOT NULL DEFAULT 'BANK'")
            }
        }
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `subcategories` (`id` TEXT NOT NULL, `parentCategoryId` TEXT NOT NULL, `name` TEXT NOT NULL, `isArchived` INTEGER NOT NULL DEFAULT 0, `sortOrder` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
            }
        }
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN icon TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN isUnlimitedRecurring INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN icon TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pockets ADD COLUMN icon TEXT NOT NULL DEFAULT ''")
            }
        }

        // v10: ikon subkategori + tabel Utang & Piutang (kolom & NOT NULL sama persis dengan DebtEntity, tanpa DEFAULT)
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subcategories ADD COLUMN icon TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE TABLE IF NOT EXISTS `debts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `personName` TEXT NOT NULL, `amount` INTEGER NOT NULL, `accountId` INTEGER, `date` INTEGER NOT NULL, `dueDate` INTEGER, `note` TEXT NOT NULL, `isSettled` INTEGER NOT NULL, `settledAt` INTEGER, `recordToBalance` INTEGER NOT NULL, `linkedTxId` INTEGER, `settleTxId` INTEGER)")
            }
        }

        // v11: riwayat cicilan & penambahan utang-piutang (kolom & NOT NULL sama persis dengan DebtEntryEntity)
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `debt_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `debtId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `amount` INTEGER NOT NULL, `accountId` INTEGER, `date` INTEGER NOT NULL, `note` TEXT NOT NULL, `txId` INTEGER)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_entries_debtId` ON `debt_entries` (`debtId`)")
            }
        }

        // v12: daftar kontak untuk Utang & Piutang
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `contacts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `note` TEXT NOT NULL)")
            }
        }

        // v13: pelacak aset kripto/ETF/saham
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `holdings` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `symbol` TEXT NOT NULL, `name` TEXT NOT NULL, `qty` TEXT NOT NULL, `avgCost` INTEGER NOT NULL, `note` TEXT NOT NULL)")
            }
        }

        // v14: pengaturan kartu kredit (limit, jatuh tempo) + cicilan bulanan
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `credit_cards` (`accountId` INTEGER PRIMARY KEY NOT NULL, `creditLimit` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL DEFAULT 0)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `installments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `accountId` INTEGER NOT NULL, `name` TEXT NOT NULL, `monthlyAmount` INTEGER NOT NULL, `months` INTEGER NOT NULL, `startDate` INTEGER NOT NULL, `note` TEXT NOT NULL DEFAULT '')")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_installments_accountId` ON `installments` (`accountId`)")
            }
        }

        @Volatile private var instance: AppDb? = null

        /**
         * Satu instance database untuk seluruh aplikasi.
         * Sebelumnya setiap pemanggilan membuat instance baru, sehingga perubahan yang ditulis lewat
         * instance lain (mis. restore dari file .json) tidak memicu pembaruan layar sampai aplikasi
         * dibuka ulang — Room hanya memberi tahu pengamat pada instance yang sama.
         */
        fun build(c: Context): AppDb = instance ?: synchronized(this) {
            instance ?: com.example.security.DbEncryption.setup(c.applicationContext).let { enc ->
              Room.databaseBuilder(c.applicationContext, AppDb::class.java, enc.name)
                .apply { enc.factory?.let { openHelperFactory(it) } }
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14)
                .build()
            }.also { instance = it }
        }
    }
}

val DEFAULT_SUBCATEGORIES = listOf(
    SubcategoryEntity("sub_food_1", "food", "Restoran & Cafe", false, 0, icon = "🍜"),
    SubcategoryEntity("sub_food_2", "food", "Bahan Makanan / Pasar", false, 1, icon = "🛒"),
    SubcategoryEntity("sub_food_3", "food", "Jajanan & Kopi", false, 2, icon = "☕"),
    SubcategoryEntity("sub_food_4", "food", "Delivery Online", false, 3, icon = "🛵"),

    SubcategoryEntity("sub_trans_1", "trans", "Bensin / BBM", false, 0, icon = "⛽"),
    SubcategoryEntity("sub_trans_2", "trans", "Ojek & Taksi Online", false, 1, icon = "🚕"),
    SubcategoryEntity("sub_trans_3", "trans", "Parkir & Tol", false, 2, icon = "🅿️"),
    SubcategoryEntity("sub_trans_4", "trans", "Servis Kendaraan", false, 3, icon = "🛠️"),

    SubcategoryEntity("sub_shop_1", "shop", "Pakaian & Fashion", false, 0, icon = "👗"),
    SubcategoryEntity("sub_shop_2", "shop", "Elektronik & Gadget", false, 1, icon = "📱"),
    SubcategoryEntity("sub_shop_3", "shop", "Kebutuhan Rumah", false, 2, icon = "🛋️"),
    SubcategoryEntity("sub_shop_4", "shop", "Skincare & Perawatan", false, 3, icon = "🧴"),

    SubcategoryEntity("sub_bill_1", "bill", "Listrik & Air (PLN/PDAM)", false, 0, icon = "💡"),
    SubcategoryEntity("sub_bill_2", "bill", "Internet & Pulsa", false, 1, icon = "🌐"),
    SubcategoryEntity("sub_bill_3", "bill", "Sewa Rumah / Kos", false, 2, icon = "🏠"),
    SubcategoryEntity("sub_bill_4", "bill", "Pajak & Asuransi", false, 3, icon = "🛡️"),

    SubcategoryEntity("sub_fun_1", "fun", "Bioskop & Nonton", false, 0, icon = "🎬"),
    SubcategoryEntity("sub_fun_2", "fun", "Game & Hobi", false, 1, icon = "🎮"),
    SubcategoryEntity("sub_fun_3", "fun", "Liburan & Wisata", false, 2, icon = "🏖️"),
    SubcategoryEntity("sub_fun_4", "fun", "Langganan Streaming", false, 3, icon = "📺"),

    SubcategoryEntity("sub_health_1", "health", "Obat & Apotek", false, 0, icon = "💊"),
    SubcategoryEntity("sub_health_2", "health", "Dokter & Klinik", false, 1, icon = "🩺"),
    SubcategoryEntity("sub_health_3", "health", "Gym & Olahraga", false, 2, icon = "🏋️"),

    SubcategoryEntity("sub_sal_1", "sal", "Gaji Pokok", false, 0, icon = "💵"),
    SubcategoryEntity("sub_sal_2", "sal", "Tunjangan", false, 1, icon = "💼"),
    SubcategoryEntity("sub_sal_3", "sal", "Bonus / THR", false, 2, icon = "🎁"),
    SubcategoryEntity("sub_sal_4", "sal", "Freelance / Sampingan", false, 3, icon = "💻"),

    SubcategoryEntity("sub_bonus_1", "bonus", "Bonus Prestasi", false, 0, icon = "🏆"),
    SubcategoryEntity("sub_bonus_2", "bonus", "Dividen & Hadiah", false, 1, icon = "📈")
)

data class Category(
    val id: String,
    val name: String,
    val color: Color,
    val income: Boolean,
    val icon: String = "",
    val archived: Boolean = false
)

/** Kategori bawaan: di-seed ke database sekali, lalu bisa diubah/diarsipkan pengguna. */
val DEFAULT_CATEGORIES = listOf(
    Category("food", "Makan", Color(0xFFF87171), false, icon = "🍔"),
    Category("trans", "Transport", Color(0xFF5AA9F0), false, icon = "🚗"),
    Category("shop", "Belanja", Color(0xFFA78BFA), false, icon = "🛍️"),
    Category("bill", "Tagihan", Color(0xFFFBBF24), false, icon = "⚡"),
    Category("fun", "Hiburan", Color(0xFF2DD4BF), false, icon = "🎮"),
    Category("health", "Kesehatan", Color(0xFF94A3B8), false, icon = "💊"),
    Category("sal", "Gaji", Color(0xFF34D399), true, icon = "💰"),
    Category("bonus", "Bonus", Color(0xFF2DD4BF), true, icon = "🎁"),
    Category("other", "Lainnya", Color(0xFF94A3B8), true, icon = "📦")
)

/**
 * Sumber kategori global. Berbasis Compose state sehingga layar yang membaca CATEGORIES / categoryOf()
 * otomatis recompose saat kategori berubah. Diisi oleh MainViewModel dari tabel Room.
 */
object CategoryRegistry {
    var all: List<Category> by mutableStateOf(DEFAULT_CATEGORIES)
    val active: List<Category> get() = all.filter { !it.archived }
}

/** Hanya kategori aktif (untuk pemilih). Kategori diarsipkan tetap terbaca lewat categoryOf(). */
val CATEGORIES: List<Category> get() = CategoryRegistry.active

fun categoryOf(id: String): Category =
    CategoryRegistry.all.firstOrNull { it.id == id }
        ?: DEFAULT_CATEGORIES.firstOrNull { it.id == id }
        ?: Category("tf", "Transfer", Color(0xFF5AA9F0), false, icon = "🔄")
