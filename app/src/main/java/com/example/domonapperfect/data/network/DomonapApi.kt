package com.example.domonapperfect.data.network

import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.PartMap

// Data transfer objects for Auth
@Serializable
data class PhoneNumberDto(val countryCode: Int, val number: Long)

@Serializable
data class AuthorizeBody(
    val phoneNumber: PhoneNumberDto
)

@Serializable
data class ConfirmAuthorizationBody(
    val phoneNumber: PhoneNumberDto,
    val confirmCode: String,
    val deviceToken: String? = null
)

@Serializable
data class UpdateDeviceTokenRequest(
    val deviceToken: String,
    val platform: String = "Android"
)

@Serializable
data class AuthResponse(val token: String, val refreshToken: String)

@Serializable
data class KeyResponse(
    val id: String,
    val name: String,
    val httpVideoUrl: String? = null,
    val webrtcVideoUrl: String? = null,
    val videoPreview: String? = null,
    val doorId: String,
    val addressString: String? = null,
    val isFavorite: Boolean = false,
    val weight: Int = 0,
    val keyType: String? = null,
    val keyStatus: String? = null,
    val owner: String? = null,
    val keyLink: String? = null,
    val expirationDate: String? = null,
    val propertyId: String? = null,
    val invitationSpan: InvitationSpanDto? = null
)

@Serializable
data class OpenRelayRequest(val keyId: String)

@Serializable
data class OpenRelayDoorRequest(val doorId: String)

@Serializable
data class DoorKeysRequest(
    val currentPage: Int = 1,
    val perPage: Int = 100,
    val keysType: String = "Active",
    val search: String? = null
)

@Serializable
data class NotifyCallEndedRequest(val callId: String)

@Serializable
data class RefreshTokenRequest(val refreshToken: String)

interface DomonapApi {
    @POST("sso-api/Authorization/Authorize")
    suspend fun authorize(@Body request: AuthorizeBody): Response<ResponseBody>

    @POST("sso-api/Authorization/ConfirmAuthorization")
    suspend fun confirmAuthorization(@Body body: ConfirmAuthorizationBody): Response<ResponseBody>

    @POST("sso-api/Authorization/RefreshToken")
    suspend fun refreshToken(@Body request: RefreshTokenRequest): Response<ResponseBody>

    @POST("sso-api/Authorization/UpdateDeviceToken")
    suspend fun updateDeviceToken(@Body request: UpdateDeviceTokenRequest): Response<ResponseBody>

    // Client API
    @POST("client-api/Device/OpenRelayByKeyId")
    suspend fun openRelayByKeyId(@Body request: OpenRelayRequest): Boolean

    @POST("client-api/Device/OpenRelayByDoorId")
    suspend fun openRelayByDoorId(@Body request: OpenRelayDoorRequest): Boolean

    @POST("client-api/CallLog/GetCallLogs")
    suspend fun getCallLogs(@Body request: CallLogRequest): Response<PagedResult<CallLogDto>>

    @POST("client-api/Key/GetPagedKeysByKeysType")
    suspend fun getKeys(@Body request: DoorKeysRequest): Response<KeyResponseList>

    @POST("communication-api/Call/NotifyCallEnded")
    suspend fun notifyCallEnded(@Body request: NotifyCallEndedRequest): Response<ResponseBody>

    // Support / Tickets (Заявки) API
    @POST("communication-api/Support/GetPagedTickets")
    suspend fun getPagedTickets(@Body request: AppealsListRequest): Response<AppealsListResponse>

    @POST("communication-api/Support/GetTicket")
    suspend fun getTicket(@Body request: AppealsDataRequest): Response<AppealDto>

    @POST("communication-api/Support/GetTicketMessages")
    suspend fun getTicketMessages(@Body request: AppealsDataRequest): Response<List<AppealDto>>

    @POST("communication-api/Support/GetSearchSupportHelpSuggestions")
    suspend fun getSupportThemes(): Response<List<AppealThemeDto>>

    @Multipart
    @POST("communication-api/Support/CreateTicket")
    suspend fun createTicket(
        @Part("eventMessage") eventMessage: RequestBody,
        @Part("supportHelpSuggestionId") supportHelpSuggestionId: RequestBody,
        @Part("body") body: RequestBody,
        @Part("propertyId") propertyId: RequestBody,
        @Part("deviceInfo") deviceInfo: RequestBody,
        @Part images: List<MultipartBody.Part>
    ): Response<ResponseBody>

    @Multipart
    @POST("communication-api/Support/SendTicketNotification")
    suspend fun sendTicketMessage(
        @Part("ticketId") ticketId: RequestBody,
        @Part("body") body: RequestBody,
        @Part images: List<MultipartBody.Part>
    ): Response<ResponseBody>

