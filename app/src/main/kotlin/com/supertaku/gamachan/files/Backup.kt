package com.supertaku.gamachan.files

import android.content.Context
import androidx.room.Room
import com.supertaku.gamachan.data.BACKUP_TABLES
import com.supertaku.gamachan.data.COUNTED_TABLES
import com.supertaku.gamachan.data.ColumnType
import com.supertaku.gamachan.data.Contents
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.replaceAll
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import org.json.JSONArray
import org.json.JSONObject

// What is inside a backup file once it is open, and whether the app can use it.

/** Every record and setting, and when they were read. */
data class Backup(val made: LocalDateTime, val contents: Contents)

private const val APP = "Gama-chan"

/** The first version of the database that could be backed up. */
private const val FIRST_VERSION = 3

/** Also what the JSON export writes, without any lock. */
fun Backup.toJson(): JSONObject {
    val tables = JSONObject()
    for (table in BACKUP_TABLES) {
        val rows = JSONArray()
        for (row in contents.tables.getValue(table.name)) {
            val json = JSONObject()
            // Written even when there is nothing, so that a missing column shows.
            for (column in table.columns) json.put(column.name, row[column.name] ?: JSONObject.NULL)
            rows.put(json)
        }
        tables.put(table.name, rows)
    }
    val counters = JSONObject()
    contents.counters.forEach { (name, value) -> counters.put(name, value) }
    return JSONObject()
        .put("app", APP)
        .put("database", GamachanDatabase.VERSION)
        .put("made", made.truncatedTo(ChronoUnit.SECONDS).toString())
        .put("entries", contents.entries)
        .put("counters", counters)
        .put("tables", tables)
}

fun Backup.toBytes(): ByteArray = toJson().toString().toByteArray(Charsets.UTF_8)

/** Throws [BackupException] unless every table and column is there, each with the right sort of value. */
fun readBackupBytes(bytes: ByteArray): Backup {
    try {
        val json = JSONObject(String(bytes, Charsets.UTF_8))
        require(json.getString("app") == APP)
        val database = json.getInt("database")
        if (database > GamachanDatabase.VERSION) throw BackupException(BackupProblem.NEWER)
        // Backups started at version 3. Each later one brings older files up to date here.
        require(database >= FIRST_VERSION)

        val tables = json.getJSONObject("tables")
        if (database < 4) tables.toVersion4(LocalDate.now())
        if (database < 5) tables.toVersion5()
        if (database < 6) tables.rows("settled").forEach { it.put("paidAmount", JSONObject.NULL) }
        if (database < 7) tables.nameRandom()
        require(tables.keyNames() == BACKUP_TABLES.map { it.name }.toSet())
        val read = BACKUP_TABLES.associate { table ->
            val rows = tables.getJSONArray(table.name)
            val columns = table.columns.map { it.name }.toSet()
            table.name to List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                require(row.keyNames() == columns)
                table.columns.associate { column ->
                    val value = row.get(column.name)
                    column.name to when {
                        value === JSONObject.NULL -> {
                            require(column.optional)
                            null
                        }
                        column.type == ColumnType.INTEGER -> {
                            require(value is Int || value is Long)
                            (value as Number).toLong()
                        }
                        else -> value as String
                    }
                }
            }
        }
        val counted = json.getJSONObject("counters")
        // Tables that began to count in version 5 start from the rows there are.
        if (database < 5) listOf("bill_money", "budgets").forEach { counted.put(it, tables.getJSONArray(it).length()) }
        require(counted.keyNames() == COUNTED_TABLES.toSet())
        val contents = Contents(read, COUNTED_TABLES.associateWith { counted.getLong(it) })
        require(json.getInt("entries") == contents.entries)
        return Backup(LocalDateTime.parse(json.getString("made")), contents)
    } catch (e: BackupException) {
        throw e
    } catch (e: Exception) {
        // The file passed its own checks, so something is missing from what was put in it.
        throw BackupException(BackupProblem.DAMAGED, e)
    }
}

