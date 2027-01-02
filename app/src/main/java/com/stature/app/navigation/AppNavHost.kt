package com.stature.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.stature.app.R
import com.stature.app.core.ui.components.navigation.StatureBottomNavBar
import com.stature.app.core.ui.components.navigation.StatureNavTab
import com.stature.app.feature.auth.LoginScreen
import com.stature.app.feature.auth.privacy.PrivacyConsentScreen
import com.stature.app.feature.auth.region.AdministrativeRegionSetupScreen
import com.stature.app.feature.auth.region.WorkRegionMismatchScreen
import com.stature.app.feature.child.detail.ChildDetailScreen
import com.stature.app.feature.child.form.ChildFormScreen
import com.stature.app.feature.child.list.ChildListScreen
import com.stature.app.feature.home.HomeScreen
import com.stature.app.feature.profile.ProfileScreen
import com.stature.app.feature.profile.privacy.PrivacyScreen
import com.stature.app.feature.screening.select.SelectChildScreen
import com.stature.app.feature.sync.conflict.ConflictResolutionOption
import com.stature.app.feature.sync.conflict.ConflictResolutionScreen
import kotlinx.coroutines.launch

private const val CONFLICT_RESULT_MESSAGE_RES_KEY = "conflict_resolution_result_message_res"

// ── Root NavHost ──────────────────────────────────────────────────────────────
// AppNavHost adalah satu-satunya titik pendaftaran seluruh destination aplikasi.

