package com.example.data.remote

import com.example.data.models.RefreshTokenRequest
import com.example.data.models.SupabaseErrorDto
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class SupabaseClient(private val sessionStore: SessionStore) {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val errorAdapter = moshi.adapter(SupabaseErrorDto::class.java)
    private val refreshMutex = Mutex()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val original = chain.request()
            val token = sessionStore.currentAccessToken ?: SupabaseConfig.anonKey
            val builder = original.newBuilder()
                .header("apikey", SupabaseConfig.anonKey)
                .header("Authorization", "Bearer $token")
            if (original.header("Content-Type") == null && original.body != null &&
                !original.url.encodedPath.contains("/storage/v1/")
            ) {
                builder.header("Content-Type", "application/json")
            }
            chain.proceed(builder.build())
        }
        .build()

    val api: SupabaseApi = Retrofit.Builder()
        .baseUrl(SupabaseConfig.baseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(SupabaseApi::class.java)

    suspend fun ensureFreshTokenIfNeeded() {
        val current = sessionStore.session.value ?: return
        val nowSec = System.currentTimeMillis() / 1000L
        if (current.expiresAtEpochSec - nowSec > 90L) return

        refreshMutex.withLock {
            val latest = sessionStore.session.value ?: return
            if (latest.expiresAtEpochSec - (System.currentTimeMillis() / 1000L) > 90L) return
            try {
                val res = api.refreshToken(RefreshTokenRequest(latest.refreshToken))
                val body = res.body()
                if (res.isSuccessful && body?.accessToken != null && body.refreshToken != null) {
                    val userId = body.user?.id ?: latest.userId
                    val email = body.user?.email ?: latest.email
                    val exp = (System.currentTimeMillis() / 1000L) + (body.expiresIn ?: 3600L)
                    sessionStore.saveSession(
                        StoredSession(body.accessToken, body.refreshToken, userId, email, exp)
                    )
                } else if (res.code() == 400 || res.code() == 401) {
                    sessionStore.clearSession()
                }
            } catch (_: Exception) {
                // Keep existing token; request will report network issue clearly
            }
        }
    }

    fun parseError(response: Response<*>): String {
        val code = response.code()
        val raw = try {
            response.errorBody()?.string().orEmpty()
        } catch (_: Exception) {
            ""
        }
        val parsed = try {
            if (raw.startsWith("{")) errorAdapter.fromJson(raw) else null
        } catch (_: Exception) {
            null
        }
        val msg = parsed?.message ?: parsed?.errorDescription ?: parsed?.msg ?: parsed?.error
        return when {
            code == 401 -> "Please sign in to continue."
            code == 403 -> msg ?: "You do not have permission for this action."
            code == 413 -> "File is too large for free storage limits. Try a smaller photo."
            code == 429 -> "Free-tier rate limit reached. Please wait a moment and try again."
            code == 507 -> "Free storage quota reached. Remove old photos or upgrade later."
            !msg.isNullOrBlank() -> msg
            else -> "Request failed (HTTP $code). Please try again."
        }
    }

    fun mapThrowable(t: Throwable): String = when (t) {
        is IOException -> "No internet connection or slow network. Check your connection and retry."
        else -> t.message?.takeIf { it.isNotBlank() } ?: "Something went wrong. Please try again."
    }
}
