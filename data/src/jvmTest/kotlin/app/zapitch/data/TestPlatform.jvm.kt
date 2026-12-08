package app.zapitch.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.zapitch.data.db.ZapitchDatabase
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

actual fun memoryDriver(): SqlDriver =
    JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { ZapitchDatabase.Schema.create(it) }

actual fun sample(path: String): String = checkNotNull(object {}.javaClass.getResource("/$path")) { path }.readText()

actual fun gzip(bytes: ByteArray): ByteArray =
    ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

actual fun environment(name: String): String? = System.getenv(name)

actual fun memoryInUse(collect: Boolean): Long {
    if (collect) System.gc()
    val runtime = Runtime.getRuntime()
    return runtime.totalMemory() - runtime.freeMemory()
}

actual val MEMORY_MEASURE: String = "allocated"
