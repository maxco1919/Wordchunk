package com.wordchunk.data.model

/** 词条 + 学习状态的联合投影，界面层只用这个，不再关心表结构。 */
data class WordWithState(
    val id: Long,
    val bookId: Long,
    val term: String,
    val phonetic: String?,
    val meaning: String,
    val example: String?,
    val orderIndex: Int,
    val unit: String?,
    val isStarred: Boolean,
    val wrongCount: Int,
    val correctCount: Int,
    val streak: Int,
    val lastResult: Int,
    val dueAt: Long?
) {
    val studied: Boolean get() = lastResult != 0
}

/** 词书内的单元清单，按首次出现顺序排列。 */
data class UnitInfo(
    val unit: String,
    val firstIndex: Int,
    val wordCount: Int
)

/** 词书进度聚合结果。 */
data class BookProgress(
    val bookId: Long,
    val total: Int,
    val studied: Int,
    val wrong: Int,
    val starred: Int,
    val due: Int,
    val mastered: Int = 0
)
