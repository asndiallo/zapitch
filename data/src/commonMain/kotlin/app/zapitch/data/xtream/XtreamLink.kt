package app.zapitch.data.xtream

import app.zapitch.domain.model.ProviderAccount
import io.ktor.http.parseQueryString

/** Recognizes `…/get.php?username=…&password=…` playlist links. */
internal object XtreamLink {
    fun parse(url: String): ProviderAccount.Xtream? {
        val path = url.trim().substringBefore('?')
        if (!path.endsWith("/get.php", ignoreCase = true)) return null
        val query = parseQueryString(url.trim().substringAfter('?', ""))
        val username = query["username"].orEmpty()
        val password = query["password"].orEmpty()
        if (username.isEmpty() || password.isEmpty()) return null
        return ProviderAccount.Xtream(path.dropLast("/get.php".length), username, password)
    }
}
