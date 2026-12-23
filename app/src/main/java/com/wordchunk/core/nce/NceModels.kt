package com.wordchunk.core.nce

/** 新概念英语学习模块的课程数据模型，全部为纯 Kotlin 类型，可在 JVM 上单测。 */

data class NceWord(
    val term: String,
    val phonetic: String,
    val meaning: String
)

data class NceSentence(
    val en: String,
    val zh: String
)

data class NceBookMeta(
    val id: String,
    val title: String,
    val englishTitle: String,
    val chineseTitle: String,
    val unitCount: Int
)

data class NceUnit(
    val id: String,
    val bookId: String,
    val index: Int,
    val label: String,
    val title: String,
    val words: List<NceWord> = emptyList(),
    val sentences: List<NceSentence> = emptyList()
)

data class NceBook(
    val meta: NceBookMeta,
    val units: List<NceUnit>
)
