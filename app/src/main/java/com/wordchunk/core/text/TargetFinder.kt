package com.wordchunk.core.text

/**
 * 在例句中定位目标词，供「目标词加粗」「音节高亮」共用。
 *
 * 纯字符串逻辑，不依赖 Android，便于单测。容忍大小写与常见词形变化，
 * 但不做词形还原的完整实现——找不到就返回 null，UI 直接使用原句。
 */
object TargetFinder {

    private val WORD = Regex("[\\p{L}][\\p{L}'’\\-]*")

    /** 优先整词/短语匹配，再退回单词 + 常见屈折变化。 */
    fun findTargetRange(sentence: String, term: String): IntRange? {
        if (sentence.isBlank() || term.isBlank()) return null
        val trimmed = term.trim()
        val phrase = Regex(
            "(?<![\\p{L}])" + Regex.escape(trimmed) + "(?![\\p{L}])",
            RegexOption.IGNORE_CASE
        )
        phrase.find(sentence)?.let { return it.range }

        if (trimmed.contains(' ') || trimmed.contains('-')) return null
        val forms = wordForms(trimmed.lowercase().replace('\u2019', '\''))
        for (match in WORD.findAll(sentence)) {
            val token = match.value.lowercase().replace('\u2019', '\'')
            if (token in forms) return match.range
        }
        return null
    }

    /**
     * 把切分块在单词内的 [start, end) 映射到例句中的字符区间。
     * 音节切分对短语会 fallback，这里只处理单词；越界或找不到都返回 null。
     */
    fun mapChunkRange(sentence: String, term: String, start: Int, end: Int): IntRange? {
        if (start < 0 || end <= start || end > term.length) return null
        val wordRange = findTargetRange(sentence, term) ?: return null
        return (wordRange.first + start)..(wordRange.first + end - 1)
    }

    private fun wordForms(base: String): Set<String> {
        val forms = mutableSetOf(base)
        // 词库里存原形、例句里是变形：play → plays/played/playing
        forms += base + "s"
        if (base.length > 2 && base.endsWith("y")) forms += base.dropLast(1) + "ies"
        if (base.endsWith("e")) {
            forms += base + "d"
            forms += base.dropLast(1) + "ing"
        } else {
            forms += base + "ed"
            forms += base + "ing"
        }
        // 词库里存变形、例句里是原形：plays → play
        if (base.length > 4 && base.endsWith("ies")) forms += base.dropLast(3) + "y"
        if (base.length > 3 && base.endsWith("es")) forms += base.dropLast(2)
        if (base.length > 2 && base.endsWith("s")) forms += base.dropLast(1)
        if (base.length > 3 && base.endsWith("ed")) forms += base.dropLast(2)
        if (base.length > 4 && base.endsWith("ing")) {
            forms += base.dropLast(3)
            forms += base.dropLast(3) + "e"
        }
        return forms
    }
}
