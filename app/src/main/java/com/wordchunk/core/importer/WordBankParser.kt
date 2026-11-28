package com.wordchunk.core.importer

/**
 * 词库文件解析入口。纯 Kotlin，不碰 Android API，可直接单测。
 *
 * 流程：嗅探编码 → 探测分隔符 → 判断表头 → 逐行切分 → 逐行校验。
 * 非法行不抛异常，而是带着原因出现在结果里，由界面标黄提示。
 */
object WordBankParser {

    private const val MAX_TERM_LENGTH = 45
    private const val MAX_MEANING_LENGTH = 200
    private const val MAX_COLUMNS = 8

    // \p{L} 覆盖带变音符号的拉丁字母（Türkiye、café）与非英文词条；
    // 数字、括号、省略号仍被拒绝，避免把语法句型当单词导进来
    private val TERM_SHAPE = Regex("^[\\p{L}][\\p{L}'’\\- ]{0,44}$")

    fun parse(bytes: ByteArray, fileName: String): ParseOutcome {
        val decoded = CharsetSniffer.decode(bytes)
        val lines = decoded.text.split("\r\n", "\n", "\r")

        val numbered = lines.mapIndexed { index, text -> (index + 1) to text }
            .filter { it.second.isNotBlank() && !it.second.trimStart().startsWith("#") }

        if (numbered.isEmpty()) {
            return ParseOutcome(
                rows = emptyList(),
                headerDetected = false,
                columnCount = 2,
                delimiter = ',',
                charset = decoded.charset,
                mapping = ColumnMapping()
            )
        }

        val delimiter = DelimitedLineReader.detectDelimiter(numbered.take(10).map { it.second })

        val firstCells = splitLine(numbered.first().second, delimiter)
        val headerDetected = HeaderMapper.looksLikeHeader(firstCells)

        val mapping = if (headerDetected) {
            HeaderMapper.suggest(firstCells)
        } else {
            ColumnMapping(term = 0, meaning = 1)
        }

        val dataRows = if (headerDetected) numbered.drop(1) else numbered

        val rows = dataRows.map { (lineNumber, text) ->
            val cells = splitLine(text, delimiter)
            val word = mapping.wordOf(cells)
            val reason = validate(word)
            ParsedRow(
                lineNumber = lineNumber,
                cells = cells,
                word = if (reason == null) word else null,
                skipReason = reason
            )
        }

        val columnCount = maxOf(
            firstCells.size,
            rows.maxOfOrNull { it.cells.size } ?: 0
        ).coerceIn(2, MAX_COLUMNS)

        return ParseOutcome(
            rows = rows,
            headerDetected = headerDetected,
            columnCount = columnCount,
            delimiter = delimiter,
            charset = decoded.charset,
            mapping = mapping
        )
    }

    private fun splitLine(text: String, delimiter: Char): List<String> {
        val cells = DelimitedLineReader.split(text, delimiter)
        if (cells.size >= 2) return cells
        val byWhitespace = DelimitedLineReader.splitOnWhitespace(text)
        return if (byWhitespace.size >= 2) byWhitespace else cells
    }

    private fun validate(word: ParsedWord?): String? {
        if (word == null) return "无法解析该行"
        if (word.term.isEmpty()) return "缺少单词"
        if (word.term.length > MAX_TERM_LENGTH) return "单词过长（> $MAX_TERM_LENGTH 字符）"
        if (!TERM_SHAPE.matches(word.term)) return "单词含非法字符"
        if (word.meaning.isEmpty()) return "缺少释义"
        if (word.meaning.length > MAX_MEANING_LENGTH) return "释义过长（> $MAX_MEANING_LENGTH 字符）"
        return null
    }
}
