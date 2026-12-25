# Spec kiếm tiền: ads, paywall, Remote Config, Analytics

Phần chức năng nằm ở `docs/SPEC.md`. Hai file mâu thuẫn thì hỏi. Giao diện: `docs/DESIGN.md`, màn 21, 22, 30, 31.

## 1. Nguyên tắc

- Lõi miễn phí hoàn toàn: check-in, streak, freeze, nhắc giờ không bao giờ bị khóa hay chen quảng cáo.
- Quảng cáo toàn màn hình chỉ hiện lúc mở app. Video có thưởng chỉ chạy khi user tự bấm.
- Mọi lỗi mạng, SDK, Remote Config đều dẫn tới app dùng bình thường. Không màn nào chờ quảng cáo vô hạn.
- Plus thì không tải, không hiện quảng cáo toàn màn hình.
- Chỉ dùng mã test công khai. Không commit mã ads thật, API key hay `google-services.json`.
- Repo tải về không có `google-services.json` vẫn build và chạy được, dùng giá trị mặc định trong app.

## 2. Remote Config

Đọc một chỗ duy nhất, `core/config`. Phần còn lại nhận `AppConfig` đã kiểm tra, không gọi Firebase trực tiếp. Giá trị sai kiểu hoặc ngoài khoảng thì dùng mặc định.

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `ads_enabled` | true | Tắt là không khởi tạo SDK ads nào |
| `inter_app_open_enabled` | true | Interstitial lúc mở app |
| `inter_app_open_from_session` | 1 | Bắt đầu hiện từ lần mở thứ mấy, 1–10 |
| `inter_min_gap_sec` | 30 | Khoảng cách tối thiểu giữa 2 interstitial, 0–86400 |
| `ad_network_order` | `admob,pangle` | Thứ tự thử các mạng. Bỏ tên nào là tắt mạng đó. Tên lạ thì bỏ qua |
| `splash_min_ms` | 3000 | Splash hiện ít nhất, 0–5000 |
| `splash_max_ms` | 8000 | Chờ quảng cáo tối đa, tính từ lúc splash hiện, 3000–15000 |
| `rewarded_freeze_enabled` | true | Xem video nhận freeze |
| `paywall_enabled` | true | Tắt là ẩn mọi lối vào paywall và bỏ giới hạn habit |
| `paywall_after_onboarding` | true | Mở paywall một lần sau onboarding |
| `paywall_plans` | `yearly,monthly` | Gói nào hiện và thứ tự. Gói đầu được chọn sẵn |
| `free_habit_limit` | 5 | Số habit đang dùng cho user miễn phí, 1–50 |

- Lần mở app nào cũng `fetchAndActivate` trong lúc splash, chờ tối đa 2 giây rồi dùng giá trị đang có. Bản debug để khoảng cách fetch bằng 0, bản release 1 giờ.
- Giá trị giữ nguyên trong suốt một lần mở app. Fetch xong muộn thì áp dụng lần sau.

## 3. Ads

### 3.1 Cấu trúc
```
AdNetwork: name, initialize(), preload(), isReady(format), show(activity, format): AdResult
AdManager: chọn mạng theo ad_network_order, giữ luật tần suất, ghi event
```
- `AdFormat`: `INTERSTITIAL`, `REWARDED`. `AdResult`: `Shown(rewarded: Boolean)`, `Failed(reason)`.
- Thêm mạng mới chỉ cần thêm một class `AdNetwork`. Không dùng thư viện ads ngoài SDK chính thức của từng mạng. Không dùng mediation, để mỗi mạng chỉ có một đường.
- Khởi tạo và gọi SDK trên background thread. Callback của GMA Next-Gen chạy ở background thread, đụng UI thì chuyển về Main.

