package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.SupabaseConfig
import com.example.ui.components.BackendSetupBanner
import com.example.ui.components.CenterLoading
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorRetryBanner
import com.example.ui.components.FilterBottomSheet
import com.example.ui.components.ListingGridCard
import com.example.ui.components.ListingListCard
import com.example.ui.components.LocationPickerSheet
import com.example.ui.components.categoryIcon
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.LocationHelper

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenListing: (String) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSell: () -> Unit,
    onOpenCategorySearch: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val state by viewModel.homeState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val recentlyViewed by viewModel.recentlyViewed.collectAsStateWithLifecycle()
    val favIds by viewModel.favouriteIds.collectAsStateWithLifecycle()
    val location by viewModel.userLocation.collectAsStateWithLifecycle()
    val unreadNotifs by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()

    var showLocationSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.fetchGpsLocation()
        } else {
            viewModel.postMessage("Location permission denied. You can choose a city manually.")
        }
    }

    val topCategories = remember(categories) { categories.filter { it.parentId == null } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Brand & Location Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_localmart_logo),
                            contentDescription = "LocalMart logo",
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier
                                    .clickable { showLocationSheet = true }
                                    .testTag("location_selector"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = location.displayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Change location",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.refreshAll() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                        }
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotifs > 0) {
                                        Badge { Text(unreadNotifs.coerceAtMost(99).toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Outlined.Notifications,
                                    contentDescription = stringResource(R.string.profile_notifications)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Search bar + Filter button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.filters.query,
                        onValueChange = { viewModel.updateQuery(it) },
                        placeholder = {
                            Text(
                                stringResource(R.string.search_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                viewModel.submitSearch()
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_search_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (state.filters.activeFilterCount > 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.background
                        },
                        tonalElevation = 1.dp,
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("open_filters_button")
                    ) {
                        Box(
                            modifier = Modifier.size(52.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BadgedBox(
                                badge = {
                                    if (state.filters.activeFilterCount > 0) {
                                        Badge { Text(state.filters.activeFilterCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Outlined.Tune,
                                    contentDescription = stringResource(R.string.filters_title),
                                    tint = if (state.filters.activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Backend setup banner if unconfigured
        if (!SupabaseConfig.isConfigured) {
            item {
                BackendSetupBanner(modifier = Modifier.padding(horizontal = 16.dp))
            }
        }

        // Offline cache indicator
        if (state.isShowingCache && state.listings.isNotEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.offline_banner),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Error banner with retry
        state.error?.let { err ->
            item {
                ErrorRetryBanner(
                    message = err,
                    onRetry = { viewModel.loadListings(reset = true) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Categories Row
        if (topCategories.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.section_categories),
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = onOpenCategories) {
                        Text(stringResource(R.string.see_all))
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(topCategories.take(10), key = { it.id }) { cat ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(72.dp)
                                .clickable { onOpenCategorySearch(cat.id) }
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = categoryIcon(cat.iconName),
                                        contentDescription = cat.name,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Nearby Highlights when GPS is active
        if (state.nearbyListings.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.section_nearby),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.nearbyListings, key = { "nearby_${it.id}" }) { listing ->
                        ListingGridCard(
                            listing = listing,
                            isFavourite = favIds.contains(listing.id),
                            onClick = { onOpenListing(listing.id) },
                            onToggleFavourite = { viewModel.toggleFavourite(listing.id) },
                            modifier = Modifier.width(172.dp)
                        )
                    }
                }
            }
        }

        // Recently Viewed (from Room cache)
        if (recentlyViewed.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.section_recently_viewed),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(recentlyViewed, key = { "recent_${it.id}" }) { listing ->
                        ListingGridCard(
                            listing = listing,
                            isFavourite = favIds.contains(listing.id),
                            onClick = { onOpenListing(listing.id) },
                            onToggleFavourite = { viewModel.toggleFavourite(listing.id) },
                            modifier = Modifier.width(164.dp)
                        )
                    }
                }
            }
        }

        // Feed header + Grid/List toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.section_recent),
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(
                    onClick = { viewModel.toggleViewMode() },
                    modifier = Modifier.testTag("toggle_view_mode_button")
                ) {
                    Icon(
                        imageVector = if (state.isGridView) Icons.Outlined.ViewAgenda else Icons.Outlined.GridView,
                        contentDescription = if (state.isGridView) stringResource(R.string.view_list) else stringResource(R.string.view_grid)
                    )
                }
            }
        }

        // Feed body
        if (state.isLoading && state.listings.isEmpty()) {
            item { CenterLoading() }
        } else if (state.listings.isEmpty()) {
            item {
                EmptyStateView(
                    illustrationRes = R.drawable.img_empty_listings,
                    title = stringResource(R.string.empty_listings_title),
                    body = stringResource(R.string.empty_listings_body),
                    actionLabel = stringResource(R.string.sell_title),
                    onAction = onOpenSell
                )
            }
        } else if (state.isGridView) {
            val rows = state.listings.chunked(2)
            items(rows, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ListingGridCard(
                        listing = pair[0],
                        isFavourite = favIds.contains(pair[0].id),
                        onClick = { onOpenListing(pair[0].id) },
                        onToggleFavourite = { viewModel.toggleFavourite(pair[0].id) },
                        modifier = Modifier.weight(1f)
                    )
                    if (pair.size > 1) {
                        ListingGridCard(
                            listing = pair[1],
                            isFavourite = favIds.contains(pair[1].id),
                            onClick = { onOpenListing(pair[1].id) },
                            onToggleFavourite = { viewModel.toggleFavourite(pair[1].id) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(state.listings, key = { it.id }) { listing ->
                ListingListCard(
                    listing = listing,
                    isFavourite = favIds.contains(listing.id),
                    onClick = { onOpenListing(listing.id) },
                    onToggleFavourite = { viewModel.toggleFavourite(listing.id) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Load More pagination
        if (state.hasMore) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isLoadingMore) {
                        CenterLoading()
                    } else {
                        OutlinedButton(onClick = { viewModel.loadListings(reset = false) }) {
                            Text("Load more listings")
                        }
                    }
                }
            }
        }
    }

    if (showLocationSheet) {
        LocationPickerSheet(
            currentLocation = location,
            onUseGpsClick = {
                if (LocationHelper.hasLocationPermission(context)) {
                    viewModel.fetchGpsLocation()
                } else {
                    locationPermLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    )
                }
            },
            onSaveManual = { st, city, loc -> viewModel.setManualLocation(st, city, loc) },
            onClearLocation = { viewModel.clearLocation() },
            onDismiss = { showLocationSheet = false }
        )
    }

    if (showFilterSheet) {
        FilterBottomSheet(
            current = state.filters,
            categories = categories,
            hasGpsLocation = location.latitude != null && location.longitude != null,
            onApply = { viewModel.updateFilters(it) },
            onDismiss = { showFilterSheet = false }
        )
    }
}
