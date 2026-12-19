package com.eva.companion

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.IOException

object EvaMemoryBackup {

    private const val DATABASE_NAME = "eva_memory.db"

    private val requiredTables = listOf(
        "conversations",
        "messages",
        "long_term_memories",
        "memory_metadata"
    )

    fun createSnapshot(context: Context): File {
        val source = context.getDatabasePath(DATABASE_NAME)

        if (!source.exists() || source.length() == 0L) {
            throw IOException("原始記憶資料庫不存在或為空")
        }

        val snapshot = File(
            context.cacheDir,
            "eva-memory-backup-${System.currentTimeMillis()}.db"
        )

        var sourceDb: SQLiteDatabase? = null

        try {
            sourceDb = SQLiteDatabase.openDatabase(
                source.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )

            val version = sourceDb.rawQuery(
                "SELECT sqlite_version()",
                null
            ).use { cursor ->
                if (!cursor.moveToFirst()) {
                    throw IOException("無法取得 SQLite 版本")
                }
                cursor.getString(0)
            }

            val versionParts = version.split(".").mapNotNull {
                it.toIntOrNull()
            }

            val supported = versionParts.size >= 3 &&
                compareVersions(versionParts, listOf(3, 27, 0)) >= 0

            if (!supported) {
                throw IOException(
                    "目前 SQLite 版本 $version 不支援安全快照"
                )
            }

            sourceDb.execSQL(
                "VACUUM INTO ?",
                arrayOf(snapshot.absolutePath)
            )

        } catch (e: Exception) {
            snapshot.delete()
            throw IOException(
                "建立記憶快照失敗：${e.message}",
                e
            )
        } finally {
            sourceDb?.close()
        }

        try {
            verifySnapshot(snapshot)
            return snapshot
        } catch (e: Exception) {
            snapshot.delete()
            throw IOException(
                "備份完整性驗證失敗：${e.message}",
                e
            )
        }
    }

    private fun compareVersions(
        actual: List<Int>,
        minimum: List<Int>
    ): Int {
        for (index in minimum.indices) {
            val a = actual.getOrElse(index) { 0 }
            val b = minimum[index]

            if (a != b) {
                return a.compareTo(b)
            }
        }
        return 0
    }

    private fun verifySnapshot(snapshot: File) {
        if (!snapshot.exists() || snapshot.length() == 0L) {
            throw IOException("快照檔案不存在或為空")
        }

        SQLiteDatabase.openDatabase(
            snapshot.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        ).use { db ->

            val integrity = db.rawQuery(
                "PRAGMA integrity_check",
                null
            ).use { cursor ->
                if (!cursor.moveToFirst()) {
                    throw IOException("無法取得完整性檢查結果")
                }
                cursor.getString(0)
            }

            if (integrity != "ok") {
                throw IOException("SQLite integrity_check：$integrity")
            }

            db.rawQuery(
                "PRAGMA foreign_key_check",
                null
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    throw IOException("資料庫外鍵檢查失敗")
                }
            }

            val tables = mutableSetOf<String>()

            db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table'",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    tables.add(cursor.getString(0))
                }
            }

            val missing = requiredTables.filterNot {
                tables.contains(it)
            }

            if (missing.isNotEmpty()) {
                throw IOException(
                    "備份缺少資料表：${missing.joinToString()}"
                )
            }
        }
    }
}
