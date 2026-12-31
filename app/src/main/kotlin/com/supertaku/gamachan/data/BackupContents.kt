package com.supertaku.gamachan.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

// What a backup holds, and how it is read from and written to the database. BACKUP_TABLES is the one list of
// every table and column, settings included. BackupTablesTest compares it with the database itself, so that
// nothing added later can be left out of a backup without a test failing.

internal enum class ColumnType { INTEGER, TEXT }

internal data class Column(val name: String, val type: ColumnType, val optional: Boolean = false)

internal data class Table(val name: String, val columns: List<Column>)

private fun number(name: String) = Column(name, ColumnType.INTEGER)

private fun numberOrNone(name: String) = Column(name, ColumnType.INTEGER, optional = true)

private fun text(name: String) = Column(name, ColumnType.TEXT)

private fun textOrNone(name: String) = Column(name, ColumnType.TEXT, optional = true)

internal val BACKUP_TABLES = listOf(
    Table(
        "accounts",
        listOf(
            number("id"), text("kind"), text("name"), number("forSpending"), numberOrNone("dueDay"),
            number("neverFlexible"), number("hidden"), textOrNone("starter"),
        ),
    ),
    Table(
        "transactions",
        listOf(
            number("id"), number("date"), text("type"), number("accountId"), numberOrNone("otherId"),
            number("amount"), numberOrNone("extra"), numberOrNone("extraCategoryId"), numberOrNone("months"),
            textOrNone("firstMonth"), numberOrNone("endedOn"), textOrNone("note"), numberOrNone("budgetId"),
            numberOrNone("paidWith"),
        ),
    ),
    Table(
        "settings",
        listOf(
            number("id"), text("paySchedule"), number("cushion"), numberOrNone("recordsSince"),
            number("setupFinished"), number("lastTransactionId"), numberOrNone("scheduleSince"),
            textOrNone("mascotSize"), numberOrNone("mascotSizedOn"), numberOrNone("shortSince"),
            number("jokesMuted"), numberOrNone("coinsAskedOn"), numberOrNone("gapAnsweredOn"),
            numberOrNone("lastBackupOn"), number("appLock"), number("hideAmounts"),
            textOrNone("feesName"), textOrNone("interestName"), textOrNone("untrackedName"),
            numberOrNone("setupStep"), numberOrNone("usualPay"), numberOrNone("payAccountId"),
        ),
    ),
    Table(
        "planned",
        listOf(
            number("id"), text("name"), number("amount"), number("firstDue"), text("repeats"), number("accountId"),
            numberOrNone("categoryId"), numberOrNone("cardId"), numberOrNone("lenderId"), numberOrNone("interest"),
            numberOrNone("payments"), number("installment"), number("paidBefore"), number("estimated"),
            numberOrNone("actualDue"), numberOrNone("actualAmount"),
        ),
    ),
    Table("settled", listOf(number("plannedId"), number("due"), numberOrNone("transactionId"), numberOrNone("paidAmount"))),
    Table(
        "bill_money",
        listOf(
            number("id"), number("plannedId"), number("due"), number("accountId"), number("amount"), number("date"),
            numberOrNone("transactionId"),
        ),
    ),
    Table("paydays", listOf(number("scheduled"), numberOrNone("changedTo"), numberOrNone("transactionId"))),
    Table(
        "budgets",
        listOf(
            number("id"), number("categoryId"), text("name"), number("amount"), number("eachPayday"),
            numberOrNone("startsOn"), numberOrNone("endsOn"),
        ),
    ),
    Table(
        "goals",
        listOf(
            number("id"), text("name"), number("target"), numberOrNone("perPayday"),
            numberOrNone("wantedBy"), number("since"), numberOrNone("finishedOn"), numberOrNone("accountId"),
        ),
    ),
    Table(
        "goal_moves",
        listOf(
            number("id"), number("goalId"), number("date"), number("amount"), numberOrNone("fromId"),
            numberOrNone("toId"), numberOrNone("transactionId"),
        ),
    ),
    Table(
        "goal_paydays",
        listOf(number("goalId"), number("scheduled"), numberOrNone("moveId"), numberOrNone("transactionId")),
    ),
)

/**
 * The tables that never give out an id twice. How far each has counted is backed up too, or a new row could
 * take the id of a removed one, and with it what still points there.
 */
internal val COUNTED_TABLES = listOf("accounts", "planned", "bill_money", "budgets", "goals", "goal_moves")

/** Every row of every table, and the counters. A value is a Long, a String or null. */
data class Contents(
    val tables: Map<String, List<Map<String, Any?>>>,
    val counters: Map<String, Long>,
) {
    /** How many transactions are in it. */
    val entries: Int get() = tables["transactions"].orEmpty().size
}

/** Call inside a transaction, so that no table is newer than another. */
internal fun SupportSQLiteDatabase.readContents(): Contents {
    val tables = BACKUP_TABLES.associate { table ->
        val names = table.columns.joinToString { "`${it.name}`" }
        val rows = query("SELECT $names FROM `${table.name}` ORDER BY rowid").use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        table.columns.withIndex().associate { (index, column) ->
                            column.name to when {
                                cursor.isNull(index) -> null
                                column.type == ColumnType.INTEGER -> cursor.getLong(index)
                                else -> cursor.getString(index)
                            }
                        },
                    )
                }
            }
        }
        table.name to rows
    }
    val saved = query("SELECT name, seq FROM sqlite_sequence").use { cursor ->
        buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getLong(1)) }
    }
    return Contents(tables, COUNTED_TABLES.associateWith { saved[it] ?: 0L })
}

/**
 * Replaces every row of every table with [contents]. Call inside a transaction: it is only safe because
 * anything that goes wrong rolls all of it back.
 */
internal fun SupportSQLiteDatabase.writeContents(contents: Contents) {
    for (table in BACKUP_TABLES) {
        execSQL("DELETE FROM `${table.name}`")
        for (row in requireNotNull(contents.tables[table.name]) { "No table ${table.name}" }) {
            val values = ContentValues()
            for (column in table.columns) {
                when (val value = row[column.name]) {
                    null -> values.putNull(column.name)
                    is Long -> values.put(column.name, value)
                    else -> values.put(column.name, value as String)
                }
            }
            insert(table.name, SQLiteDatabase.CONFLICT_ABORT, values)
        }
    }
    for (name in COUNTED_TABLES) {
        // Never below an id that is in use.
        val used = contents.tables.getValue(name).maxOfOrNull { it["id"] as Long } ?: 0L
        execSQL("DELETE FROM sqlite_sequence WHERE name = ?", arrayOf<Any>(name))
        execSQL(
            "INSERT INTO sqlite_sequence (name, seq) VALUES (?, ?)",
            arrayOf<Any>(name, maxOf(used, contents.counters[name] ?: 0L)),
        )
    }
}
