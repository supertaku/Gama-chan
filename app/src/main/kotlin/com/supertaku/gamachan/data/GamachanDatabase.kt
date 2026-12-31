package com.supertaku.gamachan.data

import android.content.Context
import androidx.room.ColumnInfo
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
import com.supertaku.gamachan.mascot.MascotSize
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
    /** The day of the month a card or pay later is due, if the owner gave one. */
    val dueDay: Int? = null,
    /** A category that is never flexible spending, such as bills. */
    val neverFlexible: Boolean = false,
    /**
     * No longer offered for anything new: a category the owner hid, or an account the owner closed. Its entries
     * stay and keep its name.
     */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
    /**
     * Which of the starting categories this is, such as "Food". It stays when the owner renames the
     * category, so ask [isStarter] and never look for one by its name. One that took over the records of a
     * deleted category stands in for that one too: "Food|Transport".
     */
    val starter: String? = null,
) {
    /** One of the starting categories, or one the owner gave the same name. */
    fun isStarter(name: String): Boolean =
        (starter ?: this.name).split('|').any { it.trim().equals(name, ignoreCase = true) }
}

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
    /** The day the pay schedule was last changed, as days since 1970-01-01. Null if it never was. */
    val scheduleSince: Long? = null,
    /** Gama-chan's size. Null until he first changes: he starts out normal. */
    val mascotSize: MascotSize? = null,
    /** The day he last changed size, as days since 1970-01-01. */
    val mascotSizedOn: Long? = null,
    /** The day safe to spend was first seen below zero, as days since 1970-01-01. Null while it is not. */
    val shortSince: Long? = null,
    /** Gama-chan makes no jokes. */
    @ColumnInfo(defaultValue = "0") val jokesMuted: Boolean = false,
    /** The day cash was last counted or the offer turned down, as days since 1970-01-01. */
    val coinsAskedOn: Long? = null,
    /** The day balances were last typed again, or that offer skipped, as days since 1970-01-01. */
    val gapAnsweredOn: Long? = null,
    /** The day the last good backup was made, as days since 1970-01-01. Null before the first. */
    val lastBackupOn: Long? = null,
    /** The app asks for a fingerprint or the phone's screen lock before it shows anything. */
    @ColumnInfo(defaultValue = "0") val appLock: Boolean = false,
    /** Every amount of the records is covered up. */
    @ColumnInfo(defaultValue = "0") val hideAmounts: Boolean = false,
    /** The owner's own names for what the app adds by itself. Null for the usual one. See [OwnName]. */
    val feesName: String? = null,
    val interestName: String? = null,
    val untrackedName: String? = null,
    /** The step of setting up the owner stopped at. Null once it is done, and for anyone from before it. */
    val setupStep: Int? = null,
)

/**
 * A bill, family support, loan repayment or other payment the owner expects, once or again and again. It
 * has no postings: confirming one payment saves an ordinary transaction, listed in [SettledRow].
 */
@Entity(tableName = "planned")
data class PlannedRow(
    /** SQLite hands out 1 and up and never reuses one, so old [SettledRow]s cannot attach to a new item. */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Long,
    /** The first due date, as days since 1970-01-01. The others are counted from it. */
    val firstDue: Long,
    /** One of [REPEAT_CODES]. */
    val repeats: String,
    /** Where it is paid from: cash, bank, e-wallet or, for a bill, a card. */
    val accountId: Long,
    /** The expense category of a bill. Null for a card payment. */
    val categoryId: Long? = null,
    /** The card being paid, for a card payment. Null for a bill. */
    val cardId: Long? = null,
    /** The person being paid back, for a loan repayment. Null for anything else. */
    val lenderId: Long? = null,
    /** How much of [amount] is interest, for a loan repayment. */
    val interest: Long? = null,
    /** How many payments there are in all, for one that stops by itself. Null when it goes on. */
    val payments: Int? = null,
)

/**
 * One due date of a planned item that is dealt with: paid by an entry, or skipped. For an item that repeats
 * every payday, [due] is the schedule's own date, which stays when that payday is moved.
 */
@Entity(tableName = "settled", primaryKeys = ["plannedId", "due"])
data class SettledRow(
    val plannedId: Long,
    /** Days since 1970-01-01. */
    val due: Long,
    /** The entry that paid it. Null when the owner skipped this one. */
    val transactionId: Long? = null,
)

