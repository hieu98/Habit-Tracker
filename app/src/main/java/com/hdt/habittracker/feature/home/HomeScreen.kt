package com.hdt.habittracker.feature.home

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AddButtonShadow
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.core.ui.HabitRow
import com.hdt.habittracker.core.ui.icon
import com.hdt.habittracker.core.ui.label
import com.hdt.habittracker.domain.CoveredDay
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.HomeBanner
import com.hdt.habittracker.domain.HomeGroup
import com.hdt.habittracker.domain.HomeHabit
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.hdt.habittracker.core.paywall.Paywall
import com.hdt.habittracker.domain.PaywallTrigger
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

private val AddButtonSize = 60.dp

private val dateFormat = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

/** [archivedHabitId] is the habit that was just archived: a snackbar offers to undo that. */
@Composable
fun HomeScreen(
    archivedHabitId: Long?,
    onArchivedShown: () -> Unit,
    onAddHabit: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
    paywall: Paywall = koinInject(),
    freezeViewModel: FreezeViewModel = koinViewModel(),
) {
    val freeze by freezeViewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val isResumed = remember(lifecycle) {
        lifecycle.currentStateFlow
            .map { it == Lifecycle.State.RESUMED }
            .stateIn(scope, SharingStarted.Eagerly, lifecycle.currentState == Lifecycle.State.RESUMED)
    }
    // Long enough to be read, and then the chip is as before.
    LaunchedEffect(freeze.isAdded) {
        if (!freeze.isAdded) return@LaunchedEffect
        delay(2.seconds)
        freezeViewModel.onAddedShown()
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isPlusOnSale by paywall.isOnSale.collectAsStateWithLifecycle(false)
    val paywallRequest by paywall.current.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val archivedMessage = stringResource(R.string.home_archived)
    val undoLabel = stringResource(R.string.home_archived_undo)
    val currentOnArchivedShown by rememberUpdatedState(onArchivedShown)
    LaunchedEffect(archivedHabitId) {
        if (archivedHabitId == null) return@LaunchedEffect
        val result = snackbars.showSnackbar(
            message = archivedMessage,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.onUndoArchive(archivedHabitId)
        currentOnArchivedShown()
    }
    HomeContent(
        uiState = uiState,
        onCheckedChange = viewModel::onCheckedChange,
        onAddHabit = onAddHabit,
        onOpenHabit = onOpenHabit,
        onOpenSettings = onOpenSettings,
        snackbars = snackbars,
        onBannerClose = viewModel::onBannerClose,
        onCelebrationClose = viewModel::onCelebrationClose,
        onSkipVideos = if (isPlusOnSale) ({ paywall.show(PaywallTrigger.FREEZE) }) else null,
        isCovered = paywallRequest != null,
        freeze = freeze,
        onFreezeSheetOpen = freezeViewModel::onSheetOpen,
        onFreezeButton = { button ->
            when (button) {
                FreezeButton.WATCH -> activity?.let { freezeViewModel.onWatch(it, isResumed) }
                FreezeButton.ADD -> freezeViewModel.onAdd()
                FreezeButton.NO_VIDEO -> freezeViewModel.onRetry()
                FreezeButton.FULL, FreezeButton.TAKEN_TODAY, FreezeButton.LOADING -> Unit
            }
        },
    )
    if (freeze.isWaiting) VideoWaiting()
}

@Composable
internal fun HomeContent(
    uiState: HomeUiState,
    onCheckedChange: (habitId: Long, checked: Boolean) -> Unit,
    onAddHabit: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    snackbars: SnackbarHostState = remember { SnackbarHostState() },
    onBannerClose: () -> Unit = {},
    onCelebrationClose: () -> Unit = {},
    onSkipVideos: (() -> Unit)? = null,
    /** True while the paywall lies over this screen. A sheet would still be above it. */
    isCovered: Boolean = false,
    freeze: FreezeUiState = FreezeUiState(),
    onFreezeSheetOpen: () -> Unit = {},
    onFreezeButton: (FreezeButton) -> Unit = {},
) {
    val hasAddButton = uiState is HomeUiState.Content && uiState.home.groups.isNotEmpty()
    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbars,
                // Above the add button, which stays usable.
                modifier = Modifier.padding(
                    // The snackbar has 12dp of its own, which is not enough for the bottom edge.
                    bottom = if (hasAddButton) AddButtonSize + Dimens.screenPadding else Dimens.rowSpacing,
                ),
                snackbar = { FlatSnackbar(it) },
            )
        },
    ) { innerPadding ->
        when (uiState) {
            HomeUiState.Loading -> Unit
            is HomeUiState.Content -> if (uiState.home.groups.isEmpty()) {
                EmptyHome(
                    date = uiState.home.date,
                    onAddHabit = onAddHabit,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(innerPadding),
                )
            } else {
                HabitList(
                    home = uiState.home,
                    banner = uiState.banner,
                    innerPadding = innerPadding,
                    onCheckedChange = onCheckedChange,
                    onAddHabit = onAddHabit,
                    onOpenHabit = onOpenHabit,
                    onOpenSettings = onOpenSettings,
                    onBannerClose = onBannerClose,
                    onSkipVideos = onSkipVideos,
                    isCovered = isCovered,
                    freeze = freeze,
                    onFreezeSheetOpen = onFreezeSheetOpen,
                    onFreezeButton = onFreezeButton,
                )
            }
        }
    }
    if (uiState is HomeUiState.Content && uiState.celebration != null) {
        AllDoneSheet(home = uiState.celebration, onClose = onCelebrationClose)
    }
}

