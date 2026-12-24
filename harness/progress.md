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