/** A payday the owner moved, or whose money the owner confirmed, or both. */
@Entity(tableName = "paydays")
data class PaydayRow(
    /** The schedule's own date, as days since 1970-01-01. It names the payday. */
    @PrimaryKey val scheduled: Long,
    /** Where the owner moved it, as days since 1970-01-01. */
    val changedTo: Long? = null,
    /** The entry that recorded the money. */
    val transactionId: Long? = null,
)

/** How much the owner means to spend on a category each month, or each payday. */
@Entity(tableName = "budgets")
data class BudgetRow(
    @PrimaryKey val categoryId: Long,
    val amount: Long,
    /** From one payday to the day before the next, instead of a month. */
    @ColumnInfo(defaultValue = "0") val eachPayday: Boolean = false,
)

/** Something the owner saves for. What is set aside for it is worked out from its [GoalMoveRow]s. */
@Entity(tableName = "goals")
data class GoalRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** How much is needed, or zero for savings without an end. */
    val target: Long,
    /** What to set aside each payday. Never there together with [wantedBy]. */
    val perPayday: Long? = null,
    /** When it is wanted, as days since 1970-01-01. The amount for each payday is worked out from it. */
    val wantedBy: Long? = null,
    /** Paydays the schedule puts on this day or later count for the plan, as days since 1970-01-01. */
    val since: Long = 0,
    /** The day the owner finished it, as days since 1970-01-01. From then on it holds no money back. */
    val finishedOn: Long? = null,
)

/**
 * Money of a goal set aside in [toId], taken back from [fromId], or with both, now kept in another account.
 * It only says which money is spoken for: what really moved is always an ordinary entry.
 */
@Entity(tableName = "goal_moves")
data class GoalMoveRow(
    /** SQLite hands out 1 and up and never reuses one, so [GoalPaydayRow.moveId] stays true. */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    /** Days since 1970-01-01. */
    val date: Long,
    val amount: Long,
    val fromId: Long? = null,
    val toId: Long? = null,
    /** The pay it came from, or the transfer that moved it. Removing that entry removes this too. */
    val transactionId: Long? = null,
)

/** A payday whose share of a goal is dealt with: set aside, or passed over. */
@Entity(tableName = "goal_paydays", primaryKeys = ["goalId", "scheduled"])
data class GoalPaydayRow(
    val goalId: Long,
    /** The schedule's own date, as days since 1970-01-01. */
    val scheduled: Long,
    /** What set it aside. Null when it was passed over, or with [transactionId]. */
    val moveId: Long? = null,
    /** The pay it was dealt with on. Removing that entry removes this too. */
    val transactionId: Long? = null,
)

@Dao
interface GamachanDao {
    @Query("SELECT * FROM accounts ORDER BY id")
    fun accounts(): List<AccountRow>

    @Insert
    fun insert(account: AccountRow): Long

    @Update
    fun update(account: AccountRow)

    @Query("DELETE FROM accounts WHERE id = :id")
    fun deleteAccount(id: Long)

    /** For a category about to be deleted. The entries stay as they are but for the category they show. */
    @Query("UPDATE transactions SET otherId = :to WHERE otherId = :from")
    fun moveCategory(from: Long, to: Long)

    @Query("UPDATE transactions SET extraCategoryId = :to WHERE extraCategoryId = :from")
    fun moveExtraCategory(from: Long, to: Long)

    @Query("UPDATE planned SET categoryId = :to WHERE categoryId = :from")
    fun movePlannedCategory(from: Long, to: Long)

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

    @Query("SELECT * FROM settings WHERE id = 1")
    fun settingsChanges(): Flow<SettingsRow?>

    @Upsert
    fun save(settings: SettingsRow)

    @Query("SELECT * FROM planned ORDER BY id")
    fun planned(): List<PlannedRow>

    @Query("SELECT * FROM planned WHERE id = :id")
    fun plannedItem(id: Long): PlannedRow?

    @Insert
    fun insert(planned: PlannedRow): Long

    @Update
    fun update(planned: PlannedRow)

    @Query("DELETE FROM planned WHERE id = :id")
    fun deletePlanned(id: Long)

    @Query("SELECT * FROM settled ORDER BY due, plannedId")
    fun settled(): List<SettledRow>

    @Query("SELECT * FROM settled WHERE plannedId = :plannedId AND due = :due")
    fun settledItem(plannedId: Long, due: Long): SettledRow?

    @Upsert
    fun save(settled: SettledRow)

