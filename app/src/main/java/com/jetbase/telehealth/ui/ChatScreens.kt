package com.jetbase.telehealth.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jetbase.telehealth.data.ChatMessage
import com.jetbase.telehealth.data.ChatThread
import com.jetbase.telehealth.data.UiState
import kotlinx.coroutines.flow.Flow

@Composable
fun ChatListScreen(
    chatsState: UiState<List<ChatThread>>,
    onBackClick: () -> Unit,
    onOpenThread: (ChatThread) -> Unit,
    onBrowseClinicians: () -> Unit
) {
    Scaffold(
        topBar = {
            TeleHealthTopBar(
                title = "Care Messages",
                subtitle = "Encrypted participant-only conversations",
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            when (chatsState) {
                is UiState.Loading -> TeleHealthLoadingView("Loading conversations...")
                is UiState.Error -> {
                    Column(modifier = Modifier.padding(16.dp)) {
                        TeleHealthBanner(message = chatsState.message, severity = BannerSeverity.ERROR)
                    }
                }
                is UiState.Success -> {
                    val threads = chatsState.data
                    if (threads.isEmpty()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            TeleHealthEmptyView(
                                icon = Icons.Default.Chat,
                                title = "No messages yet",
                                description = "Start a conversation with a clinician from the Care tab.",
                                actionLabel = "Find Clinicians",
                                onAction = onBrowseClinicians
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(threads, key = { it.id }) { thread ->
                                TeleHealthCard(
                                    onClick = { onOpenThread(thread) },
                                    testTag = "chat_thread_${thread.id}"
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(thread.doctorName, style = MaterialTheme.typography.titleMedium)
                                        val timeMillis = thread.lastMessageAt?.toDate()?.time ?: thread.updatedAt?.toDate()?.time ?: 0L
                                        if (timeMillis > 0L) {
                                            Text(
                                                text = formatMillisDateTime(timeMillis),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = thread.lastMessage.ifBlank { "No messages yet" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatDetailScreen(
    thread: ChatThread,
    currentUserId: String,
    messagesFlow: Flow<UiState<List<ChatMessage>>>,
    onSendMessage: (String, () -> Unit) -> Unit,
    onBackClick: () -> Unit
) {
    val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
    var messageDraft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TeleHealthTopBar(
                title = thread.doctorName,
                subtitle = "Direct Care Messaging",
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .imePadding()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                when (val state = messagesState) {
                    is UiState.Loading -> TeleHealthLoadingView("Loading conversation...")
                    is UiState.Error -> {
                        Column(modifier = Modifier.padding(16.dp)) {
                            TeleHealthBanner(message = state.message, severity = BannerSeverity.ERROR)
                        }
                    }
                    is UiState.Success -> {
                        if (state.data.isEmpty()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                TeleHealthEmptyView(
                                    icon = Icons.Default.Chat,
                                    title = "Start the conversation",
                                    description = "Send a secure message to ${thread.doctorName}."
                                )
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(state.data, key = { it.id }) { msg ->
                                    val isMine = msg.senderId == currentUserId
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
                                            color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                            contentColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            tonalElevation = 1.dp,
                                            modifier = Modifier.widthIn(max = 300.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = msg.senderName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                                    else MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(text = msg.body, style = MaterialTheme.typography.bodyMedium)
                                                val ts = msg.createdAt?.toDate()?.time ?: 0L
                                                if (ts > 0L) {
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = formatMillisDateTime(ts),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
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

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TeleHealthTextField(
                        value = messageDraft,
                        onValueChange = { messageDraft = it },
                        label = "Message",
                        placeholder = "Write a message...",
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.weight(1f),
                        testTag = "chat_message_input"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = {
                            val trimmed = messageDraft.trim()
                            if (trimmed.isNotEmpty()) {
                                onSendMessage(trimmed) { messageDraft = "" }
                            }
                        },
                        enabled = messageDraft.trim().isNotEmpty(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message"
                        )
                    }
                }
            }
        }
    }
}
