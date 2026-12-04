package com.macdonald.hushline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.macdonald.hushline.ui.HushlineTheme
import com.macdonald.hushline.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as HushlineApp
        setContent { HushlineTheme { MainScreen(app) } }
    }
}
