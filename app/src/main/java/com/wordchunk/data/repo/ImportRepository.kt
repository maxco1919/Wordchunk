package com.wordchunk.data.repo

import com.wordchunk.core.importer.ColumnMapping
import com.wordchunk.core.importer.ParseOutcome
import com.wordchunk.data.db.dao.StudyDao
import com.wordchunk.data.db.dao.WordBookDao
import com.wordchunk.data.db.dao.WordDao
import com.wordchunk.data.db.entity.WordBookEntity
import com.wordchunk.data.db.entity.WordEntity

data class ImportSummary(
    val bookId: Long,
    val inserted: Int,
    val updated: Int,
    val merged: Int,
    val skipped: Int,
    val skipReasons: List<String>
)

/**
 * 把解析结果落库。
 *
 * 唯一索引 (bookId, term) 承担去重；insertAll 返回 -1 的行即为冲突行，
 * 按用户选择"跳过"或"覆盖释义"。最后一定会调 ensureStates 补齐状态表，
 * 因此中途失败也不会留下查不出来的孤儿词条。
 */
class ImportRepository(
    private val bookDao: WordBookDao,
    private val wordDao: WordDao,
    private val studyDao: StudyDao
) {

    suspend fun importBook(
        bookName: String,
        fileName: String,
        outcome: ParseOutcome,
        mapping: ColumnMapping,
        overwriteExisting: Boolean
    ): ImportSummary {
        val trimmedName = bookName.trim().ifEmpty { "未命名词库" }

        var bookId = bookDao.findIdByName(trimmedName) ?: -1L
        if (bookId <= 0) {
            bookId = bookDao.insert(WordBookEntity(name = trimmedName, sourceName = fileName))
            if (bookId <= 0) {
                bookId = bookDao.findIdByName(trimmedName) ?: return ImportSummary(
                    bookId = -1L,
                    inserted = 0,
                    updated = 0,
                    merged = 0,
                    skipped = outcome.rows.size,
                    skipReasons = listOf("无法创建词书，名称可能已被占用")
                )
            }
        }

        val existingCount = wordDao.wordCount(bookId)
        val seen = HashSet<String>()
        val entities = ArrayList<WordEntity>()
        val reasons = ArrayList<String>()
        var skipped = outcome.invalidCount

        outcome.rows.forEach { row ->
            val word = row.word
            if (word == null) {
                row.skipReason?.let { reasons.add("第 ${row.lineNumber} 行：$it") }
                return@forEach
            }
            val mapped = mapping.wordOf(row.cells) ?: word
            val key = mapped.term.lowercase()
            if (!seen.add(key)) {
                skipped += 1
                reasons.add("第 ${row.lineNumber} 行：文件内重复单词 ${mapped.term}")
                return@forEach
            }
            entities.add(
                WordEntity(
                    bookId = bookId,
                    term = mapped.term,
                    phonetic = mapped.phonetic,
                    meaning = mapped.meaning,
                    example = mapped.example,
                    orderIndex = existingCount + entities.size,
                    unit = mapped.unit
                )
            )
        }

        if (entities.isEmpty()) {
            return ImportSummary(
                bookId = bookId,
                inserted = 0,
                updated = 0,
                merged = 0,
                skipped = skipped,
                skipReasons = reasons.take(5)
            )
        }

        val rowIds = wordDao.insertAll(entities)
        var inserted = 0
        var merged = 0
        var updated = 0

        rowIds.forEachIndexed { index, rowId ->
            if (rowId > 0) {
                inserted += 1
            } else {
                merged += 1
                if (overwriteExisting) {
                    val entity = entities[index]
                    wordDao.updateContent(
                        bookId = bookId,
                        term = entity.term,
                        meaning = entity.meaning,
                        phonetic = entity.phonetic,
                        example = entity.example
                    )
                    updated += 1
                }
            }
        }

        studyDao.ensureStates(bookId)

        return ImportSummary(
            bookId = bookId,
            inserted = inserted,
            updated = updated,
            merged = merged,
            skipped = skipped,
            skipReasons = reasons.take(5)
        )
    }
}
