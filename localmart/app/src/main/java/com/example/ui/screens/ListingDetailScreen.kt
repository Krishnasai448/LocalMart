package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.LocalMartApp
import com.example.R
import com.example.data.models.Listing
import com.example.data.models.ListingStatus
import com.example.ui.components.CenterLoading
import com.example.ui.components.ErrorRetryBanner
import com.example.ui.components.ListingGridCard
import com.example.ui.theme.VerifiedBadgeGold
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.FormatUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingDetailScreen(
    listingId: String,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    onOpenEdit: (String) -> Unit,
    onOpenChat: (conversationId: String, otherName: String, otherUserId: String, listingTitle: String?) -> Unit,
    onRequireAuth: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as LocalMartApp
    val marketRepo = app.container.marketplaceRepository
    val chatRepo = app.container.chatRepository
    val scope = rememberCoroutineScope()

    val session by viewModel.session.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val favIds by viewModel.favouriteIds.collectAsStateWithLifecycle()

    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var listing by remember { mutableStateOf<Listing?>(null) }
    var sellerOtherListings by remember { mutableStateOf<List<Listing>>(emptyList()) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("") }

    fun load() {
        isLoading = true
        error = null
        scope.launch {
            marketRepo.getListingDetails(listingId, userLocation)
                .onSuccess { (item, others) ->
                    listing = item
                    sellerOtherListings = others
                    isLoading = false
                }
                .onFailure { err ->
                    error = err.message
                    isLoading = false
                }
        }
    }

    LaunchedEffect(listingId) { load() }

    val item = listing
    val isOwner = item != null && session?.userId == item.sellerId
    val isFav = favIds.contains(listingId)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item?.title.orEmpty(), maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (item != null) {
                        IconButton(onClick = { viewModel.toggleFavourite(item.id) }) {
                            Icon(
                                if (isFav) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Favourite",
                                tint = if (isFav) Color(0xFFFF5A5F) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = {
                                val shareText = "${item.title} — ${FormatUtils.formatPrice(item.price)} on LocalMart (${item.locality}, ${item.city})"
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share listing"))
                            }
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.action_share))
                        }
                        if (!isOwner) {
                            IconButton(onClick = {
                                if (session == null) onRequireAuth()
                                else showReportDialog = true
                            }) {
                                Icon(Icons.Outlined.Flag, contentDescription = stringResource(R.string.action_report))
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (item != null) {
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isOwner) {
                            OutlinedButton(
                                onClick = { onOpenEdit(item.id) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_edit))
                            }
                            Button(
                                onClick = {
                                    val next = if (item.status == ListingStatus.ACTIVE) ListingStatus.SOLD else ListingStatus.ACTIVE
                                    viewModel.updateListingStatus(item.id, next) { load() }
                                },
                                modifier = Modifier.weight(1.3f).height(48.dp)
                            ) {
                                Text(
                                    if (item.status == ListingStatus.ACTIVE) stringResource(R.string.profile_mark_sold)
                                    else stringResource(R.string.profile_reactivate)
                                )
                            }
                        } else {
                            if (!item.sellerPhone.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.sellerPhone}"))
                                        context.startActivity(dial)
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.detail_call_seller))
                                }
                            }
                            Button(
                                onClick = {
                                    if (session == null) {
                                        onRequireAuth()
                                    } else {
                                        scope.launch {
                                            chatRepo.getOrCreateConversation(item.id, item.sellerId)
                                                .onSuccess { convId ->
                                                    onOpenChat(convId, item.sellerName, item.sellerId, item.title)
                                                }
                                                .onFailure { viewModel.postMessage(it.message ?: "Unable to start chat.") }
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1.4f).height(48.dp).testTag("chat_seller_button")
                            ) {
                                Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.detail_chat_seller))
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (isLoading) {
            CenterLoading(Modifier.padding(padding))
        } else if (item == null) {
            Column(Modifier.padding(padding).padding(16.dp)) {
                ErrorRetryBanner(message = error ?: "Listing not found.", onRetry = { load() })
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
            ) {
                // Image carousel
                val gallery = remember(item) {
                    if (item.images.isNotEmpty()) item.images.map { it.imageUrl }
                    else listOfNotNull(item.coverImageUrl)
                }
                if (gallery.isNotEmpty()) {
                    val pagerState = rememberPagerState { gallery.size }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                            AsyncImage(
                                model = gallery[page],
                                contentDescription = "${item.title} photo ${page + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (gallery.size > 1) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(12.dp)
                            ) {
                                Text(
                                    "${pagerState.currentPage + 1}/${gallery.size}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Image,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = FormatUtils.formatPrice(item.price),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (item.isNegotiable) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    stringResource(R.string.negotiable),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (item.status == ListingStatus.SOLD) {
                            Surface(
                                color = Color(0xFF111827),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    stringResource(R.string.detail_sold_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Text(text = item.title, style = MaterialTheme.typography.headlineSmall)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = listOfNotNull(
                                "${item.locality}, ${item.city}",
                                FormatUtils.formatDistance(item.distanceKm),
                                FormatUtils.formatRelativeDate(item.createdAt).takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider()

                    Text(stringResource(R.string.detail_details), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DetailPill("Condition", item.condition.label, Modifier.weight(1f))
                        if (!item.brand.isNullOrBlank()) {
                            DetailPill("Brand", item.brand, Modifier.weight(1f))
                        }
                    }

                    Text(stringResource(R.string.detail_description), style = MaterialTheme.typography.titleMedium)
                    Text(item.description, style = MaterialTheme.typography.bodyMedium)

                    HorizontalDivider()

                    // Seller card
                    Text(stringResource(R.string.detail_seller), style = MaterialTheme.typography.titleMedium)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!item.sellerAvatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.sellerAvatar,
                                    contentDescription = item.sellerName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp).clip(CircleShape)
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.sellerName, style = MaterialTheme.typography.titleMedium)
                                    if (item.sellerVerified) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Rounded.Verified,
                                            contentDescription = stringResource(R.string.verified_seller),
                                            tint = VerifiedBadgeGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    "${item.city}, ${item.state}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Safety tip
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.detail_safety_tip),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    if (isOwner) {
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }

                    // Seller's other listings
                    if (sellerOtherListings.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.detail_other_listings), style = MaterialTheme.typography.titleMedium)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(sellerOtherListings, key = { it.id }) { other ->
                                ListingGridCard(
                                    listing = other,
                                    isFavourite = favIds.contains(other.id),
                                    onClick = { onOpenListing(other.id) },
                                    onToggleFavourite = { viewModel.toggleFavourite(other.id) },
                                    modifier = Modifier.width(164.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog && item != null) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text(stringResource(R.string.report_title)) },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it.take(1000) },
                    placeholder = { Text(stringResource(R.string.report_hint)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reportReason.trim().length >= 3) {
                            scope.launch {
                                marketRepo.reportListing(item.id, reportReason)
                                    .onSuccess {
                                        showReportDialog = false
                                        reportReason = ""
                                        viewModel.postMessage(context.getString(R.string.report_submitted))
                                    }
                                    .onFailure { viewModel.postMessage(it.message ?: "Could not submit report.") }
                            }
                        }
                    }
                ) { Text(stringResource(R.string.action_send)) }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showDeleteConfirm && item != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete listing?") },
            text = { Text("This permanently removes your listing and its uploaded photos.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteListing(item.id) { onBack() }
                    }
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun DetailPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}