    @Query("DELETE FROM settled WHERE transactionId = :transactionId")
    fun unsettle(transactionId: Long)

    /** Forgets the skips of an item from [start] on. Payments stay. */
    @Query("DELETE FROM settled WHERE plannedId = :plannedId AND transactionId IS NULL AND due >= :start")
    fun deleteSkips(plannedId: Long, start: Long)

    @Query("SELECT * FROM paydays ORDER BY scheduled")
    fun paydays(): List<PaydayRow>

    @Query("SELECT * FROM paydays WHERE scheduled = :scheduled")
    fun payday(scheduled: Long): PaydayRow?

    @Upsert
    fun save(payday: PaydayRow)

    @Query("UPDATE paydays SET transactionId = NULL WHERE transactionId = :transactionId")
    fun unconfirm(transactionId: Long)

    @Query("DELETE FROM paydays WHERE scheduled = :scheduled")
    fun deletePayday(scheduled: Long)

    @Query("SELECT * FROM budgets ORDER BY categoryId")
    fun budgets(): List<BudgetRow>

    @Upsert
    fun save(budget: BudgetRow)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    fun deleteBudget(categoryId: Long)

    @Query("SELECT * FROM goals ORDER BY id")
    fun goals(): List<GoalRow>

    @Insert
    fun insert(goal: GoalRow): Long

    @Update
    fun update(goal: GoalRow)

    @Query("DELETE FROM goals WHERE id = :id")
    fun deleteGoal(id: Long)

    @Query("SELECT * FROM goal_moves ORDER BY id")
    fun goalMoves(): List<GoalMoveRow>

    @Insert
    fun insert(move: GoalMoveRow): Long

    @Update
    fun update(move: GoalMoveRow)

    @Query("DELETE FROM goal_moves WHERE id = :id")
    fun deleteGoalMove(id: Long)

    @Query("DELETE FROM goal_moves WHERE goalId = :goalId")
    fun deleteMovesOfGoal(goalId: Long)

    @Query("DELETE FROM goal_moves WHERE transactionId = :transactionId")
    fun deleteMovesOfEntry(transactionId: Long)

    @Query("SELECT * FROM goal_paydays ORDER BY goalId, scheduled")
    fun goalPaydays(): List<GoalPaydayRow>

    @Upsert
    fun save(payday: GoalPaydayRow)

    @Query("DELETE FROM goal_paydays WHERE goalId = :goalId")
    fun deletePaydaysOfGoal(goalId: Long)

    @Query("DELETE FROM goal_paydays WHERE moveId = :moveId")
    fun deletePaydaysOfMove(moveId: Long)

    @Query("DELETE FROM goal_paydays WHERE transactionId = :transactionId")
    fun deletePaydaysOfEntry(transactionId: Long)
}

/** A change of layout needs a new version and a migration. Never let Room wipe the data instead. */
@Database(
    entities = [
        AccountRow::class,
        TransactionRow::class,
        SettingsRow::class,
        PlannedRow::class,
        SettledRow::class,
        PaydayRow::class,
        BudgetRow::class,
        GoalRow::class,
        GoalMoveRow::class,
        GoalPaydayRow::class,
    ],
    version = GamachanDatabase.VERSION,
)
abstract class GamachanDatabase : RoomDatabase() {
    abstract fun dao(): GamachanDao

