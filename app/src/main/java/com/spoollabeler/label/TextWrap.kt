package com.spoollabeler.label

object TextWrap {
    fun lines(text: String, maxWidth: Float, maxLines: Int, measure: (String) -> Float): List<String> {
        require(maxWidth > 0f && maxWidth.isFinite() && maxLines > 0)
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        require(words.isNotEmpty())
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            require(measure(word) <= maxWidth) { "A word is too long for the label." }
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (measure(candidate) <= maxWidth) {
                current = candidate
            } else {
                lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        require(lines.size <= maxLines) { "Text would overflow the label. Shorten it instead of reducing readability." }
        return lines
    }
}
