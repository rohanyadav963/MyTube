package com.mytube.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room database for online features (currently storing local channel subscriptions).
 *
 * Existing offline playlists, hidden-media preferences, and video resume positions
 * remain untouched in SharedPreferences so in-place app updates preserve all user data.
 *
 * When introducing future tables or columns, bump [version] and register an explicit
 * `Migration(oldVersion, newVersion)` via `.addMigrations(...)` rather than destructive fallback.
 */
@Database(
    entities = [SubscribedChannelEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MyTubeDatabase : RoomDatabase() {

    abstract fun subscribedChannelDao(): SubscribedChannelDao

    companion object {
        private const val DATABASE_NAME = "mytube_online.db"

        /**
         * Reference DDL for creating the `subscribed_channels` table in any future migration.
         */
        const val CREATE_SUBSCRIBED_CHANNELS_SQL = """
            CREATE TABLE IF NOT EXISTS `subscribed_channels` (
                `channel_url` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `avatar_url` TEXT,
                `subscriber_count_text` TEXT,
                `subscribed_at_ms` INTEGER NOT NULL,
                PRIMARY KEY(`channel_url`)
            )
        """

        @Volatile
        private var instance: MyTubeDatabase? = null

        fun getInstance(context: Context): MyTubeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MyTubeDatabase::class.java,
                    DATABASE_NAME
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            db.execSQL(CREATE_SUBSCRIBED_CHANNELS_SQL.trimIndent())
                        }
                    })
                    .build()
                    .also { instance = it }
            }
        }
    }
}
