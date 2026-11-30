package app.zapitch.data.guide

import app.zapitch.data.http.ProviderHttp
import app.zapitch.domain.model.CatalogProgramme
import io.ktor.client.request.HttpRequestBuilder

private const val BATCH_SIZE = 500

internal suspend fun ProviderHttp.xmltv(
    url: String,
    configure: HttpRequestBuilder.() -> Unit = {},
    onBatch: (List<CatalogProgramme>) -> Unit,
): Unit = get(url, configure) { source -> XmltvParser.parse(source.unzipped()).chunked(BATCH_SIZE).forEach(onBatch) }
