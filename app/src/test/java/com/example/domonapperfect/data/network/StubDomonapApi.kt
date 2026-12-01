package com.example.domonapperfect.data.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

open class StubDomonapApi : DomonapApi {

    protected fun okJson(json: String = "{}"): Response<ResponseBody> =
        Response.success(json.toResponseBody("application/json".toMediaType()))

    override suspend fun authorize(request: AuthorizeBody): Response<ResponseBody> = okJson()
    override suspend fun confirmAuthorization(body: ConfirmAuthorizationBody): Response<ResponseBody> = okJson()
    override suspend fun refreshToken(request: RefreshTokenRequest): Response<ResponseBody> = okJson()
    override suspend fun updateDeviceToken(request: UpdateDeviceTokenRequest): Response<ResponseBody> = okJson()

    override suspend fun openRelayByKeyId(request: OpenRelayRequest): Boolean = true
    override suspend fun openRelayByDoorId(request: OpenRelayDoorRequest): Boolean = true

    override suspend fun getCallLogs(request: CallLogRequest): Response<PagedResult<CallLogDto>> =
        Response.success(PagedResult(results = emptyList(), currentPage = 1, pageCount = 1))

    override suspend fun getKeys(request: DoorKeysRequest): Response<KeyResponseList> =
        Response.success(KeyResponseList())

    override suspend fun notifyCallEnded(request: NotifyCallEndedRequest): Response<ResponseBody> = okJson()

    override suspend fun getPagedTickets(request: AppealsListRequest): Response<AppealsListResponse> =
        Response.success(AppealsListResponse())

    override suspend fun getTicket(request: AppealsDataRequest): Response<AppealDto> =
        Response.success(AppealDto(id = request.ticketId))

    override suspend fun getTicketMessages(request: AppealsDataRequest): Response<List<AppealDto>> =
        Response.success(emptyList())

    override suspend fun getSupportThemes(): Response<List<AppealThemeDto>> =
        Response.success(emptyList())

    override suspend fun createTicket(
        eventMessage: RequestBody,
        supportHelpSuggestionId: RequestBody,
        body: RequestBody,
        propertyId: RequestBody,
        deviceInfo: RequestBody,
        images: List<MultipartBody.Part>
    ): Response<ResponseBody> = okJson()

    override suspend fun sendTicketMessage(
        ticketId: RequestBody,
        body: RequestBody,
        images: List<MultipartBody.Part>
    ): Response<ResponseBody> = okJson()

    override suspend fun evaluateTicket(request: EvaluateAppealRequest): Response<ResponseBody> = okJson()
    override suspend fun returnTicket(request: AppealsDataRequest): Response<ResponseBody> = okJson()

    override suspend fun getUserServiceRegions(): Response<List<ResidentialComplexDto>> =
        Response.success(emptyList())

    override suspend fun getUserProperties(request: UserServiceRegionsRequest): Response<List<ApartmentDto>> =
        Response.success(emptyList())

    override suspend fun renameKey(request: RenameKeyRequest): Response<ResponseBody> = okJson()
    override suspend fun setKeyWeight(request: KeyWeightRequest): Response<ResponseBody> = okJson()
    override suspend fun toggleKeyFavorite(request: ToggleKeyFavoriteRequest): Response<ResponseBody> = okJson()

    override suspend fun getKeyGenerations(request: GetKeyGenerationsRequest): Response<List<KeyGenerationDto>> =
        Response.success(emptyList())

    override suspend fun getCreatedInvitationKeys(request: DoorIdRequest): Response<List<KeyResponse>> =
        Response.success(emptyList())

    override suspend fun shareInvitationKey(request: ShareInvitationRequest): Response<ResponseBody> = okJson("\"\"")
    override suspend fun createInvitationKeyByPhone(request: CreateKeyInvitationRequest): Response<ResponseBody> = okJson()
    override suspend fun editInvitationSpan(request: EditInvitationSpanRequest): Response<ResponseBody> = okJson()
    override suspend fun deactivateKey(request: DeactivateKeyRequest): Response<ResponseBody> = okJson()
    override suspend fun activateSharedKeyLink(request: ActivateSharedKeyLinkRequest): Response<ResponseBody> = okJson()

    override suspend fun getVideoAreas(): Response<List<CameraAreaDto>> =
        Response.success(emptyList())

    override suspend fun getUserVideoCameras(request: AreaCamerasRequest): Response<List<CameraDto>> =
        Response.success(emptyList())

    override suspend fun getFolderVideoCameras(request: FolderCamerasRequest): Response<List<CameraDto>> =
        Response.success(emptyList())

    override suspend fun createVideoCameraFolder(request: CreateVideoFolderRequest): Response<CreateFolderCamerasResponse> =
        Response.success(CreateFolderCamerasResponse("folder-1"))

    override suspend fun renameVideoCameraFolder(request: RenameVideoFolderRequest): Response<ResponseBody> = okJson()
    override suspend fun deleteVideoCameraFolder(request: RemoveVideoFolderRequest): Response<ResponseBody> = okJson()
    override suspend fun addVideoCameraToFolder(request: ManipulateCameraWithFolderRequest): Response<ResponseBody> = okJson()
    override suspend fun removeVideoCameraFromFolder(request: ManipulateCameraWithFolderRequest): Response<ResponseBody> = okJson()

    override suspend fun getFaces(): Response<FaceIdItemsResponse> =
        Response.success(FaceIdItemsResponse())

    override suspend fun createFace(
        parts: Map<String, RequestBody>,
        faceFile: MultipartBody.Part
    ): Response<ResponseBody> = okJson()
    override suspend fun deleteFace(request: DeleteFaceRequest): Response<ResponseBody> = okJson()

    override suspend fun issueAllBleKeys(): Response<ResponseBody> = okJson("[]")
}