### 3.2 AdMob
- SDK `com.google.android.libraries.ads.mobile.sdk:ads-mobile-sdk` 1.7.0. App ID `ca-app-pub-3940256099942544~3347511713`.
- Interstitial `ca-app-pub-3940256099942544/1033173712`, rewarded `ca-app-pub-3940256099942544/5224354917`.
- **Bắt buộc dùng Preloading API của Google:** `InterstitialAdPreloader` và `RewardedAdPreloader`, `PreloadConfiguration(adRequest, bufferSize = 1)`.
  - `start(id, config, callback)` đúng một lần sau khi SDK khởi tạo xong. SDK tự tải lại, không tự viết vòng thử lại.
  - Không gọi `start`, `pollAd`, `destroy` bên trong `PreloadCallback`.
  - Chỉ gọi `pollAd` đúng lúc hiện. Không giữ ad. Kiểm tra bằng `isAdAvailable`.
- Loại `play-services-ads` và `play-services-ads-lite` khỏi mọi dependency.

### 3.3 Pangle
- SDK `com.pangle.global:pag-sdk`, bắt đầu từ 8.2.0.4 (đã chạy cùng GMA Next-Gen 1.7.0 ở project khác của chủ dự án). Maven `https://artifact.bytedance.com/repository/pangle/`, chỉ cho group `com.pangle.global` và group mà nó cần.
- App ID test `8025677`, interstitial `980088188`, rewarded `980088192`.
- Tải sẵn 1 quảng cáo mỗi loại, hiện xong hoặc hết hạn thì tải lại. Tải lỗi thì chờ 30 giây, 60 giây rồi thôi đến lần mở sau.
- Lý do chọn: Pangle là mạng quảng cáo của TikTok, hợp với nguồn user từ TikTok Ads.

### 3.4 Chọn mạng
- Đến lúc hiện, duyệt theo `ad_network_order`, lấy mạng đầu tiên đã sẵn sàng. Mạng đứng trước chưa sẵn sàng thì chờ đến hết giờ của chỗ đó, trừ khi nó đã báo lỗi.
- `show` lỗi thì thử mạng kế tiếp đúng một lượt, không lặp.
- Chỉ khởi tạo các mạng có trong `ad_network_order`.

### 3.5 Interstitial lúc mở app
1. Splash hiện. Song song: đọc cờ onboarding, fetch Remote Config.
2. Có config thì mới khởi tạo SDK và tải quảng cáo.
3. Đủ `splash_min_ms` và có quảng cáo thì hiện interstitial đè lên splash. Hết `splash_max_ms` mà chưa có thì đi tiếp.
4. Đóng quảng cáo hoặc hiện lỗi thì sang màn kế. Bước sang màn kế xảy ra **đúng một lần**.

- Không hiện khi: tắt bằng config, là Plus, chưa đủ số lần mở, chưa đủ `inter_min_gap_sec`. Khi đó splash chỉ kéo dài `splash_min_ms`.
- App đang ở nền lúc quảng cáo sẵn sàng thì không hiện. Quay lại thì sang màn kế luôn.
- Chỉ tính khi app khởi động mới. Xoay máy, hoặc quay lại app đang mở, không hiện lại.
- Mở app từ thông báo vẫn đi qua luồng này như bình thường.

### 3.6 Video nhận freeze
- Lối vào: chạm chip freeze ở Home, trong sheet giải thích có nút `Watch a video, get a freeze`.
- Xem hết video (SDK báo có thưởng) thì được 1 freeze. Đóng giữa chừng thì không được, không trách.
- Mỗi ngày tối đa 1 freeze theo cách này. Đang có đủ 2 thì nút tắt, ghi `You're full`. Đã lấy hôm nay thì ghi `Come back tomorrow`.
- Chưa có quảng cáo thì nút hiện `Loading a video…`, sau 10 giây đổi thành `No video right now`, chạm để thử lại.
- Plus: nút là `Add a freeze`, không phải xem video, cùng giới hạn 1 lần mỗi ngày.
- `ads_enabled` hoặc `rewarded_freeze_enabled` tắt thì ẩn nút, trừ khi là Plus.

## 4. Freeze được tặng

Bảng mới `freeze_grants(id, date, source)`, `source` là `video` hoặc `plus`. `date` là ngày địa phương lúc nhận, không tính lại. Đây là sự kiện, giống check-in, nên không trái luật "không lưu số freeze". Mỗi `date` tối đa 1 dòng. Tăng version Room và có migration.

