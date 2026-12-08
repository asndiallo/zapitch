package app.zapitch.core

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.zapitch.data.db.ZapitchDatabase

actual fun memoryDriver(): SqlDriver =
    JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { ZapitchDatabase.Schema.create(it) }
