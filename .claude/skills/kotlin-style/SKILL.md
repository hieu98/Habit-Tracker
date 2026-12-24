---
name: kotlin-style
description: Cách viết Kotlin trong app Habit Tracker này. Dùng khi viết hoặc sửa bất kỳ file .kt nào, nhất là model, null-safety, sealed type, extension function, collection và java.time.
---
# Kotlin trong dự án này

Theo Kotlin coding conventions chính thức. Dưới đây chỉ ghi chỗ dễ sai.

## Model
- `data class` với `val`. Không `var`, không lộ `MutableList` ra ngoài.
- Tập trạng thái cố định dùng `sealed interface` hoặc `enum`. `when` phải xét hết nhánh, không thêm `else` để cho qua.
- Hai tham số cùng kiểu đứng cạnh nhau thì gọi bằng tên: `CheckIn(habitId = ..., localDate = ...)`.

## Null
- Không dùng `!!`. Null là hợp lệ thì khai `?` và xử lý, không hợp lệ thì `requireNotNull(x) { "lý do" }`.
- Không trả null để báo lỗi.

## Hàm
- Hàm ngắn, một việc. Lồng quá 3 cấp thì trả về sớm hoặc tách hàm.
- Extension function đặt cạnh nơi dùng, để `private` nếu chỉ một file dùng. Không tạo `Utils.kt`.
- Chỉ dùng scope function khi dễ đọc hơn. Không lồng `let` trong `let`.

## Collection
- Ưu tiên `map`, `filter`, `groupBy`, `associateBy`. Dùng vòng lặp khi có trạng thái chạy qua từng phần tử, như lúc tính streak.
- Không gọi `sorted` hoặc `filter` nặng trong thân Composable.

## java.time
- Ngày của user là `LocalDate`, thời điểm là `Instant`, giờ nhắc là `LocalTime`. Không dùng `Date`, `Calendar`, `Long` trần.
- Khoảng cách ngày: `ChronoUnit.DAYS.between(a, b)`. Không lấy số giờ chia 24, vì ngày đổi giờ mùa hè có 23 hoặc 25 giờ.
- Offset lấy theo thời điểm: `zone.rules.getOffset(instant)`.

## Comment
Chỉ ghi lý do mà code không tự nói được, ví dụ vì sao ngưỡng đổi múi giờ là 6 tiếng. Không diễn giải lại code.
