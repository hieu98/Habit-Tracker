# Habit Tracker: spec chức năng v1

Phạm vi: chỉ chức năng. Ads, paywall, Remote Config và analytics nằm ở `docs/SPEC-MONETIZATION.md`.
Người dùng: 18–30 tuổi, thị trường Mỹ. Toàn bộ chữ trong app là tiếng Anh.

## 1. Mục tiêu

- Vòng chính: tạo habit → check-in mỗi ngày → thấy streak tăng → hôm sau quay lại.
- Từ lúc mở app lần đầu đến check-in đầu tiên: dưới 1 phút.
- Check-in mất đúng 1 chạm, không chờ mạng.
- Streak đúng theo múi giờ, kể cả khi user bay sang nước khác.

**Không làm ở v1:** đăng nhập, cloud sync, bạn bè, AI, nuôi pet, habit đếm số lượng, lịch theo thứ hoặc theo tuần, check-in bù ngày cũ.

## 2. Các màn

### 2.1 Onboarding (chỉ lần đầu)
1. **Goal:** chọn 1 trong `Get healthier`, `Focus better`, `Sleep better`, `Stress less`.
2. **Pick habits:** 3 habit gợi ý theo goal, chọn sẵn cái đầu, phải chọn ít nhất 1.
3. **First check-in:** check-in ngay habit đầu tiên, có hiệu ứng streak lên 1.

- Có nút Skip ở bước 1 và 2. Skip thì vào Home trống.
- Thoát giữa chừng thì lần sau làm lại từ đầu. Habit chỉ được lưu khi xong bước 2.

| Goal | Habit gợi ý |
|---|---|
| Get healthier | Drink a glass of water · Stretch for 2 minutes · Take a short walk |
| Focus better | Plan top 3 tasks · Read 2 pages · Phone away for 10 minutes |
| Sleep better | No screens before bed · Dim the lights · Write down tomorrow's plan |
| Stress less | 5 deep breaths · Write one good thing · Step outside |

### 2.2 Home
- Trên: streak chung, số freeze còn lại, 7 chấm của tuần (done / freeze / travel / missed / future).
- Ngày trước khi user bắt đầu (trước cả ngày tạo habit đầu tiên lẫn check-in đầu tiên) không phải là missed: chấm để trống như future, nhãn đọc màn hình là chưa bắt đầu. Áp dụng cho mọi `StreakThread` của tuần, gồm cả màn 08. User mới không được thấy dấu trừ nào.
- Dưới: habit hôm nay chia nhóm `Morning`, `Afternoon`, `Evening`, `Anytime`. Ẩn nhóm trống.
- Mỗi dòng: emoji, tên, streak riêng, nút check. Chạm nút để check-in, chạm lại để hủy. Chạm dòng để mở chi tiết.
- Check-in có rung nhẹ và animation. Nút check không bao giờ mở chi tiết, kể cả khi habit đã done.
- Chạm số freeze: hiện giải thích freeze. Nút xem video theo `docs/SPEC-MONETIZATION.md` mục 3.6.
- Banner có nút X. Đóng rồi thì không hiện lại cho lần đó.

| Trạng thái | Hiển thị |
|---|---|
| Chưa có habit | Hình minh họa và nút `Add your first habit` |
| Làm dở | Danh sách và tiến độ `2 of 4 done` |
| Xong hết | Màn chúc mừng nhỏ, một lần mỗi ngày |
| Freeze vừa được dùng | Banner `A freeze saved your 12-day streak`, một lần cho mỗi ngày được cứu |
| Streak vừa mất | `Fresh start. Your best: 12 days`, không dùng lời trách |

### 2.3 Tạo / sửa habit
- Chọn mẫu hoặc tự nhập: tên, emoji, màu (8 màu), buổi trong ngày, giờ nhắc (không bắt buộc).
- Tên: bỏ khoảng trắng đầu và cuối, từ 1 đến 40 ký tự. Cho phép trùng tên.
- Màn chọn mẫu có 4 tab `Health`, `Focus`, `Sleep`, `Calm`, ứng với 4 goal ở 2.1, và dòng `Write your own` ở trên cùng. Mở từ Home thì mặc định tab `Health`.
- Chọn emoji: chạm emoji lớn, mở bảng chọn từ dưới lên. Chọn xong tự đóng.
- Ô đầu bảng là `+`: mở ô nhập để user lấy emoji bất kỳ từ bàn phím. Nhận đúng 1 emoji mà máy vẽ được; emoji ghép, cờ và emoji có màu da tính là 1. Chữ, số, ký hiệu thường, để trống hoặc nhiều emoji thì hiện lỗi và không nhận.
- Habit đang dùng emoji ngoài danh sách gợi ý thì emoji đó hiện ngay sau ô `+`, ở trạng thái đang chọn. Không lưu danh sách emoji riêng của user.
- Chọn giờ nhắc: chạm dòng giờ, mở time picker của Material 3 theo định dạng 12/24 giờ của máy. Mặc định 8:00 AM.
- Sửa habit dùng chung form nhưng tiêu đề là `Edit habit`, nút là `Save changes`. Lưu xong về chi tiết. Tạo mới xong thì về Home.
- Có thay đổi chưa lưu mà bấm back (nút trên màn hoặc back của máy) thì hỏi trước. Chưa đổi gì thì thoát luôn.

