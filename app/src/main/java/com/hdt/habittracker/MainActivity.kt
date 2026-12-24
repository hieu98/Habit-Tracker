package com.hdt.habittracker

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.feature.habitform.HabitFormScreen
import com.hdt.habittracker.feature.habitform.NEW_HABIT_ID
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
                AppNavigation()
            }
        }
    }
}

/** Home, or on top of it the form of [formHabitId]. */
@Composable
private fun AppNavigation() {
    // ponytail: two screens need no back stack, move to Navigation 3 with the third one.
    var formHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    val stateHolder = rememberSaveableStateHolder()
    val habitId = formHabitId
    if (habitId == null) {
        // Keeps the scroll position while the form is open.
        stateHolder.SaveableStateProvider("home") {
            HomeScreen(
                // Goes through the templates of task 10 later.
                onAddHabit = { formHabitId = NEW_HABIT_ID },
                // Stands in for the detail screen of task 11, which will open the form itself.
                onOpenHabit = { formHabitId = it },
                // Task 16.
                onOpenSettings = {},
            )
        }
    } else {
        // Its own owner, so that every visit starts with a new ViewModel.
        CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner()) {
            HabitFormScreen(
                habitId = habitId,
                onSaved = { formHabitId = null },
                onBack = { formHabitId = null },
            )
        }
    }
}
