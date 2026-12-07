package app.zapitch.data

import app.cash.sqldelight.db.SqlDriver

/** An empty database in memory, made as the app makes it. */
expect fun memoryDriver(): SqlDriver

/** A file of test data from `src/commonTest/resources`. */
expect fun sample(path: String): String

/** [bytes] zipped as a server sends a compressed guide. */
expect fun gzip(bytes: ByteArray): ByteArray

/** An environment variable of the test run. */
expect fun environment(name: String): String?

/** Memory in use now, as this platform best tells it, after collecting garbage first if [collect]. */
expect fun memoryInUse(collect: Boolean): Long

/** What [memoryInUse] counts, said in a measurement's report. */
expect val MEMORY_MEASURE: String
