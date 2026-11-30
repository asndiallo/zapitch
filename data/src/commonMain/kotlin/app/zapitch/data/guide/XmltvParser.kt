package app.zapitch.data.guide

import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.Programme
import kotlinx.io.Source

/** Reads the programmes of an XMLTV guide, one by one. */
internal object XmltvParser {
    private class Draft(
        val channel: String,
        val startMillis: Long,
        val endMillis: Long,
    ) {
        var title = ""
        var description = ""
    }

    fun parse(source: Source): Sequence<CatalogProgramme> =
        sequence {
            var draft: Draft? = null
            var field: String? = null
            for (part in XmlReader(source).parts()) {
                when (part) {
                    is XmlPart.Start -> {
                        if (part.name == "programme") draft = draft(part.attributes)
                        field = part.name.takeIf { !part.isEmpty }
                    }

                    is XmlPart.Text -> {
                        draft?.let { add(it, field, part.value) }
                    }

                    is XmlPart.End -> {
                        // The first of several languages is kept.
                        if (part.name == field) field = null
                        if (part.name == "programme") {
                            draft?.let { finish(it) }?.let { yield(it) }
                            draft = null
                        }
                    }
                }
            }
        }

    private fun draft(attributes: Map<String, String>): Draft? {
        val channel = attributes["channel"] ?: return null
        val start = XmltvTime.parse(attributes["start"]) ?: return null
        val end = XmltvTime.parse(attributes["stop"]) ?: return null
        return Draft(channel, start, end)
    }

    private fun add(
        draft: Draft,
        field: String?,
        text: String,
    ) {
        when (field) {
            "title" -> if (draft.title.isEmpty()) draft.title = text.trim()
            "desc" -> if (draft.description.isEmpty()) draft.description = text.trim()
        }
    }

    private fun finish(draft: Draft): CatalogProgramme? {
        if (draft.title.isEmpty()) return null
        val description = draft.description.ifEmpty { null }
        return CatalogProgramme(
            draft.channel,
            Programme(draft.title, description, draft.startMillis, draft.endMillis),
        )
    }
}
