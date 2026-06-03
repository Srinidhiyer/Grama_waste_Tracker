package com.example.gramawastetracker

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    // 127.0.0.1 works for physical phones over USB after running:
    // adb reverse tcp:3000 tcp:3000
    private const val BASE_URL = "http://127.0.0.1:3000/"

    val instance: WasteApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(WasteApiService::class.java)
    }
}
