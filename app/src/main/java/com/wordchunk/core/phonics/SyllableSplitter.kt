package com.wordchunk.core.phonics

/**
 * "一元一辅切"音节切分器。
 *
 * 口诀：一元一辅一刀切，从后往前切。
 * 找元音 → 从词尾往前，为每个非首个元音向前借一个辅音，在该辅音前下刀 → 校验拼接完整。
 *
 * 设计原则：
 * 1. 纯 Kotlin、无 Android 依赖，可以直接在 JVM 单测里跑（本机没有 Android SDK，这是唯一的验证途径）。
 * 2. 只做"字母层面"的切分，不承诺与音标逐音节对齐；无法可靠处理时返回 fallback，不硬猜。
 * 3. 所有可调参数在 [PhonicsRuleSet] 里，算法本身不写死字母表。
 */
object SyllableSplitter {

    /** 超过这个长度不再尝试切分，直接整块返回。 */
    private const val MAX_LENGTH = 45

    private data class Nucleus(val start: Int, val endExclusive: Int)

    fun split(raw: String): SplitResult {
        val word = raw.trim().lowercase()
        if (word.isEmpty()) return single(word, fallback = false)
        if (word.length > MAX_LENGTH) return single(word, fallback = true)
        if (word.any { it !in 'a'..'z' }) return single(word, fallback = true)

        val cleStart = cleSuffixStart(word)
        var nuclei = findNuclei(word)
        if (cleStart == null) nuclei = dropSilentFinalE(word, nuclei)
        if (nuclei.size <= 1) return single(word, fallback = false)

        val cuts = sortedSetOf<Int>()
        if (cleStart != null) cuts.add(cleStart)

        for (idx in nuclei.indices.reversed()) {
            val nucleus = nuclei[idx]
            if (cleStart != null && nucleus.start >= cleStart) continue
            if (idx == 0) continue

            val before = nucleus.start - 1
            if (before < 0) continue

            // 前一个元音核（含 r 音节）一直延伸到 before，说明中间没有可借的辅音，
            // 例如 area = ar|ea、create 的相邻元音，切点直接落在后一个元音处。
            if (before < nuclei[idx - 1].endExclusive) {
                cuts.add(nucleus.start)
                continue
            }

            // 两个元音直接相邻，没有辅音可借，切点落在后一个元音处
            if (word[before] in PhonicsRuleSet.VOWEL_LETTERS) {
                cuts.add(nucleus.start)
                continue
            }

            var runStart = before
            when {
                before - 2 >= 0 && word.substring(before - 2, before + 1) in PhonicsRuleSet.CONSONANT_TRIGRAPHS ->
                    runStart = before - 2
                before - 1 >= 0 && word.substring(before - 1, before + 1) in PhonicsRuleSet.CONSONANT_DIGRAPHS ->
                    runStart = before - 1
            }

            val unit = word.substring(runStart, before + 1)
            if (unit in PhonicsRuleSet.CLOSING_UNITS) {
                // ck / x 收束前一个音节：chick-en、box-er
                cuts.add(before + 1)
            } else {
                cuts.add(runStart)
            }
        }

        return buildResult(word, cuts)
    }

    /**
     * -Cle 结尾（apple / table / little）单独成末音节：
     * 末音节从"辅音 + le"处开始，剩余部分继续按常规规则切。
     * 返回末音节起始下标，不适用时返回 null。
     */
    private fun cleSuffixStart(word: String): Int? {
        val n = word.length
        if (n < 4) return null
        if (!word.endsWith("le")) return null
        val consonant = word[n - 3]
        if (consonant !in 'a'..'z') return null
        if (consonant in PhonicsRuleSet.VOWEL_LETTERS) return null
        if (consonant == 'l') return null
        val start = n - 3
        return if (start >= 1) start else null
    }

    private fun findNuclei(word: String): List<Nucleus> {
        val out = mutableListOf<Nucleus>()
        var i = 0
        while (i < word.length) {
            val c = word[i]
            if (c in PhonicsRuleSet.VOWEL_LETTERS) {
                if (i + 1 < word.length) {
                    val pair = word.substring(i, i + 2)
                    if (pair in PhonicsRuleSet.VOWEL_DIGRAPHS || pair in PhonicsRuleSet.R_CONTROLLED) {
                        out.add(Nucleus(i, i + 2))
                        i += 2
                        continue
                    }
                }
                out.add(Nucleus(i, i + 1))
                i += 1
                continue
            }
            if (c == 'y' && isVowelY(word, i)) {
                out.add(Nucleus(i, i + 1))
                i += 1
                continue
            }
            i += 1
        }
        return out
    }

    /** y 在词尾、或整词没有别的元音字母时当元音（happy 的 y、gym 的 y）。 */
    private fun isVowelY(word: String, index: Int): Boolean {
        if (index == word.length - 1) return true
        return word.none { it in PhonicsRuleSet.VOWEL_LETTERS }
    }

    /** 词尾不发音的 e 不构成音节（cake / nose），否则 sile 之类会被多切一刀。 */
    private fun dropSilentFinalE(word: String, nuclei: List<Nucleus>): List<Nucleus> {
        if (word.length <= 3) return nuclei
        if (!word.endsWith("e")) return nuclei
        val last = nuclei.lastOrNull() ?: return nuclei
        if (last.start != word.length - 1) return nuclei
        if (word[word.length - 2] in PhonicsRuleSet.VOWEL_LETTERS) return nuclei
        return nuclei.dropLast(1)
    }

    private fun buildResult(word: String, rawCuts: Set<Int>): SplitResult {
        val cuts = rawCuts.filter { it in 1 until word.length }.distinct().sorted()
        if (cuts.isEmpty()) return single(word, fallback = false)

        val boundaries = IntArray(cuts.size + 2)
        boundaries[0] = 0
        for (i in cuts.indices) boundaries[i + 1] = cuts[i]
        boundaries[cuts.size + 1] = word.length

        val chunks = ArrayList<SyllableChunk>(cuts.size + 1)
        for (i in 0 until boundaries.size - 1) {
            val start = boundaries[i]
            val end = boundaries[i + 1]
            if (end <= start) return single(word, fallback = true)
            chunks.add(SyllableChunk(word.substring(start, end), start, end))
        }

        // 自检：切完必须拼得回去，否则宁可整块返回
        if (chunks.joinToString(separator = "") { it.text } != word) {
            return single(word, fallback = true)
        }
        return SplitResult(word, chunks, cuts.toSet(), fallback = false)
    }

    private fun single(word: String, fallback: Boolean): SplitResult = SplitResult(
        word = word,
        chunks = if (word.isEmpty()) emptyList() else listOf(SyllableChunk(word, 0, word.length)),
        cutPositions = emptySet(),
        fallback = fallback
    )
}
