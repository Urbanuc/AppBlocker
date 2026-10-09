package com.lockdown.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lockdown.app.ui.LockdownRoot
import com.lockdown.app.ui.theme.LockdownTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LockdownTheme {
                LockdownRoot()
            }
        }
    }
}
