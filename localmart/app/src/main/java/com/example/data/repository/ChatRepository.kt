package com.example.data.repository

import com.example.data.models.AppNotification
import com.example.data.models.BlockedUserDto
import com.example.data.models.ChatMessage
import com.example.data.models.ConversationSummary
import com.example.data.models.GetOrCreateConversationRequest
import com.example.data.models.MessageDto
import com.example.data.models.ReportDto
import com.example.data.remote.SessionStore
import com.example.data.remote.SupabaseClient
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseRealtimeClient
import kotlinx.coroutines.flow.SharedFlow

class ChatRepository(
    private val client: SupabaseClient,
    private val sessionStore: SessionStore,
    private val realtimeClient: SupabaseRealtimeClient
) {
    val incomingMessages: SharedFlow<ChatMessage> = realtimeClient.incomingMessages
    val incomingNotifications: SharedFlow<AppNotification> = realtimeClient.incomingNotifications

    fun subscribeToConversation(conversationId: String) =
        realtimeClient.subscribeToConversation(conversationId)

    fun unsubscribeChat() = realtimeClient.unsubscribeChat()

    fun subscribeToNotifications() = realtimeClient.subscribeToNotifications()

    fun unsubscribeNotifications() = realtimeClient.unsubscribeNotifications()

    suspend fun getOrCreateConversation(listingId: String, sellerId: String): Result<String> {
        if (sessionStore.currentUserId == null) {
            return Result.failure(IllegalStateException("Please sign in to chat with sellers."))
        }
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.getOrCreateConversation(
                GetOrCreateConversationRequest(listingId = listingId, sellerId = sellerId)
            )
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val convId = res.body()?.trim('"')
                ?: return Result.failure(IllegalStateException("Unable to open conversation."))
            Result.success(convId)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun getConversations(): Result<List<ConversationSummary>> {
        val myId = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Sign in to view your messages."))
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val convRes = client.api.getConversations()
            if (!convRes.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(convRes)))
            }
            val rawConvs = convRes.body().orEmpty()
            if (rawConvs.isEmpty()) return Result.success(emptyList())

            val otherUserIds = rawConvs.map { if (it.buyerId == myId) it.sellerId else it.buyerId }.distinct()
            val listingIds = rawConvs.mapNotNull { it.listingId }.distinct()

            val profilesMap = try {
                client.api.getProfilesByIds("in.(${otherUserIds.joinToString(",")})")
                    .body().orEmpty().associateBy { it.id }
            } catch (_: Exception) {
                emptyMap()
            }

            val listingsMap = if (listingIds.isNotEmpty()) {
                try {
                    client.api.getListings(idFilter = "in.(${listingIds.joinToString(",")})", limit = 50)
                        .body().orEmpty().associateBy { it.id }
                } catch (_: Exception) {
                    emptyMap()
                }
            } else emptyMap()

            val coverMap = if (listingIds.isNotEmpty()) {
                try {
                    client.api.getListingImagesForIds("in.(${listingIds.joinToString(",")})")
                        .body().orEmpty()
                        .groupBy { it.listingId }
                        .mapValues { (_, list) -> list.minByOrNull { it.sortOrder }?.imageUrl }
                } catch (_: Exception) {
                    emptyMap()
                }
            } else emptyMap()

            val unreadCounts = try {
                client.api.getUnreadMessages("neq.$myId")
                    .body().orEmpty()
                    .mapNotNull { it["conversation_id"] }
                    .groupingBy { it }
                    .eachCount()
            } catch (_: Exception) {
                emptyMap()
            }

            val summaries = rawConvs.map { c ->
                val otherId = if (c.buyerId == myId) c.sellerId else c.buyerId
                val profile = profilesMap[otherId]
                val listing = c.listingId?.let { listingsMap[it] }
                ConversationSummary(
                    id = c.id,
                    listingId = c.listingId,
                    listingTitle = listing?.title,
                    listingPrice = listing?.price,
                    listingImageUrl = c.listingId?.let { coverMap[it] },
                    buyerId = c.buyerId,
                    sellerId = c.sellerId,
                    otherUserId = otherId,
                    otherUserName = profile?.fullName ?: "Neighbor",
                    otherUserAvatar = profile?.avatarUrl,
                    lastMessageText = c.lastMessageText.orEmpty(),
                    lastMessageAt = c.lastMessageAt.orEmpty(),
                    unreadCount = unreadCounts[c.id] ?: 0
                )
            }
            Result.success(summaries)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun getMessages(conversationId: String): Result<List<ChatMessage>> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.getMessages("eq.$conversationId")
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val messages = res.body().orEmpty().map {
                ChatMessage(
                    id = it.id.orEmpty(),
                    conversationId = it.conversationId,
                    senderId = it.senderId,
                    body = it.body,
                    isRead = it.isRead,
                    createdAt = it.createdAt.orEmpty()
                )
            }
            sessionStore.currentUserId?.let { myId ->
                try {
                    client.api.markMessagesRead(
                        convIdFilter = "eq.$conversationId",
                        senderNotFilter = "neq.$myId"
                    )
                } catch (_: Exception) {
                    // non-fatal
                }
            }
            Result.success(messages)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun sendMessage(conversationId: String, text: String): Result<ChatMessage> {
        val myId = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Please sign in to send messages."))
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.sendMessage(
                MessageDto(
                    conversationId = conversationId,
                    senderId = myId,
                    body = trimmed
                )
            )
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val dto = res.body()?.firstOrNull()
                ?: return Result.failure(IllegalStateException("Message could not be saved."))
            Result.success(
                ChatMessage(
                    id = dto.id.orEmpty(),
                    conversationId = dto.conversationId,
                    senderId = dto.senderId,
                    body = dto.body,
                    isRead = dto.isRead,
                    createdAt = dto.createdAt.orEmpty()
                )
            )
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun getBlockedUserIds(): Set<String> {
        val myId = sessionStore.currentUserId ?: return emptySet()
        return try {
            client.ensureFreshTokenIfNeeded()
            client.api.getBlockedUsers("eq.$myId").body().orEmpty().map { it.blockedId }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    suspend fun blockUser(targetUserId: String): Result<Unit> {
        val myId = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Sign in first."))
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.blockUser(BlockedUserDto(blockerId = myId, blockedId = targetUserId))
            if (res.isSuccessful) Result.success(Unit)
            else Result.failure(IllegalStateException(client.parseError(res)))
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun unblockUser(targetUserId: String): Result<Unit> {
        val myId = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Sign in first."))
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.unblockUser("eq.$myId", "eq.$targetUserId")
            if (res.isSuccessful) Result.success(Unit)
            else Result.failure(IllegalStateException(client.parseError(res)))
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun reportConversation(conversationId: String, reportedUserId: String, reason: String): Result<Unit> {
        val myId = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Sign in first."))
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.submitReport(
                ReportDto(
                    reporterId = myId,
                    conversationId = conversationId,
                    reportedUserId = reportedUserId,
                    reason = reason.trim()
                )
            )
            if (res.isSuccessful) Result.success(Unit)
            else Result.failure(IllegalStateException(client.parseError(res)))
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun getNotifications(): Result<List<AppNotification>> {
        if (sessionStore.currentUserId == null) return Result.success(emptyList())
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.getNotifications()
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            Result.success(
                res.body().orEmpty().map {
                    AppNotification(
                        id = it.id,
                        userId = it.userId,
                        type = it.type,
                        title = it.title,
                        body = it.body,
                        referenceId = it.referenceId,
                        isRead = it.isRead,
                        createdAt = it.createdAt.orEmpty()
                    )
                }
            )
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun markNotificationRead(id: String) {
        try {
            client.ensureFreshTokenIfNeeded()
            client.api.markNotificationRead("eq.$id")
        } catch (_: Exception) {
            // non-fatal
        }
    }

    suspend fun markAllNotificationsRead() {
        val uid = sessionStore.currentUserId ?: return
        try {
            client.ensureFreshTokenIfNeeded()
            client.api.markAllNotificationsRead("eq.$uid")
        } catch (_: Exception) {
            // non-fatal
        }
    }
}
