# Tiến độ

Harness tự ghi thêm vào cuối file sau mỗi task. Phiên Claude mới đọc phần cuối của file này.

## Task 1: chore: switch project to Compose (2026-12-25 02:37)
Task 1 xong: project đã chuyển sang Compose. `testDebugUnitTest`, `lintDebug` và `assembleDebug` đều qua; chưa mở app trên máy thật hay emulator.
- **Đã bỏ:** toàn bộ file và thư viện trong bảng "Khung XML ban đầu", cùng các chuỗi không còn dùng (chỉ còn `app_name`). `ExampleUnitTest` giữ nguyên.
- **Đã thêm:** `MainActivity` ở package gốc (edge-to-edge, hiện tên app, theo sáng/tối), minSdk 26, Java 17, Compose qua BOM.
- **Phiên bản Kotlin:** `kotlin.plugin.compose` là `2.2.10`, không phải `2.4.0` như skill gợi ý, vì `buildEnvironment` cho thấy AGP đang dùng Kotlin 2.2.10. Nâng AGP thì xem lại số này.
- **Koin:** `startKoin` chưa có `modules(...)`, vì `appModule` không tồn tại và `viewModelModule` trỏ tới class chưa có. Task đầu tiên cần DI thì tạo `di/` và thêm vào.
- **Thư viện để task sau thêm:** `koin-androidx-compose`, `lifecycle-*-compose`, DataStore, Navigation 3, ui-tooling.
- **Theme:** `MainActivity` tạm dùng màu mặc định của Material 3, task 6 thay bằng theme trong `core/theme`.
- `colors.xml` (black, white) không ai dùng từ trước, tôi để nguyên vì ngoài phạm vi.

## Task 2: feat: domain models (2026-12-25 02:43)
Task 2 xong: `domain/` có `Habit`, `CheckIn`, `TimeOfDay`, `HabitRepository`, `CheckInRepository`, không import `android.*`. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua.
- **Test:** `DomainModelsTest` viết trước, đỏ vì thiếu class, giờ xanh. Test kiểm tra `CheckIn` giữ nguyên ngày/zone/instant và thứ tự `TimeOfDay`.
- **Model:** `id = 0` nghĩa là chưa lưu. `zoneId` là `String` theo spec. Thứ tự enum `TimeOfDay` là thứ tự nhóm trên Home, đừng đảo.
- **`checkIn(habitId)`** không nhận ngày: bản cài ở task 4 tự lấy ngày, zone và instant từ nguồn thời gian inject, ngày đã có check-in thì bỏ qua. `core/time` chưa có, task 4 cần tạo phần tối thiểu hoặc inject `Clock`.
- **`checkIn` và `undoCheckIn` tách riêng**, không dùng `toggleToday` như ví dụ trong skill, vì nút `Done` trên thông báo chỉ được check-in, không được hủy.
- **`observeHabits()`** gồm cả habit đã archive, nên Home phải lọc `archivedAt == null`. Archive và khôi phục dùng `update(habit.copy(archivedAt = ...))`.
- **`observeCheckIns()`** gồm cả check-in của habit đã xóa, để streak chung không tụt.

## Task 3: feat: StreakCalculator with streak cases (2026-12-25 02:44)
Task 3 xong: `StreakCalculator` là Kotlin thuần, đủ 20 ca ở mục 3.5 ra đúng bảng. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua.
- **Test:** viết trước, đỏ vì thiếu class, giờ xanh. Có thêm 4 test: habit nối qua ngày freeze/travel, habit mất streak riêng, ngưỡng 5 giờ và 6 giờ, ngày có nhiều check-in.
- **Cách gọi:** `StreakCalculator.calculate(checkIns, now: Instant, zone: ZoneId)`, là `object` nên không cần Koin. Truyền cả check-in của habit đã xóa để streak chung không tụt.
- **Kết quả `StreakResult`:** `current`, `best`, `freezes`, `coveredDays` (ngày → `FREEZE` hoặc `TRAVEL`), `habitStreaks` (habitId → streak).
- **Habit chưa có check-in** không có trong `habitStreaks`, nên dùng `?: 0`.
- **Task 8, 14:** `coveredDays` giữ cả ngày được cứu của những streak cũ đã mất. Banner freeze phải lọc `FREEZE`, bỏ `TRAVEL`.
- **Task 11:** chưa có streak dài nhất của từng habit, vì điều kiện task này chỉ yêu cầu streak hiện tại. Màn chi tiết cần số đó thì mở rộng `habitStreak`.

## Task 3: feat: StreakCalculator with streak cases (2026-12-25 02:55)
Đã thêm `habitBestStreaks: Map<Long, Int>` vào `StreakResult`. `testDebugUnitTest`, `lintDebug` và `assembleDebug` đều qua.
- **Cách tính:** giống `habitStreaks`, nối qua ngày `FREEZE` và `TRAVEL` nhưng không cộng các ngày đó. Kết quả `habitStreaks` và 20 ca cũ giữ nguyên.
- **Test mới (viết trước, đỏ rồi mới xanh):** làm 5 ngày, nghỉ 3, làm lại 2 thì best là 5 và current là 2. Tôi thêm một test cho best nối qua ngày freeze và travel.
- **Refactor nhỏ:** tách `isUnbroken` thành hàm private để hai phép tính dùng chung.
- **Task 11:** lấy streak dài nhất của habit từ `habitBestStreaks[habitId] ?: 0`. Habit chưa có check-in không có trong map. Ghi chú cũ "chưa có streak dài nhất của từng habit" không còn đúng.
- **Lưu ý khi gọi:** truyền check-in của mọi habit, không lọc riêng một habit, vì ngày freeze và travel tính từ streak chung.

## Task 4: feat: room database and repositories (2026-12-25 03:05)
Task 4 xong: đã có Room database, hai repository và Koin module. `testDebugUnitTest` (47 test, gồm đủ 18 test của Tester), `lintDebug`, `assembleDebug` đều qua; chưa chạy app trên máy thật hay emulator.
- **Check-in:** `UNIQUE(habitId, localDate)` cùng insert `IGNORE`, nên chạm nhiều lần chỉ giữ lần đầu. Hủy check-in xóa hẳn dòng.
- **Xóa habit:** chỉ ghi `deletedAt`, check-in giữ nguyên. Không khai foreign key vì spec không nêu.
- **Kiểu lưu:** ngày, giờ và `Instant` lưu dạng chữ ISO-8601. Đừng sắp xếp hay so sánh cột `instant` bằng SQL, vì số chữ số thập phân có thể khác nhau.
- **Thời gian:** `core/time/DeviceClock` đọc múi giờ máy ở mỗi lần gọi. Task 5 inject `Clock` từ `appModule`, đừng dùng `Clock.systemDefaultZone()`.
- **Koin:** `HabitApplication` đã nạp `appModule`; task sau thêm ViewModel vào `di/`.
- **Gradle:** thêm `robolectric` 4.16.1 và `koin-test` (chỉ cho test), bật `isIncludeAndroidResources`.
- **Schema:** cần commit `app/schemas/com.hdt.habittracker.data.HabitDatabase/1.json`. Từ khi app phát hành, đổi bảng thì phải tăng version và viết migration.
- **Còn phải kiểm tra trên máy:** tắt hẳn app rồi mở lại, dữ liệu còn nguyên (mục 8), vì test dùng database in-memory.

## Task 5: feat: today ticker (2026-12-25 03:08)
Task 5 xong: `core/time/TodayTicker` phát ngày hiện tại và tự đổi khi qua nửa đêm, đổi giờ hoặc đổi múi giờ. `testDebugUnitTest` (gồm 14 test của Tester), `lintDebug`, `assembleDebug` đều qua; chưa chạy trên máy thật hay emulator.
- **Cách dùng:** inject `TodayTicker` từ Koin (đã khai trong `appModule`), rồi collect `today: Flow<LocalDate>`. Flow là cold: mỗi lần collect đăng ký receiver riêng và phát ngay ngày hiện tại; ngày không đổi thì không phát lại.
- **Nghe thêm `ACTION_DATE_CHANGED`** ngoài hai action Tester nêu, vì `delay` đứng yên khi máy ngủ sâu nên có thể trễ nửa đêm. Chưa có test riêng cho action này.
- **Task 7:** collect theo lifecycle (`WhileSubscribed` hoặc tương đương) để app quay lại foreground thì tính lại ngày.
- **Task 8:** `today` không phát khi đổi múi giờ hay đổi giờ mà ngày vẫn giữ nguyên. Lúc tính streak, đọc `now` và `zone` từ `Clock` inject, đừng suy ra từ `today`.
- **Còn phải thử trên máy (mục 8):** để app mở qua nửa đêm và đổi múi giờ Los Angeles sang Tokyo.