### 2.4 Chi tiết habit
- Streak hiện tại, streak dài nhất, tỷ lệ hoàn thành 30 ngày, lịch tháng vuốt qua lại.
- Tỷ lệ = số ngày đã làm / min(30, số ngày từ lúc tạo). Chưa làm hôm nay thì không tính hôm nay vào mẫu số. Mẫu số bằng 0 thì hiện `–`.
- Nút ⋮ mở menu `Edit`, `Archive`, `Delete`. Nút bút chì là lối tắt của Edit.
- Archive làm ngay, về Home và hiện snackbar có `Undo`. Delete hỏi lại, trong hộp thoại có thêm `Archive instead`.
- Lịch: vuốt hoặc bấm mũi tên để đổi tháng. Không đi quá tháng hiện tại và tháng tạo habit.
- Lịch phân biệt 3 loại ngày: đã làm, được freeze hoặc travel cứu, và lỡ. Ngày chỉ tính là được cứu khi habit này đã được tạo, không check-in ngày đó, và ngày đó nằm trong `coveredDays`.

### 2.5 Settings
- Bật/tắt toàn bộ nhắc nhở, danh sách habit đã lưu trữ (có nút khôi phục).
- App chỉ có theme sáng, máy bật dark mode thì app vẫn sáng. Không có mục chọn theme.
- Nhắc nhở đang tắt ở Settings thì form habit vẫn cho đặt giờ, kèm dòng `Reminders are off in Settings` dưới giờ nhắc. Android đang chặn thông báo thì Settings hiện dòng `Notifications are off. Open settings` như ở mục 5, quay lại mà đã cho phép thì tự cập nhật.
- Chưa có habit lưu trữ thì hiện `Nothing archived` và một dòng giải thích.
- `Privacy policy` mở trình duyệt. `Get Plus` theo `docs/SPEC-MONETIZATION.md` mục 5.

### 2.6 Điều hướng
Thiết kế: https://www.figma.com/design/9hyoCj4HM7PTwynRMtbj4t (trang Screens). Số màn khớp với Figma. Số từ 23 trở đi có sau khi chạy plugin bổ sung.

| Từ | Thao tác | Đến |
|---|---|---|
| 01 Splash | Theo `docs/SPEC-MONETIZATION.md` mục 3.5 | 02, hoặc 06 nếu đã xong onboarding |
| 02, 03 | Chọn thẻ | Đổi lựa chọn tại chỗ |
| 02, 03 | Skip | 07 |
| 02 → 03 → 04 → 05 | Nút chính | Màn kế tiếp, 05 về 06 |
| 04 | I'll do it later | 06 |
| 06 | Nút check | Tại chỗ. Habit cuối cùng của ngày thì mở 08 |
| 06 | Dòng habit | 14 |
| 06 | + / bánh răng / số freeze | 11 / 16 / 21 |
| 07 | Add your first habit, Browse ideas | 11 |
| 08 | Share / Close | 20 / 06 |
| 11 | Mẫu, hoặc Write your own | 12 (điền sẵn nếu là mẫu) |
| 12 | Emoji / giờ nhắc | 25 / 26 |
| 12 | Bật nhắc lần đầu | 18, rồi 27 (hộp thoại Android) |
| 27 | Từ chối | 28: toggle tắt và dòng `Open settings` |
| 12, 24 | Back khi có thay đổi | 13 |
| 12 / 24 | Lưu | 06 / 14 |
| 14 | Bút chì / ⋮ | 24 / 23 |
| 23 | Edit / Archive / Delete | 24 / 06 / 15 |
| 16 | Archived habits | 17, trống thì 29 |
| 19 Thông báo | Chạm | 06 |
| 19 Thông báo | Done | Check-in, gỡ thông báo, không mở app |
| 20 | Share | Bảng chia sẻ của Android |

Back của máy luôn về màn trước. Ở 02 và 06 thì thoát app. Từ 04 trở đi không quay lại onboarding được. Mở app từ thông báo thì back từ 06 cũng thoát app.

## 3. Luật streak