@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    appEntryViewModel: AppEntryViewModel = hiltViewModel(),
    onRootBackPressed: () -> Unit = {},
) {
    val startupState by appEntryViewModel.startupState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    BackHandler(enabled = true) {
        val canPop = navController.previousBackStackEntry != null
        if (canPop) {
            navController.popBackStack()
        } else {
            onRootBackPressed()
        }
    }

    val currentStartupState = startupState
    if (currentStartupState is AppStartupState.Loading) {
        return
    }

    val initialRoute: Any = when (currentStartupState) {
        is AppStartupState.Unauthenticated -> Auth
        is AppStartupState.RequiresPrivacyConsent -> PrivacyConsent
        is AppStartupState.RequiresRegionSetup -> RegionSetup
        is AppStartupState.WorkRegionMismatch -> WorkRegionMismatch
        is AppStartupState.Ready -> Home
        else -> Auth
    }

    val handleLoginSuccess: () -> Unit = {
        coroutineScope.launch {
            val destination = appEntryViewModel.resolvePostLoginDestination()
            when (destination) {
                PostAuthDestination.Auth -> Unit
                PostAuthDestination.PrivacyConsent -> {
                    navController.navigate(PrivacyConsent) {
                        popUpTo(Auth) { inclusive = true }
                    }
                }
                PostAuthDestination.RegionSetup -> {
                    navController.navigate(RegionSetup) {
                        popUpTo(Auth) { inclusive = true }
                    }
                }
                PostAuthDestination.WorkRegionMismatch -> {
                    navController.navigate(WorkRegionMismatch) {
                        popUpTo(Auth) { inclusive = true }
                    }
                }
                PostAuthDestination.Home -> {
                    navController.navigate(Home) {
                        popUpTo(Auth) { inclusive = true }
                    }
                }
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val selectedNavTab = when {
        currentDestination?.hasRoute<Home>() == true -> StatureNavTab.HOME
        currentDestination?.hasRoute<ChildList>() == true -> StatureNavTab.CHILD
        currentDestination?.hasRoute<History>() == true -> StatureNavTab.HISTORY
        currentDestination?.hasRoute<Profile>() == true -> StatureNavTab.ACCOUNT
        else -> null
    }

    val navigateToTab: (StatureNavTab) -> Unit = { tab ->
        val route: Any = when (tab) {
            StatureNavTab.HOME -> Home
            StatureNavTab.CHILD -> ChildList
            StatureNavTab.HISTORY -> History
            StatureNavTab.ACCOUNT -> Profile
        }
        if (tab != selectedNavTab) {
            navController.navigate(route) {
                popUpTo(Home) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (selectedNavTab != null) {
                StatureBottomNavBar(
                    selectedTab = selectedNavTab,
                    onTabSelected = navigateToTab,
                )
            }
        },
    ) { innerPadding ->
        val bottomPadding = innerPadding.calculateBottomPadding()
        NavHost(
            navController = navController,
            startDestination = initialRoute,
            modifier = Modifier
                .padding(bottom = bottomPadding)
                .consumeWindowInsets(PaddingValues(bottom = bottomPadding)),
        ) {
        composable<Auth> {
            LoginScreen(
                onLoginSuccess = handleLoginSuccess,
                onSessionActive = { /* Handled at startup by AppEntryViewModel */ },
            )
        }

        composable<PrivacyConsent> {
            PrivacyConsentScreen(
                onConsentAccepted = {
                    navController.navigate(RegionSetup) {
                        popUpTo(PrivacyConsent) { inclusive = true }
                    }
                },
            )
        }

        composable<RegionSetup> {
            AdministrativeRegionSetupScreen(
                onStartClick = { authorizedContext ->
                    appEntryViewModel.onRegionSetupCompleted(authorizedContext) { decision ->
                        when (decision) {
                            RegionSetupCompletionResult.NavigateHome -> {
                                navController.navigate(Home) {
                                    popUpTo(RegionSetup) { inclusive = true }
                                }
                            }
                            RegionSetupCompletionResult.RedirectAuth -> {
                                navController.navigate(Auth) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                            RegionSetupCompletionResult.Blocked -> {
                                appEntryViewModel.checkStartupState()
                            }
                        }
                    }
                },
            )
        }

        composable<WorkRegionMismatch> {
            var isLoggingOut by remember { mutableStateOf(false) }
            WorkRegionMismatchScreen(
                isLoggingOut = isLoggingOut,
                onLogoutClick = {
                    if (isLoggingOut) return@WorkRegionMismatchScreen
                    isLoggingOut = true
                    appEntryViewModel.logoutFromBlockedState {
                        isLoggingOut = false
                        navController.navigate(Auth) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
            )
        }

        composable<Home> {
            HomeScreen(
                onStartScreeningClick = { navController.navigate(ScreeningSelectChild) },
                onNavigateToSync = { navController.navigate(Sync) },
                onNavigateToHistory = { navigateToTab(StatureNavTab.HISTORY) },
                onScreeningClick = { screeningId ->
                    navController.navigate(ScreeningDetail(screeningId))
                },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<ScreeningSelectChild> {
            SelectChildScreen(
                onBackClick = { navController.popBackStack() },
                onAddChildClick = { navController.navigate(ChildAdd) },
                onProceedClick = { childId ->
                    navController.navigate(Screening(childId))
                },
            )
        }

        // Fitur 1: Manajemen Profil Anak routes & integration
        composable<ChildList> {
            ChildListScreen(
                onAddChildClick = { navController.navigate(ChildAdd) },
                onChildClick = { childId -> navController.navigate(ChildDetail(childId)) },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<ChildAdd> {
            ChildFormScreen(
                onBackClick = { navController.popBackStack() },
                onSaveSuccess = { navController.popBackStack() },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<ChildDetail> { backStackEntry ->
            backStackEntry.toRoute<ChildDetail>()
            ChildDetailScreen(
                onBackClick = { navController.popBackStack() },
                onEditClick = { childId -> navController.navigate(ChildEdit(childId)) },
                onStartScreeningClick = { childId -> navController.navigate(Screening(childId)) },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onScreeningClick = { screeningId -> navController.navigate(ScreeningDetail(screeningId)) },
            )
        }

        composable<ChildEdit> { backStackEntry ->
            backStackEntry.toRoute<ChildEdit>()
            ChildFormScreen(
                onBackClick = { navController.popBackStack() },
                onSaveSuccess = { navController.popBackStack() },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<Screening> { backStackEntry ->
            backStackEntry.toRoute<Screening>()
            com.stature.app.feature.screening.form.ScreeningFormScreen(
                onBackClick = { navController.popBackStack() },
                onScreeningSuccess = { screeningId ->
                    navController.navigate(ScreeningResult(screeningId)) {
                        popUpTo<Screening> { inclusive = true }
                    }
                },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<ScreeningResult> { backStackEntry ->
            backStackEntry.toRoute<ScreeningResult>()
            com.stature.app.feature.screening.result.ScreeningResultScreen(
                onBackClick = { navController.popBackStack() },
                onDoneClick = { navController.popBackStack() },
                onScreenAgainClick = { childId ->
                    navController.navigate(Screening(childId)) {
                        popUpTo<ScreeningResult> { inclusive = true }
                    }
                },
            )
        }

        composable<ScreeningDetail> { backStackEntry ->
            backStackEntry.toRoute<ScreeningDetail>()
            com.stature.app.feature.screening.detail.ScreeningDetailScreen(
                onBackClick = { navController.popBackStack() },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<History> {
            com.stature.app.feature.history.HistoryScreen(
                onBackClick = { navController.popBackStack() },
                onScreeningClick = { screeningId ->
                    navController.navigate(ScreeningDetail(screeningId))
                },
                onStartScreeningClick = { navController.navigate(ScreeningSelectChild) },
            )
        }
        composable<Sync> { backStackEntry ->
            val notificationMessageRes by backStackEntry.savedStateHandle
                .getStateFlow<Int?>(CONFLICT_RESULT_MESSAGE_RES_KEY, null)
                .collectAsStateWithLifecycle()

            com.stature.app.feature.sync.SyncScreen(
                onBackClick = { navController.popBackStack() },
                notificationMessageRes = notificationMessageRes,
                onNotificationShown = {
                    backStackEntry.savedStateHandle[CONFLICT_RESULT_MESSAGE_RES_KEY] = null
                },
                onConflictClick = { childId ->
                    navController.navigate(ConflictResolution(childId))
                },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<ConflictResolution> { backStackEntry ->
            backStackEntry.toRoute<ConflictResolution>()
            ConflictResolutionScreen(
                onBackClick = { navController.popBackStack() },
                onReLoginClick = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onResolutionSuccess = { option ->
                    val messageRes = when (option) {
                        ConflictResolutionOption.USE_SERVER -> R.string.conflict_result_use_server_success
                        ConflictResolutionOption.KEEP_LOCAL -> R.string.conflict_result_keep_local_success
                    }
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        CONFLICT_RESULT_MESSAGE_RES_KEY,
                        messageRes,
                    )
                    navController.popBackStack()
                },
            )
        }
        composable<Profile> {
            ProfileScreen(
                onNavigateToSync = { navController.navigate(Sync) },
                onPrivacyClick = { navController.navigate(PrivacyInfo) },
                onLogoutSuccess = {
                    navController.navigate(Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable<PrivacyInfo> {
            PrivacyScreen(
                onBackClick = { navController.popBackStack() },
            )
        }
        }
    }
}
