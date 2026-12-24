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
import com.hdt.habittracker.domain.HabitTemplate
import com.hdt.habittracker.feature.habitform.HabitFormScreen
import com.hdt.habittracker.feature.habitform.NEW_HABIT_ID
import com.hdt.habittracker.feature.home.HomeScreen
import com.hdt.habittracker.feature.templates.TemplatesScreen
import java.io.Serializable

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

/** [Serializable] so that it fits in the saved state of the activity. */
private sealed interface Screen : Serializable {
    data object Home : Screen
    data object Templates : Screen
    data class Form(val habitId: Long, val template: HabitTemplate? = null) : Screen
}

@Composable
private fun AppNavigation() {
    // ponytail: every screen has one fixed parent, so there is no back stack. Move to Navigation 3
    // with the detail screen of task 11, it needs a new dependency.
    var screen by rememberSaveable { mutableStateOf<Screen>(Screen.Home) }
    // Keeps the scroll position and the open tab while the form is open.
    val stateHolder = rememberSaveableStateHolder()
    when (val current = screen) {
        Screen.Home -> stateHolder.SaveableStateProvider("home") {
            HomeScreen(
                onAddHabit = {
                    // Every visit from Home starts on the first tab.
                    stateHolder.removeState("templates")
                    screen = Screen.Templates
                },
                // Stands in for the detail screen of task 11, which will open the form itself.
                onOpenHabit = { screen = Screen.Form(it) },
                // Task 16.
                onOpenSettings = {},
            )
        }
        Screen.Templates -> stateHolder.SaveableStateProvider("templates") {
            TemplatesScreen(
                onWriteOwn = { screen = Screen.Form(NEW_HABIT_ID) },
                onSelect = { screen = Screen.Form(NEW_HABIT_ID, it) },
                onClose = { screen = Screen.Home },
            )
        }
        // Its own owner, so that every visit starts with a new ViewModel.
        is Screen.Form -> CompositionLocalProvider(
            LocalViewModelStoreOwner provides rememberViewModelStoreOwner(),
        ) {
            HabitFormScreen(
                habitId = current.habitId,
                template = current.template,
                onSaved = { screen = Screen.Home },
                onBack = {
                    screen = if (current.habitId == NEW_HABIT_ID) Screen.Templates else Screen.Home
                },
            )
        }
    }
}