    companion object {
        const val FILE = "gamachan.db"
        const val VERSION = 4

        /** Version 2 adds the note on a transaction. */
        private val ADD_NOTE = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN note TEXT")
            }
        }

        /**
         * Version 3 adds planned payments and repayments, paydays, Sweldo Day, budgets, goals, what can be
         * changed about a category, and what Gama-chan has to remember. It only adds tables and columns.
         */
        private val ADD_PLANS = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `planned` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `amount` INTEGER NOT NULL, `firstDue` INTEGER NOT NULL, " +
                        "`repeats` TEXT NOT NULL, `accountId` INTEGER NOT NULL, `categoryId` INTEGER, " +
                        "`cardId` INTEGER, `lenderId` INTEGER, `interest` INTEGER)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `settled` (`plannedId` INTEGER NOT NULL, `due` INTEGER NOT NULL, " +
                        "`transactionId` INTEGER, PRIMARY KEY(`plannedId`, `due`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `paydays` (`scheduled` INTEGER NOT NULL, `changedTo` INTEGER, " +
                        "`transactionId` INTEGER, PRIMARY KEY(`scheduled`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `splits` (`transactionId` INTEGER NOT NULL, `bills` INTEGER NOT NULL, " +
                        "`family` INTEGER NOT NULL, `savings` INTEGER NOT NULL, `spending` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`transactionId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `budgets` (`categoryId` INTEGER NOT NULL, " +
                        "`amount` INTEGER NOT NULL, PRIMARY KEY(`categoryId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `target` INTEGER NOT NULL, `plannedAmount` INTEGER, " +
                        "`plannedDate` INTEGER, `plannedAfter` INTEGER NOT NULL, `finishedOn` INTEGER)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `goal_moves` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`goalId` INTEGER NOT NULL, `date` INTEGER NOT NULL, `amount` INTEGER NOT NULL, " +
                        "`fromId` INTEGER, `toId` INTEGER, `transactionId` INTEGER)",
                )
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `scheduleSince` INTEGER")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `mascotSize` TEXT")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `mascotSizedOn` INTEGER")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `shortSince` INTEGER")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `jokesMuted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `coinsAskedOn` INTEGER")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `gapAnsweredOn` INTEGER")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `lastBackupOn` INTEGER")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `appLock` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `hideAmounts` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `hidden` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `starter` TEXT")
                // Categories could not be renamed or added before, so every one there is a starting one.
                db.execSQL("UPDATE `accounts` SET `starter` = `name` WHERE `kind` IN ('EXPENSE', 'INCOME')")
            }
        }

        /**
         * Version 4 is round 8: budgets and goals by payday, bills that stop by themselves, and names of the
         * owner's own for what the app adds. A goal keeps the amount it had planned, now for each payday from
         * tomorrow on, and its one date goes. The table of splits is no longer read. It is left where it is, as
         * nothing the owner typed is thrown away.
         */
        private val ADD_ROUND_8 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `feesName` TEXT")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `interestName` TEXT")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `untrackedName` TEXT")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `setupStep` INTEGER")
                db.execSQL("ALTER TABLE `planned` ADD COLUMN `payments` INTEGER")
                db.execSQL("ALTER TABLE `budgets` ADD COLUMN `eachPayday` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `goal_paydays` (`goalId` INTEGER NOT NULL, " +
                        "`scheduled` INTEGER NOT NULL, `moveId` INTEGER, `transactionId` INTEGER, " +
                        "PRIMARY KEY(`goalId`, `scheduled`))",
                )
                // A payday was noted "Salary" besides having that category. Without the note it is called what its
                // category is, so that one new name shows on all of them.
                db.execSQL(
                    "UPDATE `transactions` SET `note` = NULL WHERE `type` = 'income' AND `note` = 'Salary' " +
                        "AND `id` IN (SELECT `transactionId` FROM `paydays`) " +
                        "AND `otherId` IN (SELECT `id` FROM `accounts` WHERE `name` = 'Salary')",
                )
                // SQLite on older phones cannot rename or drop a column, so the goals move to a new table.
                db.execSQL(
                    "CREATE TABLE `goals_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `target` INTEGER NOT NULL, `perPayday` INTEGER, " +
                        "`wantedBy` INTEGER, `since` INTEGER NOT NULL, `finishedOn` INTEGER)",
                )
                db.execSQL(
                    "INSERT INTO `goals_new` (`id`, `name`, `target`, `perPayday`, `wantedBy`, `since`, `finishedOn`) " +
                        "SELECT `id`, `name`, `target`, `plannedAmount`, NULL, " +
                        "CAST(strftime('%s', 'now') AS INTEGER) / 86400 + 1, `finishedOn` FROM `goals`",
                )
                // The highest id ever given out goes along, so that none is given out twice.
                db.execSQL("DELETE FROM sqlite_sequence WHERE name = 'goals_new'")
                db.execSQL(
                    "INSERT INTO sqlite_sequence (name, seq) SELECT 'goals_new', seq FROM sqlite_sequence " +
                        "WHERE name = 'goals'",
                )
                db.execSQL("DROP TABLE `goals`")
                db.execSQL("ALTER TABLE `goals_new` RENAME TO `goals`")
            }
        }

        fun open(context: Context): GamachanDatabase =
            Room.databaseBuilder(context, GamachanDatabase::class.java, FILE)
                .addMigrations(ADD_NOTE, ADD_PLANS, ADD_ROUND_8)
                .build()
    }
}
