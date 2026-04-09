package com.zanda.copilot.di

import android.content.SharedPreferences
import com.zanda.copilot.BuildConfig
import com.zanda.copilot.data.remote.BackendApi
import com.squareup.moshi.Moshi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideMoshi(): Moshi {
        return Moshi.Builder().build()
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(prefs: SharedPreferences): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
            else HttpLoggingInterceptor.Level.NONE
        }

        return OkHttpClient.Builder()
            // Dynamic base URL: rewrite every request to the URL from settings
            .addInterceptor { chain ->
                val original = chain.request()
                val savedUrl = prefs.getString("backend_url", "")?.takeIf { it.isNotBlank() }
                    ?: BuildConfig.DEFAULT_BACKEND_URL
                val baseUrl = savedUrl.trimEnd('/') + "/"
                val newHttpUrl = baseUrl.toHttpUrlOrNull()

                val request = if (newHttpUrl != null) {
                    // Replace only the base part, keep the relative path
                    val originalUrl = original.url
                    val placeholder = "http://placeholder/api/v1/"
                    val relativePath = originalUrl.toString().removePrefix(placeholder)
                    val finalUrl = (baseUrl + relativePath).toHttpUrlOrNull() ?: originalUrl
                    original.newBuilder().url(finalUrl).build()
                } else {
                    original
                }
                chain.proceed(request)
            }
            // Auth: attach JWT token if available
            .addInterceptor { chain ->
                val token = prefs.getString("auth_token", "") ?: ""
                val builder = chain.request().newBuilder()
                if (token.isNotEmpty()) {
                    builder.addHeader("Authorization", "Bearer $token")
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(logging)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, moshi: Moshi): Retrofit {
        // Placeholder base URL — actual URL is rewritten by the OkHttp interceptor
        return Retrofit.Builder()
            .baseUrl("http://placeholder/api/v1/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    @Provides
    @Singleton
    fun provideBackendApi(retrofit: Retrofit): BackendApi {
        return retrofit.create(BackendApi::class.java)
    }
}
