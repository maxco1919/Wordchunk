package com.wordchunk.navigation

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val IMPORT = "import"
    const val SETTINGS = "settings"
    const val STATS = "stats"

    const val BOOK_DETAIL = "book/{bookId}"
    const val STUDY = "study/{bookId}"
    const val DICTATION = "dictation/{bookId}"
    const val REVIEW = "review/{bookId}"

    const val NCE_HOME = "nce/home"
    const val NCE_BOOK = "nce/book/{bookId}"
    const val NCE_LESSON = "nce/lesson/{bookId}/{unitIndex}"

    fun bookDetail(bookId: Long) = "book/$bookId"
    fun study(bookId: Long) = "study/$bookId"
    fun dictation(bookId: Long) = "dictation/$bookId"
    fun review(bookId: Long) = "review/$bookId"
    fun nceBook(bookId: String) = "nce/book/$bookId"
    fun nceLesson(bookId: String, unitIndex: Int) = "nce/lesson/$bookId/$unitIndex"
}
