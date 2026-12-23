package com.aistudio.snoredetector.afkwd.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * App Database instance for storing snore detection assets locally and securely offline.
 *
 * Schema history:
 * - v1 (app 1.0.0): snore_events
 * - v2 (app 1.1.0): + error_logs
 * - v3 (unreleased): + movement_epochs (actigraphy)
 * - v4 (open-sleep 0.1.0): + sleep_nights, + snore_events.keepClip
 *
 * Every schema change must bump [version] and add a [Migration] to [ALL_MIGRATIONS].
 * There is deliberately no destructive fallback: a missing migration fails loudly
 * instead of silently wiping the user's snoring history.
 */
@Database(entities = [SnoreEvent::class, ErrorLog::class, MovementEpoch::class, SleepNight::class], version = 4, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun snoreDao(): SnoreDao
    abstract fun errorLogDao(): ErrorLogDao
    abstract fun movementDao(): MovementDao
    abstract fun nightDao(): NightDao

    companion object {
        const val DATABASE_NAME = "snore_detector_database"

        /** v1 -> v2: adds the error_logs table; snore_events is unchanged. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `error_logs` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "`errorType` TEXT NOT NULL, " +
                        "`message` TEXT NOT NULL, " +
                        "`diagnosticDetails` TEXT NOT NULL, " +
                        "`component` TEXT NOT NULL)"
                )
            }
        }

        /** v2 -> v3: adds the movement_epochs table for actigraphy. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `movement_epochs` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "`durationMillis` INTEGER NOT NULL, " +
                        "`sampleCount` INTEGER NOT NULL, " +
                        "`meanMagnitude` REAL NOT NULL, " +
                        "`stdevMagnitude` REAL NOT NULL, " +
                        "`activityCount` REAL NOT NULL)"
                )
            }
        }

        /** v3 -> v4: nights as sessions and the "keep" mark on clips. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sleep_nights` (" +
                        "`startMillis` INTEGER NOT NULL, " +
                        "`endMillis` INTEGER, " +
                        "PRIMARY KEY(`startMillis`))"
                )
                db.execSQL("ALTER TABLE `snore_events` ADD COLUMN `keepClip` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                .addMigrations(*ALL_MIGRATIONS)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
