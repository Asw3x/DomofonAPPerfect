package com.example.domonapperfect.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.domonapperfect.data.network.CallLogDto
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: IntercomViewModel) {
    val historyState by viewModel.historyState.collectAsState()
    var fullScreenImageUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (historyState.items == null) {
            viewModel.loadCallHistory()
        }
    }

    val items = historyState.items

    if (historyState.isLoading && items == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (historyState.error != null && items == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = historyState.error!!,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = { viewModel.loadCallHistory() }) {
                Text("Повторить")
            }
        }
    } else {
        PullToRefreshBox(
            isRefreshing = historyState.isRefreshing,
            onRefresh = { viewModel.loadCallHistory(refresh = true) },
            modifier = Modifier.fillMaxSize()
        ) {
            if (items.isNullOrEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item {
                        Text(
                            text = "История вызовов пуста",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = items,
                        key = { it.callId ?: "${it.startTime}_${it.doorId}_${it.hashCode()}" }
                    ) { log ->
                        CallHistoryCard(
                            log = log,
                            onImageClick = { url -> fullScreenImageUrl = url }
                        )
                    }

                    if (historyState.error != null) {
                        item(key = "history_error_inline") {
                            Text(
                                text = historyState.error!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (historyState.hasMore) {
                        item(key = "history_load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (historyState.isLoadingMore) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                } else {
                                    OutlinedButton(onClick = { viewModel.loadMoreCallHistory() }) {
                                        Text("Загрузить ещё")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (fullScreenImageUrl != null) {
            FullScreenImageDialog(
                imageUrl = fullScreenImageUrl!!,
                onDismiss = { fullScreenImageUrl = null }
            )
        }
    }
}

@Composable
fun FullScreenImageDialog(imageUrl: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        val extraWidth = (scale - 1) * size.width
                        val extraHeight = (scale - 1) * size.height

                        val maxX = extraWidth / 2
                        val maxY = extraHeight / 2

                        offset = Offset(
                            x = (offset.x + pan.x * scale).coerceIn(-maxX, maxX),
                            y = (offset.y + pan.y * scale).coerceIn(-maxY, maxY)
                        )
                    }
                }
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = "Фото звонившего",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    ),
                contentScale = ContentScale.Fit
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(Color(0x88000000), CircleShape)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White)
            }
        }
    }
}

@Composable
fun CallHistoryCard(log: CallLogDto, onImageClick: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!log.photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = log.photoUrl,
                    contentDescription = "Фото звонившего",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .clickable { onImageClick(log.photoUrl) },
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Call, contentDescription = "Вызов", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.address ?: "Неизвестная дверь",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = formatCallTime(log.startTime),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            CallStatusIcon(status = log.callStatus)
        }
    }
}

@Composable
fun CallStatusIcon(status: String?) {
    when (status?.lowercase()) {
        "answered", "accepted" -> {
            Icon(Icons.Default.Call, contentDescription = "Принят", tint = Color(0xFF4CAF50))
        }
        "missed" -> {
            Icon(Icons.AutoMirrored.Filled.CallMissed, contentDescription = "Пропущен", tint = MaterialTheme.colorScheme.error)
        }
        "rejected", "declined" -> {
            Icon(Icons.Default.CallEnd, contentDescription = "Отклонен", tint = MaterialTheme.colorScheme.error)
        }
        "auto_opened" -> {
            Icon(Icons.Default.SmartToy, contentDescription = "Авто-открытие", tint = MaterialTheme.colorScheme.primary)
        }
        else -> {
            Icon(Icons.Default.Call, contentDescription = status ?: "Неизвестно", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal fun formatCallTime(
    timeString: String?,
    targetTimeZone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.forLanguageTag("ru")
): String {
    if (timeString.isNullOrBlank()) return "Неизвестное время"
    val trimmed = timeString.trim()

    // Normalize fractional seconds (keep only yyyy-MM-dd'T'HH:mm:ss and optional zone suffix)
    val normalized = trimmed.replace(Regex("""(\.\d+)(?=(Z|[+-]\d{2}:?\d{2})?$)"""), "")

    val patternsWithZone = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX" to null,
        "yyyy-MM-dd'T'HH:mm:ssXX" to null,
        "yyyy-MM-dd'T'HH:mm:ss'Z'" to TimeZone.getTimeZone("UTC"),
        "yyyy-MM-dd'T'HH:mm:ss" to TimeZone.getTimeZone("UTC")
    )

    for ((pattern, forcedZone) in patternsWithZone) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                if (forcedZone != null) timeZone = forcedZone
            }
            val date = parser.parse(normalized)
            if (date != null) {
                val formatter = SimpleDateFormat("dd MMM, HH:mm", locale).apply {
                    timeZone = targetTimeZone
                }
                return formatter.format(date)
            }
        } catch (_: Exception) {
        }
    }
    return timeString
}
