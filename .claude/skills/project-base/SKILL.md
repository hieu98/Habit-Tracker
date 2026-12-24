---
name: project-base
description: Hiện trạng project HabitTracker và quy ước lấy từ các project cũ của chủ dự án (BaseCompose, HabitTracker). Dùng khi đụng Gradle, version catalog, theme, preview, Application, MainActivity, manifest, hoặc khi phân vân có nên chép cách làm từ project cũ.
---
# Nền của project

## Hiện trạng
- Package gốc `com.hdt.habittracker`, một module `app`.
- AGP 9.5.3, Gradle 9.6.0, KSP 2.3.15, Room 2.8.5, Koin 4.2.2, Lifecycle 2.11.1, coroutines 1.11.0.
- AGP 9 có Kotlin tích hợp: **không** thêm plugin `org.jetbrains.kotlin.android`. Chỉ thêm `org.jetbrains.kotlin.plugin.compose` và `...plugin.serialization` khi cần.
- `kotlin.plugin.compose` phải cùng phiên bản với Kotlin mà AGP đang dùng. Bắt đầu từ `2.4.0`; Gradle báo lệch thì xem phiên bản thật bằng `./gradlew buildEnvironment` rồi sửa theo.
- `compileSdk { version = release(37) }`, `targetSdk 37`. Giữ khối `optimization { }` trong `release`, đó là cú pháp mới của AGP 9.
- Configuration cache đang bật. Không viết task Gradle đọc file lúc cấu hình.
- Không thêm product flavor. Harness gọi `testDebugUnitTest`, `lintDebug`, `assembleDebug`; có flavor thì các tên này đổi.

## Khung XML ban đầu (task 1 thay hết)
Project được tạo với View binding + Fragment. Đề bài bắt buộc Compose nên bỏ:

| Bỏ | Vì |
|---|---|
| `res/layout/`, `res/navigation/`, `base/BaseActivity.kt`, `base/BaseFragment.kt`, `utils/extensions/FragmentExt.kt` | Kiểu XML + Fragment |
| `utils/DateUtils.kt` | Tính ngày bằng mili giây chia 86.400.000, trái luật 4 trong `CLAUDE.md`. minSdk 26 dùng thẳng `LocalDate` |
| `data/model/Habit.kt` | `Set<Long>` epochDay không giữ múi giờ lúc check-in, và streak này không có freeze hay travel |
| `di/ViewModelModule.kt` | Trỏ tới ViewModel chưa tồn tại |
| Thư viện appcompat, constraintlayout, fragment, navigation-fragment, recyclerview, material (View) | Không còn chỗ dùng |

Giữ: `HabitApplication`, chuỗi trong `strings.xml` còn dùng, icon, Room, Koin, `ExampleUnitTest` (xóa đi thì harness báo giảm số test).
Theme trong `themes.xml` đổi sang `android:Theme.Material.Light.NoActionBar` hoặc tương đương không cần AppCompat, và có bản night.

## Thư viện Compose
Phiên bản đã chạy được ở project cũ của chủ dự án. Dùng làm điểm bắt đầu:

```toml
composeBom = "2026.06.00"
activityCompose = "1.13.0"
datastore = "1.2.1"
```

`koin-androidx-compose` cùng phiên bản Koin. `lifecycle-runtime-compose` và `lifecycle-viewmodel-compose` cùng phiên bản Lifecycle. Navigation 3 xem skill `navigation-3`.

## Lấy từ BaseCompose
- Màu thô và tên theo vai trò tách riêng; màn hình chỉ gọi tên theo vai trò.
- Một annotation multi-preview dùng chung. Ở đây gồm: sáng, tối, cỡ chữ 1.5, khung 360×800.
- Mọi phiên bản nằm trong version catalog, Compose đi qua BOM.
- Lúc splash, việc chờ mạng luôn có giới hạn thời gian để user không kẹt.
- Giá trị Remote Config có khóa khai báo kiểu, kèm mặc định, đọc hỏng thì về mặc định. Dùng khi có spec kiếm tiền.

## Không lấy từ BaseCompose
| Cách cũ | Ở đây |
|---|---|
| Mỗi màn một `Activity` | Một `MainActivity`, điều hướng bằng Navigation 3 |
| `BaseActivity` ẩn thanh hệ thống | `enableEdgeToEdge()`, thanh hệ thống vẫn hiện |
| `SharePreference` + Gson | DataStore |
| SDP/SSP | `dp`, `sp` |
| `Modifier.composed {}` | `Modifier.Node` hoặc hàm modifier thường |
| Màn chọn ngôn ngữ, Feature 1/2, onboarding nhiều trang | Không có trong spec |
| SDK ads và repo Maven nội bộ công ty | **Cấm.** Cần mật khẩu nên máy khác không build được, và chạy trên GMA đời cũ |
