package com.clientfinder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.clientfinder.app.data.ClientFinderViewModel
import com.clientfinder.app.ui.ClientFinderApp

private val Forest = Color(0xFF14452F)
private val Sunflower = Color(0xFFF7BE1D)

class MainActivity : ComponentActivity() {
    private val viewModel: ClientFinderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ClientFinderTheme {
                ClientFinderApp(viewModel)
            }
        }
    }
}

@Composable
private fun ClientFinderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Forest,
            onPrimary = Color.White,
            secondary = Sunflower,
            onSecondary = Forest,
            surface = Color(0xFFFFFDF7),
            background = Color(0xFFF5F6F2)
        ),
        content = content
    )
}
