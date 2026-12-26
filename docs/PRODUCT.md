# Habit Tracker: từ tìm hiểu thị trường đến bản đầu tiên

26/12/2026 · Trần Năng Hiếu

## Tóm tắt

App giúp người 18–30 tuổi ở Mỹ giữ thói quen hằng ngày bằng một chạm, và không làm mất streak oan khi họ bay sang múi giờ khác hoặc lỡ một ngày.

- **Vòng chính:** tạo habit, check-in mỗi ngày, thấy streak tăng, hôm sau quay lại.
- **Khác biệt:** freeze và ngày di chuyển được tính tự động, nên streak chỉ mất khi user thật sự bỏ.
- **Kiếm tiền:** quảng cáo cho người dùng miễn phí, gói Plus cho người muốn bỏ quảng cáo và dùng không giới hạn.
- **Vận hành:** ads, paywall, thứ tự mạng quảng cáo và gói giá đều đổi được từ Firebase, không cần phát hành lại app.

## Tìm hiểu thị trường

Thị trường đã đông, nhưng cách tính streak và cách khóa tính năng vẫn làm user bực. Đó là chỗ bản đầu tiên nhắm vào.

**Người dùng:** 18–30 tuổi ở Mỹ, đến từ quảng cáo TikTok. Họ tải theo cảm hứng, nên phải thấy kết quả trong phút đầu tiên.

Tôi xem các app cùng dòng trên store, cài lên máy thật để dùng thử, rồi mới viết danh sách chức năng.

| App | Miễn phí tới đâu | Giá | Tôi rút ra |
| --- | --- | --- | --- |
| HabitNow | 7 habit | 11,99 USD, mua một lần | Rộng rãi, nhưng bán một lần thì khó bù chi phí quảng cáo |
| Habitify | 3 habit | khoảng 29,88 USD/năm, trọn đời 59,99 USD | Mức giá năm mà thị trường đã quen |
| Habitica | gần như không giới hạn | 4,99 USD/tháng hoặc 47,99 USD/năm | Game hóa nặng, nhiều thứ phải học |
| Productive | có giới hạn | 3,99 USD một lần hoặc 23,99 USD/năm | Chia habit theo buổi trong ngày, dễ hiểu |

