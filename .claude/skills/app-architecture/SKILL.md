---
name: app-architecture
description: Kiến trúc MVVM + Clean Architecture của riêng app Habit Tracker này. Dùng khi tạo hoặc sửa ViewModel, UiState, use case, repository, mapper, Koin module, hoặc khi phân vân đặt một file ở package nào.
---
# MVVM + Clean Architecture cho Habit Tracker

Một module `app`, chia theo package dưới `com.hdt.habittracker`. Skill này thắng các skill Android khác khi mâu thuẫn; `CLAUDE.md` và `docs/SPEC.md` thắng skill này.

## Lớp và chiều phụ thuộc

| Package | Chứa gì | Được import |
|---|---|---|
| `domain/` | model, interface repository, `StreakCalculator`, use case | Kotlin, coroutines Flow, `java.time`. Không `android.*`, không Room, không Compose |
| `data/` | Entity, DAO, mapper, bản cài repository, DataStore | `domain` |
| `feature/<tên>/` | Screen, ViewModel, UiState | `domain`, `core` |
| `core/` | theme, nguồn thời gian, thông báo | `domain` |
| `di/` | Koin module | tất cả |

`feature` không import `data`. Entity của Room không đi ra khỏi `data/`: DAO trả Entity, repository map sang model của `domain`.

## Khi nào tạo gì

| Thứ | Tạo khi | Không tạo khi |
|---|---|---|
| Interface repository | Luôn có, vì `domain` không được biết Room | |
| Use case | Gộp từ 2 nguồn trở lên hoặc có luật nghiệp vụ, ví dụ gộp habit + check-in + hôm nay để ra streak | Chỉ gọi thẳng 1 hàm repository. ViewModel gọi repository luôn |
| Mapper | Hàm mở rộng `HabitEntity.toDomain()` trong `data/` | Class `Mapper` riêng |
| UI model | Màn cần dữ liệu khác hẳn model domain | Chỉ để đổi tên field |
| `BaseViewModel`, `BaseUseCase`, `Result` tự viết | Không bao giờ | |

## ViewModel
- Một `UiState` bất biến cho mỗi màn, lộ ra bằng một `StateFlow`.
- Dữ liệu từ database đi qua `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ...)`, không `collect` trong `init`.
- Hành động là hàm thường: `onCheckIn(habitId)`. Không bọc thành MVI event.
- Không giữ `Context`, không import Compose.
- Streak tính trong use case hoặc `StreakCalculator`, không tính trong ViewModel hay Composable.
- Việc chỉ xảy ra một lần (điều hướng, snackbar) dùng `Channel(BUFFERED).receiveAsFlow()`. Còn đúng sau khi xoay máy thì là state.

```kotlin
class HomeViewModel(
    observeHome: ObserveHomeUseCase,
    todayTicker: TodayTicker,
    private val checkIns: CheckInRepository,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = observeHome(todayTicker.today)
        .map { HomeUiState.Content(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    fun onCheckedChange(habitId: Long, checked: Boolean) {
        val date = (uiState.value as? HomeUiState.Content)?.home?.date ?: return
        viewModelScope.launch {
            if (checked) checkIns.checkIn(habitId) else checkIns.undoCheckIn(habitId, date)
        }
    }
}

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Content(val home: Home) : HomeUiState
}
```

## Screen
- `HomeScreen` lấy ViewModel bằng `koinViewModel()` và đọc state bằng `collectAsStateWithLifecycle()`.
- `HomeContent` chỉ nhận state và lambda. Preview và test chạy trên hàm này: để `internal` khi có test gọi, còn lại `private`.

## Thời gian
Ngày hôm nay và múi giờ đến từ `core/time`, inject vào use case hoặc repository. `StreakCalculator` nhận chúng qua tham số.

## Lỗi
App không có mạng. Lỗi đọc ghi database để lộ ra khi phát triển. Không bọc `try/catch` quanh từng lệnh gọi, không nuốt lỗi.
