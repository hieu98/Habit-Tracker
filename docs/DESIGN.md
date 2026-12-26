# Thiết kế: thông số để code giao diện

Trích từ Figma: https://www.figma.com/design/9hyoCj4HM7PTwynRMtbj4t (trang Screens). Agent không cần mở Figma, mọi số cần dùng nằm ở đây. Khung thiết kế 360×800, 1 px trong Figma = 1 dp. `Onward` là tên tạm của app.

Thứ tự ưu tiên: `docs/SPEC.md` quyết định app làm gì, file này quyết định trông thế nào.

## 1. Màu

App chỉ có theme sáng. Cột Tối trong bảng là dữ liệu cũ, không dùng.

Khai báo trong `core/theme`, đọc qua `MaterialTheme` hoặc một `CompositionLocal` riêng cho màu ngoài Material. Màn hình không viết mã màu cứng.

| Tên | Sáng | Tối | Dùng cho |
|---|---|---|---|
| brand | FFCF33 | FFCF33 | ngày đã làm, nút check đã bật, thanh tiến độ, splash |
| onBrand | 15172B | 15172B | chữ và icon trên brand |
| bg | F4F5F8 | 101120 | nền màn hình |
| surface | FFFFFF | 1B1D31 | thẻ, dòng habit, sheet |
| surface2 | E9EBF1 | 282B43 | ngày tương lai, nền thanh tiến độ |
| ink | 15172B | F5F6FB | chữ chính |
| ink2 | 4F536B | B3B7CC | chữ phụ |
| ink3 | 6A6E85 | 9095AE | gợi ý, icon chưa chọn |
| line | DDE0E8 | 30344E | viền |
| cta | 15172B | FFCF33 | nút chính, nút +, lựa chọn đang bật |
| onCta | FFFFFF | 15172B | chữ và icon trên cta |
| ice | 6EC8F2 | 6EC8F2 | hạt freeze |
| iceSoft | DDF2FC | 17384A | chip freeze, banner freeze |
| onIce | 0B4A68 | BDE8FC | chữ trên iceSoft |
| travel | 8E7CF0 | 8E7CF0 | hạt travel |
| travelSoft | E8E4FD | 2E2A55 | nền travel |
| onTravel | 3D2E9E | D3CBFF | chữ trên travelSoft |
| danger | B3261E | FF8A80 | xóa |

8 màu habit, theo đúng thứ tự `colorIndex` 0–7 (giống nhau ở sáng và tối):
`blue 5B8DEF, teal 2FB7C4, green 3DBE8B, lime 9CCB3B, orange FF9F45, coral FF7A66, pink F277B0, violet 9A7BF2`

Nền ô emoji = màu habit pha lên nền thẻ: 24% trên FFFFFF khi sáng, 34% trên 1B1D31 khi tối. Pha ra màu đặc, không dùng alpha.
Chữ và icon đặt trên màu habit dùng onBrand.

## 2. Chữ

Font Figtree, file có sẵn ở `res/font/figtree_{medium,semibold,bold,extrabold,black}.ttf`. Bộ ký tự là Latin; tên habit có ký tự khác thì hệ thống tự thay font.

| Tên | Kiểu | Cỡ/dòng (sp) | Dùng cho |
|---|---|---|---|
| Number/Hero | Black | 96/92 | số streak ở màn 05, 20 |
| Number/Large | Black | 40/44 | số streak ở Home, ô thống kê |
| Heading/1 | ExtraBold | 28/34 | tiêu đề màn |
| Heading/2 | ExtraBold | 22/28 | tiêu đề sheet, dialog, tên habit ở chi tiết |
| Title | Bold | 17/22 | tên habit, chữ nút, tiêu đề thanh trên |
| Body | Medium | 15/22 | mô tả |
| Label | SemiBold | 13/18 | chữ phụ, chip, tên nhóm |
| Caption | SemiBold | 12/16 | thứ trong tuần, nhãn ô thống kê |

## 3. Kích thước

- Lề ngang màn hình 20. Khoảng cách: giữa các khối 16, giữa các dòng cùng nhóm 8.
- Bo góc: thẻ 20, nút check và ô emoji 16, sheet 28 (chỉ 2 góc trên), dialog 28.
- Vùng chạm tối thiểu 48×48. Icon 24, nét 2.25, kiểu Lucide (tròn đầu nét). Dùng icon Material Symbols Rounded tương đương cũng được, nhưng cả app chỉ một bộ.
- Không đổ bóng, trừ nút + (y 6, mờ 16, đen 25%).

## 4. Thành phần dùng lại

