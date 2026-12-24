# Bài học

Harness tự ghi sau mỗi task đạt, rồi đưa vào prompt của mọi phiên sau. Agent không sửa được file này. Dòng nào sai hoặc hết đúng thì người dùng xóa.

- Gọi `enableEdgeToEdge` -> đặt lại `window.isNavigationBarContrastEnforced = false` ngay sau đó (hàm này có thể bật lại, khi đó máy dùng 3 nút sẽ phủ nền trắng sau thanh điều hướng) [task 6]
- Test có `TodayTicker` hoặc `HomeViewModel` -> dùng `runCurrent()`, không dùng `advanceUntilIdle()` (ticker lặp vô hạn nên test treo) [task 7]
- Test Robolectric mở `MainActivity` -> khởi động Koin với repository giả trong `FakeRepositories.kt`, đừng mở Room thật (luồng nền làm hỏng các lớp test chạy sau) [task 7]
- Mỗi `ModalBottomSheet` -> tắt `isNavigationBarContrastEnforced` trên cửa sổ riêng của sheet, lấy qua `DialogWindowProvider` (cờ của `MainActivity` không áp dụng cho sheet, theme tối sẽ có dải tối sau 3 nút) [task 9]
