package com.wordchunk.core.nce

/**
 * 解析内置课程文本（assets/nce 目录下的 books.txt 与 nceN.txt）。
 *
 * 格式：
 * - books.txt：`BOOK \t id \t 中文名 \t 英文名 \t 副标题 \t 单元数`
 * - nceN.txt：`BOOK ...` 头 + 每个单元 `U \t 序号 \t Lesson 标签 \t 标题`，
 *   随后若干 `W \t 单词 \t 音标 \t 释义` 与 `S \t 英文 \t 中文`。
 *
 * 用行式 TSV 而不是 JSON，是为了不引入额外序列化依赖，解析器也能直接在 JVM 单测里验证。
 */
object NceCatalogParser {

    private const val SEP = "\t"

    fun parseMeta(text: String): List<NceBookMeta> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("BOOK$SEP") }
            .mapNotNull { line ->
                val parts = line.split(SEP)
                if (parts.size < 6) return@mapNotNull null
                NceBookMeta(
                    id = parts[1].trim(),
                    title = parts[2].trim(),
                    englishTitle = parts[3].trim(),
                    chineseTitle = parts[4].trim(),
                    unitCount = parts[5].trim().toIntOrNull() ?: 0
                )
            }
            .toList()

    fun parseBook(meta: NceBookMeta, text: String): NceBook {
        val units = mutableListOf<NceUnit>()
        var current: Builder? = null

        fun flush() {
            val builder = current ?: return
            units += NceUnit(
                id = "${meta.id}-${builder.index}",
                bookId = meta.id,
                index = builder.index,
                label = builder.label,
                title = builder.title,
                words = builder.words.toList(),
                sentences = builder.sentences.toList()
            )
        }

        text.lineSequence().map { it.trimEnd('\r') }.forEach { raw ->
            if (raw.isBlank()) return@forEach
            val parts = raw.split(SEP)
            when (parts[0]) {
                "U" -> {
                    if (parts.size < 4) return@forEach
                    flush()
                    val index = parts[1].trim().toIntOrNull() ?: return@forEach
                    current = Builder(index, parts[2].trim(), parts[3].trim())
                }
                "W" -> {
                    val builder = current ?: return@forEach
                    if (parts.size < 4) return@forEach
                    val term = parts[1].trim()
                    if (term.isEmpty()) return@forEach
                    builder.words += NceWord(term, parts[2].trim(), parts[3].trim())
                }
                "S" -> {
                    val builder = current ?: return@forEach
                    if (parts.size < 3) return@forEach
                    val en = parts[1].trim()
                    val zh = parts[2].trim()
                    if (en.isNotEmpty() && zh.isNotEmpty()) {
                        builder.sentences += NceSentence(en, zh)
                    }
                }
            }
        }
        flush()
        return NceBook(meta, units.sortedBy { it.index })
    }

    private class Builder(val index: Int, val label: String, val title: String) {
        val words = mutableListOf<NceWord>()
        val sentences = mutableListOf<NceSentence>()
    }
}
