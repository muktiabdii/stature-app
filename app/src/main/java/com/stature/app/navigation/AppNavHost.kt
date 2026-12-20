package com.stature.app.navigation

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.stature.app.feature.auth.splash.SplashScreen
import com.stature.app.feature.home.PlaceholderScreen
import kotlinx.coroutines.launch

private const val TAG = "StatureStartup"

// ── Root NavHost ──────────────────────────────────────────────────────────────
// AppNavHost adalah satu-satunya titik pendaftaran seluruh destination aplikasi.
//
// Start destination: Splash (Compose SplashScreen).
// AppEntryViewModel mengelola startupState (Loading, Unauthenticated, RequiresPrivacyConsent, RequiresRegionSetup, Ready).
// Saat startup, SplashScreen tampil sebagai layar pertama dan melakukan pemeriksaan sesi/consent/wilayah di background.
// Setelah inisialisasi dan durasi minimal 1 detik selesai, NavHost mengarahkan pengguna
// secara langsung ke destination tujuan (Auth, PrivacyConsent, RegionSetup, atau Home) dan menghapus
// Splash dari back stack.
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

    // Navigasi awal dari Splash ke destination sasaran setelah startupState siap
    LaunchedEffect(startupState) {
        Log.d(TAG, "AppNavHost: LaunchedEffect(startupState=$startupState)")
        when (startupState) {
            is AppStartupState.Unauthenticated -> {
                Log.d(TAG, "AppNavHost: startup resolved to Unauthenticated -> navigating to Auth")
                navController.navigate(Auth) {
                    popUpTo(Splash) { inclusive = true }
                }
            }
            is AppStartupState.RequiresPrivacyConsent -> {
                Log.d(TAG, "AppNavHost: startup resolved to RequiresPrivacyConsent -> navigating to PrivacyConsent")
                navController.navigate(PrivacyConsent) {
                    popUpTo(Splash) { inclusive = true }
                }
            }
            is AppStartupState.RequiresRegionSetup -> {
                Log.d(TAG, "AppNavHost: startup resolved to RequiresRegionSetup -> navigating to RegionSetup")
                navController.navigate(RegionSetup) {
                    popUpTo(Splash) { inclusive = true }
                }
            }
            is AppStartupState.Ready -> {
                Log.d(TAG, "AppNavHost: startup resolved to Ready -> navigating to Home")
                navController.navigate(Home) {
                    popUpTo(Splash) { inclusive = true }
                }
            }
            is AppStartupState.Loading -> Unit
        }
    }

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
        startDestination = Splash,
        modifier = modifier,
    ) {
        composable<Splash> {
            SplashScreen()
        }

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
