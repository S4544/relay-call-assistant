package com.relay.assistant.di

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.relay.assistant.BuildConfig
import com.relay.assistant.data.preferences.RelayPreferences
import com.relay.assistant.data.remote.RelayApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(prefs: RelayPreferences): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }
        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val serverUrl = runBlocking { prefs.getServerUrl() }
                val userId = runBlocking { prefs.getUserId() }
                val fbToken = runCatching {
                    FirebaseAuth.getInstance().currentUser?.let { u ->
                        Tasks.await(u.getIdToken(false)).token
                    }
                }.getOrNull()
                val original = chain.request()
                val targetBase = serverUrl.toHttpUrlOrNull()
                val newUrl = if (targetBase != null) {
                    original.url.newBuilder()
                        .scheme(targetBase.scheme)
                        .host(targetBase.host)
                        .port(targetBase.port)
                        .build()
                } else {
                    original.url
                }
                val builder = original.newBuilder()
                    .url(newUrl)
                    .header("X-User-Id", userId)
                if (!fbToken.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $fbToken")
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.DEFAULT_SERVER_URL + "/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @Provides
    @Singleton
    fun provideRelayApi(retrofit: Retrofit): RelayApi = retrofit.create(RelayApi::class.java)
}
