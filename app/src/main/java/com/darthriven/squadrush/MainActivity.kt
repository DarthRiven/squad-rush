package com.darthriven.squadrush

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.darthriven.squadrush.ui.AppRoot

class MainActivity : ComponentActivity() {
    private lateinit var host: AppHost

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        host = AppHost(applicationContext)
        host.pendingDemo = intent?.getStringExtra("demo")
        setContent {
            BackHandler(enabled = true) { if (!host.back()) finish() }
            AppRoot(host)
        }
    }

    override fun onResume() {
        super.onResume()
        host.onResume()
    }

    override fun onPause() {
        host.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        host.save()
        if (isFinishing) host.sound.release()
        super.onDestroy()
    }
}
