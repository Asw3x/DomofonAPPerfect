package com.example.domonapperfect.ui.cameras

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domonapperfect.data.network.CameraAreaDto
import com.example.domonapperfect.data.network.CameraDto
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.repository.displayTitle
import com.example.domonapperfect.data.repository.toKeyResponse

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CamerasScreen(
    viewModel: CamerasViewModel,
    doorKeys: List<KeyResponse>,
    onPlayCamera: (KeyResponse) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renamingArea by remember { mutableStateOf<CameraAreaDto?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingArea by remember { mutableStateOf<CameraAreaDto?>(null) }

    LaunchedEffect(Unit) {
        if (uiState.areas.isEmpty() && !uiState.isLoading) {
            viewModel.loadAreas()
        }
    }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        viewModel.clearActionMessage()
    }

    val serverFolders = remember(uiState.areas) {
        uiState.areas.filter { it.category.equals("Folder", ignoreCase = true) && !it.folderId.isNullOrBlank() }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    newFolderName = ""
                    showCreateFolderDialog = true
                }
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = "Создать папку камер")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            if (uiState.areas.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    uiState.areas.forEach { area ->
                        val isSelected = if (area.folderId != null) {
                            uiState.selectedArea?.folderId == area.folderId
                        } else {
                            uiState.selectedArea?.category == area.category && uiState.selectedArea?.folderId == null
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.selectArea(area) },
                            label = {
                                Text("${area.displayTitle()} (${area.camerasCount})")
                            }
                        )
                    }
                }
            }

            val selectedFolder = uiState.selectedArea?.takeIf {
                it.category.equals("Folder", ignoreCase = true) && !it.folderId.isNullOrBlank()
            }
            if (selectedFolder != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = {
                        renameText = selectedFolder.folderName.orEmpty()
                        renamingArea = selectedFolder
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Переименовать")
                    }
                    TextButton(onClick = { deletingArea = selectedFolder }) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.loadAreas(refresh = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    uiState.isLoading && uiState.cameras.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.error != null && uiState.cameras.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = uiState.error ?: "Не удалось загрузить камеры",
                                    color = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(onClick = { viewModel.loadAreas(refresh = true) }) {
                                    Text("Повторить")
                                }
                            }
                        }
                    }

                    uiState.cameras.isEmpty() -> {
                        val doorCameras = remember(doorKeys) {
                            doorKeys.filter { !it.webrtcVideoUrl.isNullOrBlank() || !it.httpVideoUrl.isNullOrBlank() }
                        }
                        if (doorCameras.isNotEmpty() && uiState.areas.isEmpty()) {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(doorCameras, key = { it.id }) { camKey ->
                                    CameraCard(
                                        title = camKey.name,
                                        address = camKey.addressString,
                                        previewUrl = camKey.videoPreview,
                                        serverFolders = serverFolders,
                                        currentFolderId = selectedFolder?.folderId,
                                        onPlay = { onPlayCamera(camKey) },
                                        onAddToFolder = {},
                                        onRemoveFromFolder = {}
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Default.Videocam,
                                        contentDescription = null,
                                        modifier = Modifier.size(56.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("В этой категории камер пока нет")
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(uiState.cameras, key = { it.id }) { cam ->
                                CameraCard(
                                    title = cam.name.ifBlank { cam.address ?: "Камера" },
                                    address = cam.address,
                                    previewUrl = cam.videoPreviewUrl,
                                    serverFolders = serverFolders,
                                    currentFolderId = selectedFolder?.folderId,
                                    onPlay = { onPlayCamera(cam.toKeyResponse()) },
                                    onAddToFolder = { folderId ->
                                        viewModel.addCameraToFolder(folderId, cam.id)
                                    },
                                    onRemoveFromFolder = { folderId ->
                                        viewModel.removeCameraFromFolder(folderId, cam.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Новая серверная папка камер") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Название папки") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newFolderName.isNotBlank(),
                    onClick = {
                        viewModel.createFolder(newFolderName)
                        showCreateFolderDialog = false
                    }
                ) {
                    Text("Создать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Отмена") }
            }
        )
    }

    renamingArea?.let { area ->
        AlertDialog(
            onDismissRequest = { renamingArea = null },
            title = { Text("Переименовать папку") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank() && area.folderId != null,
                    onClick = {
                        viewModel.renameFolder(area.folderId!!, renameText)
                        renamingArea = null
                    }
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingArea = null }) { Text("Отмена") }
            }
        )
    }

    deletingArea?.let { area ->
        AlertDialog(
            onDismissRequest = { deletingArea = null },
            title = { Text("Удалить папку «${area.folderName ?: ""}»?") },
            text = { Text("Сами камеры останутся доступны в общих категориях.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        area.folderId?.let { viewModel.deleteFolder(it) }
                        deletingArea = null
                    }
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingArea = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun CameraCard(
    title: String,
    address: String?,
    previewUrl: String?,
    serverFolders: List<CameraAreaDto>,
    currentFolderId: String?,
    onPlay: () -> Unit,
    onAddToFolder: (String) -> Unit,
    onRemoveFromFolder: (String) -> Unit
) {
    var folderMenuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
    ) {
        Column {
            if (!previewUrl.isNullOrBlank()) {
                AsyncImage(
                    model = previewUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!address.isNullOrBlank() && address != title) {
                        Text(
                            text = address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (currentFolderId != null || serverFolders.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { folderMenuExpanded = true }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = "Папки")
                            }
                            DropdownMenu(
                                expanded = folderMenuExpanded,
                                onDismissRequest = { folderMenuExpanded = false }
                            ) {
                                if (currentFolderId != null) {
                                    DropdownMenuItem(
                                        text = { Text("Убрать из этой папки") },
                                        onClick = {
                                            folderMenuExpanded = false
                                            onRemoveFromFolder(currentFolderId)
                                        }
                                    )
                                }
                                serverFolders
                                    .filter { it.folderId != currentFolderId && !it.folderId.isNullOrBlank() }
                                    .forEach { folder ->
                                        DropdownMenuItem(
                                            text = { Text("Добавить в «${folder.folderName ?: "Папка"}»") },
                                            onClick = {
                                                folderMenuExpanded = false
                                                onAddToFolder(folder.folderId!!)
                                            }
                                        )
                                    }
                            }
                        }
                    }
                    OutlinedButton(onClick = onPlay) {
                        Text("Смотреть")
                    }
                }
            }
        }
    }
}
