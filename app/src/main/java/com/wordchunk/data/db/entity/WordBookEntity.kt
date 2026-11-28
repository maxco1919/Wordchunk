package com.wordchunk.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 词书（一次导入 = 一本词书）。 */
@Entity(
    tableName = "word_books",
    indices = [Index(value = ["name"], unique = true)]
)
data class WordBookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val note: String = "",
    val sourceName: String? = null,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
