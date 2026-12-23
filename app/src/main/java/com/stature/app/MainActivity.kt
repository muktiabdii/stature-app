package com.stature.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.navigation.AppEntryViewModel
import com.stature.app.navigation.AppNavHost
import com.stature.app.navigation.AppStartupState
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val appEntryViewModel: AppEntryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        splashScreen.setKeepOnScreenCondition {
            appEntryViewModel.startupState.value == AppStartupState.Loading
        }

        enableEdgeToEdge()
        setContent {
            StatureTheme {
                AppNavHost(
                    modifier = Modifier.fillMaxSize(),
                    appEntryViewModel = appEntryViewModel,
                    onRootBackPressed = {
                        // Menghentikan Activity secara total dan menghapus task dari memori saat pengguna
                        // menekan tombol Back di layar utama (berbeda dengan tombol Home), sehingga seluruh
                        // lifecycle, ViewModel, dan state memori di-reset total saat aplikasi dibuka kembali.
                        finishAndRemoveTask()
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appEntryViewModel.onAppForeground()
    }
}
