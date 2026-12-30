package com.supertaku.gamachan.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.supertaku.gamachan.engine.AccountKind
import kotlinx.coroutines.flow.Flow

/** An account or a category. Its kind never changes: saved events depend on it. */
@Entity(tableName = "accounts")
data class AccountRow(
    /** SQLite hands out 1 and up and never reuses one. */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: AccountKind,
    val name: String,
    /** Counted in safe to spend. Only cash, bank and e-wallet can be. */
    val forSpending: Boolean = false,
    /** The day of the month a card is due, if the owner gave one. */
    val dueDay: Int? = null,
    /** A category that is never flexible spending, such as bills. */
    val neverFlexible: Boolean = false,
)

/**
 * One transaction. It holds the event, never the postings: the engine works those out. Which columns an
 * event uses is in EventColumns.kt. The id comes from the engine, not from SQLite.
 *
 * The account columns have no foreign keys, because the app's own accounts (fees, interest and so on)
 * have ids below zero and no rows.
 */
@Entity(tableName = "transactions")
data class TransactionRow(
    @PrimaryKey val id: Long,
    /** Days since 1970-01-01. */
    val date: Long,
    val type: String,
    val accountId: Long,
    val otherId: Long? = null,
    val amount: Long,
    /** A transfer fee or repayment interest. */
    val extra: Long? = null,
    val extraCategoryId: Long? = null,
    val months: Int? = null,
    /** Year and month, such as 2026-12. */
    val firstMonth: String? = null,
    /** Days since 1970-01-01. */
    val endedOn: Long? = null,
    /** What it was, such as "coffee". Kept by the app only; the engine does not see it. */
    val note: String? = null,
)

/** The one row of settings. */
@Entity(tableName = "settings")
data class SettingsRow(
    @PrimaryKey val id: Int = 1,
    /** Written by [PayScheduleText]. */
    val paySchedule: String = PayScheduleText.DEFAULT,
    val cushion: Long = 500_00,
    /** The day records started, as days since 1970-01-01. */
    val recordsSince: Long? = null,
    val setupFinished: Boolean = false,
    /** The highest transaction id ever given out, so a deleted one is not used again. */
    val lastTransactionId: Long = 0,
)

@Dao
interface GamachanDao {
    @Query("SELECT * FROM accounts ORDER BY id")
    fun accounts(): List<AccountRow>

    @Insert
    fun insert(account: AccountRow): Long

    @Update
    fun update(account: AccountRow)

    @Query("SELECT * FROM transactions ORDER BY id")
    fun transactions(): List<TransactionRow>

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun transaction(id: Long): TransactionRow?

    @Insert
    fun insert(transaction: TransactionRow)

    @Update
    fun update(transaction: TransactionRow)

    @Query("DELETE FROM transactions WHERE id = :id")
    fun deleteTransaction(id: Long)

    @Query("SELECT * FROM settings WHERE id = 1")
    fun settings(): SettingsRow?

    @Query("SELECT setupFinished FROM settings WHERE id = 1")
    fun setupFinished(): Flow<Boolean?>

    @Upsert
    fun save(settings: SettingsRow)
}

/** A change of layout needs a new version and a migration. Never let Room wipe the data instead. */
@Database(entities = [AccountRow::class, TransactionRow::class, SettingsRow::class], version = 2)
abstract class GamachanDatabase : RoomDatabase() {
    abstract fun dao(): GamachanDao

    companion object {
        const val FILE = "gamachan.db"

        /** Version 2 adds the note on a transaction. */
        private val ADD_NOTE = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN note TEXT")
            }
        }

        fun open(context: Context): GamachanDatabase =
            Room.databaseBuilder(context, GamachanDatabase::class.java, FILE)
                .addMigrations(ADD_NOTE)
                .build()
    }
}
