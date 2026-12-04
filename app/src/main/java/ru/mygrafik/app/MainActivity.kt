package ru.mygrafik.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import ru.mygrafik.app.ui.ScheduleScreen
import ru.mygrafik.app.ui.WorkScheduleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val amoled by (application as WorkScheduleApp).settings.amoled.collectAsStateWithLifecycle(initialValue = false)
            WorkScheduleTheme(amoled = amoled) { ScheduleScreen(viewModel()) }
        }
    }
}
