# Bài học

Harness tự ghi sau mỗi task đạt, rồi đưa vào prompt của mọi phiên sau. Agent không sửa được file này. Dòng nào sai hoặc hết đúng thì người dùng xóa.

- Gọi `enableEdgeToEdge` -> đặt lại `window.isNavigationBarContrastEnforced = false` ngay sau đó (hàm này có thể bật lại, khi đó máy dùng 3 nút sẽ phủ nền trắng sau thanh điều hướng) [task 6]
- Test có `TodayTicker` hoặc `HomeViewModel` -> dùng `runCurrent()`, không dùng `advanceUntilIdle()` (ticker lặp vô hạn nên test treo) [task 7]
- Test Robolectric mở `MainActivity` -> khởi động Koin với repository giả trong `FakeRepositories.kt`, đừng mở Room thật (luồng nền làm hỏng các lớp test chạy sau) [task 7]
- Mỗi `ModalBottomSheet` -> tắt `isNavigationBarContrastEnforced` trên cửa sổ riêng của sheet, lấy qua `DialogWindowProvider` (cờ của `MainActivity` không áp dụng cho sheet, theme tối sẽ có dải tối sau 3 nút) [task 9]
- Test Robolectric gọi `Paint.hasGlyph` hoặc cần font thật -> thêm `@GraphicsMode(GraphicsMode.Mode.NATIVE)` (chế độ mặc định luôn trả `false`) [task 19]
- Test Compose v2 gọi `onBackPressed()` ngay sau `performClick()` -> assert hoặc `waitForIdle()` trước (`BackHandler` chưa kịp đăng ký nên back đóng cả sheet) [task 19]
- Cần biết máy có vẽ được emoji không -> đừng chỉ dựa vào `Paint.hasGlyph`, thử thêm emoji mới như 🫠 trên máy thật (ô nhập Compose vẽ được 🫠 mà kiểm tra bằng `hasGlyph` vẫn từ chối) [task 19]
- Cần gọi `androidx.emoji2.EmojiCompat` -> không import được nếu chưa khai trong Gradle, dùng API Compose như `EmojiSupportMatch` (compile báo `Unresolved reference 'emoji2'`) [task 19]
- Màn có ô nhập và mở `ModalBottomSheet` -> thử mở sheet khi bàn phím đang hiện, rồi đổi nội dung trong sheet (sheet từng mở sai chỗ rồi thành vô hình mà vẫn che màn; đóng bàn phím trước thì không thấy lỗi) [task 19]
- Lỗi trên máy do bàn phím hoặc `ModalBottomSheet` trượt mà test có Compose rule vẫn xanh -> viết bằng `ActivityScenario` + `uiAutomation`, chạm bằng `input tap` (Compose rule thay đồng hồ của app) [task 19]
- Chữ có số ít/số nhiều -> dùng 2 string thường, không dùng `<plurals>` (`<plurals>` chọn dạng theo ngôn ngữ máy, máy tiếng Việt sẽ ra "1 freezes"; suy từ cách Android hoạt động, chưa chạy thử) [task 8]
- Unit test Robolectric cần bấm back để đóng sheet -> dùng `ShadowDialog.getLatestDialog().onBackPressed()` trong `runOnUiThread` (Espresso không có trong classpath của unit test, compile báo lỗi) [task 8]
- Test Robolectric cần ảnh render để xem màn -> lấy `LocalView.current` rồi `view.draw(Canvas(bitmap))` với `GraphicsMode.NATIVE`, đừng dùng `captureToImage()` (báo `ComposeTimeoutException`) [task 11]
- Dùng component Material 3 có sẵn bóng như `Snackbar` -> tự tắt bóng rồi xem trên máy ở theme sáng (DESIGN cấm bóng trừ nút +, theme tối gần như không thấy) [task 12]
- Test mở `MainActivity` và cần vào Home -> Robolectric khai thêm `FakeOnboardingRepository()` trong Koin, test trên máy gọi `OnboardingRepository.setDone()` trong `@BeforeClass` (app mới cài mở onboarding trước Home) [task 13]
- Đổi màu hoặc theme lúc khởi động app -> khai cả `values` và `values-night`, không chỉ `-v31`, rồi xem trên máy Android 11 trở xuống (`windowSplashScreenBackground` chỉ có từ API 31, máy cũ hiện nền cửa sổ mặc định) [task 13]
- Test Robolectric cần kiểm tra lúc splash còn hiện -> cho `OnboardingRepository` giả có `isDone` chưa phát giá trị, phát `true` khi muốn sang Home (splash chỉ chạy tiếp khi có giá trị) [task 13]
- Cần chụp splash bằng `phone.py` -> chạy `restart` ở nền, `wait 3.6` rồi `shot` vài lần liên tiếp (`restart` chờ xong mới trả về nên chụp sau đó luôn lỡ splash) [task 13]
- Test Robolectric mở `MainActivity` và vào Home -> khai thêm `single<HomeNoticeRepository> { FakeHomeNoticeRepository() }` trong Koin (thiếu thì `HomeViewModel` dùng DataStore thật) [task 14]
- Cần ảnh render của `ModalBottomSheet` trong Robolectric -> vẽ `ShadowDialog.getLatestDialog().window!!.decorView` (sheet có cửa sổ riêng, `LocalView` của màn không chứa nó) [task 14]
