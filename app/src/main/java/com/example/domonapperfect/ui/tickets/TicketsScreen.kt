package com.example.domonapperfect.ui.tickets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.domonapperfect.data.network.ApartmentDto
import com.example.domonapperfect.data.network.AppealDto
import com.example.domonapperfect.data.network.AppealThemeDto
import com.example.domonapperfect.ui.main.FullScreenImageDialog
import com.example.domonapperfect.ui.main.formatCallTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val MAX_TICKET_IMAGES = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketsScreen(
    viewModel: TicketsViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var fullScreenImageUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (uiState.tickets == null && !uiState.isLoading) {
            viewModel.loadTickets()
        }
    }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        viewModel.clearActionMessage()
    }

    LaunchedEffect(uiState.ticketCreated) {
        if (uiState.ticketCreated) {
            showCreateDialog = false
            viewModel.resetTicketCreated()
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    viewModel.loadCreateFormData()
                    showCreateDialog = true
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = "Создать заявку")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.onSearchChanged(it) },
                    placeholder = { Text("Поиск заявок...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    viewModel.onSearchChanged("")
                                    viewModel.loadTickets(refresh = true)
                                }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.loadTickets(refresh = true) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    Text("Найти")
                }
            }

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.loadTickets(refresh = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    uiState.isLoading && uiState.tickets == null -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.error != null && uiState.tickets.isNullOrEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = uiState.error ?: "Ошибка загрузки заявок",
                                    color = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(onClick = { viewModel.loadTickets(refresh = true) }) {
                                    Text("Повторить")
                                }
                            }
                        }
                    }

                    uiState.tickets.isNullOrEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Assignment,
                                    contentDescription = null,
                                    modifier = Modifier.size(56.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Заявок пока нет",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Нажмите +, чтобы создать обращение в УК ПИК",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    else -> {
                        val list = uiState.tickets.orEmpty()
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = 88.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = list,
                                key = { it.effectiveTicketId ?: "${it.createdOn}_${it.title}" }
                            ) { ticket ->
                                TicketListItem(
                                    ticket = ticket,
                                    onClick = { viewModel.openTicket(ticket) }
                                )
                            }

                            if (uiState.hasMore) {
                                item(key = "load_more_tickets") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (uiState.isLoadingMore) {
                                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                        } else {
                                            OutlinedButton(onClick = { viewModel.loadMoreTickets() }) {
                                                Text("Загрузить ещё")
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
    }

    val selectedTicket = uiState.selectedTicket
    if (selectedTicket != null) {
        TicketDetailDialog(
            ticket = selectedTicket,
            messages = uiState.messages,
            isLoadingDetails = uiState.isLoadingDetails,
            isSendingMessage = uiState.isSendingMessage,
            onDismiss = { viewModel.closeTicket() },
            onSendReply = { text, files ->
                selectedTicket.effectiveTicketId?.let { id ->
                    viewModel.sendReply(id, text, files)
                }
            },
            onEvaluate = { rating, comment ->
                selectedTicket.effectiveTicketId?.let { id ->
                    viewModel.evaluateTicket(id, rating, comment)
                }
            },
            onReturnTicket = {
                selectedTicket.effectiveTicketId?.let { id ->
                    viewModel.returnTicket(id)
                }
            },
            onImageClick = { fullScreenImageUrl = it }
        )
    }

    if (showCreateDialog) {
        CreateTicketDialog(
            themes = uiState.themes,
            apartments = uiState.apartments,
            isLoadingMeta = uiState.isLoadingCreateMeta,
            isSubmitting = uiState.isCreatingTicket,
            onDismiss = { showCreateDialog = false },
            onSubmit = { theme, apartment, description, files ->
                viewModel.createTicket(
                    eventMessage = theme?.supportHelpType ?: "Support",
                    themeId = theme?.id ?: "",
                    propertyId = apartment?.propertyId ?: "",
                    description = description,
                    imageFiles = files
                )
            }
        )
    }

    if (fullScreenImageUrl != null) {
        FullScreenImageDialog(
            imageUrl = fullScreenImageUrl!!,
            onDismiss = { fullScreenImageUrl = null }
        )
    }
}

@Composable
private fun TicketListItem(
    ticket: AppealDto,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ticket.title?.takeIf { it.isNotBlank() }
                        ?: ticket.eventMessage?.takeIf { it.isNotBlank() }
                        ?: "Обращение в поддержку",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TicketStatusBadge(status = ticket.ticketStatus, label = ticket.statusLabel)
            }

            if (!ticket.body.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = ticket.body,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatCallTime(ticket.createdOn),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val rating = ticket.rating
                if (rating != null && rating > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "$rating/5",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketStatusBadge(
    status: String?,
    label: String
) {
    val (bgColor, textColor) = when (status) {
        "Processed" -> Color(0xFFE8F5E9) to Color(0xFF1B5E20)
        "InProgress" -> Color(0xFFE3F2FD) to Color(0xFF0D47A1)
        "Unprocessed" -> Color(0xFFFFF3E0) to Color(0xFFE65100)
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TicketDetailDialog(
    ticket: AppealDto,
    messages: List<AppealDto>,
    isLoadingDetails: Boolean,
    isSendingMessage: Boolean,
    onDismiss: () -> Unit,
    onSendReply: (String, List<File>) -> Unit,
    onEvaluate: (Int, String) -> Unit,
    onReturnTicket: () -> Unit,
    onImageClick: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var replyText by remember { mutableStateOf("") }
    var attachedImages by remember { mutableStateOf<List<File>>(emptyList()) }
    var isProcessingImages by remember { mutableStateOf(false) }
    var showReturnConfirm by remember { mutableStateOf(false) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_TICKET_IMAGES)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessingImages = true
                val newFiles = copyUrisToCacheJpegs(context, uris)
                attachedImages = (attachedImages + newFiles).take(MAX_TICKET_IMAGES)
                isProcessingImages = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = ticket.title?.takeIf { it.isNotBlank() } ?: "Заявка",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ticket.statusLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                        }
                    },
                    actions = {
                        if (ticket.ticketStatus == "Processed") {
                            TextButton(onClick = { showReturnConfirm = true }) {
                                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Вернуть")
                            }
                        }
                    }
                )
            },
            bottomBar = {
                Surface(tonalElevation = 3.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (attachedImages.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                attachedImages.forEachIndexed { idx, file ->
                                    Box {
                                        AsyncImage(
                                            model = file,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        IconButton(
                                            onClick = {
                                                attachedImages = attachedImages.toMutableList().also { it.removeAt(idx) }
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(20.dp)
                                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Удалить",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                enabled = !isProcessingImages && attachedImages.size < MAX_TICKET_IMAGES,
                                onClick = {
                                    pickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            ) {
                                Icon(Icons.Default.AttachFile, contentDescription = "Прикрепить фото")
                            }

                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                placeholder = { Text("Написать сообщение...") },
                                maxLines = 4,
                                modifier = Modifier.weight(1f)
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            IconButton(
                                enabled = !isSendingMessage && !isProcessingImages &&
                                    (replyText.isNotBlank() || attachedImages.isNotEmpty()),
                                onClick = {
                                    val filesToSend = attachedImages
                                    val msgToSend = replyText
                                    replyText = ""
                                    attachedImages = emptyList()
                                    onSendReply(msgToSend, filesToSend)
                                }
                            ) {
                                if (isSendingMessage) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить")
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "header_details") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            if (!ticket.eventMessage.isNullOrBlank()) {
                                Text(
                                    text = ticket.eventMessage,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            if (!ticket.body.isNullOrBlank()) {
                                Text(text = ticket.body, style = MaterialTheme.typography.bodyLarge)
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            val headerImages = ticket.images.orEmpty()
                            if (headerImages.isNotEmpty()) {
                                ImagesRow(images = headerImages, onImageClick = onImageClick)
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            Text(
                                text = "Создано: ${formatCallTime(ticket.createdOn)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (ticket.ticketStatus == "Processed" && ticket.rating == null) {
                    item(key = "evaluate_card") {
                        EvaluateTicketCard(onSubmit = onEvaluate)
                    }
                }

                if (isLoadingDetails && messages.isEmpty()) {
                    item(key = "loading_messages") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                }

                items(
                    items = messages,
                    key = { it.id ?: "${it.createdOn}_${it.body?.hashCode()}" }
                ) { message ->
                    TicketMessageBubble(message = message, onImageClick = onImageClick)
                }
            }
        }
    }

    if (showReturnConfirm) {
        AlertDialog(
            onDismissRequest = { showReturnConfirm = false },
            title = { Text("Вернуть заявку в работу?") },
            text = { Text("Если проблема не решена, заявка будет снова открыта для специалиста.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReturnConfirm = false
                        onReturnTicket()
                    }
                ) {
                    Text("Вернуть")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReturnConfirm = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun TicketMessageBubble(
    message: AppealDto,
    onImageClick: (String) -> Unit
) {
    val isSupport = message.nameCreatedBy?.contains("Поддержка", ignoreCase = true) == true ||
        message.nameCreatedBy?.contains("Оператор", ignoreCase = true) == true ||
        message.nameCreatedBy?.contains("ПИК", ignoreCase = true) == true

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isSupport) Arrangement.Start else Arrangement.End
    ) {
        Card(
            modifier = Modifier.widthIn(max = 310.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isSupport) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!message.nameCreatedBy.isNullOrBlank()) {
                    Text(
                        text = message.nameCreatedBy,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                if (!message.body.isNullOrBlank()) {
                    Text(text = message.body, style = MaterialTheme.typography.bodyMedium)
                }
                val imgs = message.images.orEmpty()
                if (imgs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ImagesRow(images = imgs, onImageClick = onImageClick)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatCallTime(message.createdOn),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ImagesRow(
    images: List<String>,
    onImageClick: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        images.forEach { url ->
            AsyncImage(
                model = url,
                contentDescription = "Вложение",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onImageClick(url) }
            )
        }
    }
}

@Composable
private fun EvaluateTicketCard(
    onSubmit: (Int, String) -> Unit
) {
    var selectedStars by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Оцените решение заявки",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row {
                for (star in 1..5) {
                    IconButton(onClick = { selectedStars = star }) {
                        Icon(
                            imageVector = if (star <= selectedStars) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Оценка $star",
                            tint = Color(0xFFFFB300)
                        )
                    }
                }
            }
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Комментарий (необязательно)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onSubmit(selectedStars, comment) },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Отправить оценку")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateTicketDialog(
    themes: List<AppealThemeDto>,
    apartments: List<ApartmentDto>,
    isLoadingMeta: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (AppealThemeDto?, ApartmentDto?, String, List<File>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTheme by remember { mutableStateOf<AppealThemeDto?>(null) }
    var selectedApartment by remember { mutableStateOf<ApartmentDto?>(null) }
    var themeExpanded by remember { mutableStateOf(false) }
    var apartmentExpanded by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf("") }
    var attachedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var isProcessingImages by remember { mutableStateOf(false) }

    LaunchedEffect(themes) {
        if (selectedTheme == null && themes.isNotEmpty()) {
            selectedTheme = themes.first()
        }
    }

    LaunchedEffect(apartments) {
        if (selectedApartment == null && apartments.isNotEmpty()) {
            selectedApartment = apartments.first()
        }
    }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_TICKET_IMAGES)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessingImages = true
                val copied = copyUrisToCacheJpegs(context, uris)
                attachedFiles = (attachedFiles + copied).take(MAX_TICKET_IMAGES)
                isProcessingImages = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая заявка") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isLoadingMeta) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Загружаем темы и адреса...")
                    }
                }

                if (themes.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = themeExpanded,
                        onExpandedChange = { themeExpanded = !themeExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedTheme?.supportSubject ?: "Выберите тему",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Тема обращения") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = themeExpanded) },
                            modifier = Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = themeExpanded,
                            onDismissRequest = { themeExpanded = false }
                        ) {
                            themes.forEach { theme ->
                                DropdownMenuItem(
                                    text = { Text(theme.supportSubject ?: "Без названия") },
                                    onClick = {
                                        selectedTheme = theme
                                        themeExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                val suggestion = selectedTheme?.suggestion
                if (!suggestion.isNullOrBlank()) {
                    Text(
                        text = suggestion,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (apartments.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = apartmentExpanded,
                        onExpandedChange = { apartmentExpanded = !apartmentExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedApartment?.addressString ?: "Выберите адрес",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Адрес / квартира") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = apartmentExpanded) },
                            modifier = Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = apartmentExpanded,
                            onDismissRequest = { apartmentExpanded = false }
                        ) {
                            apartments.forEach { apt ->
                                DropdownMenuItem(
                                    text = {
                                        val label = buildString {
                                            append(apt.addressString)
                                            if (apt.number > 0) append(", кв. ${apt.number}")
                                        }
                                        Text(label)
                                    },
                                    onClick = {
                                        selectedApartment = apt
                                        apartmentExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Опишите проблему") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = {
                            if (!isProcessingImages && attachedFiles.size < MAX_TICKET_IMAGES) {
                                pickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        label = {
                            Text(
                                if (attachedFiles.isEmpty()) "Прикрепить фото (до $MAX_TICKET_IMAGES)"
                                else "Фото: ${attachedFiles.size}/$MAX_TICKET_IMAGES"
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    )
                }

                if (attachedFiles.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        attachedFiles.forEachIndexed { idx, file ->
                            Box {
                                AsyncImage(
                                    model = file,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                IconButton(
                                    onClick = {
                                        attachedFiles = attachedFiles.toMutableList().also { it.removeAt(idx) }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(20.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Удалить",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = description.isNotBlank() && !isSubmitting && !isProcessingImages,
                onClick = {
                    onSubmit(selectedTheme, selectedApartment, description, attachedFiles)
                }
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Отправить")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

private suspend fun copyUrisToCacheJpegs(
    context: Context,
    uris: List<Uri>
): List<File> = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, "ticket_uploads").apply { mkdirs() }
    uris.mapIndexedNotNull { index, uri ->
        runCatching {
            val outFile = File(dir, "upload_${System.currentTimeMillis()}_$index.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val original = BitmapFactory.decodeStream(input)
                if (original != null) {
                    val scaled = scaleBitmapIfNeeded(original, 1600)
                    FileOutputStream(outFile).use { fos ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                    }
                    if (scaled !== original) scaled.recycle()
                    original.recycle()
                    outFile
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}

private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
    val maxSide = maxOf(bitmap.width, bitmap.height)
    if (maxSide <= maxDimension) return bitmap
    val ratio = maxDimension.toFloat() / maxSide.toFloat()
    val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
    val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, width, height, true)
}