## Task 6: feat: theme and design tokens (2026-12-25 03:13)
Task 6 xong: `core/theme` đủ màu, kiểu chữ, kích thước (sáng và tối); `core/ui` có `DayBead`, `StreakThread`, `CheckButton`, `BigButton` kèm preview đủ trạng thái. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua. Tôi đã render thử ra ảnh (sáng, tối, cỡ chữ 2x), chưa chạy trên máy thật hay emulator.
- **Cách dùng:** bọc `HabitTrackerTheme`, rồi lấy `AppTheme.colors`, `AppType`, `Dimens`, `AppShapes`, `AddButtonShadow`. Nền ô emoji là `colors.emojiTile(colorIndex)`. Màu Material đã map sang bảng màu app; ngoài `core/theme` chỉ có `Color.Transparent`.
- **Preview:** dùng `@AppPreviews` (sáng, tối, chữ 1.5x) với `PreviewStates`.
- **Task 8:** `StreakThread(days: List<StreakDay>, today)` nhận đúng 7 ngày liền nhau, cũ trước. Hôm nay đã check-in là `DONE`, chưa thì `TODAY`.
- **DESIGN không ghi, tôi tự chọn:** icon trên hạt freeze/travel màu `onBrand`, icon trong hạt 20dp, chữ thứ dạng `Mon`. Chữ thứ phóng tối đa 1.5x vì lớn hơn thì bị cắt.
- **Chưa làm:** nảy và rung khi check-in (task 7); hạt cỡ 96 (màn 05) và trạng thái disabled của `BigButton`, task cần thì thêm.
- **Task 16:** đổi theme trong app thì phải chỉnh cả màu icon thanh hệ thống, vì `enableEdgeToEdge()` đang theo hệ thống.
- **Gradle:** thêm `ui-tooling-preview`, `ui-tooling`, `ui-test-junit4`, `ui-test-manifest`, đều theo BOM. `captureToImage()` bị timeout với Robolectric; cần ảnh thì vẽ `View` ra bitmap.

## Task 6: feat: theme and design tokens (2026-12-25 03:17)
Đã sửa cả hai góp ý của task 6. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua; chưa xem lại trên máy thật hay emulator.
- **Thanh điều hướng:** `MainActivity` gọi `enableEdgeToEdge` với `navigationBarStyle` trong suốt cho cả sáng và tối, icon vẫn đổi theo theme.
- **Phải thêm một dòng ngoài yêu cầu:** `window.isNavigationBarContrastEnforced = false` (API 29+). Chỉ đổi style thì hệ thống vẫn phủ nền mờ sau 3 nút; test đã đỏ đúng chỗ này trước khi thêm.
- **`StreakThread`:** chữ thứ dùng `TextStyle.NARROW` (S M T W T F S). Trình đọc màn hình vẫn đọc tên thứ đầy đủ từ hạt.
- **Test mới:** `MainActivityTest` kiểm tra thanh trong suốt, không có lớp phủ và màu icon ở theme sáng, tối. Chữ thứ chưa có test riêng.
- **Ghi chú cũ hết đúng:** "chữ thứ dạng `Mon`" giờ là một chữ cái. Giới hạn phóng chữ 1.5x vẫn giữ, dù lý do cũ (chữ bị cắt) có thể không còn; muốn bỏ thì báo.
- **Task 16:** đổi theme trong app thì gọi lại `enableEdgeToEdge` theo theme đã chọn, rồi đặt lại cờ contrast về `false` vì hàm này có thể bật lại.
- **Các màn sau:** nội dung vẽ được dưới thanh điều hướng, nên phải dùng `innerPadding` của `Scaffold`.

