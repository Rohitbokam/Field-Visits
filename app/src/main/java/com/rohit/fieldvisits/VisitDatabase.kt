package com.rohit.fieldvisits

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.ZoneId

class VisitDatabase(context: Context) : SQLiteOpenHelper(context, "visits.db", null, 1), VisitQueue {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE visits (
                id TEXT PRIMARY KEY, shop TEXT NOT NULL, outcome TEXT NOT NULL,
                note TEXT NOT NULL, created_at INTEGER NOT NULL, state TEXT NOT NULL
            )
        """.trimIndent())
        // A separate table represents the local demo endpoint's durable receipts.
        db.execSQL("""
            CREATE TABLE receipts (
                visit_id TEXT PRIMARY KEY, shop TEXT NOT NULL, outcome TEXT NOT NULL,
                note TEXT NOT NULL, created_at INTEGER NOT NULL, received_at INTEGER NOT NULL
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun save(visit: Visit) {
        writableDatabase.insertOrThrow("visits", null, ContentValues().apply {
            put("id", visit.id)
            put("shop", visit.shop)
            put("outcome", visit.outcome)
            put("note", visit.note)
            put("created_at", visit.createdAt)
            put("state", visit.state.name)
        })
    }

    fun today(): List<Visit> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return read("created_at >= ? AND created_at < ?", arrayOf(start.toString(), end.toString()))
    }

    override fun unsynced() = read("state != ?", arrayOf(SyncState.SYNCED.name))

    override fun setState(id: String, state: SyncState) {
        writableDatabase.update("visits", ContentValues().apply { put("state", state.name) },
            "id = ?", arrayOf(id))
    }

    fun acceptLocally(visit: Visit): Boolean {
        writableDatabase.insertWithOnConflict("receipts", null, ContentValues().apply {
            put("visit_id", visit.id)
            put("shop", visit.shop)
            put("outcome", visit.outcome)
            put("note", visit.note)
            put("created_at", visit.createdAt)
            put("received_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)
        // The same ID may be retried after the app closes between receipt and status update.
        return readableDatabase.query("receipts", arrayOf("visit_id"), "visit_id = ?",
            arrayOf(visit.id), null, null, null).use { it.moveToFirst() }
    }

    private fun read(where: String, args: Array<String>): List<Visit> =
        readableDatabase.query("visits", null, where, args, null, null, "created_at DESC").use { c ->
            buildList {
                while (c.moveToNext()) add(Visit(
                    c.string("id"), c.string("shop"), c.string("outcome"), c.string("note"),
                    c.getLong(c.getColumnIndexOrThrow("created_at")),
                    SyncState.valueOf(c.string("state"))
                ))
            }
        }

    private fun Cursor.string(name: String) = getString(getColumnIndexOrThrow(name))
}
