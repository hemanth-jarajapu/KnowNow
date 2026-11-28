package com.passion.knownow.core.parsing

/**
 * The DITA pipeline occasionally leaves HTML entities in titles and descriptions as well as
 * in body copy (`&amp;`, `&#x2014;`, `&nbsp;`). They look like ASCII noise beside normal text
 * in the catalog and card lists, so every parser funnels user-visible strings through here.
 */
object HtmlEntities {
    private val named = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to " ",
        "ensp" to " ",
        "emsp" to " ",
        "thinsp" to " ",
        "shy" to "",
        "zwj" to "",
        "zwnj" to "",
        "ndash" to "–",
        "mdash" to "—",
        "hellip" to "…",
        "bull" to "•",
        "middot" to "·",
        "rarr" to "→",
        "larr" to "←",
        "harr" to "↔",
        "uarr" to "↑",
        "darr" to "↓",
        "times" to "×",
        "divide" to "÷",
        "plusmn" to "±",
        "deg" to "°",
        "euro" to "€",
        "pound" to "£",
        "yen" to "¥",
        "cent" to "¢",
        "sect" to "§",
        "para" to "¶",
        "laquo" to "«",
        "raquo" to "»",
        "ldquo" to "“",
        "rdquo" to "”",
        "lsquo" to "‘",
        "rsquo" to "’",
        "copy" to "©",
        "reg" to "®",
        "trade" to "™",
        "micro" to "µ",
        "frac12" to "½",
        "frac14" to "¼",
        "frac34" to "¾",
        "sup2" to "²",
        "sup3" to "³",
        "alpha" to "α",
        "beta" to "β",
        "gamma" to "γ",
        "delta" to "δ",
        "pi" to "π",
        "sigma" to "σ",
    )

    fun decode(text: String): String = buildString(text.length) {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '&') {
                val semi = text.indexOf(';', i + 1)
                if (semi in (i + 1)..(i + 12)) {
                    val body = text.substring(i + 1, semi)
                    val value = when {
                        body.startsWith("#x") || body.startsWith("#X") ->
                            body.drop(2).toIntOrNull(16)?.let(::codePoint)
                        body.startsWith("#") ->
                            body.drop(1).toIntOrNull()?.let(::codePoint)
                        else -> named[body]
                    }
                    if (value != null) {
                        append(value)
                        i = semi + 1
                        continue
                    }
                }
            }
            append(c)
            i++
        }
    }

    /**
     * Decodes entities and removes the markdown escapes that make titles such as
     * `Application service \(CI\)` show their backslashes in a card list.
     */
    /** Remote markdown can contain malformed numeric entities; never let one break a parse. */
    private fun codePoint(value: Int): String? =
        if (value in 0..0x10FFFF && value !in 0xD800..0xDFFF) String(Character.toChars(value)) else null

    fun plain(text: String): String = decode(text)
        .replace(Regex("""\\([\[\]()_*#.!+\-])"""), "$1")
        .replace(Regex("""\s+"""), " ")
        .trim()
}
