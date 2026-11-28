package com.wordchunk.data.repo

import android.content.Context
import com.wordchunk.core.importer.WordBankParser
import com.wordchunk.core.settings.SettingsRepository

/**
 * 内置人教版初中词库（五册）。
 *
 * 词表来自公开开源项目 cyforkk/pep-english-words 与 wenchester8-droid/english-starry-sky
 * 整理的人教版教材词表，按教材单元切分；教材词表版权归人民教育出版社，
 * 此处仅作为个人学习用途内置，不做商业分发。
 */
class BuiltInLibrarySeeder(
    private val context: Context,
    private val importer: ImportRepository,
    private val bookRepository: WordBookRepository,
    private val settingsRepository: SettingsRepository
) {

    data class Volume(val asset: String, val bookName: String)

    val volumes: List<Volume> = listOf(
        Volume("renjiao/7a.csv", "人教版七上"),
        Volume("renjiao/7b.csv", "人教版七下"),
        Volume("renjiao/8a.csv", "人教版八上"),
        Volume("renjiao/8b.csv", "人教版八下"),
        Volume("renjiao/9.csv", "人教版九年级")
    )

    /**
     * 导入尚不存在的内置词书，返回本次新增的册数。
     * 已存在的同名词书会被跳过，所以重复调用是安全的。
     */
    suspend fun seedMissing(): Int {
        var added = 0
        for (volume in volumes) {
            if (bookRepository.findIdByName(volume.bookName) != null) continue

            val bytes = runCatching {
                context.assets.open(volume.asset).use { it.readBytes() }
            }.getOrNull() ?: continue

            val outcome = WordBankParser.parse(bytes, volume.asset)
            if (outcome.validCount == 0) continue

            importer.importBook(
                bookName = volume.bookName,
                fileName = volume.asset,
                outcome = outcome,
                mapping = outcome.mapping,
                overwriteExisting = false
            )
            added += 1
        }
        return added
    }

    /** 首次启动时只在词库完全为空时灌入，避免覆盖用户自己的增删。 */
    suspend fun seedIfEmpty(): Int =
        if (bookRepository.isLibraryEmpty()) seedMissing() else 0

    /**
     * v0.4.0 一次性回填：老用户已经导入过内置词书，seedMissing 会跳过它们。
     * 这里只按 (bookId, term) 更新 example 列，不碰释义、音标、学习状态与星标。
     */
    suspend fun upgradeExamplesIfNeeded() {
        if (settingsRepository.examplesUpgraded()) return
        for (volume in volumes) {
            val bookId = bookRepository.findIdByName(volume.bookName) ?: continue
            val bytes = runCatching {
                context.assets.open(volume.asset).use { it.readBytes() }
            }.getOrNull() ?: continue
            val outcome = WordBankParser.parse(bytes, volume.asset)
            val pairs = outcome.rows.mapNotNull { row ->
                row.word?.let { word -> word.term to word.example.orEmpty() }
            }
            if (pairs.isNotEmpty()) bookRepository.updateExamples(bookId, pairs)
        }
        settingsRepository.setExamplesUpgraded()
    }
}
