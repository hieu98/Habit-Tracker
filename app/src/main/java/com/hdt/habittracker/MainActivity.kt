package com.hdt.habittracker

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.feature.home.HomeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        // SystemBarStyle.auto still lets the system draw its own scrim behind the 3 buttons.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            HabitTrackerTheme {
                // The target screens come with tasks 9, 11 and 16 of docs/SPEC.md.
                HomeScreen(onAddHabit = {}, onOpenHabit = {}, onOpenSettings = {})
            }
        }
    }
}