| Thành phần | Thông số |
|---|---|
| `DayBead` | Tròn 36. Done: brand + dấu check. Today chưa làm: surface, viền ink 2.5. Freeze: ice + bông tuyết. Travel: travel + máy bay. Missed: surface, viền line 2, dấu trừ. Future: surface2, không icon |
| `StreakThread` | 7 `DayBead` nối bằng thanh cao 5, chữ thứ ở trên (hôm nay màu ink, còn lại ink2). Thanh tô màu khi cả 2 đầu là Done/Freeze/Travel: màu theo hạt bên phải (brand, ice, travel). Còn lại surface2 |
| `CheckButton` | 48×48, bo 16. Chưa làm: surface, viền line 2, check màu ink3. Đã làm: nền brand, check màu onBrand |
| `HabitRow` | surface, bo 20, đệm 12, cách 12. Ô emoji 48 (emoji 28) · tên Title + phụ Label · `CheckButton`. Tên tối đa 2 dòng |
| Nút lớn | Cao 56, bo 28, rộng hết khung. Primary: cta. Brand: brand. Secondary và Danger: surface, viền line 2. Nút chữ: cao 48, chữ ink2 |
| Chip | Cao 40, bo 20, đệm ngang 16. Đang chọn: cta/onCta. Thường: surface, viền line 1.5 |
| Ô thống kê | surface, bo 20, đệm 14/12. Số Number/Large, nhãn Caption |
| Switch | 52×32, bật: nền brand, núm onBrand; tắt: nền line, núm surface |
| Bottom sheet | surface, tay cầm 40×4 màu line, đệm 20, lớp phủ sau đậm 60% |

`DayBead` và `StreakThread` là nét riêng của app: một ngày lỡ thì dây vẫn liền nhờ hạt freeze. Dùng đúng một bản ở mọi màn.
Mỗi hạt có `contentDescription` dạng `Monday, saved by a freeze`. Không chỉ phân biệt bằng màu.

## 5. Các màn

| # | Màn | Bố cục từ trên xuống |
|---|---|---|
| 01 | Splash | Nền brand. 4 hạt nối nhau (hạt 3 là freeze), tên app, `Miss a day. Keep your streak.`, thanh tải. Dưới cùng, cách mép an toàn 24: `An ad may show after this screen`, Caption, onBrand, căn giữa, chỉ khi lần mở này có thể có quảng cáo. Có native thì dòng này nằm ngay trên native, theo SPEC-MONETIZATION mục 3.11 |
| 02 | Goal | 3 vạch tiến độ + Skip. `Pick your main goal`. 4 thẻ cao 92 nền màu nhạt, emoji 44, chữ Heading/2; thẻ chọn viền ink 2.5 và dấu check. `Continue` |
| 03 | Pick habits | `Start with one tiny habit`. 3 thẻ: ô emoji, tên, thời lượng, vòng chọn. `Start with 1 habit` (số đổi theo lựa chọn) |
| 04 | First check-in | `Do it right now`. Ô emoji 184, bo 56. Tên habit, `Day 1`. `I did it` (Brand), `I'll do it later` |
| 05 | Streak started | Hạt done 96, số 1 cỡ Hero, `Your streak has started`, `StreakThread`, ghi chú freeze nền iceSoft. `See my habits` |
| 06 | Home | Ngày (`Wed, Jan 6`) + bánh răng. Thẻ streak: số, `day streak`, chip freeze, `StreakThread`. `2 of 4 done` + thanh tiến độ cao 8. Nhóm theo buổi có icon. Nút + 60×60 bo 20, góc dưới phải |
| 07 | Home trống | 3 ô tròn emoji nối nhau, `What's one thing you'd do daily?`. `Add your first habit`, `Browse ideas` |
| 08 | Xong hết | Sheet: 4 ô emoji, `That's all 4 for today`, `12 days and counting. See you tomorrow.`, `StreakThread`. `Share my streak`, `Close` |
| 09 | Freeze đã dùng | Home + banner iceSoft: `A freeze saved your 10-day streak`, `You missed Monday. 1 freeze left.`, nút X |
| 10 | Mất streak | Home + banner brand: `Fresh start. Your best: 12 days`, `One check-in gets you going again.`. Dòng habit ghi `Best: 12 days` |
| 11 | Ý tưởng | X + `Add a habit`. `Write your own` viền ink. 4 chip. Dòng mẫu có dấu + |
| 12 | Tạo habit | Ô emoji 96 + `Change emoji`. Ô tên cao 60 có đếm `22/40`. 8 chấm màu 36. 4 ô buổi cao 76. Dòng nhắc giờ có switch. `Save habit` |
| 13 | Bỏ thay đổi | Dialog `Leave without saving?`: `Keep editing` (Primary), `Discard changes` |
| 14 | Chi tiết | Back, bút chì, ⋮. Ô emoji 64 + tên + giờ. 3 ô: `Streak now`, `Best streak`, `Last 30 days`. Lịch tháng: ngày đã làm là chấm 36 màu habit, ngày được freeze cứu là chấm 36 nền iceSoft chữ onIce, ngày được travel cứu nền travelSoft chữ onTravel, ngày lỡ surface2 |
| 15 | Xóa | Dialog `Delete this habit?`: `Delete habit` (Danger), `Archive instead` (Primary), `Cancel` |
| 16 | Settings | Thẻ: Reminders (switch), Archived habits. Privacy policy. Phiên bản |
| 17, 29 | Lưu trữ | Dòng habit + nút `Restore`. Trống: icon hộp, `Nothing archived`, `Habits you put away will wait here.` |
| 18 | Hỏi nhắc giờ | Sheet: `Get a nudge at 8 AM?`, `Skipped once you've checked in.`. `Turn on reminders`, `Not now` |
| 19 | Thông báo | Tên habit, `11 days so far. Keep it going.`, nút `Done` |
| 20 | Chia sẻ | Ảnh 9:16 nền brand, số cỡ Hero, `StreakThread` trên nền trắng |
| 23 | Menu ⋮ | Sheet: tên habit, Edit, Archive, Delete (màu danger) |
| 24 | Sửa habit | Như 12, tiêu đề `Edit habit`, nút `Save changes` |
| 25 | Chọn emoji | Sheet, lưới 4 cột, ô 68, bo 20. Ô đầu: surface, viền line 2, icon + màu ink. Chạm + thì lưới đổi thành ô nhập cao 60 như ô tên ở màn 12, emoji cỡ 28, chữ gợi ý `Pick one from your keyboard`, nút `Use this emoji`. Sai: `Use one emoji` màu danger dưới ô |
| 28 | Nhắc bị chặn | Dòng nhắc: `Notifications are off. Open settings`, switch tắt |