## Task 6: feat: theme and design tokens (2026-12-25 03:35)
Đã thêm Compose test cho `androidTest`, nhưng **chưa xác nhận được các test trên máy đã xanh**. Phiên này không được phép chạy `assembleDebugAndroidTest` và `adb`, nên 3 test của Tester chưa được biên dịch hay chạy; harness cần chạy bước này.
- **Đã sửa (góp ý 3):** chỉ `app/build.gradle.kts`, thêm `androidTestImplementation` cho Compose BOM và `ui-test-junit4`. Gradle tải được `ui-test-junit4` 1.11.3, là thư viện chứa các hàm Compose test mà log báo thiếu.
- **Đã chạy:** `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua.
- **Góp ý 1 và 2:** đọc lại thì code đã sửa từ lần trước nên tôi không đụng vào. Thanh điều hướng trong suốt, `Scaffold` phía sau dùng màu `bg` (sáng `F4F5F8`, tối `101120`); chữ thứ dùng `TextStyle.NARROW`. Cả hai chưa xem trên máy thật.
- **Nếu test trên máy văng `NoSuchMethodException: InputManager.getInstance`** (Android 16 trở lên): nâng `espressoCore` trong `libs.versions.toml` từ 3.5.1 lên 3.7.0. Tôi chưa nâng vì chưa thấy lỗi này.
- **Khi chạy `NavigationBarDeviceTest`:** máy phải mở khóa; test tự đổi dark mode rồi trả lại.
- **Task sau:** viết Compose test trong `androidTest` không cần thêm thư viện; dùng `createComposeRule` của gói `junit4.v2`.

## Task 7: feat: home list and check-in (2026-12-25 03:49)
Task 7 xong: Home chia nhóm theo buổi, check-in/hủy có rung và nảy, có màn trống (07) và tiến độ `2 of 4 done`. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua. Tôi đã render ra ảnh (sáng, tối, chữ 2x), **chưa chạy trên máy thật hay emulator**, nên rung và nảy chưa được cảm nhận thực tế.
- **Điều hướng:** `HomeScreen` có `onAddHabit`, `onOpenHabit(id)`, `onOpenSettings`. `MainActivity` đang truyền lambda rỗng vì chưa có màn đích; task 9, 11, 16 nối vào. App chưa có cách tạo habit nên mở lên chỉ thấy màn trống.
- **Task 8:** thẻ streak chưa làm. Mở rộng `Home` và `ObserveHomeUseCase` (đã gọi `StreakCalculator` với mọi check-in), rồi chèn thẻ giữa `TopBar` và `Progress` trong `HabitList`.
- **Tự chọn vì DESIGN không ghi:** dòng phụ là `12-day streak`, hoặc `Start your streak` khi streak bằng 0 (`Best: 12 days` của màn 10 để task 14). Màn trống vẫn giữ ngày và bánh răng, để user lưu trữ hết habit còn vào được Settings khôi phục.
- **Rung:** chỉ rung khi check-in, không rung khi hủy. Android 10 trở xuống không có `Confirm` nên dùng `VirtualKey`.
- **Test:** `MainActivityTest` giờ khởi động Koin với repository giả (`FakeRepositories.kt`), các assert giữ nguyên. Đừng để test này mở Room thật, vì luồng nền làm hỏng các lớp test chạy sau. Test ViewModel dùng `runCurrent()`, không dùng `advanceUntilIdle()`, vì `TodayTicker` lặp vô hạn.
- **Gradle:** thêm `lifecycle-runtime-compose` và `koin-androidx-compose`.

## Task 9: feat: create and edit habit (2026-12-25 04:20)
Đã sửa dải tối sau 3 nút điều hướng ở sheet chọn emoji. `testDebugUnitTest` (gồm test đang đỏ và 2 test `SurfaceContentColorTest`), `lintDebug`, `assembleDebug` đều qua. Lần này tôi **chưa xem lại trên máy thật**.
- **Đã sửa:** chỉ `HabitFormDialogs.kt`. `EmojiSheet` lấy cửa sổ riêng của sheet qua `DialogWindowProvider`, rồi đặt `isNavigationBarContrastEnforced = false` (API 29+). Suy đoán nguyên nhân của Tester là đúng.
- **Cần xem trên máy:** theme tối, 3 nút điều hướng, mở `Change emoji`; nền phải liền màu `1B1D31` tới đáy.
- **Task sau:** mỗi `ModalBottomSheet` mới cũng phải tắt cờ này trong nội dung của nó. Khi có sheet thứ hai thì tách đoạn này ra `core/ui` để dùng chung.
- **Task 10:** `onAddHabit` trong `MainActivity` đang mở thẳng form trống, cần đổi sang màn mẫu habit.
- **Task 11:** chạm habit ở Home đang mở thẳng form sửa, lưu xong về Home. Có màn 14 thì nối lại để lưu xong về chi tiết, và chuyển sang Navigation 3 vì lúc đó có màn thứ ba.
- **Người dùng tự thử:** bấm check nhanh liên tục, độ rung, time picker khi máy để 12 giờ.

## Task 19: feat: custom habit emoji (2026-12-25 05:07)
Đã sửa lỗi bảng emoji mở sai chỗ khi bàn phím ô tên đang hiện, nhưng **chưa xác nhận trên máy thật**. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua, `assembleDebugAndroidTest` biên dịch được. Harness cần chạy `EmojiSheetKeyboardDeviceTest` và `CustomEmojiDeviceTest`.
- **Đã sửa:** chỉ `HabitFormScreen.kt`. Chạm `Change emoji` thì app đóng bàn phím, chờ nó đóng hẳn (tối đa 1 giây) rồi mới mở bảng, đúng trường hợp Tester đã thử thấy không bị lỗi.
- **Nguyên nhân (suy đoán):** `ModalBottomSheet` mở lúc cửa sổ còn bị bàn phím thu nhỏ thì giữ vị trí sai. Tôi không đọc được mã nguồn thư viện để xác nhận. Nếu test vẫn đỏ thì tìm tiếp ở vị trí của sheet.
- **Cách chờ:** dùng `withFrameNanos`, không dùng `delay`, để Compose test không coi app đã rảnh khi bảng chưa mở.
- **Chưa có test riêng của tôi** cho đoạn chờ này, chỉ dựa vào test trên máy của Tester.
- **Cần thử tay:** nhận emoji xong, bàn phím ô tên tự bật lại, chạm ngay `Change emoji` lần nữa rồi chạm `+`; bấm nhanh 2 lần `Use this emoji`.

## Task 8: feat: streak header and week dots (2026-12-25 05:40)
Task 8 xong: Home có thẻ streak gồm số ngày, chip freeze và 7 chấm; chạm chip mở bảng giải thích freeze, không có nút video. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua. Tôi đã xem ảnh render Home (sáng, tối, chữ 2x), **chưa chạy trên máy thật** và chưa xem ảnh bảng freeze.
- **Tuần bắt đầu từ Chủ nhật** theo lịch Mỹ, vì spec không ghi. Muốn đổi thì sửa `Home.week()` trong `StreakCard.kt`.
- **Cần bạn xem lại:** ngày đã qua trong tuần, trước lần check-in đầu tiên, hiện là missed vì spec chỉ có 5 trạng thái. User mới tạo habit giữa tuần sẽ thấy vài dấu trừ.
- **Bay sang tây:** ngày mai đã check-in vẫn hiện done; hôm nay chưa check-in thì luôn là chấm trống, kể cả khi đang được tính freeze.
- **Bánh răng:** nét vẽ giờ cách lề phải khoảng 20, vùng chạm vẫn 48.
- **Chữ giải thích freeze** do tôi tự viết theo mục 3.2 (`freeze_info_*` trong `strings.xml`), nên đọc duyệt lại.
- **Task sau:** sheet mới dùng `AppBottomSheet` (`core/ui`), đã tắt sẵn cờ contrast; `EmojiSheet` đã chuyển sang dùng nó nên cần chạy lại 2 test emoji trên máy. Task 14 dùng lại được `Home.week()`, `streak`, `freezes`, `coveredDays`; streak dài nhất chưa có trong `Home`.

## Task 10: feat: habit templates (2026-12-25 05:48)
Task 10 xong: Home mở màn `Add a habit` với `Write your own`, 4 tab và 12 mẫu; chạm mẫu thì form điền sẵn tên, emoji, màu, buổi. `testDebugUnitTest`, `lintDebug`, `assembleDebug` qua, `assembleDebugAndroidTest` biên dịch được. Tôi đã xem ảnh render màn 11 (sáng, tối, chữ 2x), **chưa chạy trên máy thật**.
- **Bạn cần duyệt:** spec chỉ có tên mẫu, nên emoji, màu và buổi là tôi tự chọn (`domain/HabitTemplate.kt`). Icon bút chì ở `Write your own` cũng vậy.
- **Back:** form tạo mới quay về màn mẫu, giữ đúng tab; mở lại từ Home thì về `Health`. Dùng mẫu mà chưa sửa gì thì back không hỏi.
- **Đã sửa test cũ:** `HabitFormFlowTest` và 2 test emoji trên máy đi thêm bước `Write your own`. 2 test back giờ mong đợi màn mẫu trước rồi mới tới Home, theo mục 2.6. Harness cần chạy lại 2 test trên máy.
- **Task 11:** chưa dùng Navigation 3 vì không được sửa Gradle; `MainActivity` tạm dùng `Screen` (Home, Templates, Form). Task 11 cần quyền thêm thư viện để chuyển. `ic_pencil` đã có sẵn.
- **Task 13:** dùng lại `Goal`, `Goal.templates` và `HabitTemplate.label` (`core/ui`). Thời lượng ở màn 03 chưa có trong mẫu.

## Task 11: feat: habit detail and month calendar (2026-12-25 08:47)
Task 11 đã sửa xong góp ý của Reviewer. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua (test báo `UP-TO-DATE`, vì lần này chỉ đổi comment nên Gradle dùng lại kết quả trước). Phiên này chưa chạy trên máy thật.
- **Đã sửa:** chỉ KDoc của `dayState` trong `MonthCalendar.kt`, nay ghi đúng SPEC 3.1: streak từng habit nối qua ngày freeze hoặc travel. Không đổi logic, màu hay test.
- **Cần bạn quyết:** lịch tháng đang hiện ngày được freeze hoặc travel cứu như ngày lỡ, vì SPEC và DESIGN màn 14 không nói phải phân biệt. User có thể thấy `Streak now` vẫn liền dù lịch có ngày "missed" ở giữa.
- **Điều hướng:** chạm habit ở Home mở màn chi tiết. Lưu hoặc back từ form sửa thì về chi tiết, tạo mới thì lưu xong về Home. App vẫn dùng `Screen` trong `MainActivity`, chưa chuyển sang Navigation 3 vì không được thêm thư viện.
- **Task 12:** menu ⋮ mới có Edit, cần thêm Archive và Delete.
- **Task 16:** `onOpenSettings` vẫn là lambda rỗng, cần nối vào màn Settings.

## Task 12: feat: archive, restore, delete (2026-12-25 09:08)
Đã sửa lỗi snackbar "Habit archived" có đổ bóng, nhưng **chưa xác nhận trên máy thật**. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua, `assembleDebugAndroidTest` biên dịch được.
- **Đã sửa:** chỉ `HomeScreen.kt`. `Snackbar` của Material 3 không có tham số tắt bóng, nên `HomeContent` dùng `FlatSnackbar`, cắt theo đúng hình của snackbar để bỏ phần bóng bên ngoài. Vị trí, màu và nút `Undo` đặt theo mặc định của Material 3.
- **Harness cần chạy lại** `ArchivedSnackbarDeviceTest`. Tôi không chạy `connectedDebugAndroidTest` vì lệnh này có thể gỡ app và xóa dữ liệu trên máy.
- **Nên xem bằng mắt:** theme sáng, lưu trữ habit cuối cùng; quanh snackbar phải là nền trơn.
- **Phần còn lại của task 12** có sẵn từ lần trước, tôi không đụng vào.
- **Task 16:** bánh răng đang mở thẳng `Archived habits`, cần đổi sang màn Settings. `FlatSnackbar` đang `private` trong Home; màn khác cần snackbar thì chuyển nó ra `core/ui`.

## Task 13: feat: onboarding (2026-12-25 09:36)
Đã sửa lỗi icon thanh điều hướng màu trắng trên splash vàng ở theme tối. `testDebugUnitTest` (gồm test đang đỏ), `lintDebug`, `assembleDebug` đều qua, `assembleDebugAndroidTest` biên dịch được. **Chưa xem trên máy thật.**
- **Đã sửa:** chỉ `SplashScreen.kt`. `DarkStatusBarIcons` đổi tên thành `DarkSystemBarIcons`, đặt icon tối cho cả hai thanh khi splash hiện và trả lại màu cũ khi rời splash.
- **Phần còn lại của task 13** có sẵn từ lần trước, tôi không đụng vào và không soát lại. Lần này không đổi Gradle hay test.
- **Cần xem bằng mắt:** theme tối, 3 nút điều hướng, mở app. Nút phải tối suốt splash rồi chuyển trắng khi vào Home.
- **Task sau:** màn nào có nền brand sát thanh hệ thống ở theme tối cũng cần cách này. Hàm đang `private` trong splash, khi có màn thứ hai cần thì chuyển ra `core/ui`.

## Task 14: feat: freeze banner and all-done celebration (2026-12-25 09:49)
Task 14 xong, chỉ thiếu nút `Share my streak`: Home có banner freeze, banner mất streak và bảng chúc mừng. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua. Tôi đã xem ảnh render màn 08, 09, 10, **chưa chạy trên máy thật**.
- **Cần bạn duyệt:** màn 08 chưa có `Share my streak` vì màn 20 thuộc task 17, đặt nút bây giờ thì bấm không phản ứng. Task 17 cần thêm nút này vào `AllDoneSheet`.
- **Banner freeze:** hiện là tính đã xem; còn trên màn đến khi bấm X, sang ngày mới hoặc app khởi động lại. Chỉ báo ngày được cứu trong 6 ngày gần nhất của streak hiện tại; lỡ 2 ngày thì gộp một banner.
- **Banner mất streak:** ở lại, kể cả khi mở lại app, đến khi check-in hoặc bấm X; lần mất streak sau vẫn hiện. Habit nào mất streak cũng ghi `Best: N days`.
- **Chúc mừng:** chỉ mở khi chạm nút check ở Home làm xong habit cuối. Vào Home từ onboarding, hoặc lưu trữ habit còn lại, thì không mở.
- **Dữ liệu:** `HomeNoticeRepository` lưu các ngày đã hiện vào DataStore, không lưu số streak.
- **Harness cần chạy lại** `HomeCheckInDeviceTest`: nếu máy chỉ có habit của test, bảng chúc mừng sẽ mở giữa hai lần chạm.

## Task 15: feat: reminders with Done action (2026-12-25 13:59)
Đã sửa lỗi nút `Done` của thông báo hôm qua không mở app khi Android đăng thông báo chậm. `testDebugUnitTest` (gồm test đang đỏ), `lintDebug`, `assembleDebug` đều qua. **Chưa thử trên máy thật.**
- **Đã sửa:** chỉ `Reminders.kt`. `remind()` luôn đặt alarm cho nửa đêm kế tiếp qua hàm mới `setNewDayAlarm(date)`, không còn dựa vào `activeNotifications`.
- **Đổi thêm thứ tự:** `retireOldNotifications()` nay chạy trước `show()`. Nếu chạy sau, danh sách chưa cập nhật có thể làm thông báo hôm qua của cùng habit đè lên thông báo mới. Chưa có test riêng cho trường hợp này, tôi suy ra từ code.
- **Phần còn lại của task 15** có sẵn từ lần trước, tôi không đụng vào và không soát lại.
- **Cần thử tay:** để một thông báo nhắc qua nửa đêm, chờ thêm vài phút rồi bấm `Done`; app phải mở và không có check-in mới. Thử thêm việc xin quyền trên Android 13+ và khởi động lại máy.
- **Giới hạn còn lại:** alarm nửa đêm không chính xác từng phút. Bấm `Done` trước khi alarm chạy thì không check-in, nút chỉ được đổi, phải bấm lần nữa mới mở app.

## Task 16: feat: settings (2026-12-25 14:10)
CHƯA THỬ TRÊN MÁY THẬT.
Task 16 xong, trừ **địa chỉ Privacy policy còn là tạm**: spec không ghi, nên tôi để `https://example.com/privacy`. Trước khi phát hành, thay `settings_privacy_url` trong `strings.xml`. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua; đã xem ảnh render sáng và tối, **chưa chạy trên máy thật**.
- **Điều hướng:** bánh răng mở Settings, rồi tới `Archived habits`; back đi ngược lại từng bước. `RestoreFlowTest` đã thêm bước này theo mục 2.6.
- **Tắt Reminders:** hủy mọi alarm nhắc và gỡ thông báo đang hiện, giờ nhắc của từng habit vẫn giữ. Bật lại thì tự đặt lịch.
- **Cần bạn quyết:** khi Reminders tắt, form habit vẫn cho đặt giờ nhắc mà không báo là sẽ không nhắc. Công tắc ở Settings cũng không cho biết Android đang chặn thông báo. Spec không nói hai trường hợp này.
- **Theme:** áp dụng ngay, kể cả icon thanh hệ thống và sheet. Đã sửa `SplashScreen.kt` để icon vẫn tối trên splash vàng khi theme đã lưu là tối.
- **Cần thử tay:** chọn theme ngược với máy, mở lại app rồi xoay màn hình; chạm `Privacy policy`; cỡ chữ lớn nhất.
- **Task sau:** dùng lại `AppSwitch` (`core/ui`); `Reminders` nhận thêm `SettingsRepository`.

