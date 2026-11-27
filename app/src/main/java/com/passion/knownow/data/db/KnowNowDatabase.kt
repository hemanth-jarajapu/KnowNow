package com.passion.knownow.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ReleaseEntity::class,
        PublicationEntity::class,
        DocumentEntity::class,
        BookmarkEntity::class,
        NoteEntity::class,
        ReadingProgressEntity::class,
        HighlightEntity::class,
        DownloadTaskEntity::class,
        DocumentFtsEntity::class,
    ],
    version = 11,
    exportSchema = true,
)
abstract class KnowNowDatabase : RoomDatabase() {
    abstract fun releaseDao(): ReleaseDao
    abstract fun publicationDao(): PublicationDao
    abstract fun documentDao(): DocumentDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun noteDao(): NoteDao
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun highlightDao(): HighlightDao
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun libraryDao(): LibraryDao
    abstract fun documentFtsDao(): DocumentFtsDao

    companion object {
        /** v5 -> v6 added the unique indexes that keep catalogue sync idempotent. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    DELETE FROM publications WHERE id NOT IN (
                        SELECT MIN(id) FROM publications GROUP BY releaseName, slug
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM documents WHERE id NOT IN (
                        SELECT MIN(id) FROM documents GROUP BY publicationId, relativePath
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_publications_releaseName_slug` ON `publications` (`releaseName`, `slug`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_publicationId_relativePath` ON `documents` (`publicationId`, `relativePath`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `download_tasks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `publicationId` INTEGER NOT NULL,
                        `releaseName` TEXT NOT NULL,
                        `slug` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `state` TEXT NOT NULL,
                        `total` INTEGER NOT NULL,
                        `completed` INTEGER NOT NULL,
                        `bytes` INTEGER NOT NULL,
                        `error` TEXT,
                        `attempts` INTEGER NOT NULL,
                        `forceRefresh` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_download_tasks_publicationId` ON `download_tasks` (`publicationId`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS `document_fts`
                    USING FTS4(`title` TEXT NOT NULL, `description` TEXT NOT NULL, `body` TEXT NOT NULL)
                    """.trimIndent()
                )
            }
        }

        /** v8 -> v9 records pages a download could not fetch and keeps that on the topic. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `publications` ADD COLUMN `missingPages` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `skipped` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `skippedPaths` TEXT")
            }
        }

        /** v9 -> v10 flags topics removed upstream and anchors highlights to reader sections. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `publications` ADD COLUMN `removedUpstream` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `highlights` ADD COLUMN `sectionIndex` INTEGER")
            }
        }

        /** v10 -> v11 gives notes a title, separate from their body text. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `title` TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}
