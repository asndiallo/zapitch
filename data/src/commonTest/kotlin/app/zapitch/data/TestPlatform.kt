package app.zapitch.data

import app.cash.sqldelight.db.SqlDriver

/** An empty database in memory, made as the app makes it. */
expect fun memoryDriver(): SqlDriver

/** A file of test data from `src/commonTest/resources`. */
expect fun sample(path: String): String

/** [bytes] zipped as a server sends a compressed guide. */
expect fun gzip(bytes: ByteArray): ByteArray
