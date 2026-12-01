package com.example.domonapperfect.ui.main

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.domonapperfect.data.model.CustomFolder
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.ui.ble.BleProximityDialog
import com.example.domonapperfect.ui.cameras.CamerasScreen
import com.example.domonapperfect.ui.cameras.CamerasViewModel
import com.example.domonapperfect.ui.faceid.FaceIdDialog
import com.example.domonapperfect.ui.faceid.FaceIdViewModel
import com.example.domonapperfect.ui.invitations.InvitationsDialog
import com.example.domonapperfect.ui.invitations.InvitationsViewModel
import com.example.domonapperfect.ui.tickets.TicketsScreen
import com.example.domonapperfect.ui.tickets.TicketsViewModel

fun Context.getActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.getActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: IntercomViewModel,
    camerasViewModel: CamerasViewModel,
    ticketsViewModel: TicketsViewModel,
    invitationsViewModel: InvitationsViewModel,
    faceIdViewModel: FaceIdViewModel,
    onLogout: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val autoOpenEnabled by viewModel.autoOpenEnabled.collectAsState()
    val isCallNotificationOnly by viewModel.isCallNotificationOnly.collectAsState()
    val isOpenButtonOnLeft by viewModel.isOpenButtonOnLeft.collectAsState()
    val isRingtoneEnabled by viewModel.isRingtoneEnabled.collectAsState()
    val isDoNotDisturbEnabled by viewModel.isDoNotDisturbEnabled.collectAsState()
    val callWindowDelaySeconds by viewModel.callWindowDelaySeconds.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadKeys()
    }

    var playingCamera by remember { mutableStateOf<KeyResponse?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    var renamingFolder by remember { mutableStateOf<CustomFolder?>(null) }
    var renamedFolderName by remember { mutableStateOf("") }

    var deletingFolder by remember { mutableStateOf<CustomFolder?>(null) }

    var editingDoor by remember { mutableStateOf<KeyResponse?>(null) }
    var editedDoorName by remember { mutableStateOf("") }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }

    var invitationDoor by remember { mutableStateOf<KeyResponse?>(null) }
    var showGlobalInvitations by remember { mutableStateOf(false) }
    var showBleDialog by remember { mutableStateOf(false) }
    var showFaceIdDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.actionMessage) {
        uiState.actionMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearActionMessage()
        }
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Новая папка") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Название папки") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newFolderName.isNotBlank()) {
                        viewModel.createFolder(newFolderName)
                    }
                    showCreateFolderDialog = false
                    newFolderName = ""
                }) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Отмена") }
            }
        )
    }

    renamingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { renamingFolder = null },
            title = { Text("Переименовать папку") },
            text = {
                OutlinedTextField(
                    value = renamedFolderName,
                    onValueChange = { renamedFolderName = it },
                    label = { Text("Название папки") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renamedFolderName.isNotBlank()) {
                        viewModel.renameFolder(folder.id, renamedFolderName)
                    }
                    renamingFolder = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { renamingFolder = null }) { Text("Отмена") }
            }
        )
    }

    deletingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            title = { Text("Удалить папку?") },
            text = { Text("Папка «${folder.name}» будет удалена, а двери переместятся в общий список.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteFolder(folder.id)
                    deletingFolder = null
                }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolder = null }) { Text("Отмена") }
            }
        )
    }

    editingDoor?.let { door ->
        AlertDialog(
            onDismissRequest = { editingDoor = null },
            title = { Text("Настроить дверь") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editedDoorName,
                        onValueChange = { editedDoorName = it },
                        label = { Text("Свое название") },
                        singleLine = true
                    )
                    Text("Папка", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFolderId = null }
                            ) {
                                RadioButton(selected = selectedFolderId == null, onClick = { selectedFolderId = null })
                                Text("Без папки")
                            }
                        }
                        items(items = uiState.folders, key = { it.id }) { folder ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFolderId = folder.id }
                            ) {
                                RadioButton(selected = selectedFolderId == folder.id, onClick = { selectedFolderId = folder.id })
                                Text(folder.name)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateDoorCustomization(
                        door.id,
                        editedDoorName.takeIf { it.isNotBlank() },
                        selectedFolderId
                    )
                    editingDoor = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { editingDoor = null }) { Text("Отмена") }
            }
        )
    }

    if (playingCamera != null) {
        Dialog(
            onDismissRequest = { playingCamera = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = true
            )
        ) {
            var isAudioMuted by remember(playingCamera?.id) { mutableStateOf(false) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                VideoPlayer(
                    camera = playingCamera!!,
                    token = viewModel.token,
                    isAudioMuted = isAudioMuted,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 100.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp, start = 16.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val isOpening = uiState.openingKeys.contains(playingCamera!!.id)
                    Button(
                        onClick = { viewModel.openDoor(playingCamera!!.id) },
                        enabled = !isOpening,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.height(56.dp)
                    ) {
                        if (isOpening) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Открыть дверь", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Button(
                        onClick = { isAudioMuted = !isAudioMuted },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAudioMuted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.height(56.dp)
                    ) {
                        Icon(
                            imageVector = if (isAudioMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isAudioMuted) "Включить звук" else "Выключить звук",
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Button(
                        onClick = { playingCamera = null },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.height(56.dp)
                    ) {
                        Text("Закрыть", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (invitationDoor != null || showGlobalInvitations) {
        InvitationsDialog(
            viewModel = invitationsViewModel,
            initialDoor = invitationDoor,
            onDismiss = {
                invitationDoor = null
                showGlobalInvitations = false
            }
        )
    }

    if (showBleDialog) {
        BleProximityDialog(
            availableDoors = uiState.keys,
            onDismiss = { showBleDialog = false }
        )
    }

    if (showFaceIdDialog) {
        FaceIdDialog(
            viewModel = faceIdViewModel,
            onDismiss = { showFaceIdDialog = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (selectedTab) {
                            0 -> "Domofon App Perfect"
                            1 -> "Камеры и папки"
                            2 -> "История вызовов"
                            3 -> "Заявки в УК"
                            else -> "Настройки"
                        }
                    )
                },
                actions = {
                    if (selectedTab == 0) {
                        IconButton(onClick = { showGlobalInvitations = true }) {
                            Icon(Icons.Default.PersonAdd, contentDescription = "Гостевые ключи")
                        }
                        IconButton(onClick = { showCreateFolderDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Создать папку")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Двери") },
                    label = { Text("Двери") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Videocam, contentDescription = "Камеры") },
                    label = { Text("Камеры") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.History, contentDescription = "История") },
                    label = { Text("История") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.AutoMirrored.Filled.Assignment, contentDescription = "Заявки") },
                    label = { Text("Заявки") }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Настройки") },
                    label = { Text("Настройки") }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            when (selectedTab) {
                4 -> {
                    SettingsScreen(
                        isAutoOpen = autoOpenEnabled,
                        onAutoOpenChange = { viewModel.setAutoOpen(it) },
                        isCallNotificationOnly = isCallNotificationOnly,
                        onCallNotificationOnlyChange = { viewModel.setCallNotificationOnly(it) },
                        isOpenButtonOnLeft = isOpenButtonOnLeft,
                        onOpenButtonOnLeftChange = { viewModel.setOpenButtonOnLeft(it) },
                        isRingtoneEnabled = isRingtoneEnabled,
                        onRingtoneEnabledChange = { viewModel.setRingtoneEnabled(it) },
                        isDoNotDisturbEnabled = isDoNotDisturbEnabled,
                        onDoNotDisturbEnabledChange = { viewModel.setDoNotDisturbEnabled(it) },
                        callWindowDelaySeconds = callWindowDelaySeconds,
                        onCallWindowDelayChange = { viewModel.setCallWindowDelaySeconds(it) },
                        onOpenBleDialog = { showBleDialog = true },
                        onOpenFaceIdDialog = { showFaceIdDialog = true },
                        onLogout = onLogout
                    )
                }

                3 -> {
                    TicketsScreen(ticketsViewModel)
                }

                2 -> {
                    HistoryScreen(viewModel)
                }

                1 -> {
                    CamerasScreen(
                        viewModel = camerasViewModel,
                        doorKeys = uiState.keys,
                        onPlayCamera = { playingCamera = it }
                    )
                }

                else -> {
                    if (uiState.isLoading && uiState.keys.isEmpty()) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else if (uiState.error != null && uiState.keys.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = uiState.error!!,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                            Button(onClick = { viewModel.loadKeys() }) {
                                Text("Повторить")
                            }
                        }
                    } else {
                        val uniqueCameras = uiState.keys
                            .filter { !it.httpVideoUrl.isNullOrEmpty() || !it.webrtcVideoUrl.isNullOrEmpty() }
                            .distinctBy { it.webrtcVideoUrl ?: it.httpVideoUrl }

                        val keysByFolder = uiState.keys.groupBy {
                            uiState.customizations[it.id]?.folderId
                        }

                        PullToRefreshBox(
                            isRefreshing = uiState.isRefreshing,
                            onRefresh = { viewModel.loadKeys(isRefresh = true) },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (uniqueCameras.isNotEmpty()) {
                                    item {
                                        Text(
                                            text = "Камеры",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                            items(items = uniqueCameras, key = { it.id }) { cam ->
                                                val customName = uiState.customizations[cam.id]?.customName
                                                val displayName = customName?.takeIf { it.isNotBlank() } ?: cam.name
                                                Card(
                                                    shape = RoundedCornerShape(16.dp),
                                                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                                                    modifier = Modifier.width(280.dp)
                                                ) {
                                                    Column {
                                                        if (!cam.videoPreview.isNullOrEmpty()) {
                                                            AsyncImage(
                                                                model = cam.videoPreview,
                                                                contentDescription = "Превью камеры",
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(160.dp)
                                                                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                                                    .clickable { playingCamera = cam },
                                                                contentScale = ContentScale.Crop
                                                            )
                                                        }
                                                        Row(
                                                            modifier = Modifier
                                                                .padding(16.dp)
                                                                .fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = displayName,
                                                                style = MaterialTheme.typography.titleMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .padding(end = 8.dp)
                                                            )
                                                            Button(
                                                                onClick = { playingCamera = cam },
                                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                                            ) {
                                                                Text("Смотреть")
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                val sortedFolders = uiState.folders.sortedBy { it.orderIndex }
                                sortedFolders.forEach { folder ->
                                    val folderKeys = (keysByFolder[folder.id] ?: emptyList())
                                        .sortedWith(
                                            compareByDescending<KeyResponse> { it.isFavorite }
                                                .thenBy { uiState.customizations[it.id]?.orderIndex ?: it.weight }
                                        )

                                    item(key = "folder_${folder.id}") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp, bottom = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "📁 ${folder.name}",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Row {
                                                IconButton(onClick = {
                                                    renamedFolderName = folder.name
                                                    renamingFolder = folder
                                                }) {
                                                    Icon(
                                                        Icons.Default.Edit,
                                                        contentDescription = "Переименовать папку",
                                                        tint = MaterialTheme.colorScheme.outline
                                                    )
                                                }
                                                IconButton(onClick = { deletingFolder = folder }) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Удалить папку",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (folderKeys.isEmpty()) {
                                        item(key = "empty_folder_${folder.id}") {
                                            Text(
                                                text = "В этой папке пока нет дверей",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            )
                                        }
                                    } else {
                                        items(items = folderKeys, key = { it.id }) { key ->
                                            DoorCard(
                                                key = key,
                                                customName = uiState.customizations[key.id]?.customName,
                                                isOpening = uiState.openingKeys.contains(key.id),
                                                isOpenButtonOnLeft = isOpenButtonOnLeft,
                                                onOpen = { viewModel.openDoor(key.id) },
                                                onEdit = {
                                                    editedDoorName = uiState.customizations[key.id]?.customName ?: key.name
                                                    selectedFolderId = uiState.customizations[key.id]?.folderId
                                                    editingDoor = key
                                                },
                                                onToggleFavorite = { viewModel.toggleFavorite(key.id) },
                                                onGuestAccess = { invitationDoor = key },
                                                onMoveUp = { viewModel.moveDoorUp(key.id) },
                                                onMoveDown = { viewModel.moveDoorDown(key.id) }
                                            )
                                        }
                                    }
                                }

                                val uncategorizedKeys = (keysByFolder[null] ?: emptyList())
                                    .sortedWith(
                                        compareByDescending<KeyResponse> { it.isFavorite }
                                            .thenBy { uiState.customizations[it.id]?.orderIndex ?: it.weight }
                                    )
                                if (uncategorizedKeys.isNotEmpty()) {
                                    item(key = "header_uncategorized") {
                                        Text(
                                            text = if (uiState.folders.isEmpty()) "Двери" else "Остальные двери",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                                        )
                                    }
                                    items(items = uncategorizedKeys, key = { it.id }) { key ->
                                        DoorCard(
                                            key = key,
                                            customName = uiState.customizations[key.id]?.customName,
                                            isOpening = uiState.openingKeys.contains(key.id),
                                            isOpenButtonOnLeft = isOpenButtonOnLeft,
                                            onOpen = { viewModel.openDoor(key.id) },
                                            onEdit = {
                                                editedDoorName = uiState.customizations[key.id]?.customName ?: key.name
                                                selectedFolderId = uiState.customizations[key.id]?.folderId
                                                editingDoor = key
                                            },
                                            onToggleFavorite = { viewModel.toggleFavorite(key.id) },
                                            onGuestAccess = { invitationDoor = key },
                                            onMoveUp = { viewModel.moveDoorUp(key.id) },
                                            onMoveDown = { viewModel.moveDoorDown(key.id) }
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

@Composable
fun DoorCard(
    key: KeyResponse,
    customName: String?,
    isOpening: Boolean,
    isOpenButtonOnLeft: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onGuestAccess: () -> Unit = {},
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val openButton = @Composable {
                Button(
                    onClick = onOpen,
                    enabled = !isOpening,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    if (isOpening) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Открыть")
                    }
                }
            }

            if (isOpenButtonOnLeft) {
                openButton()
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (customName.isNullOrBlank()) key.name else customName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (key.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Избранное",
                            modifier = Modifier.size(18.dp),
                            tint = if (key.isFavorite) Color(0xFFFFB300) else MaterialTheme.colorScheme.outline
                        )
                    }
                    IconButton(onClick = onGuestAccess, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = "Гостевой ключ",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Редактировать",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                if (!customName.isNullOrBlank()) {
                    Text(
                        text = "Оригинал: ${key.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                IconButton(onClick = onMoveUp, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Вверх", tint = MaterialTheme.colorScheme.outline)
                }
                IconButton(onClick = onMoveDown, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Вниз", tint = MaterialTheme.colorScheme.outline)
                }
            }

            if (!isOpenButtonOnLeft) {
                Spacer(modifier = Modifier.width(16.dp))
                openButton()
            }
        }
    }
}