## Task 8: feat: streak header and week dots (2026-12-25 14:30)
Đã sửa: ngày trước khi user bắt đầu không còn dấu trừ, cả ở Home lẫn bảng chúc mừng. `testDebugUnitTest` (gồm 4 test đang đỏ), `lintDebug`, `assembleDebug` đều qua. **Chưa xem trên máy thật.**
- **Cách làm:** `Home` có thêm `firstDay`, là ngày sớm hơn giữa ngày tạo habit đầu tiên (tính cả habit đã lưu trữ) và check-in đầu tiên (tính cả check-in của habit đã xóa). Ngày trước đó nhận trạng thái mới `DayState.NOT_STARTED`, vẽ giống ngày tương lai. Ngày lỡ sau khi đã bắt đầu vẫn hiện dấu trừ.
- **Phần còn lại của task 8** (số streak, chip freeze và phần giải thích, bánh răng thẳng lề) có sẵn từ trước, tôi không đụng vào.
- **Cần bạn duyệt:** nhãn đọc màn hình `Sunday, not started` do Tester chọn.
- **Giới hạn:** habit đã xóa mà chưa từng check-in thì ngày tạo của nó không được tính. SPEC không nói trường hợp này.
- **Cần xem bằng mắt:** chấm "chưa bắt đầu" ở theme sáng và tối, trên Home và màn 08.
- **Task sau:** lịch tháng ở màn 14 vẫn hiện ngày được freeze hoặc travel cứu như ngày lỡ, trong khi SPEC 2.4 và DESIGN nay yêu cầu phân biệt. Phần này thuộc task 11 nên tôi chưa sửa.

## Task 11: feat: habit detail and month calendar (2026-12-25 14:39)
Lịch tháng ở màn chi tiết giờ phân biệt được ngày freeze, ngày travel và ngày lỡ. `testDebugUnitTest` (gồm 4 test đang đỏ), `lintDebug` và `assembleDebug` đều qua. **Chưa xem trên máy thật.**
- **Đã sửa:** `HabitDetail` có thêm `coveredDays` (mặc định `emptyMap()`), lấy từ kết quả `StreakCalculator`. `MonthCalendar.kt` tô freeze `iceSoft`/`onIce`, travel `travelSoft`/`onTravel`; nhãn đọc màn hình dùng lại `day_freeze` và `day_travel`.
- **Cần nhớ:** ngày được cứu trước khi habit được tạo thì không tô, không có nhãn trạng thái. Hôm nay và ngày tương lai không bao giờ hiện là được cứu, giống Home.
- **Phần còn lại của task 11** có sẵn từ lần trước, tôi không đụng vào và không soát lại. Lần này không đổi Gradle hay test.
- **Cần xem bằng mắt:** ở cả hai theme, nền `iceSoft`, `travelSoft` và `surface2` có đủ khác nhau không. Lịch không có icon như `DayBead`, nên người nhìn màn hình chỉ phân biệt được bằng màu.

## Task 16: feat: settings (2026-12-25 14:52)
Đã thêm hai dòng báo theo SPEC 2.5. `testDebugUnitTest` (gồm 3 test đang đỏ), `lintDebug`, `assembleDebug` đều qua. **Tôi chưa thử trên máy thật**: lệnh `phone.py` cần được cấp quyền, nên phần bạn dặn thử lại vẫn dựa vào lượt Tester đã làm trước lần sửa này.
- **Form habit:** tắt Reminders trong Settings thì vẫn đặt được giờ, kèm dòng `Reminders are off in Settings` dưới giờ nhắc. Để làm việc này, `HabitFormViewModel` nhận thêm `SettingsRepository`, và tôi sửa lệnh khởi tạo trong `HabitFormViewModelTest` cho khớp, không đổi kết quả mong đợi nào.
- **Settings:** khi Android chặn thông báo, dưới Reminders có dòng `Notifications are off. Open settings`. Chạm thì mở trang thông báo của app; quay lại mà đã cho phép thì dòng tự mất. Công tắc Reminders vẫn giữ lựa chọn của user.
- **Cần bạn duyệt:** nếu Reminders tắt và Android cũng chặn, form chỉ hiện dòng Android chặn (spec chưa nói). Trên Android 13+, user chưa từng được hỏi quyền cũng thấy dòng này trong Settings.
- **Cần thử tay:** chặn thông báo rồi mở Settings, xem dòng mới ở theme sáng, tối và cỡ chữ lớn; chạm vào, cho phép rồi quay lại. Thử lại cả đổi theme và Archived habits.
- **Trước khi phát hành:** `settings_privacy_url` vẫn là địa chỉ tạm `https://example.com/privacy`.
- **Task sau:** kiểm tra quyền hoặc mở trang thông báo thì dùng lại `core/notification/NotificationAccess.kt`.

## Task 20: refactor: light theme only (2026-12-25 16:00)
Đã sửa code cho lỗi icon thanh trạng thái thành trắng khi mở hộp thoại, nhưng **chưa xác nhận trên máy thật**. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua; `assembleDebugAndroidTest` biên dịch được. Harness cần chạy lại 2 test đang đỏ trong `StatusBarIconsDeviceTest`, tôi không có quyền dùng máy.
- **Nguyên nhân (theo hiểu biết về Android, chưa kiểm chứng):** cửa sổ hộp thoại làm tối nền nhưng không phủ tới thanh trạng thái, nên hệ thống tự vẽ icon trắng và bỏ qua cờ.
- **Đã sửa:** chỉ `core/ui/DialogWindow.kt`. `KeepDialogWindowLight()` tắt `FLAG_DIM_BEHIND` của hộp thoại, rồi phủ lớp tối cùng độ đậm lên cửa sổ activity. Cả ba hộp thoại đều đi qua hàm này; sheet không đổi.
- **Test mới:** `DialogWindowTest` kiểm tra lớp phủ có đúng độ tối, mất khi đóng hộp thoại, vẫn phủ hết khi cửa sổ đổi kích thước, và sheet không bị phủ hai lần.
- **Phần còn lại của task 20** có sẵn từ lần trước. Tôi chỉ tìm lại và không còn `ThemeMode`, `values-night` hay `SystemBarIcons`, không soát lại từng màn.
- **Cần xem bằng mắt:** nền tối hiện dần khi mở nhưng mất ngay khi đóng hộp thoại; xoay máy khi hộp thoại đang mở.
- **Task sau:** hộp thoại mới phải gọi `KeepDialogWindowLight()` trong nội dung, hoặc dùng `AppDialog`.

