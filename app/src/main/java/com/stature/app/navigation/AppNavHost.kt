package com.stature.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.stature.app.feature.auth.LoginScreen
import com.stature.app.feature.auth.privacy.PrivacyConsentScreen
import com.stature.app.feature.auth.region.AdministrativeRegionSetupScreen
import com.stature.app.feature.child.detail.ChildDetailScreen
import com.stature.app.feature.child.form.ChildFormScreen
import com.stature.app.feature.child.list.ChildListScreen
import com.stature.app.feature.home.PlaceholderScreen
import kotlinx.coroutines.launch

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
        is AppStartupState.Ready -> Home
        else -> Auth
    }

    val handleLoginSuccess: () -> Unit = {
        coroutineScope.launch {
            val destination = appEntryViewModel.resolvePostLoginDestination()
            when (destination) {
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
                PostAuthDestination.Home -> {
                    navController.navigate(Home) {
                        popUpTo(Auth) { inclusive = true }
                    }
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = initialRoute,
        modifier = modifier,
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
                onStartClick = {
                    navController.navigate(Home) {
                        popUpTo(RegionSetup) { inclusive = true }
                    }
                },
            )
        }

        composable<Home> {
            PlaceholderScreen(
                onNavigateToChildList = { navController.navigate(ChildList) },
                onNavigateToHistory = { navController.navigate(History) },
            )
        }

        // Fitur 1: Manajemen Profil Anak routes & integration
        composable<ChildList> {
            ChildListScreen(
                onAddChildClick = { navController.navigate(ChildAdd) },
                onChildClick = { childId -> navController.navigate(ChildDetail(childId)) },
            )
        }

        composable<ChildAdd> {
            ChildFormScreen(
                onBackClick = { navController.popBackStack() },
                onSaveSuccess = { navController.popBackStack() },
            )
        }

        composable<ChildDetail> { backStackEntry ->
            backStackEntry.toRoute<ChildDetail>()
            ChildDetailScreen(
                onBackClick = { navController.popBackStack() },
                onEditClick = { childId -> navController.navigate(ChildEdit(childId)) },
                onStartScreeningClick = { childId -> navController.navigate(Screening(childId)) },
                onScreeningClick = { screeningId -> navController.navigate(ScreeningDetail(screeningId)) },
            )
        }

        composable<ChildEdit> { backStackEntry ->
            backStackEntry.toRoute<ChildEdit>()
            ChildFormScreen(
                onBackClick = { navController.popBackStack() },
                onSaveSuccess = { navController.popBackStack() },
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
            )
        }

        composable<History> {
            com.stature.app.feature.history.HistoryScreen(
                onBackClick = { navController.popBackStack() },
                onScreeningClick = { screeningId ->
                    navController.navigate(ScreeningDetail(screeningId))
                },
            )
        }
        composable<Sync> { /* TODO */ }
        composable<Profile> { /* TODO */ }
    }
}
