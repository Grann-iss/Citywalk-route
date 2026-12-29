package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import com.example.ui.CitywalkApp
import com.example.ui.theme.CitywalkTheme
import com.example.ui.theme.PureWhite

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                PureWhite.copy(alpha = 0f).toArgb(),
                PureWhite.copy(alpha = 0f).toArgb(),
            ),
            navigationBarStyle = SystemBarStyle.light(
                PureWhite.toArgb(),
                PureWhite.toArgb(),
            ),
        )
        setContent {
            CitywalkTheme {
                CitywalkApp()
            }
        }
    }
}
