package app.zapitch.data.guide

/** Without regular expressions, because Android keeps native memory for every match and a guide has very many. */
internal object XmlAttributes {
    /** [tag] is what's between its brackets, starting with the name. */
    fun parse(tag: String): Map<String, String> {
        val found = LinkedHashMap<String, String>()
        var from = 0
        while (true) {
            val equals = tag.indexOf('=', from)
            if (equals < 0) return found
            val name = tag.substring(from, equals).trim().takeLastWhile { !it.isWhitespace() }
            val open = (equals + 1 until tag.length).firstOrNull { !tag[it].isWhitespace() } ?: return found
            val quote = tag[open]
            if (quote != '"' && quote != '\'') {
                from = open
                continue
            }
            val close = tag.indexOf(quote, open + 1)
            if (close < 0) return found
            if (name.isNotEmpty()) found[name] = XmlEntities.decode(tag.substring(open + 1, close))
            from = close + 1
        }
    }
}
