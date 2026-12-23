package com.wordchunk

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.wordchunk.core.audio.TtsSpeaker
import com.wordchunk.core.settings.SettingsRepository
import com.wordchunk.data.db.AppDatabase
import com.wordchunk.data.repo.BuiltInLibrarySeeder
import com.wordchunk.data.repo.ImportRepository
import com.wordchunk.data.repo.NceProgressRepository
import com.wordchunk.data.repo.NceRepository
import com.wordchunk.data.repo.StudyRepository
import com.wordchunk.data.repo.WordBookRepository

/**
 * 手写依赖容器。
 *
 * 不为四个仓库引入 Hilt：单模块、无后台注入、构造链只有一层，
 * 手写容器的可读性和编译稳定性都更好（少一个注解处理器就少一类构建风险）。
 */
class AppContainer(context: Context) {

    /** 供只需要读 assets / ContentResolver 的模块使用，始终是 Application 上下文。 */
    val context: Context = context.applicationContext

    val database: AppDatabase = Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        AppDatabase.NAME
    ).addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).build()

    val settingsRepository = SettingsRepository(context)

    val ttsSpeaker = TtsSpeaker(context)

    val bookRepository = WordBookRepository(
        bookDao = database.wordBookDao(),
        wordDao = database.wordDao(),
        studyDao = database.studyDao()
    )

    val studyRepository = StudyRepository(database.studyDao())

    val importRepository = ImportRepository(
        bookDao = database.wordBookDao(),
        wordDao = database.wordDao(),
        studyDao = database.studyDao()
    )

    val builtInSeeder = BuiltInLibrarySeeder(context, importRepository, bookRepository, settingsRepository)

    val nceRepository = NceRepository(context)

    val nceProgressRepository = NceProgressRepository(context)
}

class WordChunkApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
