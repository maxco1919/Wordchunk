package com.wordchunk.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** 常量，避免到处写魔法数字。 */
object StudyResult {
    const val UNSEEN = 0
    const val CORRECT = 1
    const val WRONG = 2
    const val FUZZY = 3
}

/**
 * 每个词条一条学习状态，插入词条时同步创建，保证 join 查询不需要处理 null。
 */
@Entity(
    tableName = "word_states",
    foreignKeys = [
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class WordStateEntity(
    @PrimaryKey val wordId: Long,
    val isStarred: Boolean = false,
    val wrongCount: Int = 0,
    val correctCount: Int = 0,
    val streak: Int = 0,
    val lastResult: Int = StudyResult.UNSEEN,
    val lastReviewedAt: Long? = null,
    val dueAt: Long? = null,
    val dictationPass: Int = 0,
    val dictationFail: Int = 0
)
