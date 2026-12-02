package com.xaarlox.microgrid_ems

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.xaarlox.microgrid_ems.ui.navigation.MicrogridApp
import com.xaarlox.microgrid_ems.ui.theme.MicrogridTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MicrogridTheme {
                MicrogridApp()
            }
        }
    }
}