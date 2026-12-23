package com.wordchunk.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.wordchunk.ui.screen.dictation.DictationScreen
import com.wordchunk.ui.screen.home.HomeScreen
import com.wordchunk.ui.screen.importword.ImportScreen
import com.wordchunk.ui.screen.library.BookDetailScreen
import com.wordchunk.ui.screen.library.LibraryScreen
import com.wordchunk.ui.screen.nce.NceBookScreen
import com.wordchunk.ui.screen.nce.NceHomeScreen
import com.wordchunk.ui.screen.nce.NceLessonScreen
import com.wordchunk.ui.screen.review.ReviewScreen
import com.wordchunk.ui.screen.settings.SettingsScreen
import com.wordchunk.ui.screen.stats.StatsScreen
import com.wordchunk.ui.screen.study.StudyScreen

@Composable
fun AppNavHost() {
    val nav = rememberNavController()

    NavHost(navController = nav, startDestination = Routes.HOME) {

        composable(Routes.HOME) {
            HomeScreen(
                onOpenLibrary = { nav.navigate(Routes.LIBRARY) },
                onOpenImport = { nav.navigate(Routes.IMPORT) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenStudy = { nav.navigate(Routes.study(it)) },
                onOpenDictation = { nav.navigate(Routes.dictation(it)) },
                onOpenReview = { nav.navigate(Routes.review(it)) },
                onOpenStats = { nav.navigate(Routes.STATS) },
                onOpenNce = { nav.navigate(Routes.NCE_HOME) }
            )
        }

        composable(Routes.LIBRARY) {
            LibraryScreen(
                onBack = { nav.popBackStack() },
                onOpenBook = { nav.navigate(Routes.bookDetail(it)) },
                onOpenImport = { nav.navigate(Routes.IMPORT) }
            )
        }

        composable(Routes.BOOK_DETAIL) { entry ->
            BookDetailScreen(
                bookId = entry.bookId(),
                onBack = { nav.popBackStack() }
            )
        }

        composable(Routes.IMPORT) {
            ImportScreen(
                onBack = { nav.popBackStack() },
                onImported = { bookId ->
                    nav.popBackStack()
                    nav.navigate(Routes.bookDetail(bookId))
                }
            )
        }

        composable(Routes.STUDY) { entry ->
            StudyScreen(bookId = entry.bookId(), onBack = { nav.popBackStack() })
        }

        composable(Routes.DICTATION) { entry ->
            DictationScreen(bookId = entry.bookId(), onBack = { nav.popBackStack() })
        }

        composable(Routes.REVIEW) { entry ->
            ReviewScreen(bookId = entry.bookId(), onBack = { nav.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { nav.popBackStack() })
        }

        composable(Routes.STATS) {
            StatsScreen(onBack = { nav.popBackStack() })
        }

        composable(Routes.NCE_HOME) {
            NceHomeScreen(
                onBackToWordChunk = { nav.popBackStack() },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenBook = { nav.navigate(Routes.nceBook(it)) },
                onOpenLesson = { bookId, unitIndex -> nav.navigate(Routes.nceLesson(bookId, unitIndex)) }
            )
        }

        composable(Routes.NCE_BOOK) { entry ->
            NceBookScreen(
                bookId = entry.stringArg("bookId"),
                onBack = { nav.popBackStack() },
                onOpenLesson = { bookId, unitIndex -> nav.navigate(Routes.nceLesson(bookId, unitIndex)) }
            )
        }

        composable(Routes.NCE_LESSON) { entry ->
            NceLessonScreen(
                bookId = entry.stringArg("bookId"),
                unitIndex = entry.stringArg("unitIndex").toIntOrNull() ?: 1,
                onBack = { nav.popBackStack() }
            )
        }
    }
}

private fun NavBackStackEntry.bookId(): Long =
    arguments?.getString("bookId")?.toLongOrNull() ?: 0L

private fun NavBackStackEntry.stringArg(name: String): String =
    arguments?.getString(name).orEmpty()
