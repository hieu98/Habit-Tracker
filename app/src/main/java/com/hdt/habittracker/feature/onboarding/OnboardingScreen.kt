package com.hdt.habittracker.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.core.ui.DayBead
import com.hdt.habittracker.core.ui.DayState
import com.hdt.habittracker.core.ui.EmojiTile
import com.hdt.habittracker.core.ui.StreakDay
import com.hdt.habittracker.core.ui.StreakThread
import com.hdt.habittracker.core.ui.checkInFeedback
import com.hdt.habittracker.core.ui.label
import com.hdt.habittracker.domain.Goal
import com.hdt.habittracker.domain.HabitTemplate
import com.hdt.habittracker.domain.templates
import java.time.LocalDate
import org.koin.androidx.compose.koinViewModel

private const val STEP_COUNT = 3

@get:StringRes
private val Goal.title: Int
    get() = when (this) {
        Goal.HEALTH -> R.string.onboarding_goal_health
        Goal.FOCUS -> R.string.onboarding_goal_focus
        Goal.SLEEP -> R.string.onboarding_goal_sleep
        Goal.CALM -> R.string.onboarding_goal_calm
    }

private val Goal.emoji: String
    get() = when (this) {
        Goal.HEALTH -> "💪"
        Goal.FOCUS -> "🎯"
        Goal.SLEEP -> "🌙"
        Goal.CALM -> "🧘"
    }

private val Goal.colorIndex: Int
    get() = when (this) {
        Goal.HEALTH -> 2
        Goal.FOCUS -> 4
        Goal.SLEEP -> 7
        Goal.CALM -> 1
    }

@Composable
fun OnboardingScreen(
    /** [skipped] is true when the user left without picking habits. */
    onFinished: (skipped: Boolean) -> Unit,
    viewModel: OnboardingViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val onSkip = {
        viewModel.onSkip()
        onFinished(true)
    }
    when (val state = uiState) {
        is OnboardingUiState.Choosing -> if (state.isPickingHabits) {
            BackHandler(onBack = viewModel::onBackToGoal)
            PickHabitsStep(
                state = state,
                onToggle = viewModel::onHabitToggle,
                onStart = { viewModel.onStart { resources.getString(it.label) } },
                onSkip = onSkip,
            )
        } else {
            GoalStep(
                selected = state.goal,
                onSelect = viewModel::onGoalSelect,
                onContinue = viewModel::onContinue,
                onSkip = onSkip,
            )
        }
        is OnboardingUiState.FirstCheckIn -> {
            val onLater = {
                viewModel.onLater()
                onFinished(false)
            }
            // The habits are stored, so there is no way back to choosing them.
            BackHandler(onBack = onLater)
            FirstCheckInStep(
                template = state.template,
                onCheckIn = {
                    haptics.performHapticFeedback(checkInFeedback)
                    viewModel.onCheckIn()
                },
                onLater = onLater,
            )
        }
        is OnboardingUiState.StreakStarted -> {
            BackHandler { onFinished(false) }
            StreakStartedStep(state, onHome = { onFinished(false) })
        }
    }
}

@Composable
internal fun GoalStep(
    selected: Goal,
    onSelect: (Goal) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
) {
    StepScaffold(
        topBar = { StepBar(step = 1, onSkip = onSkip) },
        bottomBar = {
            BigButton(text = stringResource(R.string.onboarding_goal_continue), onClick = onContinue)
        },
    ) {
        StepTitle(R.string.onboarding_goal_title)
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        ) {
            Goal.entries.forEach { goal ->
                GoalCard(goal, isSelected = goal == selected, onClick = { onSelect(goal) })
            }
        }
    }
}

@Composable
private fun GoalCard(goal: Goal, isSelected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val border = if (isSelected) Modifier.border(2.5.dp, colors.ink, AppShapes.card) else Modifier
    Row(
        modifier = border
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .clip(AppShapes.card)
            .background(colors.emojiTile(goal.colorIndex))
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Dimens.screenPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = goal.emoji,
            // Decoration next to the title.
            modifier = Modifier.clearAndSetSemantics {},
            fontSize = with(LocalDensity.current) { 44.dp.toSp() },
        )
        Text(
            text = stringResource(goal.title),
            modifier = Modifier.weight(1f),
            color = colors.ink,
            style = AppType.heading2,
        )
        // Keeps its space when hidden, so that a selection never moves the text.
        Box(Modifier.size(Dimens.icon)) {
            if (isSelected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.ink,
                )
            }
        }
    }
}