## Task 21: feat: remote config with safe defaults (2026-12-25 17:52)
Task 21 xong phần code: `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều qua, cả khi có và không áp dụng plugin google-services. **Chưa chạy trên máy thật**: chưa thử tải config thật từ Firebase, và chưa build được release vì lệnh cần cấp quyền.
- **Phiên bản:** BoM 35.3.0 lỗi metadata Kotlin 2.4, nên dùng 34.19.0 (mới nhất của 34.x) với plugin 4.6.0. Bật thêm `buildConfig`.
- **Cách dùng:** task sau gọi `ConfigRepository.current()` để lấy `AppConfig`, không gọi Firebase trực tiếp. `load()` chỉ chạy lúc splash, chờ mạng tối đa 2 giây song song với thanh tải.
- **`no_monetization`:** khi bật thì `adsEnabled` và `paywallEnabled` thành false. Release bỏ qua cả extra lẫn giá trị đã lưu.
- **Tôi tự chọn, cần bạn duyệt:** `paywall_plans` không còn gói hợp lệ thì về mặc định; `ad_network_order` rỗng hoặc toàn tên lạ thì tắt hết mạng.
- **Test cũ đã sửa:** `AppModuleTest` và `SplashScreenTest`, chỉ thêm tham số mới, không đổi kết quả mong đợi.
- **Cần thử tay:** đổi một khóa trên Firebase rồi mở app; mở app khi tắt mạng.
- **Task 23:** splash vẫn cố định 3 giây, chưa đọc `splash_min_ms` và `splash_max_ms`. Hai khóa này có thể ngược nhau (min 5000, max 3000) mà vẫn hợp lệ.

## Task 22: feat: analytics events (2026-12-25 19:39)
Task 22 xong: code dở của lần trước đã đủ điều kiện đạt, phiên này tôi chỉ soát lại, không sửa thêm. `testDebugUnitTest` (chạy lại thật), `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Chưa thử trên máy thật**, chưa xem event lên Firebase.
- **Event:** nằm trong `domain/Analytics.kt`, không event hay thuộc tính nào nhận `String` hoặc `Habit`, có test chặn. Không có Firebase thì ghi Logcat, tag `Analytics`.
- **Check-in:** phải gọi qua `CheckInUseCase(habitId, from)`, không gọi thẳng repository. Lớp này ghi `check_in` và `all_done`; nút `Done` của thông báo ghi `from=notification`.
- **Mỗi ngày một lần:** `freeze_used` dùng chung ngày đã hiện banner. `all_done` và `streak_lost` có khóa riêng trong cùng `HomeNoticeRepository`, vì có thể xong hết việc khi Home đang đóng, và banner mất streak hiện đến khi user đóng.
- **Cần bạn duyệt:** `streak` trong `check_in` là streak chung, không phải của từng habit. `onboarding_skip` có `step` là 1 hoặc 2; bấm `I'll do it later` tính là `onboarding_done` với `checked_in=false`. `reminder_shown` không ghi khi Android chặn thông báo.
- **Giới hạn:** `freeze_used` và `streak_lost` chỉ ghi khi user mở Home.
- **Task sau:** event ads, paywall, `freeze_added`, `habit_limit_hit` và thuộc tính `is_plus` đã khai báo nhưng chưa nơi nào gọi. `AdNetworkId` đã chuyển sang `domain`; `AdFormat` cũng có sẵn ở đó, task 23 dùng lại.

## Task 23: feat: app open interstitial with AdMob preloading (2026-12-25 20:58)
Đã sửa lỗi `ad_skip` ghi sai lý do, 3 test đang đỏ đã qua. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Lượt này chưa chạy trên máy thật.**
- **Đã sửa:** một dòng ở cuối `AdManager.awaitReady`. Bước có SDK không khởi tạo được, hoặc `preload()` ném lỗi, nay tính là lỗi như bước tải hỏng.
- **Quy tắc cần nhớ:** `ad_skip` ghi `error` khi mọi bước đều hỏng. Ghi `timeout` khi có ít nhất một bước không hỏng mà vẫn chưa có quảng cáo lúc hết giờ, kể cả khi SDK chưa khởi động xong.
- **Phần còn lại của task 23** có sẵn từ lần trước, tôi không sửa và không soát lại từng dòng. Tôi chỉ tìm lại 6 khóa Remote Config cũ, không còn trong `app/src`.
- **Cần thử trên máy thật:** mở nguội 5 lần cách nhau quá 30 giây (ít nhất 4 lần có quảng cáo), `AdMobStartDeviceTest`, và app open khi bước `app_open` đứng đầu.
- **Task 24:** thêm một lớp `AdNetwork` cho Pangle rồi khai trong Koin. Hiện các bước `pangle` được bỏ qua, không văng.

## Task 23: feat: app open interstitial with AdMob preloading (2026-12-26 00:38)
Task 23: cả 3 góp ý đã có trong code dở của lần trước, và 17 test đỏ trong danh sách giờ đã xanh. Phiên này tôi chỉ đọc lại phần đó, không sửa thêm dòng nào. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Chưa thử trên máy thật** vì `phone.py` cần được cấp quyền.
- **Dòng báo ở cuối splash:** quyết định một lần từ cấu hình đã lưu (`AdManager.mayShowAppOpen`), cấu hình mới về không làm nó đổi.
- **Chuyển màn:** SDK báo quảng cáo đã hiện là mở màn kế ngay phía sau. `screen_view`, banner ở Home và việc tải video có thưởng chờ `AdManager.isAdOpen` về false.
- **SDK không báo đóng:** `MainActivity` hoạt động lại 3 giây thì app coi như quảng cáo đã đóng.
- **Phủ kín màn hình:** `AdActivity` dùng theme `Theme.HabitTracker.Ad` theo mục 3.5.1.
- **Cần bạn duyệt:** `onboarding_start` vẫn được ghi khi màn onboarding mở sau quảng cáo, tức là trước lúc đóng. Spec chỉ nói rõ `screen_view`, nên tôi để nguyên.
- **Còn phải thử trên máy:** `AdMobStartDeviceTest`; mở nguội 5 lần cách nhau quá 30 giây (ít nhất 4 lần có quảng cáo); `app_open` đứng đầu danh sách; lúc đóng quảng cáo có thoáng thấy splash không và icon thanh trạng thái có tối lại không.
- **Task sau:** hiệu ứng, banner hay hộp thoại mới ở Home hoặc onboarding phải chờ `isAdOpen` là false. Task 24 cần đặt theme phủ kín cho Activity của Pangle.

## Task 23: feat: app open interstitial with AdMob preloading (2026-12-26 01:03)
Đã sửa vị trí quảng cáo theo "Cách thử trước" ở mục 3.5.1, nhưng **chưa xác nhận trên máy thật**. Lệnh `adb` và `phone.py` cần được cấp quyền nên tôi chưa chạy `AdMobStartDeviceTest`. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua, nhưng các test này không đo vị trí quảng cáo.
- **Đã sửa:** chỉ `Theme.HabitTracker.Ad` trong `themes.xml`. Bỏ `shortEdges`, `windowTranslucentStatus`, `windowDrawsSystemBarBackgrounds`; khai rõ `windowIsTranslucent` false; giữ nền đen.
- **Kỳ vọng:** cửa sổ bắt đầu dưới thanh trạng thái, tâm quảng cáo khoảng 793 trên 800 (được lệch tối đa 24 px). Số này suy từ lần đo theme gốc của SDK ghi trong spec, chưa đo với theme mới.
- **Harness cần chạy:** `AdMobStartDeviceTest`, test đo vị trí do Tester viết. Nếu đỏ ở `the ad is not in the middle` hoặc `not black at the top`, dùng cách thứ hai trong spec: giữ `shortEdges`, đệm trên cho `android.R.id.content` của `AdActivity`.
- **Rủi ro trên Android 15 trở lên:** hệ thống có thể ép cửa sổ tràn viền dù không có `shortEdges`, nên quảng cáo có thể lại lệch. Đây là theo hiểu biết của tôi, chưa thử; nên xem thêm trên một máy đời mới.
- **Phần còn lại của task 23** có sẵn từ lần trước, tôi không sửa và không soát lại.
- **Task 24:** Activity của Pangle cũng cần theme phủ kín và phải đo vị trí riêng.

