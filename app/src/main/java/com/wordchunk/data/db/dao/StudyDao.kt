package com.wordchunk.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.wordchunk.data.db.entity.DailyStatEntity
import com.wordchunk.data.db.entity.DictationRecordEntity
import com.wordchunk.data.db.entity.WordStateEntity
import com.wordchunk.data.model.BookProgress
import com.wordchunk.data.model.UnitInfo
import com.wordchunk.data.model.WordWithState
import kotlinx.coroutines.flow.Flow

/**
 * 学习状态相关查询。
 *
 * 注意：所有 join 都写 INNER JOIN，因为"插入词条时同步插入 state"是本项目的硬约定，
 * 这样查询结果不会出现 null 列，Room 也不需要类型转换器。
 * SQL 一律内联，不用常量拼接——注解参数必须是编译期常量，内联最稳。
 */
@Dao
interface StudyDao {

    @Query(
        "SELECT w.id AS id, w.bookId AS bookId, w.term AS term, w.phonetic AS phonetic, " +
            "w.meaning AS meaning, w.example AS example, w.orderIndex AS orderIndex, w.unit AS unit, " +
            "s.isStarred AS isStarred, s.wrongCount AS wrongCount, s.correctCount AS correctCount, " +
            "s.streak AS streak, s.lastResult AS lastResult, s.dueAt AS dueAt " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id " +
            "WHERE w.bookId = :bookId AND s.lastResult = 0 ORDER BY w.orderIndex ASC LIMIT :limit"
    )
    suspend fun newWords(bookId: Long, limit: Int): List<WordWithState>

    @Query(
        "SELECT w.id AS id, w.bookId AS bookId, w.term AS term, w.phonetic AS phonetic, " +
            "w.meaning AS meaning, w.example AS example, w.orderIndex AS orderIndex, w.unit AS unit, " +
            "s.isStarred AS isStarred, s.wrongCount AS wrongCount, s.correctCount AS correctCount, " +
            "s.streak AS streak, s.lastResult AS lastResult, s.dueAt AS dueAt " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id " +
            "WHERE w.bookId = :bookId AND s.dueAt IS NOT NULL AND s.dueAt <= :now " +
            "ORDER BY s.dueAt ASC LIMIT :limit"
    )
    suspend fun dueWords(bookId: Long, now: Long, limit: Int): List<WordWithState>

    @Query(
        "SELECT w.id AS id, w.bookId AS bookId, w.term AS term, w.phonetic AS phonetic, " +
            "w.meaning AS meaning, w.example AS example, w.orderIndex AS orderIndex, w.unit AS unit, " +
            "s.isStarred AS isStarred, s.wrongCount AS wrongCount, s.correctCount AS correctCount, " +
            "s.streak AS streak, s.lastResult AS lastResult, s.dueAt AS dueAt " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id " +
            "WHERE w.bookId = :bookId AND s.wrongCount > 0 " +
            "ORDER BY s.wrongCount DESC, w.orderIndex ASC LIMIT :limit"
    )
    suspend fun wrongWords(bookId: Long, limit: Int): List<WordWithState>

    @Query(
        "SELECT w.id AS id, w.bookId AS bookId, w.term AS term, w.phonetic AS phonetic, " +
            "w.meaning AS meaning, w.example AS example, w.orderIndex AS orderIndex, w.unit AS unit, " +
            "s.isStarred AS isStarred, s.wrongCount AS wrongCount, s.correctCount AS correctCount, " +
            "s.streak AS streak, s.lastResult AS lastResult, s.dueAt AS dueAt " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id " +
            "WHERE w.bookId = :bookId AND s.isStarred = 1 ORDER BY w.orderIndex ASC LIMIT :limit"
    )
    suspend fun starredWords(bookId: Long, limit: Int): List<WordWithState>