    @POST("communication-api/Support/EvaluateTicketSupport")
    suspend fun evaluateTicket(@Body request: EvaluateAppealRequest): Response<ResponseBody>

    @POST("communication-api/Support/SetTicketReturned")
    suspend fun returnTicket(@Body request: AppealsDataRequest): Response<ResponseBody>

    // Properties / Residential Complexes
    @POST("client-api/Property/GetUserServiceRegions")
    suspend fun getUserServiceRegions(): Response<List<ResidentialComplexDto>>

    @POST("client-api/Property/GetUserProperties")
    suspend fun getUserProperties(@Body request: UserServiceRegionsRequest): Response<List<ApartmentDto>>

    // Door Server Sync
    @POST("client-api/Key/RenameKey")
    suspend fun renameKey(@Body request: RenameKeyRequest): Response<ResponseBody>

    @POST("client-api/Key/SetKeyWeight")
    suspend fun setKeyWeight(@Body request: KeyWeightRequest): Response<ResponseBody>

    @POST("client-api/Key/ToggleIsKeyFavorite")
    suspend fun toggleKeyFavorite(@Body request: ToggleKeyFavoriteRequest): Response<ResponseBody>

    // Invitations / Guest Keys
    @POST("client-api/Key/GetKeyGenerations")
    suspend fun getKeyGenerations(@Body request: GetKeyGenerationsRequest): Response<List<KeyGenerationDto>>

    @POST("client-api/Key/GetCraetedInvitationKeys")
    suspend fun getCreatedInvitationKeys(@Body request: DoorIdRequest): Response<List<KeyResponse>>

    @POST("client-api/Key/ShareInvitationKey")
    suspend fun shareInvitationKey(@Body request: ShareInvitationRequest): Response<ResponseBody>

    @POST("client-api/Key/CreateInvitationKeyByPhoneNumber")
    suspend fun createInvitationKeyByPhone(@Body request: CreateKeyInvitationRequest): Response<ResponseBody>

    @POST("client-api/Key/EditInvitationSpan")
    suspend fun editInvitationSpan(@Body request: EditInvitationSpanRequest): Response<ResponseBody>

    @POST("client-api/Key/DeactivateKey")
    suspend fun deactivateKey(@Body request: DeactivateKeyRequest): Response<ResponseBody>

    @POST("client-api/Key/ActivateSharedKeyLink")
    suspend fun activateSharedKeyLink(@Body request: ActivateSharedKeyLinkRequest): Response<ResponseBody>

    // Cameras & Server Folders
    @POST("client-api/VideoCamera/GetVideoArea")
    suspend fun getVideoAreas(): Response<List<CameraAreaDto>>

    @POST("client-api/VideoCamera/GetUserVideoCameras")
    suspend fun getUserVideoCameras(@Body request: AreaCamerasRequest): Response<List<CameraDto>>

    @POST("client-api/VideoCamera/GetFolderVideoCameras")
    suspend fun getFolderVideoCameras(@Body request: FolderCamerasRequest): Response<List<CameraDto>>

    @POST("client-api/VideoCamera/CreateVideoCameraFolder")
    suspend fun createVideoCameraFolder(@Body request: CreateVideoFolderRequest): Response<CreateFolderCamerasResponse>

    @POST("client-api/VideoCamera/RenameVideoCameraFolder")
    suspend fun renameVideoCameraFolder(@Body request: RenameVideoFolderRequest): Response<ResponseBody>

    @POST("client-api/VideoCamera/DeleteVideoCameraFolder")
    suspend fun deleteVideoCameraFolder(@Body request: RemoveVideoFolderRequest): Response<ResponseBody>

    @POST("client-api/VideoCamera/AddVideoCameraToFolder")
    suspend fun addVideoCameraToFolder(@Body request: ManipulateCameraWithFolderRequest): Response<ResponseBody>

    @POST("client-api/VideoCamera/RemoveVideoCameraFromFolder")
    suspend fun removeVideoCameraFromFolder(@Body request: ManipulateCameraWithFolderRequest): Response<ResponseBody>

    // Face ID / Biometry
    @POST("client-api/Face/GetFaces")
    suspend fun getFaces(): Response<FaceIdItemsResponse>

    @Multipart
    @POST("client-api/Face/CreateFace")
    suspend fun createFace(
        @PartMap parts: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part faceFile: MultipartBody.Part
    ): Response<ResponseBody>

    @POST("client-api/Face/DeleteFace")
    suspend fun deleteFace(@Body request: DeleteFaceRequest): Response<ResponseBody>

    // BLE Proximity Keys
    @POST("client-api/Ble/IssueAllBleKeys")
    suspend fun issueAllBleKeys(): Response<ResponseBody>
}

@Serializable
data class KeyResponseList(
    val results: List<KeyResponse> = emptyList()
)

@Serializable
data class ConfirmAuthorizationResponse(
    val token: String? = null
)
