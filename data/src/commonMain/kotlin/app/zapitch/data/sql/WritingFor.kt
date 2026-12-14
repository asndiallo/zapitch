package app.zapitch.data.sql

import app.cash.sqldelight.TransactionWithoutReturn
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.SourceId

/**
 * A transaction that does nothing once [source] is gone: another device can have it removed while its channels, films
 * or guide are on their way here, and nothing would ever delete those again.
 */
internal fun ZapitchDatabase.writingFor(
    source: SourceId,
    write: TransactionWithoutReturn.() -> Unit,
) = transaction { if (catalogQueries.hasSource(source.value).executeAsOne()) write() }
