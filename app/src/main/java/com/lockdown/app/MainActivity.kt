package com.lockdown.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lockdown.app.service.LockdownService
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

    override fun onResume() {
        super.onResume()
        // Starting from the foreground always works; also revives the service if Samsung killed it.
        LockdownService.start(this)
    }
}
