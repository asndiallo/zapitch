package app.zapitch.core

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.inMemoryDriver
import app.zapitch.data.db.ZapitchDatabase

actual fun memoryDriver(): SqlDriver = inMemoryDriver(ZapitchDatabase.Schema)
