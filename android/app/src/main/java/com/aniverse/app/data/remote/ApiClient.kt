package com.aniverse.app.data.remote

import com.aniverse.app.BuildConfig
import com.aniverse.app.data.Repo
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    @Volatile
    var baseUrl: String = BuildConfig.API_BASE_URL
        private set

    fun create(): ApiService = build(baseUrl)

    fun rebuild(url: String): ApiService {
        baseUrl = if (url.endsWith("/")) url else "$url/"
        return build(baseUrl)
    }

    private fun build(url: String): ApiService {
        val auth = okhttp3.Interceptor { chain ->
            val builder = chain.request().newBuilder()
            Repo.token?.let { builder.header("Authorization", "Bearer $it") }
            if (Repo.profileId > 0) builder.header("X-Profile-Id", Repo.profileId.toString())
            builder.header("Accept", "application/json")
            chain.proceed(builder.build())
        }

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(auth)
            .addInterceptor(logging)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(url)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
