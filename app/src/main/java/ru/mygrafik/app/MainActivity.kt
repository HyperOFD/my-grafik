package ru.mygrafik.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.mygrafik.app.data.ThemeMode
import ru.mygrafik.app.ui.ScheduleScreen
import ru.mygrafik.app.ui.ScheduleViewModel
import ru.mygrafik.app.ui.WorkScheduleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: ScheduleViewModel = viewModel()
            val savedTheme by vm.theme.collectAsStateWithLifecycle(initialValue = null)
            val mode = savedTheme ?: return@setContent
            LaunchedEffect(mode) {
                val bars = if (mode == ThemeMode.Light) {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                } else SystemBarStyle.dark(Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            WorkScheduleTheme(mode) { ScheduleScreen(vm, mode) }
        }
    }
}