@Composable
internal fun PickHabitsStep(
    state: OnboardingUiState.Choosing,
    onToggle: (HabitTemplate) -> Unit,
    onStart: () -> Unit,
    onSkip: () -> Unit,
) {
    val count = state.selected.size
    StepScaffold(
        topBar = { StepBar(step = 2, onSkip = onSkip) },
        bottomBar = {
            BigButton(
                text = when (count) {
                    0 -> stringResource(R.string.onboarding_pick_none)
                    1 -> stringResource(R.string.onboarding_pick_start_one)
                    else -> stringResource(R.string.onboarding_pick_start_other, count)
                },
                onClick = onStart,
                enabled = count > 0,
            )
        },
    ) {
        StepTitle(R.string.onboarding_pick_title)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
            state.goal.templates.forEach { template ->
                HabitCard(
                    template = template,
                    isSelected = template in state.selected,
                    onToggle = { onToggle(template) },
                )
            }
        }
    }
}

@Composable
private fun HabitCard(template: HabitTemplate, isSelected: Boolean, onToggle: () -> Unit) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(colors.surface)
            .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmojiTile(emoji = template.emoji, colorIndex = template.colorIndex)
        Column(Modifier.weight(1f)) {
            Text(text = stringResource(template.label), color = colors.ink, style = AppType.title)
            Text(
                text = stringResource(R.string.onboarding_pick_minutes, template.minutes),
                color = colors.ink2,
                style = AppType.label,
            )
        }
        SelectionCircle(isSelected)
    }
}

@Composable
private fun SelectionCircle(isSelected: Boolean) {
    val colors = AppTheme.colors
    val circle = Modifier.size(28.dp)
    Box(
        modifier = if (isSelected) {
            circle.background(colors.cta, CircleShape)
        } else {
            circle.border(2.dp, colors.line, CircleShape)
        },
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.onCta,
            )
        }
    }
}

@Composable
internal fun FirstCheckInStep(template: HabitTemplate, onCheckIn: () -> Unit, onLater: () -> Unit) {
    val colors = AppTheme.colors
    StepScaffold(
        isCentered = true,
        bottomBar = {
            BigButton(
                text = stringResource(R.string.onboarding_check_in_done),
                onClick = onCheckIn,
                style = BigButtonStyle.BRAND,
            )
            BigButton(
                text = stringResource(R.string.onboarding_check_in_later),
                onClick = onLater,
                style = BigButtonStyle.TEXT,
            )
        },
    ) {
        StepTitle(R.string.onboarding_check_in_title, TextAlign.Center)
        Box(Modifier.padding(vertical = Dimens.blockSpacing)) {
            EmojiTile(
                emoji = template.emoji,
                colorIndex = template.colorIndex,
                size = 184.dp,
                shape = RoundedCornerShape(56.dp),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(template.label),
                color = colors.ink,
                textAlign = TextAlign.Center,
                style = AppType.heading2,
            )
            Text(
                text = stringResource(R.string.onboarding_check_in_day),
                color = colors.ink2,
                style = AppType.body,
            )
        }
    }
}

