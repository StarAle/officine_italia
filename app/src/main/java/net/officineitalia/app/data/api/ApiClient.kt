package net.officineitalia.app.data.api

import android.content.Context
import net.officineitalia.app.BuildConfig
import net.officineitalia.app.data.local.SessionStore
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Costruzione di Retrofit/OkHttp con il bearer token allegato a ogni richiesta.
 *
 * Il token viene letto a ogni chiamata (non catturato una volta), così logout
 * e cambio password hanno effetto immediato senza ricreare il client.
 */
object ApiClient {

    private const val TIMEOUT_SECONDI = 20L

    fun crea(context: Context): ApiService {
        val session = SessionStore(context)

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDI, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDI, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDI, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val token = session.token
                val richiesta = chain.request().newBuilder().apply {
                    header("Accept", "application/json")
                    if (!token.isNullOrBlank()) {
                        header("Authorization", "Bearer $token")
                    }
                }.build()
                chain.proceed(richiesta)
            }
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
