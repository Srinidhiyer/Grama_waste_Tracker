package com.example.gramawastetracker

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "waste_reports")
data class WasteReport(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long,
    val status: String = "Pending",
    val imagePath: String? = null
)