@Composable
internal fun StreakStartedStep(state: OnboardingUiState.StreakStarted, onHome: () -> Unit) {
    val colors = AppTheme.colors
    // Counts up once. Saved, so that turning the phone does not play it again.
    var shownStreak by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.streak) { shownStreak = state.streak }
    val beadScale by animateFloatAsState(
        targetValue = if (shownStreak == state.streak) 1f else 0.3f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
        label = "bead",
    )
    StepScaffold(
        isCentered = true,
        bottomBar = {
            BigButton(text = stringResource(R.string.onboarding_started_home), onClick = onHome)
        },
    ) {
        DayBead(
            state = DayState.DONE,
            dayOfWeek = state.date.dayOfWeek,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = beadScale
                    scaleY = beadScale
                }
                // The thread below says the same.
                .clearAndSetSemantics {},
            size = 96.dp,
        )
        AnimatedContent(
            targetState = shownStreak,
            transitionSpec = {
                (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
            },
            label = "streak",
        ) { streak ->
            Text(text = "$streak", color = colors.ink, style = AppType.numberHero)
        }
        StepTitle(R.string.onboarding_started_title, TextAlign.Center)
        // Starts today instead of on Sunday: a new user has not missed the days before.
        StreakThread(
            days = List(7) { index ->
                StreakDay(
                    date = state.date.plusDays(index.toLong()),
                    state = if (index == 0) DayState.DONE else DayState.FUTURE,
                )
            },
            today = state.date,
            modifier = Modifier
                .background(colors.surface, AppShapes.card)
                .padding(16.dp),
        )
        FreezeNote()
    }
}

@Composable
private fun FreezeNote() {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.iceSoft, AppShapes.card)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_snowflake),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = colors.onIce,
        )
        Text(
            text = stringResource(R.string.onboarding_started_freeze),
            color = colors.onIce,
            style = AppType.body,
        )
    }
}

/** The buttons stay at the bottom while the content scrolls. */
@Composable
private fun StepScaffold(
    topBar: @Composable () -> Unit = {},
    isCentered: Boolean = false,
    bottomBar: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = Dimens.screenPadding),
        ) {
            topBar()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = Dimens.blockSpacing),
                verticalArrangement = Arrangement.spacedBy(
                    Dimens.blockSpacing,
                    if (isCentered) Alignment.CenterVertically else Alignment.Top,
                ),
                horizontalAlignment = if (isCentered) Alignment.CenterHorizontally else Alignment.Start,
                content = content,
            )
            Column(
                modifier = Modifier.padding(vertical = Dimens.blockSpacing),
                verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
                content = bottomBar,
            )
            // At least 16dp below the buttons, by their own padding.
            LocalOnboardingAd.current()
        }
    }
}

@Composable
private fun StepBar(step: Int, onSkip: () -> Unit) {
    val colors = AppTheme.colors
    val description = stringResource(R.string.onboarding_step, step, STEP_COUNT)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        ) {
            repeat(STEP_COUNT) { index ->
                Spacer(
                    Modifier
                        .weight(1f)
                        .height(8.dp)
                        .background(if (index < step) colors.brand else colors.surface2, CircleShape),
                )
            }
        }
        TextButton(
            onClick = onSkip,
            modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
            colors = ButtonDefaults.textButtonColors(contentColor = colors.ink2),
        ) {
            Text(text = stringResource(R.string.onboarding_skip), style = AppType.title)
        }
    }
}

@Composable
private fun StepTitle(@StringRes text: Int, textAlign: TextAlign = TextAlign.Start) {
    Text(
        text = stringResource(text),
        modifier = Modifier.semantics { heading() },
        color = AppTheme.colors.ink,
        textAlign = textAlign,
        style = AppType.heading1,
    )
}

@AppPreviews
@Composable
private fun GoalPreview() {
    HabitTrackerTheme { GoalStep(selected = Goal.SLEEP, onSelect = {}, onContinue = {}, onSkip = {}) }
}

@AppPreviews
@Composable
private fun PickHabitsPreview() {
    HabitTrackerTheme {
        PickHabitsStep(OnboardingUiState.Choosing(), onToggle = {}, onStart = {}, onSkip = {})
    }
}

@AppPreviews
@Composable
private fun FirstCheckInPreview() {
    HabitTrackerTheme { FirstCheckInStep(HabitTemplate.WATER, onCheckIn = {}, onLater = {}) }
}

@AppPreviews
@Composable
private fun StreakStartedPreview() {
    HabitTrackerTheme {
        StreakStartedStep(
            OnboardingUiState.StreakStarted(date = LocalDate.of(2027, 1, 6), streak = 1),
            onHome = {},
        )
    }
}
