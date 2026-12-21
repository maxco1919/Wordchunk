package com.wordchunk.data.repo

import com.wordchunk.data.db.dao.StudyDao
import com.wordchunk.data.db.dao.WordBookDao
import com.wordchunk.data.db.dao.WordDao
import com.wordchunk.data.db.entity.DailyStatEntity
import com.wordchunk.data.db.entity.DictationRecordEntity
import com.wordchunk.data.db.entity.StudyResult
import com.wordchunk.data.db.entity.WordBookEntity
import com.wordchunk.data.db.entity.WordEntity
import com.wordchunk.core.review.ReviewScheduler
import com.wordchunk.core.review.StatsCalculator
import com.wordchunk.core.review.StudyGrade
import com.wordchunk.data.model.BookProgress
import com.wordchunk.data.model.UnitInfo
import com.wordchunk.data.model.WordWithState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WordBookRepository(
    private val bookDao: WordBookDao,
    private val wordDao: WordDao,
    private val studyDao: StudyDao
) {

    fun observeBooks(): Flow<List<WordBookEntity>> = bookDao.observeAll()

    /**
     * 进度聚合。now 在订阅时取一次即可——间隔以"天"为单位，
     * 一次会话内不会因为时钟走动而需要重新计算。
     */
    fun observeProgress(): Flow<Map<Long, BookProgress>> =
        studyDao.observeProgress(System.currentTimeMillis())
            .map { list -> list.associateBy { it.bookId } }

    fun observeWords(bookId: Long): Flow<List<WordEntity>> = wordDao.observeWords(bookId)

    /** 一次性回填内置例句，只改 example 列。 */
    suspend fun updateExamples(bookId: Long, examples: List<Pair<String, String>>) =
        studyDao.updateExamples(bookId, examples)

    fun observeWordCount(bookId: Long): Flow<Int> = wordDao.observeWordCount(bookId)

    fun observeDueCount(bookId: Long): Flow<Int> =
        studyDao.observeDueCount(bookId, System.currentTimeMillis())

    fun observeReviewedSince(bookId: Long, since: Long): Flow<Int> =
        studyDao.observeReviewedSince(bookId, since)

    suspend fun findBook(bookId: Long): WordBookEntity? = bookDao.findById(bookId)

    suspend fun findIdByName(name: String): Long? = bookDao.findIdByName(name)

    /** 单元清单，供学习/听写按单元筛选。自建词库没有单元列时返回空表。 */
    suspend fun units(bookId: Long): List<UnitInfo> = studyDao.units(bookId)

    suspend fun createBook(name: String, note: String = ""): Long =
        bookDao.insert(WordBookEntity(name = name, note = note))

    suspend fun rename(bookId: Long, name: String) = bookDao.rename(bookId, name)

    suspend fun deleteBook(bookId: Long) = bookDao.deleteById(bookId)

    suspend fun search(bookId: Long, query: String): List<WordEntity> =
        wordDao.search(bookId, "%${query.trim()}%")

    suspend fun deleteWord(wordId: Long) = wordDao.deleteWord(wordId)

    suspend fun ensureStates(bookId: Long) = studyDao.ensureStates(bookId)

    suspend fun resetProgress(bookId: Long) = studyDao.resetProgress(bookId)

    suspend fun newWordCount(bookId: Long): Int = studyDao.newCount(bookId)

    /** 首次启动时灌入示例词库，避免用户面对空白页。 */
    suspend fun isLibraryEmpty(): Boolean = bookDao.count() == 0
}

class StudyRepository(private val studyDao: StudyDao) {