/** The Material snackbar always has a shadow and no parameter for it, so the clip cuts it off. */
@Composable
private fun FlatSnackbar(data: SnackbarData) {
    Snackbar(
        modifier = Modifier
            .padding(12.dp)
            .clip(SnackbarDefaults.shape),
        action = data.visuals.actionLabel?.let { label ->
            {
                TextButton(
                    onClick = data::performAction,
                    colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor),
                ) {
                    Text(label)
                }
            }
        },
    ) {
        Text(data.visuals.message)
    }
}

@Composable
private fun HabitList(
    home: Home,
    banner: HomeBanner?,
    innerPadding: PaddingValues,
    onCheckedChange: (habitId: Long, checked: Boolean) -> Unit,
    onAddHabit: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onBannerClose: () -> Unit,
    onSkipVideos: (() -> Unit)?,
    isCovered: Boolean,
    freeze: FreezeUiState,
    onFreezeSheetOpen: () -> Unit,
    onFreezeButton: (FreezeButton) -> Unit,
) {
    var showFreezeInfo by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showFreezeInfo) { if (showFreezeInfo) onFreezeSheetOpen() }
    // The new freeze is shown on the card below the sheet.
    LaunchedEffect(freeze.isAdded) { if (freeze.isAdded) showFreezeInfo = false }
    // Rows do not scroll behind the system bars: their check buttons would end up under the clock
    // and the navigation buttons.
    Box(
        Modifier
            .fillMaxSize()
            .padding(innerPadding),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Dimens.screenPadding,
                end = Dimens.screenPadding,
                // The last row can scroll clear of the add button.
                bottom = AddButtonSize + Dimens.screenPadding * 2,
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        ) {
            item(key = "top") { TopBar(home.date, onOpenSettings) }
            if (banner != null) {
                item(key = "banner") {
                    // Together with the row spacing this makes the space between two blocks.
                    Box(Modifier.padding(bottom = Dimens.blockSpacing - Dimens.rowSpacing)) {
                        HomeBannerCard(banner, freezesLeft = home.freezes, onClose = onBannerClose)
                    }
                }
            }
            item(key = "streak") {
                StreakCard(home, onFreezesClick = { showFreezeInfo = true }, isFreezeAdded = freeze.isAdded)
            }
            item(key = "progress") { Progress(done = home.doneCount, total = home.totalCount) }
            home.groups.forEach { group ->
                item(key = group.timeOfDay.name, contentType = "header") {
                    GroupHeader(group.timeOfDay)
                }
                items(
                    items = group.habits,
                    key = { it.habit.id },
                    contentType = { "habit" },
                ) { (habit, streak, isDone, bestStreak) ->
                    HabitRow(
                        name = habit.name,
                        emoji = habit.emoji,
                        colorIndex = habit.colorIndex,
                        streak = streak,
                        checked = isDone,
                        onCheckedChange = { onCheckedChange(habit.id, it) },
                        onClick = { onOpenHabit(habit.id) },
                        bestStreak = bestStreak,
                    )
                }
            }
        }
        AddButton(
            onClick = onAddHabit,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(Dimens.screenPadding),
        )
    }
    // Comes back when the paywall is closed.
    if (showFreezeInfo && !isCovered) {
        FreezeSheet(
            onDismiss = { showFreezeInfo = false },
            onSkipVideos = onSkipVideos,
            button = freeze.button,
            onButton = onFreezeButton,
        )
    }
}

@Composable
private fun TopBar(date: LocalDate, onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = dateFormat.format(date),
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            color = AppTheme.colors.ink,
            style = AppType.title,
        )
        IconButton(
            onClick = onOpenSettings,
            // Lines up the drawn gear with the cards. It is 12 dp inside the button and 2 inside
            // its icon, and the button may reach into the screen padding.
            modifier = Modifier
                .offset(x = 14.dp)
                .size(Dimens.minTouchTarget),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = stringResource(R.string.home_settings),
                tint = AppTheme.colors.ink,
            )
        }
    }
}

