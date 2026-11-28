package com.yieldzero.prototype.gatea.db

import app.cash.sqldelight.db.SqlDriver

expect class DriverFactory {
    fun createDriver(dbName: String = "yieldzero.db"): SqlDriver
    fun createInMemoryDriver(): SqlDriver
    fun getDatabasePath(dbName: String = "yieldzero.db"): String
    fun getBackupDirectory(): String
    fun getAttachmentsDirectory(): String
}
