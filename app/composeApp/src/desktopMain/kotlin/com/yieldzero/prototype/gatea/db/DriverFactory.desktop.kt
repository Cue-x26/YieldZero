package com.yieldzero.prototype.gatea.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File

actual class DriverFactory {
    private val appDir = File(System.getProperty("user.home"), ".yieldzero")

    actual fun createDriver(dbName: String): SqlDriver {
        if (!appDir.exists()) {
            appDir.mkdirs()
        }
        val dbFile = File(appDir, dbName)
        val fileExisted = dbFile.exists() && dbFile.length() > 0L
        val props = java.util.Properties().apply {
            put("journal_mode", "WAL")
            put("synchronous", "FULL")
            put("foreign_keys", "true")
            put("busy_timeout", "5000")
        }
        val driver = JdbcSqliteDriver("jdbc:sqlite:${dbFile.absolutePath}", props)
        if (!fileExisted) {
            AppDatabase.Schema.create(driver)
            driver.execute(null, "PRAGMA user_version = ${AppDatabase.Schema.version};", 0)
        } else {
            val currentVersion = driver.executeQuery(
                identifier = null,
                sql = "PRAGMA user_version;",
                mapper = { cursor ->
                    app.cash.sqldelight.db.QueryResult.Value(
                        if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L
                    )
                },
                parameters = 0
            ).value
            if (currentVersion in 1L until AppDatabase.Schema.version) {
                AppDatabase.Schema.migrate(driver, currentVersion, AppDatabase.Schema.version)
                driver.execute(null, "PRAGMA user_version = ${AppDatabase.Schema.version};", 0)
            } else if (currentVersion == 0L) {
                driver.execute(null, "PRAGMA user_version = ${AppDatabase.Schema.version};", 0)
            }
        }
        return driver
    }

    actual fun createInMemoryDriver(): SqlDriver {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        AppDatabase.Schema.create(driver)
        return driver
    }

    actual fun getDatabasePath(dbName: String): String {
        if (!appDir.exists()) appDir.mkdirs()
        return File(appDir, dbName).absolutePath
    }

    actual fun getBackupDirectory(): String {
        val bDir = File(appDir, "backups")
        if (!bDir.exists()) bDir.mkdirs()
        return bDir.absolutePath
    }

    actual fun getAttachmentsDirectory(): String {
        val aDir = File(appDir, "attachments")
        if (!aDir.exists()) aDir.mkdirs()
        return aDir.absolutePath
    }
}
