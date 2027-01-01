package com.example.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/** Private, durable mapping. A record is written BEFORE any source is moved. */
internal class TrashJournal(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "recycle_bin_v29.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE trash (trashed TEXT PRIMARY KEY NOT NULL, original TEXT NOT NULL, deleted_at INTEGER NOT NULL, device INTEGER, inode INTEGER, size INTEGER NOT NULL, modified INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun prepare(original: File, trashed: File) {
        check(writableDatabase.insertWithOnConflict("trash", null, ContentValues().apply {
            put("trashed", trashed.canonicalPath)
            put("original", original.absolutePath)
            put("deleted_at", System.currentTimeMillis())
            putIdentity(this, original)
        }, SQLiteDatabase.CONFLICT_REPLACE) != -1L)
    }

    private fun putIdentity(values: ContentValues, file: File) {
        val stat = runCatching { android.system.Os.stat(file.absolutePath) }.getOrNull()
        if (stat != null && stat.st_ino != 0L) {
            values.put("device", stat.st_dev)
            values.put("inode", stat.st_ino)
        } else {
            values.putNull("device"); values.putNull("inode")
        }
        values.put("size", file.length())
        values.put("modified", file.lastModified())
    }

    /** A copy creates a new inode. Record that identity before publishing the stage. */
    fun updateIdentity(trashed: File, stage: File) {
        val values = ContentValues().apply { putIdentity(this, stage) }
        check(writableDatabase.update("trash", values, "trashed=?", arrayOf(trashed.canonicalPath)) == 1)
    }

    fun lookup(trashed: File): String? =
        readableDatabase.query("trash", arrayOf("original", "device", "inode", "size", "modified"),
            "trashed=?", arrayOf(trashed.canonicalPath), null, null, null).use { cursor ->
            if (!cursor.moveToFirst() || !trashed.exists()) return@use null
            val stat = runCatching { android.system.Os.stat(trashed.absolutePath) }.getOrNull()
            val matches = if (!cursor.isNull(2) && stat != null && stat.st_ino != 0L)
                stat.st_dev == cursor.getLong(1) && stat.st_ino == cursor.getLong(2)
            else trashed.length() == cursor.getLong(3) && trashed.lastModified() == cursor.getLong(4)
            if (matches) cursor.getString(0) else null
        }

    /** Records are retained even when an external volume is temporarily unavailable. */
    fun paths(): List<String> = readableDatabase.query("trash", arrayOf("trashed"),
        null, null, null, null, "deleted_at DESC").use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
    }

    fun remove(trashed: File) {
        writableDatabase.delete("trash", "trashed=?", arrayOf(trashed.canonicalPath))
    }
}
