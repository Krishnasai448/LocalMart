package com.example

import android.app.Application
import com.example.data.local.LocalMartDatabase
import com.example.data.remote.SessionStore
import com.example.data.remote.SupabaseClient
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.repository.AuthRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.MarketplaceRepository

class AppContainer(app: Application) {
    val sessionStore = SessionStore(app)
    val supabaseClient = SupabaseClient(sessionStore)
    val realtimeClient = SupabaseRealtimeClient(supabaseClient.okHttpClient, sessionStore)
    val database = LocalMartDatabase.getInstance(app)

    val authRepository = AuthRepository(supabaseClient, sessionStore)
    val marketplaceRepository = MarketplaceRepository(supabaseClient, database.dao(), sessionStore)
    val chatRepository = ChatRepository(supabaseClient, sessionStore, realtimeClient)
}

class LocalMartApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
