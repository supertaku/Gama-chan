package com.supertaku.gamachan.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// How a database of an older version becomes one of the next. One that was released is never changed again.

/** Version 2 adds the note on a transaction. */
internal val ADD_NOTE = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN note TEXT")
    }
}

/**
 * Version 3 adds planned payments and repayments, paydays, Sweldo Day, budgets, goals, what can be
 * changed about a category, and what Gama-chan has to remember. It only adds tables and columns.
 */
internal val ADD_PLANS = object : Migration(2, 3) {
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
internal val ADD_ROUND_8 = object : Migration(3, 4) {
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

/** Version 6 is round 10: a due date of a bill can be already paid, which is not the same as skipped. */
internal val ADD_ROUND_10 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `settled` ADD COLUMN `paidAmount` INTEGER")
    }
}

/**
 * Version 5 is round 9: budgets by name, so a category can have more than one, money set aside for a bill,
 * installments paid straight to a store or a person, the usual pay and its account, an account for each goal, and pay that is split
 * over the accounts. Every budget there is goes on as the one of its category.
 */
internal val ADD_ROUND_9 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `budgetId` INTEGER")
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `paidWith` INTEGER")
        db.execSQL("ALTER TABLE `goals` ADD COLUMN `accountId` INTEGER")
        db.execSQL("ALTER TABLE `settings` ADD COLUMN `usualPay` INTEGER")
        db.execSQL("ALTER TABLE `settings` ADD COLUMN `payAccountId` INTEGER")
        db.execSQL("ALTER TABLE `planned` ADD COLUMN `installment` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `planned` ADD COLUMN `paidBefore` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `planned` ADD COLUMN `estimated` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `planned` ADD COLUMN `actualDue` INTEGER")
        db.execSQL("ALTER TABLE `planned` ADD COLUMN `actualAmount` INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bill_money` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`plannedId` INTEGER NOT NULL, `due` INTEGER NOT NULL, `accountId` INTEGER NOT NULL, " +
                "`amount` INTEGER NOT NULL, `date` INTEGER NOT NULL, `transactionId` INTEGER)",
        )
        // A budget used to go by its category. The key of a table cannot be changed, so they move to a new one.
        db.execSQL(
            "CREATE TABLE `budgets_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`categoryId` INTEGER NOT NULL, `name` TEXT NOT NULL, `amount` INTEGER NOT NULL, " +
                "`eachPayday` INTEGER NOT NULL DEFAULT 0, `startsOn` INTEGER, `endsOn` INTEGER)",
        )
        db.execSQL(
            "INSERT INTO `budgets_new` (`categoryId`, `name`, `amount`, `eachPayday`) " +
                "SELECT `categoryId`, '', `amount`, `eachPayday` FROM `budgets` ORDER BY `categoryId`",
        )
        db.execSQL("DROP TABLE `budgets`")
        db.execSQL("ALTER TABLE `budgets_new` RENAME TO `budgets`")
    }
}

/** Version 7 is round 14: the category for what is in no budget is called Random, as its budget is. No table changes. */
internal val NAME_RANDOM = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "UPDATE `accounts` SET `name` = 'Random' WHERE `kind` = 'EXPENSE' AND `name` = 'None' AND `starter` = 'Random' " +
                "AND NOT EXISTS (SELECT 1 FROM `accounts` WHERE `kind` IN ('EXPENSE', 'INCOME') AND lower(trim(`name`)) = 'random')",
        )
    }
}
