package app.zapitch.data.xtream

import app.zapitch.data.guide.xmltv
import app.zapitch.data.http.ProviderHttp
import app.zapitch.data.provider.GuideAdapter
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.ProviderAccount.Xtream
import io.ktor.client.request.parameter

internal class XtreamGuide(
    private val http: ProviderHttp,
) : GuideAdapter<Xtream> {
    override suspend fun load(
        account: Xtream,
        onBatch: (List<CatalogProgramme>) -> Unit,
    ): Unit =
        http.xmltv(
            url = "${account.baseUrl}/xmltv.php",
            configure = {
                parameter("username", account.username)
                parameter("password", account.password)
            },
            onBatch = onBatch,
        )
}
