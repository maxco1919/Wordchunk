package com.wordchunk.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.wordchunk.data.db.entity.WordBookEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WordBookDao {

    @Query("SELECT * FROM word_books ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<WordBookEntity>>

    @Query("SELECT * FROM word_books WHERE id = :id")
    suspend fun findById(id: Long): WordBookEntity?

    @Query("SELECT id FROM word_books WHERE name = :name LIMIT 1")
    suspend fun findIdByName(name: String): Long?

    @Query("SELECT COUNT(*) FROM word_books")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(book: WordBookEntity): Long

    @Query("DELETE FROM word_books WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE word_books SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)
}
