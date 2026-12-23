package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.LocalMartApp
import com.example.data.models.AppNotification
import com.example.data.models.Category
import com.example.data.models.DistanceFilter
import com.example.data.models.Listing
import com.example.data.models.ListingStatus
import com.example.data.models.SearchFilters
import com.example.data.models.SortOption
import com.example.data.models.UserLocation
import com.example.data.models.UserProfile
import com.example.data.remote.SupabaseConfig
import com.example.data.repository.SignUpResult
import com.example.utils.LocationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null,
    val isShowingCache: Boolean = false,
    val isGridView: Boolean = true,
    val listings: List<Listing> = emptyList(),
    val nearbyListings: List<Listing> = emptyList(),
    val filters: SearchFilters = SearchFilters()
)

data class AuthUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val infoMessage: String? = null,
    val currentProfile: UserProfile? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LocalMartApp
    private val sessionStore = app.container.sessionStore
    private val authRepo = app.container.authRepository
    private val marketRepo = app.container.marketplaceRepository
    private val chatRepo = app.container.chatRepository

    val session = sessionStore.session
    val darkMode = sessionStore.darkMode
    val userLocation = sessionStore.location

    val categories: StateFlow<List<Category>> = marketRepo.cachedCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyViewed: StateFlow<List<Listing>> = marketRepo.recentlyViewedListings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favouriteIds: StateFlow<Set<String>> = marketRepo.favouriteIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _unreadNotificationCount = MutableStateFlow(0)
    val unreadNotificationCount: StateFlow<Int> = _unreadNotificationCount.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val pageSize = 20

    init {
        if (SupabaseConfig.isConfigured) {
            refreshAll()
        }
        viewModelScope.launch {
            marketRepo.cachedActiveListings.collect { cached ->
                if (_homeState.value.listings.isEmpty() && cached.isNotEmpty()) {
                    _homeState.update { it.copy(listings = cached, isShowingCache = true) }
                }
            }
        }
        viewModelScope.launch {
            session.collect { sess ->
                if (sess != null && SupabaseConfig.isConfigured) {
                    loadProfile(sess.userId)
                    marketRepo.refreshFavourites()
                    refreshNotifications()
                    chatRepo.subscribeToNotifications()
                } else {
                    _authState.update { it.copy(currentProfile = null) }
                    _notifications.value = emptyList()
                    _unreadNotificationCount.value = 0
                    chatRepo.unsubscribeNotifications()
                }
            }
        }
        viewModelScope.launch {
            chatRepo.incomingNotifications.collect { notif ->
                _notifications.update { listOf(notif) + it.filterNot { existing -> existing.id == notif.id } }
                _unreadNotificationCount.value = _notifications.value.count { !it.isRead }
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun toggleDarkMode(enabled: Boolean) {
        sessionStore.setDarkMode(enabled)
    }

    fun toggleViewMode() {
        _homeState.update { it.copy(isGridView = !it.isGridView) }
    }

    fun refreshAll() {
        if (!SupabaseConfig.isConfigured) return
        viewModelScope.launch { marketRepo.refreshCategories() }
        loadListings(reset = true)
        sessionStore.currentUserId?.let { uid ->
            viewModelScope.launch { loadProfile(uid) }
            viewModelScope.launch { marketRepo.refreshFavourites() }
            refreshNotifications()
        }
    }

    fun updateFilters(filters: SearchFilters) {
        _homeState.update { it.copy(filters = filters) }
        loadListings(reset = true)
    }

    fun updateQuery(query: String) {
        _homeState.update { it.copy(filters = it.filters.copy(query = query)) }
    }

    fun submitSearch() {
        loadListings(reset = true)
    }

    fun loadListings(reset: Boolean = true) {
        if (!SupabaseConfig.isConfigured) {
            _homeState.update { it.copy(isLoading = false, isLoadingMore = false, error = null) }
            return
        }
        val current = _homeState.value
        val offset = if (reset) 0 else current.listings.size
        if (!reset && (current.isLoadingMore || !current.hasMore)) return

        viewModelScope.launch {
            _homeState.update {
                if (reset) it.copy(isLoading = true, error = null)
                else it.copy(isLoadingMore = true, error = null)
            }
            val loc = userLocation.value
            val result = marketRepo.searchListings(
                filters = current.filters,
                userLocation = loc,
                limit = pageSize,
                offset = offset,
                cacheResults = reset && current.filters.query.isBlank() && current.filters.activeFilterCount == 0
            )
            result.onSuccess { fetched ->
                val merged = if (reset) fetched else (current.listings + fetched).distinctBy { it.id }
                _homeState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        hasMore = fetched.size >= pageSize,
                        isShowingCache = false,
                        error = null,
                        listings = merged
                    )
                }
                if (reset && loc.latitude != null && loc.longitude != null &&
                    current.filters.query.isBlank() && current.filters.activeFilterCount == 0
                ) {
                    loadNearbyHighlights(loc)
                }
            }.onFailure { err ->
                _homeState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        error = err.message,
                        isShowingCache = it.listings.isNotEmpty()
                    )
                }
            }
        }
    }

    private fun loadNearbyHighlights(loc: UserLocation) {
        viewModelScope.launch {
            val res = marketRepo.searchListings(
                filters = SearchFilters(distance = DistanceFilter.KM_25, sort = SortOption.DISTANCE),
                userLocation = loc,
                limit = 10,
                offset = 0
            )
            res.onSuccess { list ->
                _homeState.update { it.copy(nearbyListings = list) }
            }
        }
    }

    fun fetchGpsLocation() {
        viewModelScope.launch {
            val loc = LocationHelper.getLastKnownLocation(getApplication())
            if (loc != null) {
                sessionStore.saveLocation(loc)
                _snackbarMessage.value = "Location updated to ${loc.displayLabel}"
                loadListings(reset = true)
            } else {
                _snackbarMessage.value = "Unable to detect GPS location. You can enter your city manually."
            }
        }
    }

    fun setManualLocation(state: String, city: String, locality: String) {
        val loc = UserLocation(
            state = state.trim(),
            city = city.trim(),
            locality = locality.trim(),
            isGps = false
        )
        sessionStore.saveLocation(loc)
        _homeState.value = _homeState.value.copy(
            filters = _homeState.value.filters.copy(cityFilter = loc.city.takeIf { it.isNotBlank() })
        )
        loadListings(reset = true)
    }

    fun clearLocation() {
        sessionStore.saveLocation(UserLocation())
        _homeState.update {
            it.copy(
                nearbyListings = emptyList(),
                filters = it.filters.copy(cityFilter = null, distance = DistanceFilter.ANYWHERE)
            )
        }
        loadListings(reset = true)
    }

    fun toggleFavourite(listingId: String) {
        if (!authRepo.isLoggedIn) {
            _snackbarMessage.value = "Sign in to save favourite items."
            return
        }
        val isFav = favouriteIds.value.contains(listingId)
        viewModelScope.launch {
            marketRepo.toggleFavourite(listingId, isFav)
                .onFailure { _snackbarMessage.value = it.message }
        }
    }

    // --- Auth ---
    fun clearAuthFeedback() {
        _authState.update { it.copy(error = null, infoMessage = null) }
    }

    fun signIn(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, error = null, infoMessage = null) }
            authRepo.signIn(email, password)
                .onSuccess {
                    _authState.update { it.copy(isLoading = false) }
                    onSuccess()
                }
                .onFailure { err ->
                    _authState.update { it.copy(isLoading = false, error = err.message) }
                }
        }
    }

    fun signUp(email: String, password: String, fullName: String, city: String, state: String, onSignedIn: () -> Unit) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, error = null, infoMessage = null) }
            authRepo.signUp(email, password, fullName, city, state)
                .onSuccess { result ->
                    when (result) {
                        is SignUpResult.SignedIn -> {
                            _authState.update { it.copy(isLoading = false) }
                            onSignedIn()
                        }
                        SignUpResult.VerificationEmailSent -> {
                            _authState.update {
                                it.copy(
                                    isLoading = false,
                                    infoMessage = "Account created! Please verify your email inbox before logging in."
                                )
                            }
                        }
                    }
                }
                .onFailure { err ->
                    _authState.update { it.copy(isLoading = false, error = err.message) }
                }
        }
    }

    fun recoverPassword(email: String) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, error = null, infoMessage = null) }
            authRepo.recoverPassword(email)
                .onSuccess {
                    _authState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = "If an account exists for that email, a password reset link has been sent."
                        )
                    }
                }
                .onFailure { err ->
                    _authState.update { it.copy(isLoading = false, error = err.message) }
                }
        }
    }

    fun signOut(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            authRepo.signOut()
            _snackbarMessage.value = "Signed out."
            onDone()
        }
    }

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            authRepo.deleteAccount()
                .onSuccess {
                    _snackbarMessage.value = "Your account has been permanently deleted."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.message }
        }
    }

    fun loadProfile(userId: String) {
        viewModelScope.launch {
            authRepo.fetchProfile(userId).onSuccess { profile ->
                _authState.update { it.copy(currentProfile = profile) }
            }
        }
    }

    fun saveProfile(
        fullName: String,
        bio: String,
        city: String,
        state: String,
        locality: String,
        phone: String?,
        showPhone: Boolean,
        newAvatarUri: Uri?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, error = null) }
            var avatarUrl = _authState.value.currentProfile?.avatarUrl
            if (newAvatarUri != null) {
                val upload = authRepo.uploadAvatar(getApplication(), newAvatarUri)
                upload.onSuccess { avatarUrl = it }
                    .onFailure {
                        _authState.update { s -> s.copy(isLoading = false, error = it.message) }
                        return@launch
                    }
            }
            authRepo.updateProfile(fullName, bio, city, state, locality, phone, showPhone, avatarUrl)
                .onSuccess { profile ->
                    _authState.update { it.copy(isLoading = false, currentProfile = profile) }
                    _snackbarMessage.value = "Profile updated."
                    onSuccess()
                }
                .onFailure { err ->
                    _authState.update { it.copy(isLoading = false, error = err.message) }
                }
        }
    }

    fun refreshNotifications() {
        viewModelScope.launch {
            chatRepo.getNotifications().onSuccess { list ->
                _notifications.value = list
                _unreadNotificationCount.value = list.count { !it.isRead }
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            chatRepo.markNotificationRead(id)
            _notifications.update { list -> list.map { if (it.id == id) it.copy(isRead = true) else it } }
            _unreadNotificationCount.value = _notifications.value.count { !it.isRead }
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            chatRepo.markAllNotificationsRead()
            _notifications.update { list -> list.map { it.copy(isRead = true) } }
            _unreadNotificationCount.value = 0
        }
    }

    fun updateListingStatus(listingId: String, status: ListingStatus, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            marketRepo.updateListingStatus(listingId, status)
                .onSuccess {
                    _snackbarMessage.value = "Listing marked as ${status.label}."
                    loadListings(reset = true)
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.message }
        }
    }

    fun deleteListing(listingId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            marketRepo.deleteListing(listingId)
                .onSuccess {
                    _snackbarMessage.value = "Listing deleted."
                    loadListings(reset = true)
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.message }
        }
    }

    override fun onCleared() {
        super.onCleared()
        chatRepo.unsubscribeChat()
        chatRepo.unsubscribeNotifications()
    }
}
