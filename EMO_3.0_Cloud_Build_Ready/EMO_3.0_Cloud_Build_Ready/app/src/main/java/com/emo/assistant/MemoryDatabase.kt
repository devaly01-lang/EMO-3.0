package com.emo.assistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteException

class MemoryDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE memory_categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE)")
        db.execSQL("CREATE TABLE user_memories (id INTEGER PRIMARY KEY AUTOINCREMENT, content TEXT NOT NULL COLLATE NOCASE UNIQUE, category_id INTEGER NOT NULL, created_at INTEGER NOT NULL, FOREIGN KEY(category_id) REFERENCES memory_categories(id))")
        db.execSQL("CREATE TABLE memory_timestamps (memory_id INTEGER PRIMARY KEY, created_at INTEGER NOT NULL, FOREIGN KEY(memory_id) REFERENCES user_memories(id) ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE conversation_history (id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT NOT NULL, content TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_memories_category ON user_memories(category_id)")
        db.execSQL("CREATE INDEX idx_memory_timestamps_created ON memory_timestamps(created_at)")
        db.execSQL("CREATE INDEX idx_history_time ON conversation_history(created_at)")
        listOf("personal", "preference", "important", "other").forEach { name ->
            val values = ContentValues().apply { put("name", name) }
            db.insertWithOnConflict("memory_categories", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the first public schema. Future upgrades must be additive and preserve memories.
    }

    @Synchronized
    fun addMemory(content: String, category: String = "other"): Boolean {
        val clean = content.trim().replace(Regex("\\s+"), " ")
        if (clean.isBlank()) return false
        val db = writableDatabase
        val categoryId = ensureCategory(db, category)
        val createdAt = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("content", clean)
                put("category_id", categoryId)
                put("created_at", createdAt)
            }
            val inserted = db.insertWithOnConflict("user_memories", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            if (inserted != -1L) {
                val timestamp = ContentValues().apply {
                    put("memory_id", inserted)
                    put("created_at", createdAt)
                }
                db.insertOrThrow("memory_timestamps", null, timestamp)
                db.setTransactionSuccessful()
                return true
            }
            if (memoryExists(clean)) {
                db.setTransactionSuccessful()
                return false // A duplicate is already safely stored.
            }
            throw SQLiteException("Memory insert failed; no matching saved record exists.")
        } finally {
            db.endTransaction()
        }
    }

    private fun memoryExists(content: String): Boolean = readableDatabase.rawQuery(
        "SELECT 1 FROM user_memories WHERE content = ? COLLATE NOCASE LIMIT 1", arrayOf(content)
    ).use { it.moveToFirst() }

    private fun ensureCategory(db: SQLiteDatabase, category: String): Long {
        val safe = category.trim().lowercase().ifBlank { "other" }
        val values = ContentValues().apply { put("name", safe) }
        db.insertWithOnConflict("memory_categories", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        db.rawQuery("SELECT id FROM memory_categories WHERE name = ? LIMIT 1", arrayOf(safe)).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else throw SQLiteException("Could not create or find memory category: $safe")
        }
    }

    @Synchronized
    fun getMemories(): List<MemoryItem> {
        val result = mutableListOf<MemoryItem>()
        val sql = "SELECT m.id, m.content, c.name, COALESCE(t.created_at, m.created_at) FROM user_memories m JOIN memory_categories c ON c.id = m.category_id LEFT JOIN memory_timestamps t ON t.memory_id = m.id ORDER BY m.created_at DESC"
        readableDatabase.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) result += MemoryItem(
                id = cursor.getLong(0), content = cursor.getString(1),
                category = cursor.getString(2), createdAt = cursor.getLong(3)
            )
        }
        return result
    }

    @Synchronized
    fun deleteMemory(id: Long): Boolean {
        val db = writableDatabase
        db.delete("memory_timestamps", "memory_id = ?", arrayOf(id.toString()))
        return db.delete("user_memories", "id = ?", arrayOf(id.toString())) > 0
    }

    @Synchronized
    fun deleteMemoryMatching(query: String): Int {
        val clean = query.trim()
        if (clean.isBlank()) return 0
        val db = writableDatabase
        val ids = mutableListOf<Long>()
        db.rawQuery("SELECT id FROM user_memories WHERE instr(lower(content), lower(?)) > 0", arrayOf(clean)).use { cursor ->
            while (cursor.moveToNext()) ids += cursor.getLong(0)
        }
        ids.forEach { db.delete("memory_timestamps", "memory_id = ?", arrayOf(it.toString())) }
        return ids.sumOf { db.delete("user_memories", "id = ?", arrayOf(it.toString())) }
    }

    @Synchronized
    fun clearMemories(): Int {
        val db = writableDatabase
        db.delete("memory_timestamps", null, null)
        return db.delete("user_memories", null, null)
    }


    @Synchronized
    fun saveMessage(role: String, content: String) {
        val values = ContentValues().apply {
            put("role", role)
            put("content", content)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("conversation_history", null, values)
        // Keep the local log bounded on a phone.
        writableDatabase.execSQL("DELETE FROM conversation_history WHERE id NOT IN (SELECT id FROM conversation_history ORDER BY id DESC LIMIT 200)")
    }

    @Synchronized
    fun recentHistory(limit: Int = 8): List<ChatLine> {
        val result = mutableListOf<ChatLine>()
        readableDatabase.rawQuery(
            "SELECT role, content, created_at FROM conversation_history ORDER BY id DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 30).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += ChatLine(cursor.getString(0), cursor.getString(1), cursor.getLong(2))
        }
        return result.asReversed()
    }

    companion object {
        private const val DATABASE_NAME = "emo_memory.db"
        private const val DATABASE_VERSION = 1
    }
}