    @Query(
        "SELECT w.id AS id, w.bookId AS bookId, w.term AS term, w.phonetic AS phonetic, " +
            "w.meaning AS meaning, w.example AS example, w.orderIndex AS orderIndex, w.unit AS unit, " +
            "s.isStarred AS isStarred, s.wrongCount AS wrongCount, s.correctCount AS correctCount, " +
            "s.streak AS streak, s.lastResult AS lastResult, s.dueAt AS dueAt " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id " +
            "WHERE w.bookId = :bookId AND s.lastResult <> 0 ORDER BY RANDOM() LIMIT :limit"
    )
    suspend fun randomStudied(bookId: Long, limit: Int): List<WordWithState>

    @Query(
        "SELECT w.id AS id, w.bookId AS bookId, w.term AS term, w.phonetic AS phonetic, " +
            "w.meaning AS meaning, w.example AS example, w.orderIndex AS orderIndex, w.unit AS unit, " +
            "s.isStarred AS isStarred, s.wrongCount AS wrongCount, s.correctCount AS correctCount, " +
            "s.streak AS streak, s.lastResult AS lastResult, s.dueAt AS dueAt " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id " +
            "WHERE w.bookId = :bookId ORDER BY RANDOM() LIMIT :limit"
    )
    suspend fun randomAny(bookId: Long, limit: Int): List<WordWithState>

    /** 词书原始顺序（导入时的 orderIndex），供拼读训练逐词顺序练习。 */
    @Query(
        "SELECT w.id AS id, w.bookId AS bookId, w.term AS term, w.phonetic AS phonetic, " +
            "w.meaning AS meaning, w.example AS example, w.orderIndex AS orderIndex, w.unit AS unit, " +
            "s.isStarred AS isStarred, s.wrongCount AS wrongCount, s.correctCount AS correctCount, " +
            "s.streak AS streak, s.lastResult AS lastResult, s.dueAt AS dueAt " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id " +
            "WHERE w.bookId = :bookId ORDER BY w.orderIndex ASC LIMIT :limit"
    )
    suspend fun orderedWords(bookId: Long, limit: Int): List<WordWithState>

    @Query(
        "SELECT w.id AS id, w.bookId AS bookId, w.term AS term, w.phonetic AS phonetic, " +
            "w.meaning AS meaning, w.example AS example, w.orderIndex AS orderIndex, w.unit AS unit, " +
            "s.isStarred AS isStarred, s.wrongCount AS wrongCount, s.correctCount AS correctCount, " +
            "s.streak AS streak, s.lastResult AS lastResult, s.dueAt AS dueAt " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id WHERE w.id = :wordId"
    )
    suspend fun findWord(wordId: Long): WordWithState?

    @Query("SELECT * FROM word_states WHERE wordId = :wordId")
    suspend fun findState(wordId: Long): WordStateEntity?

    /** 单元清单：按单元在词书中首次出现的顺序返回，附带词数。 */
    @Query(
        "SELECT unit AS unit, MIN(orderIndex) AS firstIndex, COUNT(*) AS wordCount " +
            "FROM words WHERE bookId = :bookId AND unit IS NOT NULL " +
            "GROUP BY unit ORDER BY firstIndex ASC"
    )
    suspend fun units(bookId: Long): List<UnitInfo>

    /**
     * 兜底补齐：给本词书里还没有状态的词条插入默认状态。
     * 导入后调用一次即可自愈，即使中途中断也不会出现"词存在但查不出来"的情况。
     */
    @Query(
        "INSERT OR IGNORE INTO word_states " +
            "(wordId, isStarred, wrongCount, correctCount, streak, lastResult, lastReviewedAt, dueAt, dictationPass, dictationFail) " +
            "SELECT id, 0, 0, 0, 0, 0, NULL, NULL, 0, 0 FROM words WHERE bookId = :bookId"
    )
    suspend fun ensureStates(bookId: Long)

    @Upsert
    suspend fun upsertState(state: WordStateEntity)

    @Query("UPDATE words SET example = :example WHERE bookId = :bookId AND term = :term")
    suspend fun updateExample(bookId: Long, term: String, example: String)

