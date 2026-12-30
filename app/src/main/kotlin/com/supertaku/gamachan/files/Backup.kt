package com.supertaku.gamachan.files

import android.content.Context
import androidx.room.Room
import com.supertaku.gamachan.data.BACKUP_TABLES
import com.supertaku.gamachan.data.COUNTED_TABLES
import com.supertaku.gamachan.data.ColumnType
import com.supertaku.gamachan.data.Contents
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.Store
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import org.json.JSONArray
import org.json.JSONObject

// What is inside a backup file once it is open, and whether the app can use it.

/** Every record and setting, and when they were read. */
data class Backup(val made: LocalDateTime, val contents: Contents)

private const val APP = "Gama-chan"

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
        // Backups start at this version. A later one has to bring older files up to date here.
        require(database == GamachanDatabase.VERSION)

        val tables = json.getJSONObject("tables")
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
