package com.stature.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.stature.app.feature.auth.LoginScreen
import com.stature.app.feature.home.PlaceholderScreen

// ── Root NavHost ──────────────────────────────────────────────────────────────
// AppNavHost adalah satu-satunya titik pendaftaran seluruh destination aplikasi.
//
// Start destination: Auth (LoginScreen).
// LoginScreen memeriksa sesi aktif saat pertama tampil; jika sesi valid,
// callback onSessionActive mengarahkan langsung ke Home tanpa menampilkan form.
//
// NavController tidak diteruskan ke layar — gunakan callback lambda untuk navigasi.

@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = Auth,
        modifier = modifier,
    ) {
        composable<Auth> {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Home) {
                        popUpTo(Auth) { inclusive = true }
                    }
                },
                onSessionActive = {
                    navController.navigate(Home) {
                        popUpTo(Auth) { inclusive = true }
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