// The same as the migration of the database from version 3 to 4 does.
private fun JSONObject.toVersion4(today: LocalDate) {
    remove("splits")
    rows("settings").forEach { row ->
        listOf("feesName", "interestName", "untrackedName", "setupStep")
            .forEach { row.put(it, JSONObject.NULL) }
    }
    val paydays = rows("paydays").map { it.get("transactionId") }.toSet()
    val salaries = rows("accounts").filter { it.get("name") == "Salary" }.map { it.get("id") }.toSet()
    rows("transactions")
        .filter { it.get("type") == "income" && it.get("note") == "Salary" }
        .filter { it.get("id") in paydays && it.get("otherId") in salaries }
        .forEach { it.put("note", JSONObject.NULL) }
    rows("planned").forEach { it.put("payments", JSONObject.NULL) }
    rows("budgets").forEach { it.put("eachPayday", 0) }
    rows("goals").forEach { row ->
        row.put("perPayday", row.get("plannedAmount"))
        row.put("wantedBy", JSONObject.NULL)
        row.put("since", today.plusDays(1).toEpochDay())
        listOf("plannedAmount", "plannedDate", "plannedAfter").forEach { row.remove(it) }
    }
    put("goal_paydays", JSONArray())
}

// The same as the migration of the database from version 4 to 5 does.
private fun JSONObject.toVersion5() {
    rows("transactions").forEach { it.put("budgetId", JSONObject.NULL).put("paidWith", JSONObject.NULL) }
    rows("goals").forEach { it.put("accountId", JSONObject.NULL) }
    rows("settings").forEach { it.put("usualPay", JSONObject.NULL).put("payAccountId", JSONObject.NULL) }
    rows("planned").forEach { row ->
        listOf("installment", "paidBefore", "estimated").forEach { row.put(it, 0) }
        listOf("actualDue", "actualAmount").forEach { row.put(it, JSONObject.NULL) }
    }
    put("bill_money", JSONArray())
    rows("budgets").sortedBy { it.getLong("categoryId") }.forEachIndexed { index, row ->
        row.put("id", index + 1).put("name", "").put("startsOn", JSONObject.NULL).put("endsOn", JSONObject.NULL)
    }
}

// The same as the migration of the database from version 6 to 7 does.
private fun JSONObject.nameRandom() {
    val rows = rows("accounts")
    val categories = rows.filter { it.getString("kind") in setOf("EXPENSE", "INCOME") }
    if (categories.any { it.getString("name").trim().equals("Random", ignoreCase = true) }) return
    categories.filter { it.getString("kind") == "EXPENSE" && it.getString("name") == "None" && it.optString("starter") == "Random" }
        .forEach { it.put("name", "Random") }
}

private fun JSONObject.rows(table: String): List<JSONObject> =
    getJSONArray(table).let { rows -> List(rows.length(), rows::getJSONObject) }

// Not "names": JSONObject has one of its own, which would be called instead.
private fun JSONObject.keyNames(): Set<String> = keys().asSequence().toSet()

/**
 * Throws [BackupException] unless the app can use [contents]. They are put into a database of their own, in
 * memory, and read as the app reads them: the records on the phone are not touched. Call off the main thread.
 */
fun checkContents(context: Context, contents: Contents) {
    // A database in memory holds up nothing, so it may be asked on any thread.
    val staging = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
        Store(staging).replaceAll(contents)
    } catch (e: RuntimeException) {
        throw BackupException(BackupProblem.UNSOUND, e)
    } finally {
        staging.close()
    }
}

/** The file opened and checked, all of it, before anything is done with it. */
fun openBackup(context: Context, file: ByteArray, password: CharArray): Backup {
    val backup = readBackupBytes(BackupFile.open(file, password))
    checkContents(context, backup.contents)
    return backup
}