### 3.1 Khái niệm
- **Ngày của user:** `LocalDate` theo múi giờ của máy lúc check-in. Lưu luôn, không bao giờ tính lại.
- **Streak chung:** ngày nào có ít nhất 1 check-in là được tính.
- **Streak từng habit:** số ngày làm habit đó, nối qua các ngày freeze hoặc travel.
- Hôm nay chưa check-in thì streak vẫn giữ, chỉ mất khi hết ngày.
- Mọi con số streak và freeze được **tính lại từ danh sách check-in**. Không lưu số streak, không cần bảng freeze.

### 3.2 Freeze
- Bắt đầu với 1. Mỗi khi streak chung chạm bội số của 7 thì thêm 1. Tối đa 2.
- Chỉ dùng cho ngày **không có check-in nào**. Đủ freeze cho mọi ngày bị lỡ thì trừ và giữ streak.
- Không đủ thì streak về 0 và **không trừ** freeze.
- Ngày freeze không cộng thêm vào streak.
- Có làm habit A nhưng lỡ habit B: streak chung giữ, streak của B mất, không dùng freeze.

### 3.3 Đổi múi giờ
- **Bay sang tây** (ngày lặp lại): hôm nay có thể nhỏ hơn ngày check-in cuối. Coi như không lỡ ngày nào.
- **Bay sang đông** (mất ngày): so múi giờ của hai lần check-in liền nhau, hoặc của lần cuối với hiện tại. Nếu lệch về phía đông từ 6 giờ trở lên thì tha đúng 1 ngày bị hụt, đánh dấu `TRAVEL`, không tốn freeze.
- So bằng offset thực tế tại thời điểm đó, nên đổi giờ mùa hè (1 giờ) không được tha nhầm.
- Ngưỡng 6 giờ là lựa chọn sản phẩm: bay nội địa Mỹ lệch tối đa vài giờ, user vẫn còn gần trọn ngày để check-in.

### 3.4 Thuật toán

```
missing(a, b):                       # a, b là hai ngày active liền nhau
  dates = các ngày nằm giữa a và b
  shift = offset(b.zone lúc bắt đầu ngày b) - offset(a.zone lúc check-in a)
  nếu dates không rỗng và shift >= 6h:
      travel = [dates[0]], missed = dates[1:]
  ngược lại:
      travel = [], missed = dates

streak = 0, freeze = 1, covered = {}
duyệt từng ngày active d theo thứ tự tăng:
  nếu có ngày trước p: bridge(p, d)
  streak += 1; best = max(best, streak)
  nếu streak % 7 == 0: freeze = min(2, freeze + 1)
cuối cùng, nếu today > ngày active cuối: bridge(ngày cuối, today)

bridge(p, d):
  (travel, missed) = missing(p, d)
  nếu missed.size <= freeze:
      freeze -= missed.size; covered += travel + missed
  ngược lại: streak = 0
```

Một ngày có nhiều check-in thì lấy lần muộn nhất khi nó là `a`, lần sớm nhất khi nó là `b`.

### 3.5 Unit test bắt buộc

Đã chạy thử bằng bản nháp Python. Bản Kotlin phải ra cùng kết quả. Các ca dùng giờ New York nếu không ghi khác.

| # | Tình huống | Streak | Freeze |
|---|---|---|---|
| 1 | Chưa có check-in | 0 | 1 |
| 2 | Làm 1–3/12, xem tối 3/12 | 3 | 1 |
| 3 | Làm 1–3/12, xem 23:59 ngày 4/12 | 3 | 1 |
| 4 | Làm 1–3/12, xem 00:01 ngày 5/12 | 3 | 0 |
| 5 | Làm 1–3/12, xem 00:01 ngày 6/12 | 0 | 1 |
| 6 | Như ca 4, rồi check-in ngày 5/12 | 4 | 0 |
| 7 | Làm 7 ngày liền | 7 | 2 |
| 8 | Làm 14 ngày liền | 14 | 2 |
| 9 | Làm 14 ngày, lỡ 2 ngày | 14 | 0 |
| 10 | Làm 21–23/12 lúc 23:00 ở LA, đến Tokyo 04:00 ngày 25/12 | 3 | 1 |
| 11 | Như ca 10, xem 23:59 ngày 25/12 ở Tokyo | 3 | 1 |
| 12 | Như ca 10, xem 00:01 ngày 26/12 ở Tokyo | 3 | 0 |
| 13 | Làm 22–24/12 ở Tokyo, về LA lúc 12:00 ngày 23/12 | 3 | 1 |
| 14 | Làm 5–7/3/2026, lỡ 8/3 (đổi giờ mùa hè), xem 9/3 | 3 | 0 |
| 15 | Làm 31/10 và 1/11/2026 (đổi giờ mùa đông) | 2 | 1 |
| 16 | Làm 1–3/12 ở Chicago, lỡ 4/12, xem 5/12 ở New York | 3 | 0 |
| 17 | A làm 1–4/12; B làm 1, 2, 4/12 | chung 4, A 4, B 1 | 1 |
| 18 | Check-in 23:59 và 00:01 hôm sau | 2 | 1 |
| 19 | Làm 1–3/12, nghỉ đến 8/12 mới làm lại | 1 (best 3) | 1 |
| 20 | Làm 7 ngày rồi hủy check-in ngày thứ 7 | 6 | 1 |