`StreakCalculator` nhận thêm danh sách ngày được tặng. Quy tắc:
- Freeze tặng ngày G dùng được cho các ngày lỡ **từ G trở đi**. Không cứu ngày đã lỡ trước G.
- Tổng không bao giờ quá 2.
- Duyệt khoảng trống giữa hai ngày active: với từng ngày lỡ X, cộng các freeze tặng có ngày ≤ X rồi mới trừ 1. Không đủ cho mọi ngày lỡ thì streak về 0 và không trừ freeze nào, freeze tặng vẫn được cộng.
- Không có freeze tặng thì kết quả của 20 ca cũ giữ nguyên.

Ca test thêm, giờ New York, đã chạy thử bằng Python:

| # | Tình huống | Streak | Freeze |
|---|---|---|---|
| 21 | Làm 1–3/12, tặng 3/12, xem 3/12 | 3 | 2 |
| 22 | Làm 1–3/12, tặng 3/12, xem 6/12 | 3 | 0 |
| 23 | Làm 1–3/12, tặng 6/12, xem 6/12 (tặng sau khi đã mất) | 0 | 2 |
| 24 | Làm 1–3/12, tặng 5/12, xem 5/12 | 3 | 1 |
| 25 | Làm 1–3/12, tặng 5/12, xem 6/12 | 3 | 0 |
| 26 | Làm 7 ngày liền, tặng ngày 7 (đã đủ 2) | 7 | 2 |
| 27 | Làm 1–3/12, tặng 3/12, xem 9/12 | 0 | 2 |
| 28 | Chưa có check-in, tặng 1/12 | 0 | 2 |

## 5. Paywall

### 5.1 Gói

| Gói | Mã | Giá | Ghi chú |
|---|---|---|---|
| Yearly | `plus_yearly` | $29.99/năm | Dùng thử 7 ngày, chọn sẵn, nhãn `Save 50%`, dòng phụ `$2.50/month` |
| Monthly | `plus_monthly` | $4.99/tháng | Không dùng thử |
| Weekly | `plus_weekly` | $2.99/tuần | Ẩn mặc định, để dành cho A/B test |

Plus có 3 quyền lợi, đều có thật trong app: không quảng cáo, không giới hạn habit, thêm freeze không cần xem video.

### 5.2 Khi nào mở

| `trigger` | Khi nào |
|---|---|
| `onboarding` | Sau màn 05 (hoặc `I'll do it later`), một lần duy nhất, trước khi vào Home. Bỏ qua onboarding thì không mở |
| `habit_limit` | Tạo hoặc khôi phục habit khi đã đủ `free_habit_limit` habit đang dùng |
| `freeze` | Dòng `Skip the videos with Plus` trong sheet freeze |
| `settings` | Dòng `Get Plus` trong Settings |

- Đóng thì về đúng chỗ đã mở. Nút X hiện ngay, không đếm ngược, back của máy cũng đóng.
- User đã có nhiều habit hơn giới hạn thì giữ hết, chỉ không thêm được.
- Đã là Plus: không mở paywall nữa. Settings ghi `You have Plus` và gói đang dùng, có mục `Cancel test subscription`.

### 5.3 Mua giả lập
- Interface `BillingRepository`: `plusStatus: Flow<PlusStatus>`, `buy(plan)`, `restore()`, `cancel()`. Sau này thay bằng Google Play Billing mà không đổi màn hình.
- `MockBillingRepository` mở hộp thoại của app: tiêu đề `Test purchase`, dòng `This is a demo. You won't be charged.`, nút `Buy`, `Simulate an error`, `Cancel`. **Không vẽ giống màn thanh toán của Google Play.**
- Trạng thái lưu DataStore, còn sau khi tắt app. `Restore purchase` khôi phục gói đã mua trên máy này, chưa mua thì báo `No purchase to restore`.
- Paywall phải ghi rõ: giá sau khi hết dùng thử, tự gia hạn, hủy lúc nào cũng được, link `Privacy policy`.

## 6. Analytics

Interface `Analytics` trong `domain/`. Có Firebase thì gửi Firebase, không có thì ghi Logcat. Không gửi tên habit, emoji tự nhập hay bất kỳ chữ nào user gõ.

