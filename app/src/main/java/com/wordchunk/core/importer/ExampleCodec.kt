package com.wordchunk.core.importer

/**
 * 例句的单元格编码。
 *
 * 内置词库每条例句存成 `⟦英文⟧⟦中文⟧`，一条单词最多两句（课本句 + 中考句）。
 * 用户自建词库的 example 列是普通文本，decode 会当成一条英文例句，保持兼容。
 * 选 ⟦/⟧ 而不是 CSV 分隔符候选或控制字符：不影响分隔符探测，也不会被 trim() 吞掉。
 */
data class ExampleSentence(
    val en: String,
    val zh: String,
    val source: Source
) {
    enum class Source { TB, ZK, CUSTOM }
}

object ExampleCodec {

    private const val OPEN = '\u27e6'
    private const val CLOSE = '\u27e7'
    private val PAIR = Regex("$OPEN([^$OPEN$CLOSE]*)$CLOSE$OPEN([^$OPEN$CLOSE]*)$CLOSE")

    /** 生成单元格文本；没有任何英文例句时返回 null。 */
    fun encode(items: List<Pair<String, String>>): String? {
        val body = items.filter { it.first.isNotBlank() }
            .joinToString("") { "$OPEN${it.first.trim()}$CLOSE$OPEN${it.second.trim()}$CLOSE" }
        return body.ifEmpty { null }
    }

    /** 解析单元格：结构化编码得到 0..2 条，普通文本得到 1 条 CUSTOM。 */
    fun decode(raw: String?): List<ExampleSentence> {
        if (raw.isNullOrBlank()) return emptyList()
        val matches = PAIR.findAll(raw).toList()
        if (matches.isEmpty()) {
            return listOf(ExampleSentence(raw.trim(), "", ExampleSentence.Source.CUSTOM))
        }
        return matches.mapIndexed { index, match ->
            ExampleSentence(
                en = match.groupValues[1],
                zh = match.groupValues[2],
                source = if (index == 0) ExampleSentence.Source.TB else ExampleSentence.Source.ZK
            )
        }
    }
}
