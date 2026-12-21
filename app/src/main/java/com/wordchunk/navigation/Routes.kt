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

    fun bookDetail(bookId: Long) = "book/$bookId"
    fun study(bookId: Long) = "study/$bookId"
    fun dictation(bookId: Long) = "dictation/$bookId"
    fun review(bookId: Long) = "review/$bookId"
}
