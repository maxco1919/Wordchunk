package com.wordchunk.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 词条内容。与学习状态分表存放，删书/重置进度互不牵连。 */
@Entity(
    tableName = "words",
    foreignKeys = [
        ForeignKey(
            entity = WordBookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    // 同一本词书内单词唯一，导入去重直接依赖这个索引
    indices = [Index(value = ["bookId", "term"], unique = true)]
)
data class WordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: Long,
    val term: String,
    val phonetic: String? = null,
    val meaning: String,
    val example: String? = null,
    val orderIndex: Int = 0,
    /** 所属单元，例如 "Unit 3" / "Starter Unit 1"；无单元概念的自建词库为 null。 */
    val unit: String? = null
)