## Task 30: chore: release build and signing (2026-12-26 02:18)
Đã sửa nguyên nhân gây văng khi mở bản release, nhưng **chưa mở thử trên máy thật** vì lệnh `adb` cần cấp quyền.
- **Nguyên nhân:** `packageScope` chỉ cho R8 tối ưu một phần app. R8 chuyển `StringsKt__StringBuilderKt` (`m62`) sang package khác, còn lớp cha chỉ dùng được trong package vẫn ở `kotlin.text`, nên Android báo `IllegalAccessError`.
- **Đã sửa:** bỏ `packageScope` trong `app/build.gradle.kts`, R8 xử lý cả app. Trong mapping mới, nhóm lớp `StringsKt` còn lại đã về cùng một package.
- **Đã chạy, đều qua:** `assembleRelease` (không có cảnh báo thiếu class, ra `HabitTracker-1.0-release.apk`, lần sau dùng lại configuration cache), `testDebugUnitTest` (UP-TO-DATE, không chạy lại), `lintDebug`, `assembleDebug`.
- **Có sẵn từ lần trước:** ký bằng `keystore.properties` (thiếu thì dùng khóa debug), tên file APK, `-Xmx4096m`. `.gitignore` đã có keystore và `keystore.properties`.
- **Chưa kiểm chứng:** build release khi thiếu `google-services.json` và ký bằng keystore thật, vì lệnh đổi tên file và tạo khóa thử bị chặn. Hiện chỉ có code xử lý hai trường hợp này.
- **Cần thử trên máy:** cài bản release, mở nguội, check-in, xem quảng cáo và Remote Config; R8 giờ tối ưu cả code app và SDK.
- **Task 24:** Pangle chưa có trong app nên chưa kiểm tra với R8. Thêm xong phải build và mở lại bản release.

## Task 35: perf: faster cold start (2026-12-26 02:47)
Đã xử lý cả 2 góp ý. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Chưa chạy trên máy thật**, nên điều kiện 4 lần mở nguội và `AdMobStartDeviceTest` còn chờ harness.
- **Lỗi 1, đã sửa trong `AdManager.loadInOrder`:** chờ xong mới chọn bước, lấy từ `splashSteps` hiện tại. Bước bị cấu hình mới bỏ trong lúc chờ không còn được tải; test đỏ của Tester giờ xanh.
- **Lỗi 2, đã kiểm chứng `HabitApplicationTest`:** tôi tạm gọi tải quảng cáo trong `onCreate` thì test đỏ ở dòng 30, bỏ đi thì xanh lại.
- **Phần còn lại của task 35** có sẵn từ lần trước. Tôi không sửa và không soát lại từng dòng.
- **Chưa xóa `TmpProbeTest.kt`:** file nằm trong danh sách khóa, xóa thì harness báo vi phạm và khôi phục. File chỉ còn `package` và chú thích, vô hại; chủ dự án hoặc harness xóa giúp.
- **Giới hạn còn lại:** bước đã bắt đầu tải mà bị cấu hình mới bỏ thì SDK vẫn tải nốt, vì app không hủy preloader. Quảng cáo đó không hiện, nhưng bước mới có thể tải cùng lúc với nó.

## Task 24: feat: Pangle network and switching (2026-12-26 03:14)
Task 24 xong phần code: `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest`, `assembleRelease` đều qua. **Chưa thử trên máy thật**: quảng cáo test Pangle, phủ kín màn, thanh trạng thái sau khi đóng còn chờ.
- Thêm `PangleNetwork`, `KeptAd` (thử lại 30s/60s), cờ `startsLate` (Pangle không khởi tạo lúc splash), `PangleStepsTest`. Repo Maven chỉ mở cho `com.pangle.global`; R8 thêm `app/src/main/keepRules/pangle.keep`.
- **Cần duyệt:** SDK không cho biết hạn quảng cáo, tôi tự đặt 1 giờ. Pangle không báo doanh thu nên không có `ad_revenue`.
- **Cần kiểm trên máy:** tôi đổi theme 5 Activity quảng cáo của Pangle sang `Theme.HabitTracker.Ad`. Nếu video không chạy hoặc quảng cáo lệch tâm thì xem chỗ này trước; bản release cũng cần mở thử.

## Task 37: feat: Mintegral and Unity Ads networks (2026-12-26 06:16)
Đã sửa cả 2 test Pangle đỏ, nhưng **chưa chạy lại trên máy thật** vì `adb` và `phone.py` cần cấp quyền. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest`, `assembleRelease` đều qua.
- **Quảng cáo bị cắt (`CenteredAds.kt`):** Pangle giữ chiều cao 1536 px đo lúc đầu nên đệm thêm là cắt mất đáy. Giờ app cho cửa sổ phủ cả tai thỏ (`SHORT_EDGES`, sau lần layout đầu) rồi dời quảng cáo lên, không thu nhỏ. Tính ra vùng 32–1568, tâm 800. Cách này áp dụng cho Pangle, Mintegral, Unity, nên cần xem lại cả ba; lúc mở có thể thấy quảng cáo nhích 32 px.
- **`no Pangle ad on the splash`:** lần tải trước lỗi thì lần mở sau trong cùng tiến trình bỏ qua luôn, trái mục 3.3. Đã thêm `AdNetwork.retry()`, có test đỏ rồi xanh. Không có logcat của lần đỏ nên đây chỉ là nguyên nhân khả dĩ; còn đỏ thì xem log tag `Ads`.
- **Test tôi đổi:** `CenteredAdsTest` (test của Coder) từ 64/64 thành 32/32 và thêm kiểm tra giữ nguyên chiều cao, vì số cũ chính là cách làm gây cắt.
- **Ghi vào progress:** APK release từ 8.307.845 lên 13.469.670 byte (thêm khoảng 5,2 MB). Quyền mới duy nhất là `ACCESS_ADSERVICES_TOPICS`, do Unity thêm. Repo Mintegral chỉ mở cho `com.mbridge.msdk.oversea`.
- **Cần chủ dự án quyết:** placement `video` của Unity trong spec báo `52102 Placement not found`; quảng cáo Mintegral trông như thật, không có nhãn test.

## Task 25: feat: extra freezes in the streak rules (2026-12-26 06:37)
Task 25 đã đủ điều kiện đạt. Lượt này không sửa dòng code nào, vì góp ý của reviewer chỉ nằm ở test và Tester đã sửa.
- **Test mới bắt được lỗi thật:** tôi tạm đổi `toSortedSet()` thành `sorted()` trong `StreakCalculator`. Chỉ `two grants of the same day count once` đỏ, ở dòng kiểm tra `freezes`; 8 ca 21–28 vẫn xanh. Đã trả code lại như cũ.
- **Đã chạy, đều qua:** `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest`. Unit test lấy kết quả từ build cache (`FROM-CACHE`) vì code trùng với lần chạy xanh trước đó.
- **Chưa thử trên máy thật:** nâng cấp từ bản cài cũ (database version 1) mới chỉ kiểm tra bằng Robolectric.
- **Quyết định cần nhớ:** freeze tặng có ngày sau hôm nay (user bay về phía tây) vẫn được cộng vào tổng. Spec không nói rõ trường hợp này.
- **Task sau:** tặng freeze bằng `CheckInRepository.addFreezeGrant(FreezeSource.VIDEO)` hoặc `PLUS`; ngày lấy từ `Clock`, gọi lần 2 cùng ngày thì bỏ qua. Hàm không báo đã ghi hay bị bỏ qua, và chưa nơi nào trong app gọi nó.

## Task 26: feat: Plus status with mock billing (2026-12-26 07:02)
Task 26 xong phần code. `testDebugUnitTest` (gồm 3 test `PlusSplashTest`), `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Chưa chạy lại `PangleAdAreaDeviceTest` trên máy thật**, harness cần chạy.
- **Vì sao test đỏ:** server Pangle trả `20001 internal service error` ở lần tải đầu. App vào màn kế ngay theo mục 3.4, và lần thử lại sau 30 giây theo mục 3.3 tải được, nên tôi không sửa code app.
- **Đã sửa:** chỉ `PangleAdAreaDeviceTest`. Khi log có lỗi tải của SDK, test mở lại app, tối đa 3 lần. Không có quảng cáo vì lý do khác thì vẫn đỏ ngay, kèm log `Ads`. Các khẳng định về vị trí và cắt chữ giữ nguyên.
- **Giới hạn:** Pangle lỗi cả 3 lần (khoảng 2 phút) thì test vẫn đỏ, với câu `Pangle had no ad in 3 starts of the app`.
- **Phần Plus và billing** có sẵn từ lần trước, lượt này tôi không sửa. Khóa `paywall_plans` không còn trong `app/src`.
- **Task 27:** gọi `BillingRepository.buy()` là hộp thoại `Test purchase` tự hiện, vì `MockPurchaseDialog` đã đặt ở `MainActivity`. Nhãn giảm giá và giá theo tháng lấy từ `savingPercent`, `monthlyPriceMicros`, `formatPrice`.

