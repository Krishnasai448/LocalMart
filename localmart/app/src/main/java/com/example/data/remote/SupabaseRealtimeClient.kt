package com.example.data.remote

import android.util.Log
import com.example.data.models.AppNotification
import com.example.data.models.ChatMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight Supabase Realtime (Phoenix Channels v1.0.0) WebSocket client.
 * Subscribes only to active screens to stay well within free-tier concurrent connection limits.
 */
class SupabaseRealtimeClient(
    private val okHttpClient: OkHttpClient,
    private val sessionStore: SessionStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCounter = AtomicInteger(1)

    private var chatSocket: WebSocket? = null
    private var chatHeartbeatJob: Job? = null
    private var notifSocket: WebSocket? = null
    private var notifHeartbeatJob: Job? = null

    private val _incomingMessages = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 32)
    val incomingMessages: SharedFlow<ChatMessage> = _incomingMessages.asSharedFlow()

    private val _incomingNotifications = MutableSharedFlow<AppNotification>(extraBufferCapacity = 16)
    val incomingNotifications: SharedFlow<AppNotification> = _incomingNotifications.asSharedFlow()

    fun subscribeToConversation(conversationId: String) {
        unsubscribeChat()
        if (!SupabaseConfig.isConfigured) return
        val token = sessionStore.currentAccessToken ?: return
        val topic = "realtime:public:messages:conv_$conversationId"

        val request = Request.Builder().url(SupabaseConfig.realtimeUrl).build()
        chatSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val filterObj = JSONObject()
                    .put("event", "INSERT")
                    .put("schema", "public")
                    .put("table", "messages")
                    .put("filter", "conversation_id=eq.$conversationId")
                val config = JSONObject()
                    .put("postgres_changes", JSONArray().put(filterObj))
                val payload = JSONObject()
                    .put("config", config)
                    .put("access_token", token)
                val joinFrame = JSONObject()
                    .put("topic", topic)
                    .put("event", "phx_join")
                    .put("payload", payload)
                    .put("ref", refCounter.getAndIncrement().toString())
                webSocket.send(joinFrame.toString())

                chatHeartbeatJob?.cancel()
                chatHeartbeatJob = scope.launch {
                    while (isActive) {
                        delay(25_000L)
                        val hb = JSONObject()
                            .put("topic", "phoenix")
                            .put("event", "heartbeat")
                            .put("payload", JSONObject())
                            .put("ref", refCounter.getAndIncrement().toString())
                        webSocket.send(hb.toString())
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)
                    if (root.optString("event") != "postgres_changes") return
                    val record = root.optJSONObject("payload")
                        ?.optJSONObject("data")
                        ?.optJSONObject("record") ?: return
                    val msg = ChatMessage(
                        id = record.optString("id"),
                        conversationId = record.optString("conversation_id"),
                        senderId = record.optString("sender_id"),
                        body = record.optString("body"),
                        isRead = record.optBoolean("is_read", false),
                        createdAt = record.optString("created_at")
                    )
                    if (msg.id.isNotBlank() && msg.body.isNotBlank()) {
                        _incomingMessages.tryEmit(msg)
                    }
                } catch (e: Exception) {
                    Log.w("RealtimeChat", "Failed to parse message event", e)
                }
            }
        })
    }

    fun unsubscribeChat() {
        chatHeartbeatJob?.cancel()
        chatHeartbeatJob = null
        chatSocket?.close(1000, "screen closed")
        chatSocket = null
    }

    fun subscribeToNotifications() {
        unsubscribeNotifications()
        if (!SupabaseConfig.isConfigured) return
        val token = sessionStore.currentAccessToken ?: return
        val userId = sessionStore.currentUserId ?: return
        val topic = "realtime:public:notifications:user_$userId"

        val request = Request.Builder().url(SupabaseConfig.realtimeUrl).build()
        notifSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val filterObj = JSONObject()
                    .put("event", "INSERT")
                    .put("schema", "public")
                    .put("table", "notifications")
                    .put("filter", "user_id=eq.$userId")
                val config = JSONObject()
                    .put("postgres_changes", JSONArray().put(filterObj))
                val payload = JSONObject()
                    .put("config", config)
                    .put("access_token", token)
                val joinFrame = JSONObject()
                    .put("topic", topic)
                    .put("event", "phx_join")
                    .put("payload", payload)
                    .put("ref", refCounter.getAndIncrement().toString())
                webSocket.send(joinFrame.toString())

                notifHeartbeatJob?.cancel()
                notifHeartbeatJob = scope.launch {
                    while (isActive) {
                        delay(25_000L)
                        val hb = JSONObject()
                            .put("topic", "phoenix")
                            .put("event", "heartbeat")
                            .put("payload", JSONObject())
                            .put("ref", refCounter.getAndIncrement().toString())
                        webSocket.send(hb.toString())
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)
                    if (root.optString("event") != "postgres_changes") return
                    val record = root.optJSONObject("payload")
                        ?.optJSONObject("data")
                        ?.optJSONObject("record") ?: return
                    val notif = AppNotification(
                        id = record.optString("id"),
                        userId = record.optString("user_id"),
                        type = record.optString("type"),
                        title = record.optString("title"),
                        body = record.optString("body"),
                        referenceId = record.optString("reference_id").takeIf { it.isNotBlank() },
                        isRead = record.optBoolean("is_read", false),
                        createdAt = record.optString("created_at")
                    )
                    if (notif.id.isNotBlank()) {
                        _incomingNotifications.tryEmit(notif)
                    }
                } catch (e: Exception) {
                    Log.w("RealtimeNotif", "Failed to parse notification event", e)
                }
            }
        })
    }

    fun unsubscribeNotifications() {
        notifHeartbeatJob?.cancel()
        notifHeartbeatJob = null
        notifSocket?.close(1000, "stopped")
        notifSocket = null
    }
}
