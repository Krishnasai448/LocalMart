package com.example.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.LocalMartApp
import com.example.R
import com.example.data.models.ChatMessage
import com.example.data.models.ConversationSummary
import com.example.data.remote.SupabaseConfig
import com.example.ui.components.BackendSetupBanner
import com.example.ui.components.CenterLoading
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorRetryBanner
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.FormatUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsListScreen(
    viewModel: MainViewModel,
    onOpenThread: (ConversationSummary) -> Unit,
    onNavigateToAuth: () -> Unit
) {
    val context = LocalContext.current
    val chatRepo = (context.applicationContext as LocalMartApp).container.chatRepository
    val scope = rememberCoroutineScope()
    val session by viewModel.session.collectAsStateWithLifecycle()

    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var conversations by remember { mutableStateOf<List<ConversationSummary>>(emptyList()) }

    fun load() {
        if (session == null || !SupabaseConfig.isConfigured) return
        isLoading = true
        error = null
        scope.launch {
            chatRepo.getConversations()
                .onSuccess {
                    conversations = it
                    isLoading = false
                }
                .onFailure {
                    error = it.message
                    isLoading = false
                }
        }
    }

    LaunchedEffect(session?.userId) { load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.chats_title)) },
                actions = {
                    if (session != null) {
                        IconButton(onClick = { load() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh chats")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (session == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                EmptyStateView(
                    illustrationRes = R.drawable.img_empty_chats,
                    title = stringResource(R.string.chats_title),
                    body = "Sign in to chat securely with local buyers and sellers in real time.",
                    actionLabel = stringResource(R.string.auth_login),
                    onAction = onNavigateToAuth
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!SupabaseConfig.isConfigured) {
                item { BackendSetupBanner() }
            }
            error?.let { err ->
                item { ErrorRetryBanner(message = err, onRetry = { load() }) }
            }
            if (isLoading && conversations.isEmpty()) {
                item { CenterLoading() }
            } else if (conversations.isEmpty()) {
                item {
                    EmptyStateView(
                        illustrationRes = R.drawable.img_empty_chats,
                        title = stringResource(R.string.chats_empty_title),
                        body = stringResource(R.string.chats_empty_body)
                    )
                }
            } else {
                items(conversations, key = { it.id }) { conv ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenThread(conv) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!conv.listingImageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = conv.listingImageUrl,
                                        contentDescription = conv.listingTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        conv.otherUserName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        FormatUtils.formatRelativeDate(conv.lastMessageAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!conv.listingTitle.isNullOrBlank()) {
                                    Text(
                                        conv.listingTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        conv.lastMessageText.ifBlank { "Started a conversation" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (conv.unreadCount > 0) {
                                        Spacer(Modifier.width(6.dp))
                                        Badge { Text(conv.unreadCount.toString()) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThreadScreen(
    conversationId: String,
    otherName: String,
    otherUserId: String,
    listingTitle: String?,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val chatRepo = (context.applicationContext as LocalMartApp).container.chatRepository
    val scope = rememberCoroutineScope()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val myId = session?.userId

    val messages = remember { mutableStateListOf<ChatMessage>() }
    val listState = rememberLazyListState()
    var messageInput by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isSending by remember { mutableStateOf(false) }
    var isBlocked by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("") }

    LaunchedEffect(conversationId) {
        isLoading = true
        chatRepo.getMessages(conversationId).onSuccess { loaded ->
            messages.clear()
            messages.addAll(loaded)
            if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
        }
        isBlocked = chatRepo.getBlockedUserIds().contains(otherUserId)
        isLoading = false

        // Subscribe to Supabase Realtime for live incoming messages
        chatRepo.subscribeToConversation(conversationId)
        chatRepo.incomingMessages.collect { incoming ->
            if (incoming.conversationId == conversationId && messages.none { it.id == incoming.id }) {
                messages.add(incoming)
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
    }

    DisposableEffect(conversationId) {
        onDispose { chatRepo.unsubscribeChat() }
    }

    fun send() {
        val text = messageInput.trim()
        if (text.isEmpty() || isSending || isBlocked) return
        isSending = true
        messageInput = ""
        scope.launch {
            chatRepo.sendMessage(conversationId, text)
                .onSuccess { saved ->
                    if (messages.none { it.id == saved.id }) {
                        messages.add(saved)
                        listState.animateScrollToItem(messages.lastIndex)
                    }
                }
                .onFailure {
                    messageInput = text
                    viewModel.postMessage(it.message ?: "Failed to send message.")
                }
            isSending = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(otherName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        if (!listingTitle.isNullOrBlank()) {
                            Text(
                                listingTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = {
                                    Text(if (isBlocked) stringResource(R.string.action_unblock) else stringResource(R.string.action_block))
                                },
                                onClick = {
                                    showMenu = false
                                    scope.launch {
                                        if (isBlocked) {
                                            chatRepo.unblockUser(otherUserId).onSuccess {
                                                isBlocked = false
                                                viewModel.postMessage("User unblocked.")
                                            }
                                        } else {
                                            chatRepo.blockUser(otherUserId).onSuccess {
                                                isBlocked = true
                                                viewModel.postMessage("User blocked.")
                                            }
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_report)) },
                                onClick = {
                                    showMenu = false
                                    showReportDialog = true
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
            ) {
                if (isBlocked) {
                    Text(
                        stringResource(R.string.chat_blocked_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = messageInput,
                            onValueChange = { messageInput = it.take(2000) },
                            placeholder = { Text(stringResource(R.string.chat_message_hint)) },
                            maxLines = 3,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f).testTag("chat_message_input")
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            onClick = { send() },
                            modifier = Modifier.size(48.dp).testTag("chat_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.action_send),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (isLoading) {
            CenterLoading(Modifier.padding(padding))
        } else if (messages.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Say hello and ask about availability or local pickup!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == myId
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isMine) 16.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 16.dp
                            ),
                            color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.widthIn(max = 290.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = msg.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = FormatUtils.formatChatTime(msg.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report conversation") },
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
                                chatRepo.reportConversation(conversationId, otherUserId, reportReason)
                                    .onSuccess {
                                        showReportDialog = false
                                        reportReason = ""
                                        viewModel.postMessage("Report submitted.")
                                    }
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
}
