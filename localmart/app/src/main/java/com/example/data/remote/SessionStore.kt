package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import com.example.data.models.UserLocation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val expiresAtEpochSec: Long
)

class SessionStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(loadSession())
    val session: StateFlow<StoredSession?> = _session.asStateFlow()

    private val _darkMode = MutableStateFlow(prefs.getBoolean(KEY_DARK_MODE, false))
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    private val _location = MutableStateFlow(loadLocation())
    val location: StateFlow<UserLocation> = _location.asStateFlow()

    val currentUserId: String?
        get() = _session.value?.userId

    val currentAccessToken: String?
        get() = _session.value?.accessToken

    val isLoggedIn: Boolean
        get() = _session.value != null

    fun saveSession(session: StoredSession) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_REFRESH_TOKEN, session.refreshToken)
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putLong(KEY_EXPIRES_AT, session.expiresAtEpochSec)
            .apply()
        _session.value = session
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_EXPIRES_AT)
            .apply()
        _session.value = null
    }

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
        _darkMode.value = enabled
    }

    fun saveLocation(loc: UserLocation) {
        prefs.edit()
            .putString(KEY_LOC_STATE, loc.state)
            .putString(KEY_LOC_CITY, loc.city)
            .putString(KEY_LOC_LOCALITY, loc.locality)
            .putBoolean(KEY_LOC_IS_GPS, loc.isGps)
            .apply {
                if (loc.latitude != null && loc.longitude != null) {
                    putString(KEY_LOC_LAT, loc.latitude.toString())
                    putString(KEY_LOC_LON, loc.longitude.toString())
                } else {
                    remove(KEY_LOC_LAT)
                    remove(KEY_LOC_LON)
                }
            }
            .apply()
        _location.value = loc
    }

    private fun loadSession(): StoredSession? {
        val token = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val refresh = prefs.getString(KEY_REFRESH_TOKEN, null) ?: return null
        val uid = prefs.getString(KEY_USER_ID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, "") ?: ""
        val exp = prefs.getLong(KEY_EXPIRES_AT, 0L)
        return StoredSession(token, refresh, uid, email, exp)
    }

    private fun loadLocation(): UserLocation {
        val lat = prefs.getString(KEY_LOC_LAT, null)?.toDoubleOrNull()
        val lon = prefs.getString(KEY_LOC_LON, null)?.toDoubleOrNull()
        return UserLocation(
            state = prefs.getString(KEY_LOC_STATE, "") ?: "",
            city = prefs.getString(KEY_LOC_CITY, "") ?: "",
            locality = prefs.getString(KEY_LOC_LOCALITY, "") ?: "",
            latitude = lat,
            longitude = lon,
            isGps = prefs.getBoolean(KEY_LOC_IS_GPS, false)
        )
    }

    companion object {
        private const val PREFS_NAME = "localmart_private_prefs"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_LOC_STATE = "loc_state"
        private const val KEY_LOC_CITY = "loc_city"
        private const val KEY_LOC_LOCALITY = "loc_locality"
        private const val KEY_LOC_LAT = "loc_lat"
        private const val KEY_LOC_LON = "loc_lon"
        private const val KEY_LOC_IS_GPS = "loc_is_gps"
    }
}
