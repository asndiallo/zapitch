package app.zapitch.tv.di

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.zapitch.data.db.ZapitchDatabase

/**
 * Opens the app's database. Write-ahead logging gives reads their own connections, so Search's three queries run at
 * once rather than in turn, and a refresh writing a guide doesn't hold them up.
 */
fun appDatabaseDriver(
    context: Context,
    name: String = "zapitch.db",
): SqlDriver =
    AndroidSqliteDriver(
        ZapitchDatabase.Schema,
        context,
        name,
        callback =
            object : AndroidSqliteDriver.Callback(ZapitchDatabase.Schema) {
                override fun onConfigure(db: SupportSQLiteDatabase) {
                    super.onConfigure(db)
                    db.enableWriteAheadLogging()
                }
            },
    )
