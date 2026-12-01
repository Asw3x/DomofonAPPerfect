package com.example.domonapperfect

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.domonapperfect.data.network.DeviceInfoHelper
import com.example.domonapperfect.ui.auth.AuthViewModel
import com.example.domonapperfect.ui.auth.LoginScreen
import com.example.domonapperfect.ui.cameras.CamerasViewModel
import com.example.domonapperfect.ui.faceid.FaceIdViewModel
import com.example.domonapperfect.ui.invitations.InvitationsViewModel
import com.example.domonapperfect.ui.main.IntercomViewModel
import com.example.domonapperfect.ui.main.MainScreen
import com.example.domonapperfect.ui.tickets.TicketsViewModel

@Composable
fun MainNavigation(application: DomonapApplication) {
    val authRepository = application.authRepository
    val intercomRepository = application.intercomRepository
    val settingsRepository = application.settingsRepository
    val startRoute = if (authRepository.isAuthorized()) Main else Login
    val backStack = rememberNavBackStack(startRoute)

    LaunchedEffect(authRepository) {
        authRepository.authStateFlow.collect { isAuthorized ->
            if (!isAuthorized && backStack.lastOrNull() != Login) {
                backStack.clear()
                backStack.add(Login)
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        },
        entryProvider = entryProvider {
            entry<Login> {
                val viewModel: AuthViewModel = viewModel(
                    factory = AuthViewModel.Factory(authRepository)
                )
                LoginScreen(
                    viewModel = viewModel,
                    onLoginSuccess = {
                        ShortcutsHelper.updateShortcutsAsync(application)
                        if (backStack.lastOrNull() != Main) {
                            backStack.clear()
                            backStack.add(Main)
                        }
                    }
                )
            }
            entry<Main> {
                val viewModel: IntercomViewModel = viewModel(
                    factory = IntercomViewModel.Factory(
                        repository = intercomRepository,
                        authRepository = authRepository,
                        settingsRepository = settingsRepository,
                        onShortcutsChanged = { ShortcutsHelper.updateShortcutsAsync(application) }
                    )
                )
                val ticketsViewModel: TicketsViewModel = viewModel(
                    factory = TicketsViewModel.Factory(
                        repository = application.ticketsRepository,
                        deviceInfoProvider = { DeviceInfoHelper.buildJson(settingsRepository.getInstanceId()) }
                    )
                )
                val camerasViewModel: CamerasViewModel = viewModel(
                    factory = CamerasViewModel.Factory(application.camerasRepository)
                )
                val invitationsViewModel: InvitationsViewModel = viewModel(
                    factory = InvitationsViewModel.Factory(
                        repository = application.invitationsRepository,
                        onKeysChanged = { viewModel.loadKeys(isRefresh = true) }
                    )
                )
                val faceIdViewModel: FaceIdViewModel = viewModel(
                    factory = FaceIdViewModel.Factory(application.faceIdRepository)
                )
                MainScreen(
                    viewModel = viewModel,
                    camerasViewModel = camerasViewModel,
                    ticketsViewModel = ticketsViewModel,
                    invitationsViewModel = invitationsViewModel,
                    faceIdViewModel = faceIdViewModel,
                    onLogout = {
                        authRepository.logout()
                        ShortcutsHelper.updateShortcutsAsync(application)
                        backStack.clear()
                        backStack.add(Login)
                    }
                )
            }
        }
    )
}
