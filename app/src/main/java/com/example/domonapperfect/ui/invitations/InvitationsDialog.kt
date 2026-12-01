package com.example.domonapperfect.ui.invitations

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domonapperfect.data.network.KeyGenerationDto
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.repository.InvitationsRepository
import com.example.domonapperfect.ui.main.formatCallTime

private val DAY_LABELS = listOf(
    "Monday" to "Пн",
    "Tuesday" to "Вт",
    "Wednesday" to "Ср",
    "Thursday" to "Чт",
    "Friday" to "Пт",
    "Saturday" to "Сб",
    "Sunday" to "Вс"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvitationsDialog(
    viewModel: InvitationsViewModel,
    initialDoor: KeyResponse?,
    onDismiss: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedGeneration by remember { mutableStateOf<KeyGenerationDto?>(null) }
    var genExpanded by remember { mutableStateOf(false) }

    var durationChoice by remember { mutableIntStateOf(24) } // -1 = permanent
    var startHour by remember { mutableIntStateOf(0) }
    var endHour by remember { mutableIntStateOf(23) }
    var selectedDays by remember { mutableStateOf(InvitationsRepository.ALL_DAYS.toSet()) }
    var byPhoneMode by remember { mutableStateOf(false) }
    var phoneInput by remember { mutableStateOf("") }
    var activateLinkInput by remember { mutableStateOf("") }
    var keyPendingRevoke by remember { mutableStateOf<KeyResponse?>(null) }

    LaunchedEffect(initialDoor?.doorId) {
        viewModel.loadForDoor(initialDoor?.doorId)
    }

    LaunchedEffect(uiState.generations, initialDoor) {
        if (uiState.generations.isNotEmpty()) {
            val matched = uiState.generations.firstOrNull {
                it.doorId == initialDoor?.doorId || it.id == initialDoor?.id
            }
            selectedGeneration = matched ?: uiState.generations.first()
        }
    }

    LaunchedEffect(uiState.message, uiState.error) {
        val text = uiState.message ?: uiState.error ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    val activeDoorId = selectedGeneration?.doorId ?: initialDoor?.doorId

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Гостевые ключи")
                            initialDoor?.name?.let { name ->
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Закрыть")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Выдать ключ") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Выданные (${uiState.createdKeys.size})") }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("По ссылке") }
                    )
                }

                when (selectedTab) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (uiState.isLoading) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            }

                            if (uiState.generations.isNotEmpty()) {
                                item {
                                    ExposedDropdownMenuBox(
                                        expanded = genExpanded,
                                        onExpandedChange = { genExpanded = !genExpanded }
                                    ) {
                                        OutlinedTextField(
                                            value = selectedGeneration?.let {
                                                it.name.ifBlank { it.addressString ?: it.id }
                                            } ?: "Выберите дверь",
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Дверь для гостя") },
                                            trailingIcon = {
                                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = genExpanded)
                                            },
                                            modifier = Modifier
                                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                                .fillMaxWidth()
                                        )
                                        ExposedDropdownMenu(
                                            expanded = genExpanded,
                                            onDismissRequest = { genExpanded = false }
                                        ) {
                                            uiState.generations.forEach { gen ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(gen.addressString?.takeIf { it.isNotBlank() } ?: gen.name)
                                                    },
                                                    onClick = {
                                                        selectedGeneration = gen
                                                        genExpanded = false
                                                        viewModel.loadForDoor(gen.doorId)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (!uiState.isLoading) {
                                item {
                                    Text(
                                        text = "Нет доступных дверей с правом выдачи гостевых ключей.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            item {
                                Text("Срок действия", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        2 to "2 часа",
                                        24 to "24 часа",
                                        72 to "3 дня",
                                        168 to "7 дней",
                                        -1 to "Постоянный"
                                    ).forEach { (hours, label) ->
                                        FilterChip(
                                            selected = durationChoice == hours,
                                            onClick = { durationChoice = hours },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                            }

                            item {
                                Text("Дни недели", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    DAY_LABELS.forEach { (apiDay, shortLabel) ->
                                        val isSelected = apiDay in selectedDays
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                selectedDays = if (isSelected && selectedDays.size > 1) {
                                                    selectedDays - apiDay
                                                } else {
                                                    selectedDays + apiDay
                                                }
                                            },
                                            label = { Text(shortLabel) }
                                        )
                                    }
                                }
                            }

                            item {
                                Text(
                                    text = "Часы доступа: с $startHour:00 по ${if (endHour == 23 && startHour == 0) "23:59" else "$endHour:00"}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Slider(
                                    value = startHour.toFloat(),
                                    onValueChange = {
                                        startHour = it.toInt().coerceAtMost(endHour)
                                    },
                                    valueRange = 0f..23f,
                                    steps = 22
                                )
                                Slider(
                                    value = endHour.toFloat(),
                                    onValueChange = {
                                        endHour = it.toInt().coerceAtLeast(startHour)
                                    },
                                    valueRange = 0f..23f,
                                    steps = 22
                                )
                            }

                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !byPhoneMode,
                                        onClick = { byPhoneMode = false },
                                        label = { Text("Ссылка-приглашение") }
                                    )
                                    FilterChip(
                                        selected = byPhoneMode,
                                        onClick = { byPhoneMode = true },
                                        label = { Text("По номеру телефона") }
                                    )
                                }
                            }

                            if (byPhoneMode) {
                                item {
                                    OutlinedTextField(
                                        value = phoneInput,
                                        onValueChange = { phoneInput = it },
                                        label = { Text("Номер телефона (например, +79991234567)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            item {
                                val targetGenId = selectedGeneration?.id
                                val isPermanent = durationChoice == -1
                                val hours = if (isPermanent) null else durationChoice

                                Button(
                                    enabled = targetGenId != null && !uiState.isSubmitting && (!byPhoneMode || phoneInput.isNotBlank()),
                                    onClick = {
                                        val genId = targetGenId ?: return@Button
                                        if (byPhoneMode) {
                                            viewModel.sendByPhone(
                                                generationKeyId = genId,
                                                doorId = activeDoorId,
                                                phoneRaw = phoneInput,
                                                durationHours = hours,
                                                isPermanent = isPermanent,
                                                startHour = startHour,
                                                endHour = endHour,
                                                days = selectedDays
                                            )
                                        } else {
                                            viewModel.createShareLink(
                                                generationKeyId = genId,
                                                doorId = activeDoorId,
                                                durationHours = hours,
                                                isPermanent = isPermanent,
                                                startHour = startHour,
                                                endHour = endHour,
                                                days = selectedDays
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (uiState.isSubmitting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Text(if (byPhoneMode) "Отправить приглашение" else "Создать гостевую ссылку")
                                    }
                                }
                            }

                            val link = uiState.generatedLink
                            if (!link.isNullOrBlank()) {
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                                        )
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = "Гостевая ссылка готова",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(text = link, style = MaterialTheme.typography.bodySmall)
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(onClick = { copyToClipboard(context, link) }) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Копировать")
                                                }
                                                Button(onClick = { shareText(context, link) }) {
                                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Поделиться")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (uiState.createdKeys.isEmpty()) {
                                item {
                                    Text(
                                        text = "Для выбранной двери пока нет выданных гостевых ключей.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                items(uiState.createdKeys, key = { it.id }) { guestKey ->
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = guestKey.owner?.takeIf { it.isNotBlank() }
                                                            ?: guestKey.name.ifBlank { "Гостевой ключ" },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "Статус: ${guestKey.keyStatus ?: "Активен"}",
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                    if (!guestKey.expirationDate.isNullOrBlank()) {
                                                        Text(
                                                            text = "До: ${formatCallTime(guestKey.expirationDate)}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                IconButton(onClick = { keyPendingRevoke = guestKey }) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Отозвать ключ",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                            val link = guestKey.keyLink
                                            if (!link.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    TextButton(onClick = { copyToClipboard(context, link) }) {
                                                        Text("Копировать ссылку")
                                                    }
                                                    TextButton(onClick = { shareText(context, link) }) {
                                                        Text("Поделиться")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Активация чужого приглашения",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Вставьте ссылку или токен, которым с вами поделились через Domonap / ПИК.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = activateLinkInput,
                                onValueChange = { activateLinkInput = it },
                                label = { Text("Ссылка или код ключа") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                enabled = activateLinkInput.isNotBlank() && !uiState.isSubmitting,
                                onClick = {
                                    viewModel.activateLink(activateLinkInput)
                                    activateLinkInput = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Активировать ключ")
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    keyPendingRevoke?.let { guestKey ->
        AlertDialog(
            onDismissRequest = { keyPendingRevoke = null },
            title = { Text("Отозвать гостевой ключ?") },
            text = { Text("Гость больше не сможет открывать дверь этим ключом.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deactivateKey(guestKey.id, activeDoorId)
                    keyPendingRevoke = null
                }) {
                    Text("Отозвать", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { keyPendingRevoke = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Domonap key link", text))
    Toast.makeText(context, "Ссылка скопирована", Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Гостевой ключ от домофона: $text")
    }
    context.startActivity(Intent.createChooser(intent, "Поделиться ключом"))
}