    /** 一次性回填内置例句：在一个事务里完成，中途失败整体回滚。 */
    @Transaction
    suspend fun updateExamples(bookId: Long, examples: List<Pair<String, String>>) {
        examples.forEach { (term, example) -> updateExample(bookId, term, example) }
    }

    @Query(
        "SELECT COUNT(*) FROM word_states s INNER JOIN words w ON w.id = s.wordId " +
            "WHERE w.bookId = :bookId AND s.lastResult = 0"
    )
    suspend fun newCount(bookId: Long): Int

    @Query(
        "SELECT COUNT(*) FROM word_states s INNER JOIN words w ON w.id = s.wordId " +
            "WHERE w.bookId = :bookId AND s.dueAt IS NOT NULL AND s.dueAt <= :now"
    )
    fun observeDueCount(bookId: Long, now: Long): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM word_states s INNER JOIN words w ON w.id = s.wordId " +
            "WHERE w.bookId = :bookId AND s.lastReviewedAt >= :since"
    )
    fun observeReviewedSince(bookId: Long, since: Long): Flow<Int>

    @Query(
        "SELECT w.bookId AS bookId, COUNT(w.id) AS total, " +
            "COALESCE(SUM(CASE WHEN s.lastResult <> 0 THEN 1 ELSE 0 END), 0) AS studied, " +
            "COALESCE(SUM(CASE WHEN s.wrongCount > 0 THEN 1 ELSE 0 END), 0) AS wrong, " +
            "COALESCE(SUM(CASE WHEN s.isStarred = 1 THEN 1 ELSE 0 END), 0) AS starred, " +
            "COALESCE(SUM(CASE WHEN s.dueAt IS NOT NULL AND s.dueAt <= :now THEN 1 ELSE 0 END), 0) AS due, " +
            "COALESCE(SUM(CASE WHEN s.streak >= 3 THEN 1 ELSE 0 END), 0) AS mastered " +
            "FROM words w INNER JOIN word_states s ON s.wordId = w.id GROUP BY w.bookId"
    )
    fun observeProgress(now: Long): Flow<List<BookProgress>>

    @Query("SELECT * FROM daily_stats WHERE dayKey = :dayKey LIMIT 1")
    suspend fun findDaily(dayKey: String): DailyStatEntity?

    @Query("SELECT * FROM daily_stats ORDER BY dayKey DESC LIMIT 400")
    fun observeDaily(): Flow<List<DailyStatEntity>>

    @Upsert
    suspend fun upsertDaily(stat: DailyStatEntity)

    /**
     * 累加某天的学习记录。
     *
     * 不用 SQLite 的 UPSERT 语法（Android 8 自带的 SQLite 版本不支持），
     * 改为事务内「读-改-写」，在 minSdk 26 上也能稳定工作。
     */
    @Transaction
    suspend fun recordDaily(
        dayKey: String,
        isNew: Boolean,
        correct: Boolean,
        wrong: Boolean,
        fuzzy: Boolean
    ) {
        val existing = findDaily(dayKey) ?: DailyStatEntity(dayKey = dayKey)
        upsertDaily(
            existing.copy(
                reviewedCount = existing.reviewedCount + 1,
                newCount = existing.newCount + if (isNew) 1 else 0,
                correctCount = existing.correctCount + if (correct) 1 else 0,
                wrongCount = existing.wrongCount + if (wrong) 1 else 0,
                fuzzyCount = existing.fuzzyCount + if (fuzzy) 1 else 0
            )
        )
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: DictationRecordEntity): Long

    @Query("SELECT * FROM dictation_records WHERE bookId = :bookId ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recentRecords(bookId: Long, limit: Int): List<DictationRecordEntity>

    @Query(
        "UPDATE word_states SET isStarred = 0, wrongCount = 0, correctCount = 0, streak = 0, " +
            "lastResult = 0, lastReviewedAt = NULL, dueAt = NULL, dictationPass = 0, dictationFail = 0 " +
            "WHERE wordId IN (SELECT id FROM words WHERE bookId = :bookId)"
    )
    suspend fun resetProgress(bookId: Long)
}