    /**
     * 取一批要学的词。
     *
     * [unit] 非空时只在该单元内取词。为了不把 SQL 拆成「带单元/不带单元」两套，
     * 这里统一取一个较大的候选池再在内存里过滤——词书规模在千级，代价可以忽略。
     */
    suspend fun loadStudyBatch(
        bookId: Long,
        limit: Int,
        dueFirst: Boolean,
        unit: String? = null
    ): List<WordWithState> {
        val now = System.currentTimeMillis()
        val pool = ArrayList<WordWithState>(POOL_SIZE * 2)
        if (dueFirst) pool.addAll(studyDao.dueWords(bookId, now, POOL_SIZE))
        pool.addAll(studyDao.newWords(bookId, POOL_SIZE))
        if (pool.isEmpty()) pool.addAll(studyDao.randomStudied(bookId, POOL_SIZE))

        val filtered = if (unit == null) pool else pool.filter { it.unit == unit }
        return filtered.take(limit)
    }

    suspend fun markStudy(wordId: Long, grade: StudyGrade, now: Long = System.currentTimeMillis()) {
        val state = studyDao.findState(wordId) ?: ReviewScheduler.defaultState(wordId)
        val isNew = state.lastResult == StudyResult.UNSEEN
        studyDao.upsertState(ReviewScheduler.apply(state, grade, now))
        studyDao.recordDaily(
            dayKey = StatsCalculator.dayKey(now),
            isNew = isNew,
            correct = grade == StudyGrade.KNOWN,
            wrong = grade == StudyGrade.FORGOT,
            fuzzy = grade == StudyGrade.FUZZY
        )
    }

    suspend fun markDictation(
        word: WordWithState,
        input: String,
        correct: Boolean,
        now: Long = System.currentTimeMillis()
    ) {
        val state = studyDao.findState(word.id) ?: ReviewScheduler.defaultState(word.id)
        val isNew = state.lastResult == StudyResult.UNSEEN
        studyDao.upsertState(ReviewScheduler.applyDictation(state, correct, now))
        studyDao.recordDaily(
            dayKey = StatsCalculator.dayKey(now),
            isNew = isNew,
            correct = correct,
            wrong = !correct,
            fuzzy = false
        )
        studyDao.insertRecord(
            DictationRecordEntity(
                wordId = word.id,
                bookId = word.bookId,
                input = input,
                isCorrect = correct,
                createdAt = now
            )
        )
    }

    /** 每日学习汇总，供首页今日任务、连续打卡与学习统计页观察。 */
    fun observeDaily(): Flow<List<DailyStatEntity>> = studyDao.observeDaily()

    suspend fun toggleStar(wordId: Long) {
        val state = studyDao.findState(wordId) ?: ReviewScheduler.defaultState(wordId)
        studyDao.upsertState(state.copy(isStarred = !state.isStarred))
    }

    suspend fun findWord(wordId: Long): WordWithState? = studyDao.findWord(wordId)

    suspend fun wrongWords(bookId: Long, limit: Int = 200): List<WordWithState> =
        studyDao.wrongWords(bookId, limit)

    suspend fun starredWords(bookId: Long, limit: Int = 200): List<WordWithState> =
        studyDao.starredWords(bookId, limit)

    suspend fun dueWords(bookId: Long, limit: Int = 200): List<WordWithState> =
        studyDao.dueWords(bookId, System.currentTimeMillis(), limit)

    suspend fun randomPool(bookId: Long, limit: Int, unit: String? = null): List<WordWithState> {
        val pool = studyDao.randomStudied(bookId, limit * 3)
            .ifEmpty { studyDao.randomAny(bookId, limit * 3) }
        val filtered = if (unit == null) pool else pool.filter { it.unit == unit }
        return filtered.take(limit)
    }

    /**
     * 按词表原始顺序取词，供拼读训练使用。
     * 默认上限足以覆盖教材整本书，避免一次把超大自建词库全部读进内存。
     */
    suspend fun orderedPool(
        bookId: Long,
        limit: Int = 5000,
        unit: String? = null
    ): List<WordWithState> {
        val pool = studyDao.orderedWords(bookId, limit)
        return if (unit == null) pool else pool.filter { it.unit == unit }
    }
}

/** 候选池上限：足够覆盖一本教材词书，又不会把整库读进内存。 */
private const val POOL_SIZE = 600

/** 词条默认状态常量，供界面判断"是否学过"。 */
val WordWithState.unseen: Boolean get() = lastResult == StudyResult.UNSEEN
