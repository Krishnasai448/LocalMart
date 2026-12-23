package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.LocalMartApp
import com.example.R
import com.example.data.models.ContactPreference
import com.example.data.models.ListingCondition
import com.example.data.models.ListingImage
import com.example.data.models.ListingStatus
import com.example.data.remote.SupabaseConfig
import com.example.data.repository.ListingDraftInput
import com.example.ui.components.BackendSetupBanner
import com.example.ui.components.EmptyStateView
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.LocationHelper
import kotlinx.coroutines.launch
import java.io.File

private sealed class PhotoItem {
    data class Existing(val image: ListingImage) : PhotoItem()
    data class Local(val uri: Uri) : PhotoItem()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SellScreen(
    viewModel: MainViewModel,
    editingListingId: String? = null,
    onNavigateToAuth: () -> Unit,
    onPublished: (listingId: String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val app = context.applicationContext as LocalMartApp
    val marketRepo = app.container.marketplaceRepository
    val scope = rememberCoroutineScope()

    val session by viewModel.session.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val topCategories = remember(categories) { categories.filter { it.parentId == null } }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf("") }
    var selectedSubcategoryId by remember { mutableStateOf<String?>(null) }
    var condition by remember { mutableStateOf(ListingCondition.GOOD) }
    var isNegotiable by remember { mutableStateOf(true) }
    var contactPref by remember { mutableStateOf(ContactPreference.CHAT_ONLY) }
    var stateText by remember { mutableStateOf(userLocation.state) }
    var cityText by remember { mutableStateOf(userLocation.city) }
    var localityText by remember { mutableStateOf(userLocation.locality) }
    var latitude by remember { mutableStateOf(userLocation.latitude) }
    var longitude by remember { mutableStateOf(userLocation.longitude) }

    val photos = remember { mutableStateListOf<PhotoItem>() }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var categoryExpanded by remember { mutableStateOf(false) }
    var subcategoryExpanded by remember { mutableStateOf(false) }

    var isSubmitting by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var publishedId by remember { mutableStateOf<String?>(null) }

    // Pre-fill when editing existing listing
    LaunchedEffect(editingListingId) {
        if (!editingListingId.isNullOrBlank()) {
            marketRepo.getListingDetails(editingListingId, userLocation).onSuccess { (listing, _) ->
                title = listing.title
                description = listing.description
                priceText = listing.price.toLong().toString()
                brand = listing.brand.orEmpty()
                selectedCategoryId = listing.categoryId
                selectedSubcategoryId = listing.subcategoryId
                condition = listing.condition
                isNegotiable = listing.isNegotiable
                contactPref = listing.contactPreference
                stateText = listing.state
                cityText = listing.city
                localityText = listing.locality
                latitude = listing.latitude
                longitude = listing.longitude
                photos.clear()
                listing.images.forEach { photos.add(PhotoItem.Existing(it)) }
            }
        }
    }

    val subcategories = remember(categories, selectedCategoryId) {
        categories.filter { it.parentId == selectedCategoryId && selectedCategoryId.isNotBlank() }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        val remaining = (8 - photos.size).coerceAtLeast(0)
        uris.take(remaining).forEach { photos.add(PhotoItem.Local(it)) }
        if (uris.size > remaining) {
            viewModel.postMessage("Maximum 8 photos allowed per listing.")
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingCameraUri != null && photos.size < 8) {
            photos.add(PhotoItem.Local(pendingCameraUri!!))
        }
        pendingCameraUri = null
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
        val photoFile = File(dir, "localmart_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera()
        else viewModel.postMessage("Camera permission denied. You can choose photos from your gallery.")
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            scope.launch {
                LocationHelper.getLastKnownLocation(context)?.let { loc ->
                    latitude = loc.latitude
                    longitude = loc.longitude
                    if (stateText.isBlank()) stateText = loc.state
                    if (cityText.isBlank()) cityText = loc.city
                    if (localityText.isBlank()) localityText = loc.locality
                    viewModel.postMessage("Approximate GPS attached to listing.")
                }
            }
        }
    }

    fun submit(targetStatus: ListingStatus) {
        formError = null
        val price = priceText.toDoubleOrNull()
        when {
            !SupabaseConfig.isConfigured -> formError = "Connect your Supabase backend first."
            title.trim().length < 3 -> formError = "Enter a product title (at least 3 characters)."
            selectedCategoryId.isBlank() -> formError = "Select a product category."
            description.trim().length < 5 -> formError = "Add a short description (at least 5 characters)."
            price == null || price < 0 -> formError = "Enter a valid price (0 for free items)."
            stateText.isBlank() || cityText.isBlank() || localityText.isBlank() ->
                formError = "Enter State, City, and Area/Locality."
            else -> {
                isSubmitting = true
                uploadProgress = 0.05f
                progressLabel = "Saving listing…"
                val existingImgs = photos.filterIsInstance<PhotoItem.Existing>().map { it.image }
                val newUris = photos.filterIsInstance<PhotoItem.Local>().map { it.uri }

                scope.launch {
                    val res = marketRepo.publishOrUpdateListing(
                        context = context,
                        input = ListingDraftInput(
                            existingId = editingListingId,
                            title = title,
                            description = description,
                            categoryId = selectedCategoryId,
                            subcategoryId = selectedSubcategoryId,
                            price = price,
                            condition = condition,
                            brand = brand,
                            state = stateText,
                            city = cityText,
                            locality = localityText,
                            latitude = latitude,
                            longitude = longitude,
                            isNegotiable = isNegotiable,
                            contactPreference = contactPref,
                            status = targetStatus
                        ),
                        newPhotoUris = newUris,
                        keptExistingImages = existingImgs,
                        onProgress = { uploaded, total, statusText ->
                            progressLabel = statusText
                            uploadProgress = if (total > 0) (uploaded.toFloat() / total.toFloat()).coerceIn(0.08f, 1f) else 0.7f
                        }
                    )
                    isSubmitting = false
                    res.onSuccess { id ->
                        viewModel.loadListings(reset = true)
                        if (targetStatus == ListingStatus.DRAFT) {
                            viewModel.postMessage("Draft saved.")
                            onPublished(id)
                        } else {
                            publishedId = id
                        }
                    }.onFailure { err ->
                        formError = err.message
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (editingListingId.isNullOrBlank()) stringResource(R.string.sell_title)
                        else stringResource(R.string.sell_edit_title)
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (session == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                EmptyStateView(
                    illustrationRes = R.drawable.img_welcome_hero,
                    title = stringResource(R.string.sell_title),
                    body = stringResource(R.string.sell_sign_in_prompt),
                    actionLabel = stringResource(R.string.auth_login),
                    onAction = onNavigateToAuth
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!SupabaseConfig.isConfigured) {
                BackendSetupBanner()
            }

            // Photos section
            Text(
                text = "${stringResource(R.string.sell_photos_label)} (${photos.size}/8)",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.sell_photo_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = photos.size < 8 && !isSubmitting,
                    modifier = Modifier.weight(1f).testTag("pick_gallery_button")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sell_add_gallery))
                }
                OutlinedButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) launchCamera()
                        else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                    },
                    enabled = photos.size < 8 && !isSubmitting,
                    modifier = Modifier.weight(1f).testTag("capture_camera_button")
                ) {
                    Icon(Icons.Outlined.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sell_add_camera))
                }
            }

