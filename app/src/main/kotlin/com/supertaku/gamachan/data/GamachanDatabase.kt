package com.supertaku.gamachan.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** A change of layout needs a new version and a migration. Never let Room wipe the data instead. */
@Database(
    entities = [
        AccountRow::class,
        TransactionRow::class,
        SettingsRow::class,
        PlannedRow::class,
        SettledRow::class,
        BillMoneyRow::class,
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
        const val VERSION = 7

        fun open(context: Context): GamachanDatabase =
            Room.databaseBuilder(context, GamachanDatabase::class.java, FILE)
                .addMigrations(ADD_NOTE, ADD_PLANS, ADD_ROUND_8, ADD_ROUND_9, ADD_ROUND_10, NAME_RANDOM)
                .build()
    }
}