| Event | Tham số | Trả lời câu hỏi |
|---|---|---|
| `onboarding_start` | | Bao nhiêu người bắt đầu |
| `onboarding_goal` | `goal` | User muốn gì |
| `onboarding_done` | `habit_count`, `checked_in` | Tỷ lệ hoàn thành và check-in đầu tiên |
| `onboarding_skip` | `step` | Rơi ở đâu |
| `habit_created` | `source` (template, custom, onboarding), `has_reminder`, `active_count` | Dùng sâu cỡ nào |
| `habit_archived`, `habit_deleted` | `age_days` | Bỏ habit sau bao lâu |
| `check_in` | `from` (home, onboarding, notification), `streak`, `is_first_today` | Sự kiện lõi |
| `all_done` | `habit_count`, `streak` | |
| `freeze_used` | `days`, `streak` | Freeze có giữ được user không |
| `freeze_added` | `source` (video, plus) | |
| `streak_lost` | `best` | |
| `reminder_shown`, `reminder_done` | | Nhắc giờ có hiệu quả không |
| `ad_show` | `placement` (app_open, freeze), `format`, `network`, `wait_ms` | |
| `ad_skip` | `placement`, `reason` (disabled, plus, cap, timeout, background, error) | Vì sao không có quảng cáo |
| `ad_revenue` | `placement`, `network`, `value`, `currency` | Doanh thu mỗi lượt, khi SDK có báo |
| `paywall_view` | `trigger`, `plans` | |
| `paywall_close` | `trigger`, `seconds` | |
| `purchase_start`, `purchase_fail` | `plan`, `trigger` | |
| `purchase_mock` | `plan`, `trigger`, `value`, `currency` | Mua giả lập. Không dùng `purchase` để số liệu doanh thu thật không bị bẩn |
| `habit_limit_hit` | `limit` | |

- Thuộc tính user: `is_plus`, `goal`, `habit_count_bucket` (0, 1, 2-3, 4-5, 6+).
- `freeze_used`, `streak_lost`, `all_done` mỗi ngày chỉ ghi một lần, dùng chung chỗ lưu ngày đã hiện banner.
- `screen_view` gửi tay theo tên màn, tắt phần tự gửi theo Activity vì app chỉ có một Activity.

## 7. Công cụ thử (chỉ bản debug)

Dòng `Test tools` ở cuối Settings, không có trong bản release. Để người chấm bài thử nhanh:
- Firebase đang nối hay chưa. Từng khóa Remote Config, giá trị, lấy từ đâu (remote, default).
- Chọn mạng: `Remote`, `AdMob only`, `Pangle only`. Áp dụng từ lần mở app sau.
- Nút: tải lại Remote Config, hiện interstitial, hiện video, mở paywall.
- 20 dòng log ads gần nhất: mạng, loại, kết quả.
- Công tắc `Turn off ads and paywall`.

Bản debug nhận thêm intent extra `no_monetization` (true hoặc false): bật hoặc tắt công tắc trên và lưu lại, có tác dụng ngay trong lần mở đó. Không có extra thì giữ nguyên. Test tự động trên máy dùng cái này. Bản release bỏ qua extra.

## 8. Rủi ro đã biết, ghi trong tài liệu nộp

- Đề yêu cầu interstitial ngay khi mở app. Trang hướng dẫn hiện tại của AdMob xếp interstitial lúc mở app vào loại không cho phép và khuyên dùng App Open ad. App đặt quảng cáo trên màn splash không có gì để bấm, dùng mã test. Trước khi phát hành thật nên đổi sang App Open ad.
- Chưa có form đồng ý dữ liệu (UMP). Thị trường là Mỹ, trước khi phát hành phải thêm thông báo theo luật từng bang.
- Pangle 8.x và quyền `AD_ID` phải khai trong mục Data safety của Play.

## 9. Task theo commit

21. `feat: remote config with safe defaults`
22. `feat: analytics events`
23. `feat: app open interstitial with AdMob preloading`
24. `feat: Pangle network and switching`
25. `feat: extra freezes in the streak rules`
26. `feat: Plus status with mock billing`
27. `feat: paywall`
28. `feat: watch a video for a freeze`
29. `feat: test tools`
