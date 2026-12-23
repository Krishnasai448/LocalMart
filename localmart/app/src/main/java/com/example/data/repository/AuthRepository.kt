package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.models.AuthRequest
import com.example.data.models.ProfileDto
import com.example.data.models.ProfileUpdateDto
import com.example.data.models.RecoverRequest
import com.example.data.models.UserProfile
import com.example.data.remote.SessionStore
import com.example.data.remote.StoredSession
import com.example.data.remote.SupabaseClient
import com.example.data.remote.SupabaseConfig
import com.example.utils.ImageCompressor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID

sealed class SignUpResult {
    data class SignedIn(val userId: String) : SignUpResult()
    data object VerificationEmailSent : SignUpResult()
}

class AuthRepository(
    private val client: SupabaseClient,
    private val sessionStore: SessionStore
) {
    val session = sessionStore.session
    val currentUserId: String? get() = sessionStore.currentUserId
    val isLoggedIn: Boolean get() = sessionStore.isLoggedIn

    suspend fun signUp(
        email: String,
        password: String,
        fullName: String,
        city: String,
        state: String
    ): Result<SignUpResult> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            val res = client.api.signUp(
                AuthRequest(
                    email = email.trim(),
                    password = password,
                    data = mapOf(
                        "full_name" to fullName.trim(),
                        "city" to city.trim(),
                        "state" to state.trim()
                    )
                )
            )
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val body = res.body()
            if (body?.accessToken != null && body.refreshToken != null && body.user != null) {
                val exp = (System.currentTimeMillis() / 1000L) + (body.expiresIn ?: 3600L)
                sessionStore.saveSession(
                    StoredSession(
                        accessToken = body.accessToken,
                        refreshToken = body.refreshToken,
                        userId = body.user.id,
                        email = body.user.email ?: email.trim(),
                        expiresAtEpochSec = exp
                    )
                )
                Result.success(SignUpResult.SignedIn(body.user.id))
            } else {
                Result.success(SignUpResult.VerificationEmailSent)
            }
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun signIn(email: String, password: String): Result<String> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            val res = client.api.signIn(AuthRequest(email.trim(), password))
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val body = res.body()
            if (body?.accessToken == null || body.refreshToken == null || body.user == null) {
                return Result.failure(IllegalStateException("Invalid login response from server."))
            }
            val exp = (System.currentTimeMillis() / 1000L) + (body.expiresIn ?: 3600L)
            sessionStore.saveSession(
                StoredSession(
                    accessToken = body.accessToken,
                    refreshToken = body.refreshToken,
                    userId = body.user.id,
                    email = body.user.email ?: email.trim(),
                    expiresAtEpochSec = exp
                )
            )
            Result.success(body.user.id)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun recoverPassword(email: String): Result<Unit> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            val res = client.api.recoverPassword(RecoverRequest(email.trim()))
            if (res.isSuccessful) Result.success(Unit)
            else Result.failure(IllegalStateException(client.parseError(res)))
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun signOut() {
        if (SupabaseConfig.isConfigured && sessionStore.isLoggedIn) {
            try {
                client.ensureFreshTokenIfNeeded()
                client.api.signOut()
            } catch (_: Exception) {
                // Always clear local session
            }
        }
        sessionStore.clearSession()
    }

    suspend fun deleteAccount(): Result<Unit> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.deleteMyAccount()
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            sessionStore.clearSession()
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun fetchProfile(userId: String): Result<UserProfile> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.getProfile("eq.$userId")
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val dto = res.body()?.firstOrNull()
                ?: return Result.failure(IllegalStateException("Profile not found."))
            Result.success(dto.toDomain())
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun updateProfile(
        fullName: String,
        bio: String,
        city: String,
        state: String,
        locality: String,
        phoneNumber: String?,
        showPhone: Boolean,
        avatarUrl: String?
    ): Result<UserProfile> {
        val uid = currentUserId ?: return Result.failure(IllegalStateException("Please sign in first."))
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.updateProfile(
                idFilter = "eq.$uid",
                update = ProfileUpdateDto(
                    fullName = fullName.trim(),
                    bio = bio.trim(),
                    city = city.trim(),
                    state = state.trim(),
                    locality = locality.trim(),
                    phoneNumber = phoneNumber?.trim()?.takeIf { it.isNotBlank() },
                    showPhone = showPhone,
                    avatarUrl = avatarUrl
                )
            )
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val dto = res.body()?.firstOrNull()
                ?: return Result.failure(IllegalStateException("Could not update profile."))
            Result.success(dto.toDomain())
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun uploadAvatar(context: Context, imageUri: Uri): Result<String> {
        val uid = currentUserId ?: return Result.failure(IllegalStateException("Please sign in first."))
        val compressed = ImageCompressor.compress(context, imageUri, quality = 80)
            .getOrElse { return Result.failure(it) }
        return try {
            client.ensureFreshTokenIfNeeded()
            val path = "$uid/avatar_${UUID.randomUUID()}.${compressed.extension}"
            val reqBody = compressed.bytes.toRequestBody(compressed.contentType.toMediaType())
            val res = client.api.uploadStorageObject(
                bucket = "avatars",
                path = path,
                contentType = compressed.contentType,
                body = reqBody
            )
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            Result.success(SupabaseConfig.publicStorageUrl("avatars", path))
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    private fun ProfileDto.toDomain(): UserProfile = UserProfile(
        id = id,
        fullName = fullName,
        avatarUrl = avatarUrl,
        bio = bio.orEmpty(),
        city = city.orEmpty(),
        state = state.orEmpty(),
        locality = locality.orEmpty(),
        phoneNumber = if (showPhone || id == currentUserId) phoneNumber else null,
        showPhone = showPhone,
        isVerified = isVerified,
        createdAt = createdAt.orEmpty()
    )
}
