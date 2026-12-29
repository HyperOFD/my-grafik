package ru.mygrafik.app

import android.graphics.Color
import android.os.Bundle
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.mygrafik.app.data.ThemeMode
import ru.mygrafik.app.ui.CalendarOpening
import ru.mygrafik.app.ui.ScheduleScreen
import ru.mygrafik.app.ui.ScheduleViewModel
import ru.mygrafik.app.ui.WorkScheduleTheme

class MainActivity : ComponentActivity() {
    private val vm: ScheduleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Keep the system launch screen for the initial theme read, never for a timer or payroll query.
        val root = window.decorView
        val theme = vm.theme
        root.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (theme.value == null) return false
                root.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        setContent {
            val savedTheme by theme.collectAsStateWithLifecycle()
            // Read the month in parallel with the theme so the first rows have their shift markers.
            val schedule by vm.state.collectAsStateWithLifecycle()
            val mode = savedTheme ?: return@setContent
            LaunchedEffect(mode) {
                val bars = if (mode == ThemeMode.Light) {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                } else SystemBarStyle.dark(Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            WorkScheduleTheme(mode) {
                CalendarOpening(firstLaunch = savedInstanceState == null) { ScheduleScreen(vm, mode, schedule) }
            }
        }
    }
}
