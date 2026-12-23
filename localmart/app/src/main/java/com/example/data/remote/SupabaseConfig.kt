package com.example.data.remote

import com.example.BuildConfig

object SupabaseConfig {
    val rawUrl: String
        get() = try {
            BuildConfig.SUPABASE_URL.trim().trimEnd('/')
        } catch (_: Throwable) {
            ""
        }

    val anonKey: String
        get() = try {
            BuildConfig.SUPABASE_ANON_KEY.trim()
        } catch (_: Throwable) {
            ""
        }

    val baseUrl: String
        get() = if (rawUrl.startsWith("https://") &&
            !rawUrl.contains("YOUR_SUPABASE_URL", ignoreCase = true)
        ) "$rawUrl/" else "https://unconfigured.invalid/"

    val isConfigured: Boolean
        get() = rawUrl.startsWith("https://") &&
            !rawUrl.contains("unconfigured") &&
            !rawUrl.contains("YOUR_SUPABASE_URL", ignoreCase = true) &&
            !anonKey.contains("YOUR_SUPABASE_ANON_KEY", ignoreCase = true) &&
            anonKey.length >= 20

    val realtimeUrl: String
        get() {
            val wsBase = rawUrl.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
            return "$wsBase/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
        }

    fun publicStorageUrl(bucket: String, storagePath: String): String {
        val cleanPath = storagePath.trimStart('/')
        return "$rawUrl/storage/v1/object/public/$bucket/$cleanPath"
    }
}
