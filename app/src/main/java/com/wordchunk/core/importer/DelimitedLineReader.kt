package com.wordchunk.core.importer

/**
 * 分隔符探测与单行切分。支持引号包裹与转义双引号（CSV 标准），
 * 也支持"单词 释义"这种用空格分隔的纯文本行。
 */
object DelimitedLineReader {

    private val CANDIDATES = listOf(',', '\t', ';', '|')

    fun detectDelimiter(lines: List<String>): Char {
        val sample = lines.asSequence().filter { it.isNotBlank() }.take(10).toList()
        if (sample.isEmpty()) return ','

        var best = ','
        var bestScore = -1
        for (candidate in CANDIDATES) {
            val hits = sample.count { it.indexOf(candidate) >= 0 }
            if (hits == 0) continue
            val total = sample.sumOf { line -> line.count { it == candidate } }
            // 先看有多少行真的被切开，再看总出现次数
            val score = hits * 100 + total
            if (score > bestScore) {
                bestScore = score
                best = candidate
            }
        }
        return best
    }

    fun split(line: String, delimiter: Char): List<String> {
        if (line.indexOf('"') < 0) {
            return line.split(delimiter).map { it.trim() }
        }
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i += 2
                        continue
                    }
                    inQuotes = !inQuotes
                }
                c == delimiter && !inQuotes -> {
                    out.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(c)
            }
            i += 1
        }
        out.add(current.toString().trim())
        return out
    }

    /**
     * 没有任何分隔符命中时（例如 "abandon 放弃"），按首个空白切开：
     * 第一段当单词，其余合并当释义。
     */
    fun splitOnWhitespace(line: String): List<String> {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return emptyList()
        val firstSpace = trimmed.indexOfFirst { it == ' ' || it == '\t' }
        if (firstSpace <= 0) return listOf(trimmed)
        val head = trimmed.substring(0, firstSpace).trim()
        var rest = trimmed.substring(firstSpace).trim()
        // 允许"单词 + 制表符对齐的音标"这类额外列，简单按空白再切一次
        val secondSpace = rest.indexOfFirst { it == '\t' }
        if (secondSpace > 0) {
            val middle = rest.substring(0, secondSpace).trim()
            val tail = rest.substring(secondSpace).trim()
            return listOf(head, middle, tail)
        }
        return listOf(head, rest)
    }
}
