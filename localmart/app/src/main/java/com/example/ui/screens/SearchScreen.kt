package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.LocalMartApp
import com.example.R
import com.example.data.models.Listing
import com.example.data.models.SearchFilters
import com.example.data.remote.SupabaseConfig
import com.example.ui.components.CenterLoading
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorRetryBanner
import com.example.ui.components.FilterBottomSheet
import com.example.ui.components.ListingGridCard
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    initialCategoryId: String?,
    initialSubcategoryId: String?,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit
) {
    val context = LocalContext.current
    val marketRepo = (context.applicationContext as LocalMartApp).container.marketplaceRepository
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val location by viewModel.userLocation.collectAsStateWithLifecycle()
    val favIds by viewModel.favouriteIds.collectAsStateWithLifecycle()

    var filters by remember {
        mutableStateOf(
            SearchFilters(
                categoryId = initialCategoryId?.takeIf { it.isNotBlank() },
                subcategoryId = initialSubcategoryId?.takeIf { it.isNotBlank() }
            )
        )
    }
    var listings by remember { mutableStateOf<List<Listing>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val title = remember(categories, filters.categoryId, filters.subcategoryId) {
        val sub = categories.firstOrNull { it.id == filters.subcategoryId }?.name
        val cat = categories.firstOrNull { it.id == filters.categoryId }?.name
        sub ?: cat ?: "Browse Listings"
    }

    fun runSearch(reset: Boolean = true) {
        if (!SupabaseConfig.isConfigured) return
        val offset = if (reset) 0 else listings.size
        isLoading = true
        error = null
        scope.launch {
            marketRepo.searchListings(filters, location, limit = 20, offset = offset)
                .onSuccess { fetched ->
                    listings = if (reset) fetched else (listings + fetched).distinctBy { it.id }
                    hasMore = fetched.size >= 20
                    isLoading = false
                }
                .onFailure {
                    error = it.message
                    isLoading = false
                }
        }
    }

    LaunchedEffect(initialCategoryId, initialSubcategoryId) { runSearch(reset = true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        BadgedBox(
                            badge = {
                                if (filters.activeFilterCount > 0) {
                                    Badge { Text(filters.activeFilterCount.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.filters_title))
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = filters.query,
                onValueChange = { filters = filters.copy(query = it) },
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        runSearch(reset = true)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            error?.let { err ->
                ErrorRetryBanner(
                    message = err,
                    onRetry = { runSearch(reset = true) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (isLoading && listings.isEmpty()) {
                    item { CenterLoading() }
                } else if (listings.isEmpty()) {
                    item {
                        EmptyStateView(
                            illustrationRes = R.drawable.img_empty_listings,
                            title = stringResource(R.string.empty_listings_title),
                            body = stringResource(R.string.empty_listings_body),
                            actionLabel = stringResource(R.string.action_clear),
                            onAction = {
                                filters = SearchFilters()
                                runSearch(reset = true)
                            }
                        )
                    }
                } else {
                    val rows = listings.chunked(2)
                    items(rows, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                }

                if (hasMore) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                            OutlinedButton(onClick = { runSearch(reset = false) }) {
                                Text("Load more")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        FilterBottomSheet(
            current = filters,
            categories = categories,
            hasGpsLocation = location.latitude != null && location.longitude != null,
            onApply = {
                filters = it
                runSearch(reset = true)
            },
            onDismiss = { showFilterSheet = false }
        )
    }
}
