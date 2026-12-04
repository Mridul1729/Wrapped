package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ListeningEventEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class PhasesDatabase : RoomDatabase() {
    abstract fun listeningDao(): ListeningDao

    companion object {
        @Volatile
        private var INSTANCE: PhasesDatabase? = null

        fun getInstance(context: Context): PhasesDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhasesDatabase::class.java,
                    "phases_local_vault.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
