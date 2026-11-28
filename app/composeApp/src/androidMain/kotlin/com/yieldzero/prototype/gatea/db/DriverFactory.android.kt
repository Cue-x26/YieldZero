package com.yieldzero.prototype.gatea.db

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import java.io.File

actual class DriverFactory(private val context: Context) {
    actual fun createDriver(dbName: String): SqlDriver {
        return AndroidSqliteDriver(
            schema = AppDatabase.Schema,
            context = context,
            name = dbName,
            callback = object : AndroidSqliteDriver.Callback(AppDatabase.Schema) {
                override fun onConfigure(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    super.onConfigure(db)
                    db.enableWriteAheadLogging()
                    db.setForeignKeyConstraintsEnabled(true)
                    db.query("PRAGMA synchronous = FULL;").use { it.moveToFirst() }
                }
            }
        )
    }

    actual fun createInMemoryDriver(): SqlDriver {
        return AndroidSqliteDriver(
            schema = AppDatabase.Schema,
            context = context,
            name = null
        )
    }

    actual fun getDatabasePath(dbName: String): String {
        return context.getDatabasePath(dbName).absolutePath
    }

    actual fun getBackupDirectory(): String {
        val bDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "backups")
        if (!bDir.exists()) bDir.mkdirs()
        return bDir.absolutePath
    }

    actual fun getAttachmentsDirectory(): String {
        val aDir = File(context.filesDir, "attachments")
        if (!aDir.exists()) aDir.mkdirs()
        return aDir.absolutePath
    }
}
