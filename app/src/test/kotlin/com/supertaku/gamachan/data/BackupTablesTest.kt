package com.supertaku.gamachan.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Fails when a table or column is added to the database and not to the list of what is backed up. */
@RunWith(RobolectricTestRunner::class)
class BackupTablesTest {

    private fun withDatabase(check: (SupportSQLiteDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        check(database.openHelper.writableDatabase)
        database.close()
    }

    private fun SupportSQLiteDatabase.names(sql: String): List<String> = query(sql).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
    }

    // Leaving out the tables SQLite, Room and Android keep for themselves.
    private val ownTables = "SELECT name FROM sqlite_master WHERE type = 'table' " +
        "AND name NOT LIKE 'sqlite~_%' ESCAPE '~' AND name NOT LIKE 'room~_%' ESCAPE '~' " +
        "AND name NOT LIKE 'android~_%' ESCAPE '~'"

    @Test
    fun everyTableAndColumnIsBackedUp() = withDatabase { database ->
        assertEquals(database.names(ownTables).toSet(), BACKUP_TABLES.map { it.name }.toSet())
        for (table in BACKUP_TABLES) {
            val columns = database.query("PRAGMA table_info(`${table.name}`)").use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(cursor.getColumnIndexOrThrow("name"))
                        val type = cursor.getString(cursor.getColumnIndexOrThrow("type"))
                        val optional = cursor.getInt(cursor.getColumnIndexOrThrow("notnull")) == 0
                        add(Column(name, ColumnType.valueOf(type), optional))
                    }
                }
            }
            assertEquals(table.name, columns, table.columns.toSet())
        }
    }

    @Test
    fun everyCounterIsBackedUp() = withDatabase { database ->
        val counted = database.names("$ownTables AND sql LIKE '%AUTOINCREMENT%'")
        assertEquals(counted.toSet(), COUNTED_TABLES.toSet())
    }
}