## Task 27: feat: paywall (2026-12-26 10:43)
Đã sửa lỗi paywall mở lại khi app được mở mới. `testDebugUnitTest` (gồm 2 test mới của Tester), `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Chưa thử trên máy thật.**
- **Lỗi 1:** thêm `Paywall.dropLeftover()`. `MainActivity` gọi hàm này trước `setContent` khi `savedInstanceState == null`: bỏ yêu cầu còn sót và hoàn tất `bought` bằng `false`. Xoay máy thì paywall vẫn còn.
- **Lỗi 2:** test của Tester đã phủ, tôi không sửa file đó.
- **Sửa thêm, cùng nguyên nhân:** hộp thoại `Test purchase` cũng hiện lại sau khi mở mới. Tôi viết test trong `PaywallFlowTest`, thấy đỏ rồi mới sửa: mở mới thì coi như Cancel. User đã bấm Buy thì gói vẫn được ghi.
- **Giới hạn số liệu:** app bị đóng khi paywall đang mở thì không có `paywall_close`; đang mở hộp thoại mua thì cũng không có `purchase_fail`. Spec không nói trường hợp này.
- **Phần còn lại của task 27** có sẵn từ lần trước, tôi không sửa và không soát lại với `docs/DESIGN.md`.
- **Cần thử trên máy:** để paywall mở, bấm Home rồi chạm thông báo nhắc; app phải vào Home, không có paywall.

## Task 34: feat: no internet dialog and ads consent (2026-12-26 11:18)
Đã sửa cả 4 lỗi, 4 test đỏ của Tester giờ xanh. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Chưa thử trên máy thật**, nên điều kiện đạt cuối và mốc "không chậm hơn 1 giây" còn chờ harness.
- **Lỗi 1:** bị chặn giữa splash thì dừng việc tải. Có mạng lại thì fetch lại Remote Config, cho SDK và bước đã lỗi chạy lại, không đếm thêm lần mở (`prepareAppOpen(isAgain = true)`).
- **Lỗi 2:** quảng cáo sắp mở hoặc sắp rời splash thì không hiện form nữa, lần mở sau hỏi lại.
- **Lỗi 3:** form mất do xoay máy thì hiện lại trên activity mới. Với UMP thật, `ON_DESTROY` đến trước khi `isDestroyed` thành true nên phải thêm `yield()`; bỏ dòng này thì `UmpFormTest` đỏ.
- **Lỗi 4:** mỗi lần mở app đưa `no_monetization` mới vào gate, và bỏ qua cấu hình còn lại của lần mở trước.
- **Test thêm:** `SplashNetworkLossTest`, `UmpFormTest`, 1 ca trong `AdManagerTest`. Phần còn lại của task có sẵn từ lần trước, tôi không soát lại.
- **AdMob sau khi có mạng lại:** app chỉ xóa cờ lỗi mạng rồi chờ SDK tự tải lại (spec chỉ cho gọi `start` một lần), nên quảng cáo có thể về chậm; cần xem trên máy.
- **Giới hạn:** nếu mọi bước đều báo lỗi trong 2 giây đầu mất mạng, trước khi hộp thoại hiện, thì app vẫn vào màn kế và không có quảng cáo.

## Task 38: feat: ads between screens, on return and in onboarding (2026-12-26 12:10)
Task 38 xong phần code, nhưng **3 điều kiện trên máy thật chưa thử**: interstitial khi chuyển màn, app open khi quay lại, native ở onboarding với cỡ chữ 1.0 và 1.3.
- **Kiểm tra:** `testDebugUnitTest` (gồm 3 test từng đỏ), `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. Lượt này tôi không sửa dòng nào, code sửa 2 góp ý đã có sẵn từ lần trước.
- **Lỗi consent:** `AdManager.hasConsent` mặc định `null`. Splash chưa chạy trong tiến trình thì dùng `can_request_ads` đã lưu; giá trị này là false hoặc chưa có thì không khởi tạo SDK, không tải.
- **Lỗi mất app open:** `MainActivity` lưu `lastScreen` trong `onSaveInstanceState` và khôi phục trước `watchReturns`.
- **Cần nhớ:** máy chưa từng lưu `can_request_ads = true` mà bị giết tiến trình rồi khôi phục thì không có quảng cáo chuyển màn hay app open, đến lần splash chạy tiếp theo.
- **Tải song song:** sau splash, video nhận freeze và interstitial chuyển màn tải cùng lúc, vì `preloadReward` không được chờ xong. Mỗi vị trí vẫn tải lần lượt theo `list_ads`; nếu máy yếu bị chậm thì xem `SplashViewModel.onLeft`.
- **Thư viện thêm:** chỉ `androidx.lifecycle:lifecycle-process`, để theo dõi app xuống nền và quay lại.

## Task 28: feat: watch a video for a freeze (2026-12-26 12:31)
Đã sửa lỗi Plus vẫn khởi tạo SDK và tải video. `testDebugUnitTest` (gồm test từng đỏ), `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Chưa thử trên máy thật** việc video phủ kín màn và trả thưởng thật.
- **Lỗi 1:** chỉ sửa `AdManager.kt`. Là Plus thì `awaitReward` không khởi tạo SDK, không tải và không hỏi mạng nào; nút vẫn là `Add a freeze`. Lần tải lại sau `showReward` cũng chặn Plus, giống `showBetween`, nhưng chỗ này không có test.
- **Lỗi 2:** Tester đã sửa test, code app giữ nguyên và test xanh.
- **Phần còn lại của task** (sheet, màn chờ, nút) có sẵn từ lần trước; lượt này tôi không soát lại với `docs/DESIGN.md`.
- **Cần nhớ:** với Plus, `awaitReward` chờ mãi nên nơi gọi phải tự giới hạn thời gian; `FreezeViewModel` đang giới hạn 10 giây.
- **Trường hợp hiếm:** Plus hết hạn khi sheet đang mở thì nút sẽ thành `No video right now`, chạm để tải lại.

## Task 39: feat: native ad on the splash (2026-12-26 15:37)
CHƯA THỬ TRÊN MÁY THẬT.
Đã sửa lỗi native AdMob từng tải lỗi thì bị bỏ qua ở lần mở sau. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. **Chưa chạy trên máy thật.**
- **Sửa lỗi:** `AdMobNetwork.drop` giờ xóa luôn lỗi đã nhớ của quảng cáo, kể cả no fill, nên lần mở sau được chờ như lần đầu.
- **Chú thích:** đã sửa ở `AdManager.firstNative` theo góp ý, và ghi thêm vào `AdNetwork.drop` là hàm này quên lỗi tải.
- **Harness cần chạy:** `AdMobNativeDropDeviceTest` mới chỉ biên dịch được; tôi chưa thấy nó đỏ hay xanh. Unit test không bắt được lỗi này vì `FakeAdNetwork` không nhớ lỗi.
- **Còn chờ thử trên máy:** luồng native rồi interstitial từ `reset ads`, mở lại sau 30 giây, và popup validator ở cả debug lẫn release. Lượt này tôi không chạy `assembleRelease`.
- **Phần còn lại của task 39** có sẵn từ lần trước, tôi không sửa và không soát lại với `docs/DESIGN.md`.
- **Cần nhớ:** nếu preloader chưa bị `drop` (user đóng app ngay giữa splash), `retry` vẫn chỉ xóa lỗi mất mạng. Lỗi no fill khi đó còn giữ đến khi SDK tự tải lại được.

## Task 40: fix: show all goals on a small phone (2026-12-26 15:53)
CHƯA THỬ TRÊN MÁY THẬT.
Đã sửa lỗi thẻ mục tiêu cuối bị giấu hẳn trên màn thấp có native. `testDebugUnitTest` (gồm 2 test từng đỏ trong `GoalFoldTest`), `lintDebug`, `assembleDebug` đều qua. **Chưa thử trên máy thật**, harness cần chụp màn Goal có native và xem đủ 4 mục tiêu.
- **Lỗi 1:** chỉ sửa `goalCardHeight` trong `OnboardingScreen.kt`. Khi 3 thẻ ở mức thấp nhất mà vẫn dư ít nhất 8dp thì thẻ 4 luôn lộ ra. Chỉ cắt giữa thẻ 3 hoặc thẻ 2 khi màn không đủ chỗ cho việc đó. KDoc đã sửa cho khớp.
- **Lỗi 2:** Tester đã sửa test, tôi không đụng vào.
- **Phần còn lại của task** (thu thẻ xuống tối thiểu 56dp, trở lại 92 khi không có native) có sẵn từ lần trước, tôi không sửa.
- **Cần nhớ:** chiều cao thấp nhất của thẻ là số lớn hơn giữa 56dp và chiều cao nội dung, nên cỡ chữ lớn thì thẻ cao hơn 56dp.
- **Giới hạn:** màn quá thấp thì thẻ 4 vẫn nằm dưới mép cuộn; khi đó thẻ 3 hoặc thẻ 2 bị cắt để user biết còn nữa.

## Task 33: feat: ads consent and startup order (2026-12-26 16:00)
CHƯA THỬ TRÊN MÁY THẬT.
Task 33 xong phần code; **chưa thử trên máy thật** nên điều kiện mở nguội có quảng cáo test và không có hộp thoại lỗi UMP còn chờ harness. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua; không chạy `assembleRelease`.
- **Có sẵn từ task 34, 38:** UMP, `can_request_ads`, dừng đồng hồ khi form hiện. Tôi chỉ bù chỗ hở, 6 test đỏ trước khi sửa. Không đổi Gradle hay manifest.
- **Consent từ chối hoặc thành Plus giữa lúc tải:** splash bỏ quảng cáo và vào app trong khoảng 0,1 giây, trước đây chờ tới 30 giây. SDK khởi tạo xong mà user đã là Plus thì không tải.
- **Mua Plus:** `AdManager` theo dõi `plusStatus` và bỏ mọi quảng cáo đang giữ. `AdNetwork.drop` giờ dùng cho mọi loại, cả Pangle, Mintegral, Unity. Hết Plus thì tải lại được.
- **Form UMP tải treo:** việc chờ consent giờ nằm trong `total_timeout_ms`; hết giờ ở lần mở đầu thì ghi `reason=timeout`.
- **Test:** thêm `StartupOrderTest` (thứ tự, từng bước lỗi hoặc treo), thêm ca trong `BetweenScreensAdTest`, `PangleStepsTest`.
- **Manifest đã ghép (debug):** chỉ có App ID test, không có `AD_SERVICES_CONFIG` nào nên không trùng.
- **Harness nên thử thêm:** mua Plus khi interstitial đã tải rồi chuyển màn. `destroy` của preloader AdMob mới chỉ biên dịch, chưa chạy thật.

## Task 29: feat: test tools (2026-12-26 16:20)
CHƯA THỬ TRÊN MÁY THẬT.
Đã sửa cả 3 lỗi, 8 test đỏ giờ xanh. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest`, `compileReleaseKotlin` đều qua.
**CHƯA THỬ TRÊN MÁY THẬT:** điều kiện đổi mạng rồi mở lại app với cả 4 mạng, kèm ghi lỗi SDK của mạng không trả quảng cáo, vẫn còn chờ harness.
- **Lỗi 1:** thêm `ConfigRepository.updates()`. `Paywall.isOnSale` và card Plus theo flow này nên đổi ngay khi gạt công tắc; Home cũng đổi theo vì dùng chung `isOnSale`.
- **Lỗi 2:** `showBetweenScreens` trả về `Boolean`, nút chỉ báo `Done` khi quảng cáo đã hiện thật.
- **Lỗi 3:** hai nút quảng cáo chạy trong scope của màn Test tools, rời màn là hủy. `AdManager.awaitInterstitial` chỉ chờ interstitial, tối đa 15 giây, và dừng sớm khi mọi bước đã lỗi.
- **Cần nhớ:** rời màn chỉ hủy việc hiện; việc tải vẫn chạy tiếp để lần sau dùng.
- **Giới hạn:** nếu đóng màn đúng lúc SDK đã nhận lệnh `show` thì quảng cáo vẫn có thể hiện, vì không rút lại được lệnh đó.
- **Phần còn lại của task** (trạng thái từng bước, log, chọn mạng, bản release rỗng) có sẵn từ lần trước, tôi không sửa.

