package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DeviceEntity::class, TrafficSnapshotEntity::class, RouterEventEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class RouterDatabase : RoomDatabase() {
    abstract fun routerDao(): RouterDao

    companion object {
        @Volatile
        private var instance: RouterDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE devices ADD COLUMN scheduleEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE devices ADD COLUMN scheduleLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE devices ADD COLUMN scheduleStartHour INTEGER NOT NULL DEFAULT 22")
                db.execSQL("ALTER TABLE devices ADD COLUMN scheduleStartMinute INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE devices ADD COLUMN scheduleEndHour INTEGER NOT NULL DEFAULT 6")
                db.execSQL("ALTER TABLE devices ADD COLUMN scheduleEndMinute INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE devices ADD COLUMN scheduleDaysMask INTEGER NOT NULL DEFAULT 127")
                db.execSQL("ALTER TABLE devices ADD COLUMN blockedBySchedule INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): RouterDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    RouterDatabase::class.java,
                    "router_pro.db",
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
