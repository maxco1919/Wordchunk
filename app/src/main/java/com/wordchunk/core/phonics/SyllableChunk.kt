package com.wordchunk.core.phonics

/**
 * 一个切好的音节块。[start]/[end] 是在规范化单词中的下标区间（左闭右开）。
 */
data class SyllableChunk(
    val text: String,
    val start: Int,
    val end: Int
)

/**
 * 切分结果。
 *
 * [cutPositions] 是"允许下刀"的字符间隙集合（值为切点右侧字符的下标），
 * 拼读练习的判分完全以它为准，UI 不应自行推导。
 */
data class SplitResult(
    val word: String,
    val chunks: List<SyllableChunk>,
    val cutPositions: Set<Int>,
    val fallback: Boolean
) {
    val syllableCount: Int get() = chunks.size

    /** 拼回去必须与原文完全一致，这是切分器的自检条件。 */
    fun joined(): String = chunks.joinToString(separator = "") { it.text }
}

/**
 * "一元一辅切"用到的字母组合表。
 *
 * 维护说明：这些集合是规则的全部可调参数，新增特例优先改这里，
 * 而不是在算法里加 if。改完请同步 docs/phonics-rules.md 与单测。
 */
object PhonicsRuleSet {

    val VOWEL_LETTERS: Set<Char> = setOf('a', 'e', 'i', 'o', 'u')

    /** 两个字母只发一个元音的常见组合，算一个元音核。 */
    val VOWEL_DIGRAPHS: Set<String> = setOf(
        "ai", "ay", "au", "aw",
        "ea", "ee", "ei", "eu", "ew",
        "ie", "io", "iu",
        "oa", "oe", "oi", "oo", "ou", "ow", "oy",
        "ue", "ui", "ua", "uo", "eo"
    )

    /** 元音 + r 构成 r 音节，整体算一个核。 */
    val R_CONTROLLED: Set<String> = setOf("ar", "er", "ir", "or", "ur")

    /** 双字母辅音组合，切分时不可拆开。 */
    val CONSONANT_DIGRAPHS: Set<String> = setOf(
        "sh", "ch", "th", "ph", "wh", "ck", "ng", "gh", "qu"
    )

    /** 三字母辅音连缀，同样整体搬运。 */
    val CONSONANT_TRIGRAPHS: Set<String> = setOf(
        "str", "spr", "scr", "spl", "shr", "thr", "sch"
    )

    /** "ck" 与 "x" 收束前一个音节，切点落在它们之后。 */
    val CLOSING_UNITS: Set<String> = setOf("ck", "x")
}
