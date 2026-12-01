package com.example.domonapperfect.data.network

import kotlinx.serialization.Serializable

// --- Door Server Sync ---

@Serializable
data class RenameKeyRequest(
    val keyId: String,
    val name: String
)

@Serializable
data class KeyWeightRequest(
    val keyId: String,
    val weight: Int
)

@Serializable
data class ToggleKeyFavoriteRequest(
    val keyId: String
)

// --- Guest Keys & Invitations ---

@Serializable
data class GetKeyGenerationsRequest(
    val keyType: String = "Invitation"
)

@Serializable
data class KeyGenerationDto(
    val id: String,
    val name: String = "",
    val addressString: String? = null,
    val doorId: String? = null,
    val propertyId: String? = null,
    val keyType: String? = null,
    val expirationDate: String? = null
)

@Serializable
data class DoorIdRequest(
    val doorId: String
)

@Serializable
data class InvitationSpanDto(
    val beginDate: String? = null,
    val endDate: String? = null,
    val beginTime: String? = null,
    val endTime: String? = null,
    val days: List<String>? = null,
    val isPermanent: Boolean = false
)

@Serializable
data class ShareInvitationRequest(
    val keyId: String,
    val beginDate: String,
    val endDate: String,
    val beginTime: String,
    val endTime: String,
    val days: List<String>,
    val isPermanent: Boolean,
    val offset: Int
)

@Serializable
data class CreateKeyInvitationRequest(
    val keyId: String,
    val phoneNumber: PhoneNumberDto,
    val beginDate: String,
    val endDate: String,
    val beginTime: String,
    val endTime: String,
    val days: List<String>,
    val isPermanent: Boolean,
    val offset: Int
)

@Serializable
data class EditInvitationSpanRequest(
    val keyId: String,
    val beginDate: String,
    val endDate: String,
    val beginTime: String,
    val endTime: String,
    val days: List<String>,
    val isPermanent: Boolean,
    val offset: Int
)

@Serializable
data class DeactivateKeyRequest(
    val keyId: String
)

@Serializable
data class ActivateSharedKeyLinkRequest(
    val keyLink: String
)

// --- Cameras & Server Folders ---

@Serializable
data class CameraAreaDto(
    val category: String = "None",
    val folderId: String? = null,
    val folderName: String? = null,
    val camerasCount: Int = 0,
    val cameraIds: List<String>? = null,
    val videoPreviewUrls: List<String>? = null
)

@Serializable
data class CameraDto(
    val id: String,
    val name: String = "",
    val address: String? = null,
    val httpVideoUrl: String? = null,
    val webrtcVideoUrl: String? = null,
    val videoPreviewUrl: String? = null,
    val videoPreviewDate: String? = null,
    val protocol: String? = null
)

@Serializable
data class AreaCamerasRequest(
    val category: String
)

@Serializable
data class FolderCamerasRequest(
    val cameraFolderId: String
)

@Serializable
data class CreateVideoFolderRequest(
    val folderName: String
)

@Serializable
data class CreateFolderCamerasResponse(
    val cameraFolderId: String
)

@Serializable
data class RemoveVideoFolderRequest(
    val cameraFolderId: String
)

@Serializable
data class RenameVideoFolderRequest(
    val cameraFolderId: String,
    val folderName: String
)

@Serializable
data class ManipulateCameraWithFolderRequest(
    val cameraFolderId: String,
    val cameraId: String
)

// --- Face ID ---

@Serializable
data class FaceIdItemDto(
    val imageId: String,
    val name: String = "",
    val url: String = ""
)

@Serializable
data class FaceIdItemsResponse(
    val faceImages: List<FaceIdItemDto> = emptyList()
)

@Serializable
data class DeleteFaceRequest(
    val imageId: String
)

// --- BLE ---

@Serializable
data class BleKeyInfo(
    val id: String,
    val title: String,
    val lockId: String,
    val deviceName: String? = null,
    val macAddress: String? = null,
    val serviceUuid: String? = null,
    val charDataUuid: String? = null
)

@Serializable
data class BleDoorBinding(
    val keyId: String,
    val doorName: String,
    val macAddress: String? = null,
    val deviceName: String? = null,
    val serviceUuid: String? = null
)
