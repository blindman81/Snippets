package com.android.snippets.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PhotoEntity::class, CollectionEntity::class, PhotoFtsEntity::class],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class SnippetsDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao
    abstract fun collectionDao(): CollectionDao

    companion object {
        @Volatile
        private var INSTANCE: SnippetsDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_date` ON `photos` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_isFavorite_date` ON `photos` (`isFavorite`, `date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_dateAdded` ON `photos` (`dateAdded`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `photos_new` (
                        `id` TEXT NOT NULL,
                        `uriString` TEXT NOT NULL,
                        `date` INTEGER NOT NULL,
                        `dateAdded` INTEGER NOT NULL,
                        `snippets` TEXT NOT NULL,
                        `isViewed` INTEGER NOT NULL,
                        `lastViewedTime` INTEGER NOT NULL,
                        `snippetsAddedTime` INTEGER NOT NULL,
                        `surfacedTime` INTEGER NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `isLibraryUpload` INTEGER NOT NULL,
                        `collections` TEXT NOT NULL,
                        `widthPx` INTEGER NOT NULL,
                        `heightPx` INTEGER NOT NULL,
                        `isPublic` INTEGER NOT NULL,
                        `locationName` TEXT,
                        `rating` INTEGER NOT NULL,
                        `name` TEXT,
                        `title` TEXT,
                        `tags` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `photos_new` (
                        `id`, `uriString`, `date`, `dateAdded`, `snippets`, `isViewed`,
                        `lastViewedTime`, `snippetsAddedTime`, `surfacedTime`, `isFavorite`,
                        `isLibraryUpload`, `collections`, `widthPx`, `heightPx`, `isPublic`,
                        `locationName`, `rating`, `name`, `title`, `tags`
                    )
                    SELECT
                        `id`, `uriString`, `date`, `dateAdded`, `snippets`, `isViewed`,
                        `lastViewedTime`, `snippetsAddedTime`, `surfacedTime`, `isFavorite`,
                        `isLibraryUpload`, `collections`, `widthPx`, `heightPx`, `isPublic`,
                        COALESCE(
                            NULLIF(`locationName`, ''),
                            CASE
                                WHEN `locationLink` IS NOT NULL
                                    AND `locationLink` NOT LIKE 'http://%'
                                    AND `locationLink` NOT LIKE 'https://%'
                                    AND TRIM(`locationLink`) != ''
                                THEN TRIM(`locationLink`)
                                ELSE NULL
                            END
                        ),
                        `rating`, `name`, `title`, `tags`
                    FROM `photos`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `photos`")
                db.execSQL("ALTER TABLE `photos_new` RENAME TO `photos`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_date` ON `photos` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_isFavorite_date` ON `photos` (`isFavorite`, `date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_dateAdded` ON `photos` (`dateAdded`)")
            }
        }

        fun getInstance(context: Context): SnippetsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SnippetsDatabase::class.java,
                    "snippets_database.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
