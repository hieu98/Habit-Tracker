---
name: project-base
description: Hiện trạng project HabitTracker và quy ước lấy từ các project cũ của chủ dự án (BaseCompose, HabitTracker). Dùng khi đụng Gradle, version catalog, theme, preview, Application, MainActivity, manifest, hoặc khi phân vân có nên chép cách làm từ project cũ.
---
# Nền của project

## Hiện trạng
- Package gốc `com.hdt.habittracker`, một module `app`.
- AGP 9.5.3, Gradle 9.6.0, KSP 2.3.15, Room 2.8.5, Koin 4.2.2, Lifecycle 2.11.1, coroutines 1.11.0.
- AGP 9 có Kotlin tích hợp: **không** thêm plugin `org.jetbrains.kotlin.android`. Chỉ thêm `org.jetbrains.kotlin.plugin.compose` và `...plugin.serialization` khi cần.
- AGP đang dùng Kotlin 2.2.10, nên `kotlin.plugin.compose` và các plugin Kotlin khác cũng là `2.2.10`. Nâng AGP thì xem lại bằng `./gradlew buildEnvironment`.
- `compileSdk { version = release(37) }`, `targetSdk 37`. Giữ khối `optimization { }` trong `release`, đó là cú pháp mới của AGP 9.
- Configuration cache đang bật. Không viết task Gradle đọc file lúc cấu hình.
- Không thêm product flavor. Harness gọi `testDebugUnitTest`, `lintDebug`, `assembleDebug`; có flavor thì các tên này đổi.
- Giữ `ExampleUnitTest`: xóa đi thì harness báo giảm số test.

## Lấy từ BaseCompose
- Màu thô và tên theo vai trò tách riêng; màn hình chỉ gọi tên theo vai trò.
- Một annotation multi-preview dùng chung. Ở đây gồm: sáng, tối, cỡ chữ 1.5, khung 360×800.
- Mọi phiên bản nằm trong version catalog, Compose đi qua BOM.
- Lúc splash, việc chờ mạng luôn có giới hạn thời gian để user không kẹt.
- Giá trị Remote Config có khóa khai báo kiểu, kèm mặc định, đọc hỏng thì về mặc định. Dùng khi có spec kiếm tiền.

## Không lấy từ BaseCompose
| Cách cũ | Ở đây |
|---|---|
| Mỗi màn một `Activity` | Một `MainActivity`, điều hướng bằng `Screen` trong `MainActivity.kt`. Chuyển sang Navigation 3 khi có màn mở được từ hai nơi |
| `BaseActivity` ẩn thanh hệ thống | `enableEdgeToEdge()`, thanh hệ thống vẫn hiện |
| `SharePreference` + Gson | DataStore |
| SDP/SSP | `dp`, `sp` |
| `Modifier.composed {}` | `Modifier.Node` hoặc hàm modifier thường |
| Màn chọn ngôn ngữ, Feature 1/2, onboarding nhiều trang | Không có trong spec |
| SDK ads và repo Maven nội bộ công ty | **Cấm.** Cần mật khẩu nên máy khác không build được, và chạy trên GMA đời cũ |