@Composable
private fun Progress(done: Int, total: Int) {
    val colors = AppTheme.colors
    val fraction by animateFloatAsState(
        targetValue = done.toFloat() / total,
        animationSpec = tween(durationMillis = 250),
        label = "progress",
    )
    Column(
        // Together with the row spacing this makes the space between two blocks.
        modifier = Modifier.padding(top = Dimens.blockSpacing - Dimens.rowSpacing),
        verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
    ) {
        Text(
            text = stringResource(R.string.home_progress, done, total),
            color = colors.ink,
            style = AppType.title,
        )
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(colors.surface2)
                .drawBehind {
                    drawRoundRect(
                        color = colors.brand,
                        size = size.copy(width = size.width * fraction),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                },
        )
    }
}

@Composable
private fun GroupHeader(timeOfDay: TimeOfDay) {
    val color = AppTheme.colors.ink2
    Row(
        // Together with the row spacing this makes the space between two blocks.
        modifier = Modifier.padding(top = Dimens.blockSpacing - Dimens.rowSpacing),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(timeOfDay.icon),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = color,
        )
        Text(
            text = stringResource(timeOfDay.label),
            modifier = Modifier.semantics { heading() },
            color = color,
            style = AppType.label,
        )
    }
}

@Composable
private fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(AddButtonSize)
            .dropShadow(AppShapes.card, AddButtonShadow)
            .clip(AppShapes.card)
            .background(AppTheme.colors.cta)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_plus),
            contentDescription = stringResource(R.string.home_add_habit),
            tint = AppTheme.colors.onCta,
        )
    }
}

/** Keeps the gear: with every habit archived, Settings is the only way to restore one. */
@Composable
private fun EmptyHome(
    date: LocalDate,
    onAddHabit: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(horizontal = Dimens.screenPadding)) {
        TopBar(date, onOpenSettings)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = Dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(
                Dimens.blockSpacing,
                Alignment.CenterVertically,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EmojiThread()
            Text(
                text = stringResource(R.string.home_empty_title),
                modifier = Modifier
                    .padding(vertical = Dimens.rowSpacing)
                    .semantics { heading() },
                color = AppTheme.colors.ink,
                textAlign = TextAlign.Center,
                style = AppType.heading1,
            )
            BigButton(text = stringResource(R.string.home_empty_add), onClick = onAddHabit)
            BigButton(
                text = stringResource(R.string.home_empty_browse),
                onClick = onAddHabit,
                style = BigButtonStyle.TEXT,
            )
        }
    }
}

/** Decoration: three emoji beads on a thread, each with the color index of its tile. */
@Composable
private fun EmojiThread() {
    val colors = AppTheme.colors
    val emojiSize = with(LocalDensity.current) { 32.dp.toSp() }
    Row(
        modifier = Modifier.clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("💧" to 0, "📖" to 4, "🌙" to 7).forEachIndexed { index, (emoji, colorIndex) ->
            if (index > 0) {
                Spacer(
                    Modifier
                        .width(24.dp)
                        .height(5.dp)
                        .background(colors.surface2),
                )
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(colors.emojiTile(colorIndex), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = emoji, fontSize = emojiSize)
            }
        }
    }
}

@AppPreviews
@Composable
private fun HomeInProgressPreview() {
    HomePreview(
        listOf(
            HomeGroup(
                TimeOfDay.MORNING,
                listOf(
                    previewHabit(id = 1, name = "Drink a glass of water", emoji = "💧", streak = 12, isDone = true),
                    previewHabit(id = 2, name = "Stretch for 2 minutes", emoji = "🤸", streak = 1, isDone = true),
                ),
            ),
            HomeGroup(
                TimeOfDay.EVENING,
                listOf(previewHabit(id = 3, name = "Write down tomorrow's plan", emoji = "📝", streak = 4)),
            ),
            HomeGroup(
                TimeOfDay.ANYTIME,
                listOf(previewHabit(id = 4, name = "Read 2 pages", emoji = "📖", streak = 0)),
            ),
        ),
    )
}

@AppPreviews
@Composable
private fun HomeEmptyPreview() {
    HomePreview(emptyList())
}

@Composable
private fun HomePreview(groups: List<HomeGroup>) {
    val today = LocalDate.of(2027, 1, 6)
    val home = Home(
        date = today,
        groups = groups,
        streak = 12,
        freezes = 1,
        doneDays = setOf(today.minusDays(3), today.minusDays(1), today),
        coveredDays = mapOf(today.minusDays(2) to CoveredDay.FREEZE),
    )
    HabitTrackerTheme {
        HomeContent(
            uiState = HomeUiState.Content(home),
            onCheckedChange = { _, _ -> },
            onAddHabit = {},
            onOpenHabit = {},
            onOpenSettings = {},
        )
    }
}

private fun previewHabit(
    id: Long,
    name: String,
    emoji: String,
    streak: Int,
    isDone: Boolean = false,
) = HomeHabit(
    habit = Habit(
        id = id,
        name = name,
        emoji = emoji,
        colorIndex = id.toInt(),
        timeOfDay = TimeOfDay.ANYTIME,
        sortOrder = 0,
        createdDate = LocalDate.of(2027, 1, 1),
    ),
    streak = streak,
    isDone = isDone,
)
