package com.frogobox.urlads.internal.engine

/** Decodes the HTML entities found in page metadata, including numeric ones such as `&#8211;` and `&#x27;`. */
internal object HtmlEntityDecoder {

    private val ENTITY_REGEX = Regex("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[a-zA-Z]+);")
    private val NAMED_ENTITIES = mapOf(
        "amp" to "&",
        "quot" to "\"",
        "apos" to "'",
        "lt" to "<",
        "gt" to ">",
        "nbsp" to "\u00A0"
    )

    /** Works in a single pass, so an escaped entity such as `&amp;lt;` stays `&lt;`. */
    fun decode(value: String): String = ENTITY_REGEX.replace(value) { match ->
        val entity = match.groupValues[1]
        val decoded = if (entity.startsWith("#")) decodeNumeric(entity.drop(1)) else NAMED_ENTITIES[entity]
        decoded ?: match.value
    }

    private fun decodeNumeric(digits: String): String? {
        val codePoint = if (digits.startsWith("x", ignoreCase = true)) {
            digits.drop(1).toIntOrNull(radix = 16)
        } else {
            digits.toIntOrNull()
        }
        val isText = codePoint != null && Character.isValidCodePoint(codePoint) &&
            codePoint !in SURROGATES && !Character.isISOControl(codePoint)
        return if (isText) String(Character.toChars(codePoint)) else null
    }

    private val SURROGATES = 0xD800..0xDFFF
}
