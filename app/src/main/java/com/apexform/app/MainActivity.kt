package com.apexform.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.apexform.app.timer.Notifications
import com.apexform.app.timer.RestTimer
import com.apexform.app.ui.ApexApp
import com.apexform.app.ui.theme.ApexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            ApexTheme {
                ApexApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        RestTimer.appInForeground = true
        Notifications.cancelRestOver(this)
    }

    override fun onStop() {
        RestTimer.appInForeground = false
        super.onStop()
    }
}
