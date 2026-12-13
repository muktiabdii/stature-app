package com.stature.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.stature.app.feature.home.PlaceholderScreen

// ── Root NavHost ──────────────────────────────────────────────────────────────
// AppNavHost adalah satu-satunya titik pendaftaran seluruh destination aplikasi.
//
// Start destination saat ini: Home (placeholder).
// Akan diganti ke Auth setelah session management diimplementasikan.
//
// Setiap fitur mendaftarkan composable-nya di sini.
// NavController tidak diteruskan ke layar — gunakan callback lambda untuk navigasi.

@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = Home,
        modifier = modifier,
    ) {
        composable<Home> {
            PlaceholderScreen()
        }

        // Destination berikut akan diisi saat fitur masing-masing diimplementasikan.
        composable<Auth> { /* TODO: AuthScreen() */ }
        composable<Child> { /* TODO: ChildScreen() */ }
        composable<Screening> { /* TODO: ScreeningScreen() */ }
        composable<History> { /* TODO: HistoryScreen() */ }
        composable<Sync> { /* TODO: SyncScreen() */ }
        composable<Profile> { /* TODO: ProfileScreen() */ }
    }
}
