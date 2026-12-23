package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiagnosticLogDao {
  @Query("SELECT * FROM diagnostic_logs ORDER BY timestampMs DESC LIMIT 200")
  fun observeLogs(): Flow<List<DiagnosticLogEntity>>

  @Insert
  suspend fun insertAll(logs: List<DiagnosticLogEntity>)

  @Insert
  suspend fun insert(log: DiagnosticLogEntity)

  @Query("DELETE FROM diagnostic_logs")
  suspend fun clearAll()
}

@Dao
interface CallRecordDao {
  @Query("SELECT * FROM call_records ORDER BY timestampMs DESC LIMIT 50")
  fun observeRecent(): Flow<List<CallRecordEntity>>

  @Insert
  suspend fun insert(record: CallRecordEntity)

  @Query("DELETE FROM call_records WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM call_records")
  suspend fun clearAll()
}