Giá do [loggd.life](https://loggd.life/blog/best-habit-tracker-apps-2026) kiểm tra tháng 6/2026.

**Điều user phàn nàn:** một [bài tổng hợp đánh giá 1–3 sao](https://unstar.app/blog/streaks-habitica-way-of-life-strides-habit-tracking-apps-ranked-2026) của 4 app ghi nhận mất streak khó chịu hơn cả việc lỡ một habit. Nhiều người bỏ app sau khi mất chuỗi dài. Nhắc giờ sai lúc và khóa thống kê sau paywall cũng bị chê.

**Bằng chứng cho freeze:** Duolingo cho giữ 2 Streak Freeze cùng lúc và [số người học mỗi ngày tăng 0,38%](https://blog.duolingo.com/how-duolingo-streak-builds-habit).

Các số liệu trên được kiểm tra lại ngày 26/12/2026.

## Từ ý tưởng đến danh sách chức năng

Tôi giữ những gì giúp user check-in lần đầu và quay lại hôm sau, bỏ mọi thứ còn lại.

| Chức năng | Vì sao có |
| --- | --- |
| Onboarding 3 bước: chọn mục tiêu, chọn habit gợi ý, check-in ngay | Có kết quả đầu tiên trong dưới 1 phút |
| Check-in một chạm, chạm lại để hủy | Hành động lõi, làm mỗi ngày |
| Streak chung và streak từng habit | Lý do để quay lại |
| Freeze: có sẵn 1, thêm 1 mỗi 7 ngày, giữ tối đa 2 | Lỡ một ngày không mất hết |
| Mẫu habit theo 4 mục tiêu, tự nhập, emoji tùy chọn | Tạo habit nhanh mà vẫn là của mình |
| Nhắc giờ, có nút `Done` ngay trên thông báo | Check-in không cần mở app |
| Chi tiết habit và lịch tháng | Nhìn lại tiến bộ, miễn phí hoàn toàn |
| Lưu trữ, khôi phục, xóa mà không tụt streak | Đổi habit không bị phạt |

**Chủ động không làm ở bản đầu:** đăng nhập, đồng bộ, bạn bè, AI, nuôi thú, habit đếm số lượng, lịch theo thứ, check-in bù ngày cũ. Các phần này tốn thời gian mà chưa trả lời câu hỏi chính: user có quay lại hôm sau không.

## Thiết kế và streak theo múi giờ

Mỗi lần check-in lưu ngày theo giờ địa phương tại lúc bấm, kèm múi giờ và thời điểm tuyệt đối. Nhờ vậy ngày đã check-in không đổi khi user bay đi nơi khác.

- **Bay về phía đông, mất một ngày lịch:** ngày bị nhảy qua được tính là ngày di chuyển, streak không đứt và không tốn freeze.
- **Bay về phía tây, lặp lại một ngày:** check-in lần hai của cùng ngày không được cộng thêm.
- **App đang mở qua nửa đêm hoặc đổi múi giờ:** Home tự sang ngày mới.
- **Kiểm chứng:** bảng ca kiểm thử được viết trước khi viết code. Sau đó tôi đổi múi giờ, tua ngày, thử thông báo và khởi động lại trên máy thật: 33/33 bước đạt, khởi động lại 3/3.

Giao diện được vẽ trên Figma trước, gồm các màn và đường nối giữa các màn, rồi mới code. App chỉ có giao diện sáng để dồn thời gian cho việc hiển thị tràn viền, cỡ chữ lớn và các trạng thái trống.

## Kiếm tiền

Người dùng miễn phí xem quảng cáo, người gắn bó mua Plus. Không khóa check-in, streak hay lịch sử, vì đó là lý do user ở lại.

### Quảng cáo

| Vị trí | Loại | Lý do |
| --- | --- | --- |
| Mở app, sau splash | Interstitial, dự phòng bằng App Open | Đề yêu cầu. Hai lần cách nhau ít nhất 30 giây |
| Đáy màn splash | Native có ảnh | Tận dụng lúc chờ interstitial tải |
| Đáy các bước onboarding | Native có ảnh | Không cắt ngang luồng, user vẫn làm tiếp được |
| Chuyển màn, từ Home trở đi | Interstitial | Cách quảng cáo toàn màn trước ít nhất 30 giây, không bắt user chờ |
| Quay lại app, từ Home trở đi | App Open | Bỏ qua khi chính app đưa user ra ngoài |
| Bảng freeze | Video có thưởng | User tự chọn xem để được thêm 1 freeze |

- Dùng GMA Next-Gen SDK với Preloading API. Màn kế tiếp mở sẵn phía sau, đóng quảng cáo là dùng được ngay.
- 4 mạng gọi thẳng SDK: AdMob, Pangle, Mintegral, Unity Ads. Thứ tự và bật/tắt từng mạng nằm trong Remote Config. Mạng trước lỗi thì sang mạng sau.
- Chọn Pangle vì đây là mạng của TikTok, cùng nguồn user với chiến dịch.
- SDK của mạng dự phòng chỉ khởi tạo khi tới lượt, để không làm chậm lúc mở app.

### Gói Plus

| Gói | Giá | Dùng thử |
| --- | --- | --- |
| Năm | 29,99 USD | 7 ngày |
| Tháng | 4,99 USD | không |

Plus bỏ quảng cáo, bỏ giới hạn 5 habit, và thêm freeze không cần xem video.

- **Đặt gói năm lên đầu:** ở nhóm Health & Fitness, gói năm chiếm [60,6% doanh thu và 35% người dùng thử trả tiền](https://adapty.io/state-of-in-app-subscriptions-2026).
- **Giới hạn 5 habit:** rộng hơn mức 3 của Habitify, để user kịp có streak trước khi gặp giới hạn. Con số này đổi được từ Firebase.
- **Paywall mở ở 4 chỗ:** sau onboarding, khi hết chỗ habit, trong bảng freeze, trong Settings. Nút đóng hiện ngay, không đếm ngược.
- **Mua là giả lập:** hộp thoại ghi rõ đây là bản thử và không trừ tiền. Phần mua nằm sau một interface, thay bằng Google Play Billing mà không phải sửa màn hình.

## Đo lường và A/B test

Chỉ số chính là tỷ lệ user check-in lại vào ngày thứ 7. Doanh thu chỉ tính là tốt khi chỉ số này không giảm.

**Phễu theo dõi:** `onboarding_start` → `onboarding_done` → `check_in` đầu tiên → `check_in` ngày 2 → ngày 7. Bên kiếm tiền có `ad_show`, `ad_skip` kèm lý do, `ad_revenue`, `paywall_view`, `purchase_start`, `purchase_mock`. Không event nào chứa tên habit hay chữ user gõ.

Các thử nghiệm chạy bằng Firebase A/B Testing trên Remote Config, xếp theo thứ tự ưu tiên:

| # | Câu hỏi | Nhóm A | Nhóm B | Chỉ số quyết định | Dừng khi |
| --- | --- | --- | --- | --- | --- |
| 1 | Quảng cáo lúc mở app có đuổi user không? | Interstitial | App Open | Quay lại ngày 1, ngày 7 | Ngày 1 của một nhóm giảm rõ |
| 2 | Có nên mở paywall ngay sau onboarding? | Có | Không, chờ user chạm giới hạn | Tỷ lệ bắt đầu dùng thử | Quay lại ngày 1 giảm |
| 3 | Cho miễn phí bao nhiêu habit? | 5 | 3 | Doanh thu mỗi lượt cài | Số check-in mỗi user giảm |
| 4 | Gói nào nên bán? | Năm + tháng | Năm + tuần | Doanh thu mỗi lượt cài | Tỷ lệ hủy dùng thử tăng |
| 5 | Mạng nào đứng đầu? | AdMob | Pangle | Doanh thu mỗi nghìn lượt hiện, thời gian chờ | `ad_skip` do lỗi tăng |
| 6 | Quảng cáo khi chuyển màn dày tới đâu? | 30 giây | 90 giây | Doanh thu mỗi user trong 7 ngày | Quay lại ngày 1 giảm |

- Mỗi lần chỉ chạy một thử nghiệm trên cùng một luồng user mới, đủ ít nhất 7 ngày để tính trọn chu kỳ tuần.
- Cỡ mẫu tính trước từ tỷ lệ thật của tuần đầu. Chưa có số liệu đó thì chưa chốt con số.
- Mua giả lập dùng event riêng `purchase_mock`, để doanh thu thật sau này không bị lẫn.

## Quá trình làm với AI agent

Tôi quyết định sản phẩm, viết spec và duyệt từng phần. AI viết code và test trong một vòng lặp có kiểm tra, không được tự chấm bài mình.

1. **Coder** làm một task nhỏ theo spec.
2. Script chạy unit test, lint và build. Đỏ thì trả lại Coder.
3. **Reviewer** chỉ được đọc, soát code theo từng điều kiện đạt.
4. App được cài lên điện thoại thật. **Tester** bấm thử, chụp màn hình và so với thiết kế.
5. Có lỗi thì Tester thêm test bắt được lỗi đó trước, rồi Coder mới sửa.
6. Đạt thì commit. Bài học được ghi lại cho các task sau.

Task lớn hoặc nhìn thấy được trên màn hình thì vòng lặp dừng lại chờ tôi xem.

| Thời gian | Việc chính |
| --- | --- |
| 23–24/12 | Đọc đề, xem app cùng dòng, chốt phạm vi, viết spec, vẽ Figma, dựng vòng lặp agent |
| 25/12, sáng và trưa | Toàn bộ chức năng: tạo habit, check-in, streak, freeze, lịch, nhắc giờ, onboarding, Settings |
| 25/12, chiều và tối | Kiểm tra múi giờ trên máy thật, spec kiếm tiền, Remote Config, Analytics, quảng cáo lúc mở app |
| 26/12, đêm | Bản release, tăng tốc mở app, Pangle, Mintegral, Unity Ads, luật freeze thêm |
| 26/12, sáng | Paywall và mua giả lập, hộp thoại mất mạng, hỏi đồng ý quảng cáo, tài liệu, APK, **nộp bài lúc 11:27** |
| 26/12, chiều (sau khi nộp) | Native, interstitial khi chuyển màn, App Open khi quay lại, xem video nhận freeze, native ở splash |

Toàn bộ cấu hình agent nằm trong `.claude/`, vòng lặp nằm trong `harness/`, nhật ký từng task nằm trong `harness/progress.md`.

## Lỗi đáng nhớ và số đo

Những lỗi nặng nhất chỉ lộ ra khi chạy trên máy thật, không lộ trong unit test.

| Lỗi | Nguyên nhân | Cách xử lý |
| --- | --- | --- |
| Mở app không có quảng cáo | Chờ cấu hình rồi mới tải, quảng cáo về sau khi hết giờ | Tải ngay theo cấu hình đã lưu, chờ tối đa 30 giây |
| Quảng cáo lệch lên hoặc bị cắt đáy | Mỗi SDK tính vùng thanh trạng thái một kiểu | Đo vị trí trên ảnh chụp máy và chỉnh riêng cửa sổ quảng cáo |
| Bản release văng ngay khi mở | R8 chỉ tối ưu một phần app, tách nhầm nhóm class của Kotlin | Cho R8 xử lý cả app, và luôn mở thử bản release trên máy |
| Bảng chọn emoji thành vô hình | Mở bảng lúc bàn phím đang hiện | Đóng bàn phím trước, thêm test chạy trên máy |

**Thời gian mở app** trên máy yếu chạy Android 11, tính từ lúc bấm biểu tượng:

| Bản | Khung hình đầu | Quảng cáo hiện |
| --- | --- | --- |
| Debug, trước khi sửa | khoảng 6,8 giây | 14–15,5 giây |
| Release, sau khi sửa | 0,7 giây | 6–7 giây |

Hai bản build khác nhau, nên phần chênh gồm cả lợi ích của việc build release.

## Hạn chế và việc cần làm trước khi phát hành

Bản này đủ để thử với user, chưa đủ để lên Play ngay. Các điểm cần xử lý:

- **Interstitial lúc mở app:** làm theo đề. Hướng dẫn của AdMob khuyên dùng App Open ở vị trí này. App đã có sẵn App Open, đổi được từ Firebase mà không cần build lại.
- **Unity Ads:** mã mẫu công khai chưa trả interstitial (lỗi `52102`), mới tải được video có thưởng. Cần mã từ tài khoản thật.
- **Mintegral:** quảng cáo mẫu không có nhãn test, nên cần xem lại trước khi bật.
- **Google Play Billing:** đang giả lập.
- **Đồng ý quảng cáo và Data safety:** cần tạo thông báo trong AdMob với App ID thật và khai đủ 4 mạng.
- **Chính sách quyền riêng tư:** link trong app đang là địa chỉ tạm.

**Nếu có thêm một tuần:** thẻ chia sẻ streak để user đăng lên TikTok, widget màn hình chính, và thử nghiệm A/B số 1.
