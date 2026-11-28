package com.wordchunk.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 听写原始记录。保留用户真实输入，便于后续做错误模式分析。 */
@Entity(
    tableName = "dictation_records",
    foreignKeys = [
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("wordId")]
)
data class DictationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val wordId: Long,
    val bookId: Long,
    val input: String,
    val isCorrect: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)
