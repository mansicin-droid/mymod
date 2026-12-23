package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "diagnostic_logs")
data class DiagnosticLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val timestampMs: Long,
  val source: String,
  val severity: String,
  val code: String,
  val title: String,
  val detail: String,
)

@Entity(tableName = "call_records")
data class CallRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val timestampMs: Long,
  val number: String,
  val egressCountry: String,
  val vpnActive: Boolean,
  val statusCode: String,
  val note: String,
)
