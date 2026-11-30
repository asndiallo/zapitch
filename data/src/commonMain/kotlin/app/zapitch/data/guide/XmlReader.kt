package app.zapitch.data.guide

import app.zapitch.domain.model.ProviderException
import kotlinx.io.Source
import kotlinx.io.indexOf
import kotlinx.io.readString

internal sealed interface XmlPart {
    class Start(
        val name: String,
        val attributes: Map<String, String>,
        val isEmpty: Boolean,
    ) : XmlPart

    class End(
        val name: String,
    ) : XmlPart

    class Text(
        val value: String,
    ) : XmlPart
}

/** Reads XML piece by piece, as much of it as guides use, so the size of a document doesn't matter. */
internal class XmlReader(
    private val source: Source,
) {
    fun parts(): Sequence<XmlPart> =
        sequence {
            while (!source.exhausted()) {
                val text = upTo('<')
                if (text.isNotBlank()) yield(XmlPart.Text(XmlEntities.decode(text)))
                if (source.exhausted()) break
                source.skip(1)
                val markup = markup() ?: continue
                yield(markup)
            }
        }

    /** Null for what doesn't matter, such as comments. */
    private fun markup(): XmlPart? {
        val start = through('>')
        return when {
            start.startsWith(COMMENT) -> {
                finish(start, "--")
                null
            }

            start.startsWith(CDATA) -> {
                XmlPart.Text(finish(start, "]]").removePrefix(CDATA).removeSuffix("]]"))
            }

            start.startsWith("!") || start.startsWith("?") -> {
                null
            }

            start.startsWith("/") -> {
                XmlPart.End(start.drop(1).trim())
            }

            else -> {
                tag(start)
            }
        }
    }

    private fun tag(start: String): XmlPart {
        var text = start
        // A quoted value may contain the character that ends a tag.
        while (!source.exhausted() && hasOpenQuote(text)) text += ">" + through('>')
        val isEmpty = text.endsWith("/")
        val body = text.removeSuffix("/")
        return XmlPart.Start(body.takeWhile { !it.isWhitespace() }, XmlAttributes.parse(body), isEmpty)
    }

    private fun hasOpenQuote(text: String): Boolean {
        var quote: Char? = null
        for (char in text) {
            when {
                quote == null && (char == '"' || char == '\'') -> quote = char
                char == quote -> quote = null
            }
        }
        return quote != null
    }

    private fun finish(
        start: String,
        end: String,
    ): String {
        val text = StringBuilder(start)
        while (!text.endsWith(end) && !source.exhausted()) text.append('>').append(through('>'))
        return text.toString()
    }

    private fun through(end: Char): String = upTo(end).also { if (!source.exhausted()) source.skip(1) }

    private fun upTo(end: Char): String {
        val length = source.indexOf(end.code.toByte(), 0, MAX_PIECE_BYTES)
        if (length >= 0) return source.readString(length)
        // Something this long isn't a guide, and reading on could fill the memory.
        if (source.request(MAX_PIECE_BYTES)) throw ProviderException.UnexpectedResponse()
        return source.readString()
    }

    private companion object {
        const val COMMENT = "!--"
        const val CDATA = "![CDATA["
        const val MAX_PIECE_BYTES = 256L * 1024
    }
}
