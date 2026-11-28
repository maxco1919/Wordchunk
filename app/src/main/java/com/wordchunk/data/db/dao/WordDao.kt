package com.wordchunk.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.wordchunk.data.db.entity.WordEntity
import com.wordchunk.data.db.entity.WordStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WordDao {

    /** 返回各行的 rowId，冲突（同书同词）的行返回 -1。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(words: List<WordEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStates(states: List<WordStateEntity>)

    @Query("SELECT * FROM words WHERE bookId = :bookId ORDER BY orderIndex ASC")
    fun observeWords(bookId: Long): Flow<List<WordEntity>>

    @Query("SELECT COUNT(*) FROM words WHERE bookId = :bookId")
    fun observeWordCount(bookId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM words WHERE bookId = :bookId")
    suspend fun wordCount(bookId: Long): Int

    @Query(
        "SELECT * FROM words WHERE bookId = :bookId AND (term LIKE :like OR meaning LIKE :like) " +
            "ORDER BY orderIndex ASC"
    )
    suspend fun search(bookId: Long, like: String): List<WordEntity>

    @Query(
        "UPDATE words SET meaning = :meaning, phonetic = :phonetic, example = :example " +
            "WHERE bookId = :bookId AND term = :term"
    )
    suspend fun updateContent(
        bookId: Long,
        term: String,
        meaning: String,
        phonetic: String?,
        example: String?
    )

    @Query("DELETE FROM words WHERE id = :id")
    suspend fun deleteWord(id: Long)
}