## Task 31: feat: Firebase push notifications (2026-12-26 18:23)
CHƯA THỬ TRÊN MÁY THẬT: `adb` và `phone.py` đòi quyền nên tôi không chạy lại được test đỏ. Phần push của Task 31 có sẵn từ lần trước, đã soát với spec mục 7 và 10, không sửa.
- **Kiểm tra:** `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` qua. `testDebugUnitTest` là kết quả xanh từ trước (`UP-TO-DATE`), vì lần này chỉ đổi file `androidTest`. Không chạy `assembleRelease`.
- **Test đỏ `AdMobNativeFontDeviceTest`:** chưa rõ vì sao SDK không trả quảng cáo trong 30 giây, test cũ không in lỗi. Test chỉ thử mã native đầu tiên, trong khi app lỗi mã đầu thì thử mã thứ hai. Giờ test thử lần lượt cả hai, mỗi mã tối đa 30 giây; phần kiểm tra font giữ nguyên.
- **Nếu còn đỏ:** thông báo sẽ ghi lỗi SDK của từng mã, đủ để biết do mạng hay do Google hết quảng cáo.
- **Người dùng tự thử push:** Settings → Test tools → `Copy push token`, rồi Firebase Console → Messaging → `Send test message`. Gửi khi app đang mở, ở nền và đã tắt. Chạm thông báo khi app đang mở phải không thấy splash. Tắt kênh `News and offers` thì nhắc giờ vẫn phải chạy.
- **Cần nhớ:** `MainActivity` giờ là `singleTop`. Chạm push lúc quảng cáo toàn màn hình đang mở có thể đóng quảng cáo đó (do `CLEAR_TOP`), chưa thử.

## Task 43: fix: native ads flush with the bottom edge, no navigation bar (2026-12-26 20:29)
CHƯA THỬ TRÊN MÁY THẬT.
Đã sửa lỗi bàn phím che ô nhập trong sheet emoji, nhưng **CHƯA THỬ TRÊN MÁY THẬT** (`adb`, `phone.py`, `connectedDebugAndroidTest` đều đòi quyền). `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua.
- **Nguyên nhân (suy từ số đo, chưa chứng minh trên máy):** trên Android 11, hiệu ứng bàn phím bị ngắt giữa chừng nên Compose giữ khoảng né dở dang. Ô nhập ở y=1248 khớp với khoảng né kẹt ở 48px. Tôi chưa giải thích được số `visible down to 544`.
- **Đã sửa:** chỉ `KeepDialogWindowLight` trong `DialogWindow.kt`. Riêng Android 11, sheet và hộp thoại nhận thẳng khoảng né cuối, nên sheet nhảy lên trên bàn phím thay vì trượt.
- **Test mới:** `SheetWindowTest` giả lập hiệu ứng không báo kết thúc; đỏ trước khi sửa, xanh sau khi sửa.
- **Lỗi 2 của Tester** (`type_layout` khi mọi bước sai): code có sẵn đã đúng, `SplashNativeAdTest` xanh. Phần còn lại của task có từ lần trước, tôi không soát lại.
- **Harness cần chạy:** `EmojiSheetKeyboardDeviceTest`, `CustomEmojiDeviceTest`, `NavigationBarHiddenDeviceTest`, rồi chụp splash có native và 3 bước onboarding để xem mép dưới và hai cạnh.
- **Nếu vẫn đỏ:** ghi riêng `keyboardTop`, `windowBottom` và chụp màn lúc lỗi, vì thông báo hiện chỉ in số nhỏ hơn trong hai số.

## Task 41: test: splash native and goals on the phone (2026-12-26 20:46)
**CHƯA THỬ TRÊN MÁY THẬT.** Đã sửa nguyên nhân test đỏ, nhưng chưa thấy test xanh trên máy và chưa chụp ảnh nào cho 4 điều kiện đạt. Phiên này tôi không chạy `phone.py` hay test trên máy.
- **Nguyên nhân:** log ghi `no ad (APP_OPEN): PLUS`, tức máy còn lưu một gói Plus mua giả, nhiều khả năng từ lần thử tay trước. App bỏ quảng cáo là đúng SPEC 3.5, nên tôi không sửa code app.
- **Đã sửa (chỉ `androidTest`):** thêm `cancelPlus()` vào `DeviceTestSetup.kt`. `AdMobStartDeviceTest` và `PangleAdAreaDeviceTest` gọi hàm này trước khi mở app. Không đổi kết quả mong đợi nào.
- **Kiểm tra:** `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua. Unit test là kết quả xanh từ trước (`UP-TO-DATE`), vì code app không đổi.
- **Harness cần chạy:** `AdMobStartDeviceTest`, rồi `reset ads` và chụp splash có native, onboarding sau interstitial, màn Goal ở cỡ chữ 1.0 và 1.3. Sau đó mở lại app sau hơn 30 giây và khi chưa đủ 30 giây.
- **Cần nhớ:** chạy hai test này sẽ xóa gói Plus giả trên máy. Muốn thử tiếp Plus thì mua lại.

## Task 42: test: Plus and test tools on the phone (2026-12-26 21:20)
**CHƯA THỬ TRÊN MÁY THẬT:** `phone.py` đòi quyền nên tôi chưa thấy test đỏ xanh lại, và cả 4 điều kiện đạt của task 42 vẫn chờ harness.
- **Nguyên nhân test đỏ:** test đo sai, không thấy lỗi app. Bàn phím trên máy đang ở dạng thanh nổi, chỉ chiếm (16,544–128,1072) và dải đáy từ 1552. Test lại coi cả cửa sổ trong suốt từ 544 là bàn phím; ô nhập (40,1248–680,1368) không bị che.
- **Đã sửa:** chỉ `EmojiSheetKeyboardDeviceTest.kt`. Test lấy vùng bàn phím thật từ `dumpsys window InputMethod`, không đọc được thì dùng cả khung như cũ. Ô nhập và nút vẫn phải nằm trong cửa sổ và không bị bàn phím che. Đã bỏ phần in chẩn đoán của lần trước.
- **Kiểm tra:** `testDebugUnitTest` (`UP-TO-DATE`, code app không đổi), `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest` đều qua.
- **Giới hạn:** với bàn phím nổi, test không chứng minh sheet né được bàn phím thường. Nên chuyển bàn phím máy về dạng thường rồi chạy lại.
- **Cần nhớ:** bản sửa Android 11 của task 43 (`IgnoreInsetsAnimations` trong `DialogWindow.kt`) dựa trên chẩn đoán có thể sai. Tôi chưa gỡ; nên thử lại với bàn phím thường rồi quyết định.
- **Harness cần chạy:** test trên, rồi chụp Test tools, đổi 3 mạng (ghi lỗi SDK, trả về Remote), gạt `Turn off ads and paywall`, mua Plus khi đã có quảng cáo tải sẵn.