            if (photos.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(photos) { idx, item ->
                        val model: Any = when (item) {
                            is PhotoItem.Existing -> item.image.imageUrl
                            is PhotoItem.Local -> item.uri
                        }
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            AsyncImage(
                                model = model,
                                contentDescription = "Selected photo ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (idx == 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(4.dp)
                                ) {
                                    Text(
                                        "Cover",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            // Remove button
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .clickable { photos.removeAt(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove photo",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            // Reorder right button
                            if (idx < photos.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .clickable {
                                            val moved = photos.removeAt(idx)
                                            photos.add(idx + 1, moved)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Move photo right",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Title & Description
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = { Text(stringResource(R.string.sell_field_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("sell_title_input")
            )

            // Category Dropdown
            val selectedCategoryName = topCategories.firstOrNull { it.id == selectedCategoryId }?.name.orEmpty()
            ExposedDropdownMenuBox(
                expanded = categoryExpanded,
                onExpandedChange = { categoryExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedCategoryName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.sell_field_category)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false }
                ) {
                    topCategories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.name) },
                            onClick = {
                                selectedCategoryId = cat.id
                                selectedSubcategoryId = null
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }

            // Subcategory Dropdown
            if (subcategories.isNotEmpty()) {
                val subName = subcategories.firstOrNull { it.id == selectedSubcategoryId }?.name.orEmpty()
                ExposedDropdownMenuBox(
                    expanded = subcategoryExpanded,
                    onExpandedChange = { subcategoryExpanded = it }
                ) {
                    OutlinedTextField(
                        value = subName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.sell_field_subcategory)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subcategoryExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = subcategoryExpanded,
                        onDismissRequest = { subcategoryExpanded = false }
                    ) {
                        subcategories.forEach { sub ->
                            DropdownMenuItem(
                                text = { Text(sub.name) },
                                onClick = {
                                    selectedSubcategoryId = sub.id
                                    subcategoryExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(4000) },
                label = { Text(stringResource(R.string.sell_field_description)) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().testTag("sell_description_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text(stringResource(R.string.sell_field_price)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("sell_price_input")
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it.take(80) },
                    label = { Text(stringResource(R.string.sell_field_brand)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Price is negotiable", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = isNegotiable, onCheckedChange = { isNegotiable = it })
            }

            // Condition chips
            Text(stringResource(R.string.sell_field_condition), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ListingCondition.entries.forEach { cond ->
                    FilterChip(
                        selected = condition == cond,
                        onClick = { condition = cond },
                        label = { Text(cond.label) }
                    )
                }
            }

            // Contact preference
            Text(stringResource(R.string.sell_contact_pref), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContactPreference.entries.forEach { pref ->
                    FilterChip(
                        selected = contactPref == pref,
                        onClick = { contactPref = pref },
                        label = { Text(pref.label) }
                    )
                }
            }

            // Location
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Item location (address stays private)", style = MaterialTheme.typography.titleSmall)
                TextButton(
                    onClick = {
                        if (LocationHelper.hasLocationPermission(context)) {
                            scope.launch {
                                LocationHelper.getLastKnownLocation(context)?.let { loc ->
                                    latitude = loc.latitude
                                    longitude = loc.longitude
                                    if (stateText.isBlank()) stateText = loc.state
                                    if (cityText.isBlank()) cityText = loc.city
                                    if (localityText.isBlank()) localityText = loc.locality
                                    viewModel.postMessage("GPS coordinates attached.")
                                }
                            }
                        } else {
                            locationPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }
                    }
                ) {
                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (latitude != null) "GPS attached" else "Use GPS")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = stateText,
                    onValueChange = { stateText = it },
                    label = { Text(stringResource(R.string.sell_field_state)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cityText,
                    onValueChange = { cityText = it },
                    label = { Text(stringResource(R.string.sell_field_city)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = localityText,
                onValueChange = { localityText = it },
                label = { Text(stringResource(R.string.sell_field_locality)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Upload Progress
            if (isSubmitting) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = progressLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            formError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { submit(ListingStatus.DRAFT) },
                    enabled = !isSubmitting && SupabaseConfig.isConfigured,
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text(stringResource(R.string.sell_save_draft))
                }
                Button(
                    onClick = { submit(ListingStatus.ACTIVE) },
                    enabled = !isSubmitting && SupabaseConfig.isConfigured,
                    modifier = Modifier.weight(1.4f).height(50.dp).testTag("publish_listing_button")
                ) {
                    Text(
                        if (isSubmitting) stringResource(R.string.sell_publishing)
                        else stringResource(R.string.sell_publish)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    publishedId?.let { id ->
        AlertDialog(
            onDismissRequest = {
                publishedId = null
                onPublished(id)
            },
            icon = {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = { Text(stringResource(R.string.sell_success_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sell_success_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        publishedId = null
                        onPublished(id)
                    }
                ) { Text("View listing") }
            }
        )
    }
}
