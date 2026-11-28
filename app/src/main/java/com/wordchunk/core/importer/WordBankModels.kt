package com.wordchunk.core.importer

/** 导入流程的数据契约。全部为纯 Kotlin 类型，不依赖 Android。 */

data class ParsedWord(
    val term: String,
    val meaning: String,
    val phonetic: String? = null,
    val example: String? = null,
    val unit: String? = null
)

/** 原始行 + 解析结果。保留 cells 供预览表格原样显示。 */
data class ParsedRow(
    val lineNumber: Int,
    val cells: List<String>,
    val word: ParsedWord?,
    val skipReason: String? = null
) {
    val valid: Boolean get() = word != null
}

/** 列角色 → 列下标的映射。null 表示该字段文件里没有。 */
data class ColumnMapping(
    val term: Int = 0,
    val meaning: Int = 1,
    val phonetic: Int? = null,
    val example: Int? = null,
    val unit: Int? = null
) {
    fun wordOf(cells: List<String>): ParsedWord? {
        val term = cells.getOrNull(term)?.trim().orEmpty()
        val meaning = cells.getOrNull(meaning)?.trim().orEmpty()
        val phonetic = phonetic?.let { cells.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
        val example = example?.let { cells.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
        val unit = unit?.let { cells.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
        return ParsedWord(
            term = term,
            meaning = meaning,
            phonetic = phonetic,
            example = example,
            unit = unit
        )
    }

    fun columnCount(): Int =
        listOfNotNull(term, meaning, phonetic, example, unit).max() + 1
}

data class ParseOutcome(
    val rows: List<ParsedRow>,
    val headerDetected: Boolean,
    val columnCount: Int,
    val delimiter: Char,
    val charset: String,
    val mapping: ColumnMapping
) {
    val validCount: Int get() = rows.count { it.valid }
    val invalidCount: Int get() = rows.size - validCount
}
