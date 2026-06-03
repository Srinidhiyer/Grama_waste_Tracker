package com.example.gramawastetracker

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WasteReportDao {
    @Query("SELECT * FROM waste_reports ORDER BY timestamp DESC")
    fun getAllReports(): Flow<List<WasteReport>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: WasteReport)

    @Query("UPDATE waste_reports SET status = :newStatus WHERE id = :reportId")
    suspend fun updateStatus(reportId: Int, newStatus: String)

    @Delete
    suspend fun deleteReport(report: WasteReport)
}
