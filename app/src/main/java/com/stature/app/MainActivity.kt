package com.stature.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.navigation.AppEntryViewModel
import com.stature.app.navigation.AppNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val appEntryViewModel: AppEntryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContent {
            StatureTheme {
                AppNavHost(
                    modifier = Modifier.fillMaxSize(),
                    appEntryViewModel = appEntryViewModel,
                )
            }
        }
    }
}