Màn thêm từ `docs/SPEC-MONETIZATION.md`:

| Màn | Tên | Nội dung |
|---|---|---|
| 21 | Sheet freeze | Phần giải thích cũ, thêm nút Primary `Watch a video, get a freeze` (icon play) và nút chữ `Skip the videos with Plus`. Trạng thái tắt: surface2, chữ ink3. Nhận được: chip freeze nảy nhẹ và `+1 freeze` |
| 22 | Paywall | Toàn màn hình, nền bg. Nút X góc trái, vùng chạm 48. Hình: `StreakThread` 7 hạt có 1 hạt freeze trên thẻ brand bo 28, đệm 24. Heading/1 theo chỗ mở, xem spec mục 5.2. 3 dòng quyền lợi, icon 24 trong ô 40 bo 12 iceSoft: `No ads`, `Unlimited habits`, `Add freezes without videos`. Thẻ gói: surface, bo 20, viền line 2; đang chọn viền ink 2.5 và dấu check; tên Title, giá Title bên phải, dòng phụ Label ink2; nhãn giảm giá (tính từ giá, ví dụ `Save 49%`) nền brand chữ onBrand. Nút Brand dưới cùng: `Try 7 days free` (gói có dùng thử) hoặc `Continue`. Dưới nút là điều kiện gia hạn, Caption ink2, rồi `Restore purchase` và `Privacy policy`. Màn thấp hoặc chữ lớn thì cuộn, nút mua luôn thấy |
| 30 | Mua giả lập | `AppDialog` tiêu đề `Test purchase`, dòng `This is a demo. You won't be charged.`, tên gói và giá. `Buy` (Primary), `Simulate an error` (Secondary), `Cancel` (nút chữ) |
| 31 | Test tools | Danh sách thẻ như Settings. Không cần đẹp, cần đọc được |
| 32 | Mất mạng | `AppDialog` không đóng được, icon wifi-off 28 trong ô 56 bo 16 iceSoft, tiêu đề `You're offline`, dòng `Connect to the internet to keep going. Your habits are safe on this phone.` `Try again` (Primary), `Open settings` (Secondary) |
| 33 | Chờ quảng cáo | Phủ kín màn, nền bg, giữa màn là vòng tải ink 32 và `Loading your video…` Body ink2. Không có nút |

Settings (16) thêm thẻ đầu tiên: `Get Plus` nền brand, icon sao, dòng phụ `No ads, unlimited habits`. Có Plus thì ghi `You have Plus`, nền surface.

## 6. Chuyển động

- Check-in: nút đổi màu và nảy nhẹ (0.9 → 1), rung `HapticFeedbackType.Confirm`, hạt hôm nay và thanh tiến độ chạy theo. Dưới 300 ms, không chặn thao tác tiếp theo.
- Màn 05 là chỗ duy nhất được làm hiệu ứng lớn.
- Tắt animation trong hệ thống thì bỏ phần nảy.
