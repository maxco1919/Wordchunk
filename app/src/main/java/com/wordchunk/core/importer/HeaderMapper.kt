package com.wordchunk.core.importer

/**
 * 表头识别与列映射建议。
 *
 * 只认"单词 + 释义"两类关键字同时出现的情形，避免把一行普通数据误判成表头。
 * 用户仍可在导入界面手动改列，这里的建议只是默认值。
 */
object HeaderMapper {

    private val TERM_KEYS = setOf("word", "words", "term", "english", "spelling", "单词", "英文", "词")
    private val MEANING_KEYS = setOf(
        "meaning", "meanings", "definition", "translation", "释义", "中文", "翻译", "意思", "解释", "词义"
    )
    private val PHONETIC_KEYS = setOf("phonetic", "phonetics", "ipa", "pronunciation", "音标", "发音")
    private val EXAMPLE_KEYS = setOf("example", "examples", "sentence", "例句", "示例", "造句")
    private val UNIT_KEYS = setOf("unit", "units", "module", "lesson", "单元", "课", "章节", "模块")

    fun normalize(cell: String): String = cell
        .trim()
        .removePrefix("\uFEFF")
        .replace("*", "")
        .trim()
        .lowercase()

    fun looksLikeHeader(cells: List<String>): Boolean {
        val normalized = cells.map { normalize(it) }
        val hasTerm = normalized.any { it in TERM_KEYS }
        val hasMeaning = normalized.any { it in MEANING_KEYS }
        return hasTerm && hasMeaning
    }

    fun suggest(cells: List<String>): ColumnMapping {
        val normalized = cells.map { normalize(it) }
        val term = normalized.indexOfFirst { it in TERM_KEYS }.takeIf { it >= 0 } ?: 0
        val meaning = normalized.indexOfFirst { it in MEANING_KEYS }.takeIf { it >= 0 }
            ?: if (term == 0) 1 else 0
        val phonetic = normalized.indexOfFirst { it in PHONETIC_KEYS }.takeIf { it >= 0 }
        val example = normalized.indexOfFirst { it in EXAMPLE_KEYS }.takeIf { it >= 0 }
        val unit = normalized.indexOfFirst { it in UNIT_KEYS }.takeIf { it >= 0 }
        return ColumnMapping(term = term, meaning = meaning, phonetic = phonetic, example = example, unit = unit)
    }

    /** 给界面下拉框用的默认列名。 */
    fun columnLabel(index: Int, headerCells: List<String>?): String {
        val header = headerCells?.getOrNull(index)?.trim()
        if (!header.isNullOrEmpty()) return "第 ${index + 1} 列 · $header"
        return "第 ${index + 1} 列"
    }
}
