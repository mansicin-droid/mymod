package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [DiagnosticLogEntity::class, CallRecordEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class AramaDatabase : RoomDatabase() {
  abstract fun diagnosticLogDao(): DiagnosticLogDao
  abstract fun callRecordDao(): CallRecordDao

  companion object {
    @Volatile
    private var instance: AramaDatabase? = null

    fun get(context: Context): AramaDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          AramaDatabase::class.java,
          "arama.db",
        ).fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { instance = it }
      }
    }
  }
}
