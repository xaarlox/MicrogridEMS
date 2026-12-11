package com.xaarlox.microgrid_ems.data.remote

import com.xaarlox.microgrid_ems.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/** Network client setup: OkHttp (timeouts, logging) + Retrofit (Gson converter) */
object NetworkModule {

    private fun okHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            // release: nothing is logged; dev flavor: full bodies for debugging; prod debug: request lines only
            level = when {
                !BuildConfig.DEBUG -> HttpLoggingInterceptor.Level.NONE
                BuildConfig.VERBOSE_LOGGING -> HttpLoggingInterceptor.Level.BODY
                else -> HttpLoggingInterceptor.Level.BASIC
            }
        }
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(logging)
            .build()
    }

    fun createOpenMeteoApi(): OpenMeteoApi =
        Retrofit.Builder()
            .baseUrl(OpenMeteoApi.BASE_URL)
            .client(okHttpClient())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OpenMeteoApi::class.java)
}