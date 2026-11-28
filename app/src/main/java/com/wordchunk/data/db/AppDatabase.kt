package com.wordchunk.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.wordchunk.data.db.dao.StudyDao
import com.wordchunk.data.db.dao.WordBookDao
import com.wordchunk.data.db.dao.WordDao
import com.wordchunk.data.db.entity.DictationRecordEntity
import com.wordchunk.data.db.entity.WordBookEntity
import com.wordchunk.data.db.entity.WordEntity
import com.wordchunk.data.db.entity.WordStateEntity

@Database(
    entities = [
        WordBookEntity::class,
        WordEntity::class,
        WordStateEntity::class,
        DictationRecordEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wordBookDao(): WordBookDao
    abstract fun wordDao(): WordDao
    abstract fun studyDao(): StudyDao

    companion object {
        const val NAME = "wordchunk.db"

        /**
         * v1 → v2：词条新增 unit 列（按单元导入教材词库）。
         * 老库里的词条 unit 为 null，行为与之前一致。
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE words ADD COLUMN unit TEXT")
            }
        }
    }
}
