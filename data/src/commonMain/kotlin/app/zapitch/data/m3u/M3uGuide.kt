package app.zapitch.data.m3u

import app.zapitch.data.guide.xmltv
import app.zapitch.data.http.ProviderHttp
import app.zapitch.data.provider.GuideAdapter
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.ProviderAccount.M3u
import kotlinx.io.readLine

/** A playlist may say in its first line where its guides are. */
internal class M3uGuide(
    private val http: ProviderHttp,
) : GuideAdapter<M3u> {
    override suspend fun load(
        account: M3u,
        onBatch: (List<CatalogProgramme>) -> Unit,
    ) {
        val header = http.get(account.url) { it.readLine().orEmpty() }
        guideUrls(header).forEach { http.xmltv(it, onBatch = onBatch) }
    }

    private fun guideUrls(header: String): List<String> =
        attribute
            .findAll(header)
            .flatMap { it.groupValues[1].split(',') }
            .map { it.trim() }
            .filter { it.startsWith("http") }
            .distinct()
            .toList()

    private companion object {
        val attribute = Regex("""(?:x-tvg-url|url-tvg|tvg-url)\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    }
}
