package com.wordchunk.data.repo

import android.content.Context
import com.wordchunk.core.nce.NceBook
import com.wordchunk.core.nce.NceBookMeta
import com.wordchunk.core.nce.NceCatalogParser
import com.wordchunk.core.nce.NceUnit

/** 读取 assets/nce 下的内置新概念英语课程数据，解析结果按册缓存。 */
class NceRepository(context: Context) {

    private val assets = context.applicationContext.assets
    private var metaCache: List<NceBookMeta>? = null
    private val bookCache = mutableMapOf<String, NceBook>()

    @Synchronized
    fun catalog(): List<NceBookMeta> {
        metaCache?.let { return it }
        val parsed = NceCatalogParser.parseMeta(readAsset("nce/books.txt"))
        metaCache = parsed
        return parsed
    }

    @Synchronized
    fun book(bookId: String): NceBook? {
        bookCache[bookId]?.let { return it }
        val meta = catalog().firstOrNull { it.id == bookId } ?: return null
        val book = NceCatalogParser.parseBook(meta, readAsset("nce/$bookId.txt"))
        bookCache[bookId] = book
        return book
    }

    fun unit(bookId: String, unitIndex: Int): NceUnit? =
        book(bookId)?.units?.firstOrNull { it.index == unitIndex }

    fun unitById(unitId: String): NceUnit? {
        val bookId = unitId.substringBeforeLast('-', "")
        val index = unitId.substringAfterLast('-', "").toIntOrNull() ?: return null
        if (bookId.isEmpty()) return null
        return unit(bookId, index)
    }

    private fun readAsset(path: String): String =
        assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
}
