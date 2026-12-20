package com.stature.app.navigation

import android.util.Log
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
import com.stature.app.feature.auth.LoginScreen
import com.stature.app.feature.auth.privacy.PrivacyConsentScreen
import com.stature.app.feature.auth.region.AdministrativeRegionSetupScreen
import com.stature.app.feature.home.PlaceholderScreen
import kotlinx.coroutines.launch

private const val TAG = "StatureStartup"

// ── Root NavHost ──────────────────────────────────────────────────────────────
// AppNavHost adalah satu-satunya titik pendaftaran seluruh destination aplikasi.
//
// Android System Splash Screen (via AndroidX SplashScreen API) menahan tampilan native
// splash di layar selama appEntryViewModel.startupState bernilai Loading.
// NavHost baru dibuat setelah startupState siap dengan startDestination yang tepat
// (Auth, PrivacyConsent, RegionSetup, atau Home) sehingga LoginScreen tidak pernah dirender atau di-flash
// ketika sesi pengguna sudah aktif.
//
// NavController tidak diteruskan ke layar — gunakan callback lambda untuk navigasi.

@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    appEntryViewModel: AppEntryViewModel = hiltViewModel(),
) {
    val startupState by appEntryViewModel.startupState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    // Dalam kondisi Loading, System Splash Screen (setKeepOnScreenCondition)
    // menahan layar native di atas Activity Window. NavHost belum dibuat agar LoginScreen
    // tidak pernah dirender atau di-flash ketika sesi aktif.
    val currentStartupState = startupState
    if (currentStartupState is AppStartupState.Loading) {
        return
    }

    // Tentukan startDestination awal langsung dari hasil startupState
    val initialRoute: Any = when (currentStartupState) {
        is AppStartupState.Unauthenticated -> Auth
        is AppStartupState.RequiresPrivacyConsent -> PrivacyConsent
        is AppStartupState.RequiresRegionSetup -> RegionSetup
        is AppStartupState.Ready -> Home
        else -> Auth
    }

    Log.d(TAG, "AppNavHost: Creating NavHost with startDestination=$initialRoute")

    val handleLoginSuccess: () -> Unit = {
        Log.d(TAG, "AppNavHost: handleLoginSuccess invoked")
        coroutineScope.launch {
            val destination = appEntryViewModel.resolvePostLoginDestination()
            Log.d(TAG, "AppNavHost: post-login destination resolved to $destination")
            when (destination) {
                PostAuthDestination.PrivacyConsent -> {
                    Log.d(TAG, "AppNavHost: navigating from Auth to PrivacyConsent")
                    navController.navigate(PrivacyConsent) {
                        popUpTo(Auth) { inclusive = true }
                    }
                }
                PostAuthDestination.RegionSetup -> {
                    Log.d(TAG, "AppNavHost: navigating from Auth to RegionSetup")
                    navController.navigate(RegionSetup) {
                        popUpTo(Auth) { inclusive = true }
                    }
                }
                PostAuthDestination.Home -> {
                    Log.d(TAG, "AppNavHost: navigating from Auth to Home")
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
                    Log.d(TAG, "AppNavHost: onConsentAccepted, navigating to RegionSetup")
                    navController.navigate(RegionSetup) {
                        popUpTo(PrivacyConsent) { inclusive = true }
                    }
                },
            )
        }

        composable<RegionSetup> {
            AdministrativeRegionSetupScreen(
                onStartClick = {
                    Log.d(TAG, "AppNavHost: RegionSetup onStartClick, navigating to Home")
                    navController.navigate(Home) {
                        popUpTo(RegionSetup) { inclusive = true }
                    }
                },
            )
        }

        composable<Home> {
            PlaceholderScreen()
        }

        // Destination berikut akan diisi saat fitur masing-masing diimplementasikan.
        composable<Child> { /* TODO: ChildScreen() */ }
        composable<Screening> { /* TODO: ScreeningScreen() */ }
        composable<History> { /* TODO: HistoryScreen() */ }
        composable<Sync> { /* TODO: SyncScreen() */ }
        composable<Profile> { /* TODO: ProfileScreen() */ }
    }
}
