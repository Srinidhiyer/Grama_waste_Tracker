package com.example.gramawastetracker

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface WasteApiService {
    @POST("/api/reports")
    suspend fun uploadReport(@Body report: WasteReport): Response<Unit>

    @GET("/api/reports")
    suspend fun getAllReports(): List<WasteReport>
}