### 3.6 Giới hạn đã biết
- User tự chỉnh đồng hồ máy thì có thể gian lận. Chấp nhận vì không có server.
- Đi rồi về mà không check-in lần nào ở nơi đến thì app không biết có chuyến bay.

## 4. Dữ liệu

```
Habit
  id, name, emoji, colorIndex, timeOfDay, reminderTime?, sortOrder,
  createdDate: LocalDate, archivedAt: Instant?, deletedAt: Instant?

CheckIn
  id, habitId, localDate: LocalDate, zoneId: String, instant: Instant
  UNIQUE(habitId, localDate)
```

- `UNIQUE` cùng `INSERT OR IGNORE` để chạm nhanh 2 lần không tạo trùng.
- Delete là xóa mềm và giữ check-in, để streak chung không tụt. Hủy check-in thì xóa hẳn dòng đó.
- Bật/tắt nhắc nhở, cờ xong onboarding, và các ngày đã hiện banner hoặc chúc mừng: lưu DataStore.

## 5. Nhắc giờ

- Chỉ xin quyền `POST_NOTIFICATIONS` khi user bật nhắc lần đầu. Thứ tự: màn giải thích của app, rồi hộp thoại Android. Từ chối thì habit vẫn lưu, toggle tắt, và hiện `Notifications are off. Open settings`. Chạm vào thì mở trang thông báo của app trong Settings; quay lại mà đã cấp quyền thì tự cập nhật. Android 12 trở xuống không có hộp thoại này nên bỏ qua bước xin quyền.
- Dùng alarm không chính xác tuyệt đối, không xin quyền exact alarm.
- Đã check-in thì không nhắc nữa. Check-in xong thì gỡ thông báo đang hiện.
- Nút `Done` trên thông báo check-in luôn, không mở app. Nếu thông báo là của hôm qua thì chỉ mở app.
- Đặt lại lịch khi máy khởi động lại, đổi giờ hoặc đổi múi giờ. Giờ nhắc luôn theo giờ địa phương hiện tại.

## 6. Kỹ thuật

- Kotlin, Compose, MVVM, Room, DataStore, Koin. minSdk 26, package `com.hdt.habittracker`.
- Giao diện theo `docs/DESIGN.md`.
- `StreakCalculator` là Kotlin thuần, không phụ thuộc Android, nhận `Clock` và `ZoneId` từ ngoài.
- Home tính lại "hôm nay" khi app quay lại foreground, qua nửa đêm, hoặc đổi giờ/múi giờ.

## 7. Task theo commit

1. `chore: switch project to Compose` (project tạo ban đầu bằng XML + Fragment)
2. `feat: domain models`
3. `test: streak cases` rồi `feat: StreakCalculator` cho đến khi 20 ca đều qua
4. `feat: room database and repositories` và test chống check-in trùng
5. `feat: today ticker` (nửa đêm, đổi múi giờ)
6. `feat: theme and design tokens`
7. `feat: home list and check-in`
8. `feat: streak header and week dots`
9. `feat: create and edit habit` (làm trước task 8 để Home có dữ liệu xem trên máy), rồi `feat: custom habit emoji`
10. `feat: habit templates`
11. `feat: habit detail and month calendar`
12. `feat: archive, restore, delete`
13. `feat: onboarding`
14. `feat: freeze banner and all-done celebration`
15. `feat: reminders with Done action`
16. `feat: settings`, rồi `refactor: light theme only`
17. *(còn giờ)* `feat: share streak card`
18. *(còn giờ)* `feat: home screen widget`

Xong task 9 là app đã dùng được. Thiếu giờ thì bỏ 18, 17, rồi 15.

## 8. Kiểm tra trước khi nộp

- [ ] 20 unit test đều xanh.
- [ ] Đổi múi giờ trên máy thật từ Los Angeles sang Tokyo, streak không mất.
- [ ] Để app mở qua nửa đêm, Home tự sang ngày mới.
- [ ] Tắt hẳn app rồi mở lại, dữ liệu còn nguyên.
- [ ] Bấm check liên tục thật nhanh, không trùng và không crash.
- [ ] Đi hết bảng điều hướng ở mục 2.6, không nút nào bấm mà không phản ứng.
- [ ] Cỡ chữ hệ thống lớn nhất không vỡ giao diện. Máy bật dark mode thì app vẫn sáng, icon thanh hệ thống vẫn tối.
- [ ] Edge-to-edge đúng trên máy dùng 3 nút và máy dùng cử chỉ.
