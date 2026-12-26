# Habit Tracker

App giữ thói quen hằng ngày cho người 18–30 tuổi ở Mỹ. Check-in một chạm, streak đúng theo múi giờ kể cả khi bay sang nước khác, kiếm tiền bằng quảng cáo và gói Plus.

- **APK:** [tải ở trang Releases](https://github.com/hieu98/Habit-Tracker/releases/latest), Android 8.0 trở lên
- **Quá trình làm sản phẩm:** [`docs/PRODUCT.md`](docs/PRODUCT.md)
- **Spec:** [chức năng](docs/SPEC.md), [kiếm tiền](docs/SPEC-MONETIZATION.md), [thiết kế](docs/DESIGN.md)

## Build

Cần Android Studio bản mới (AGP 9.5.3), Android SDK 37 và mạng để tải thư viện. Gradle 9.6.0 có sẵn qua wrapper và chạy trên JDK 25, máy chưa có thì Gradle tự tải.

```bash
./gradlew assembleDebug      # app/build/outputs/apk/debug/
./gradlew assembleRelease    # app/build/outputs/apk/release/
./gradlew testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest   # cần cắm máy hoặc mở emulator, có mạng
```

Trên Windows dùng `gradlew.bat`.

Repo không chứa khóa hay file bí mật nào, và vẫn build được khi thiếu hai file sau:

| File | Để làm gì | Khi thiếu |
|---|---|---|
| `app/google-services.json` | Nối Firebase (Remote Config, Analytics) | App dùng cấu hình mặc định, event ghi ra Logcat với tag `Analytics` |
| `keystore.properties` | Ký bản release | Bản release ký bằng khóa debug |

`keystore.properties` gồm `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.

Mọi mã quảng cáo trong repo đều là mã test công khai của từng mạng. App Key của Mintegral là khóa mẫu ai cũng dùng được.

## Đáp ứng đề bài

| Yêu cầu | Cách làm | Xem ở đâu |
|---|---|---|
| Kotlin, Jetpack Compose | 100% Compose, một Activity | `feature/` |
| Tạo habit, check-in, streak | Room, check-in không cần mạng | `domain/`, `data/` |
| Streak đúng khi đổi múi giờ | Lưu ngày địa phương, múi giờ và thời điểm. Ngày bị nhảy qua khi bay không làm đứt streak | `domain/StreakCalculator.kt` |
| Interstitial khi mở app | GMA Next-Gen SDK 1.7.0, Preloading API | `core/ads/AdMobNetwork.kt` |
| Nhiều mạng, đổi qua lại được | AdMob, Pangle, Mintegral, Unity Ads. Thứ tự nằm trong Remote Config | `core/ads/AdManager.kt` |
| Paywall giả lập | `BillingRepository`, thay bằng Google Play Billing mà không sửa màn hình | `docs/SPEC-MONETIZATION.md` mục 5 |
| Bật/tắt ads và paywall từ xa | `ads_enabled`, `paywall_enabled` | `core/config/` |
| Firebase Analytics | Khoảng 20 event, không gửi chữ user gõ | `domain/Analytics.kt` |

## Remote Config

App đọc cấu hình lúc splash. Bản debug nhận giá trị mới ở lần mở kế tiếp, bản release tối đa 1 giờ sau.

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `ads_enabled` | `true` | Bật hoặc tắt toàn bộ quảng cáo |
| `ad_splash` | JSON | Quảng cáo lúc mở app: thứ tự mạng, thời gian chờ, khoảng cách tối thiểu |
| `paywall_enabled` | `true` | Tắt thì ẩn paywall và bỏ luôn giới hạn habit |
| `paywall_after_onboarding` | `true` | Mở paywall một lần sau onboarding |
| `product_id_list` | JSON | Gói đang bán và thứ tự |
| `free_habit_limit` | `5` | Số habit miễn phí |
| `require_internet` | `true` | Mất mạng thì hiện hộp thoại chờ mạng |

Đổi mạng quảng cáo bằng cách đổi thứ tự trong `list_ads`, hoặc đặt `"enable": false` cho một mạng. Mẫu đầy đủ: [`docs/remote-config.json`](docs/remote-config.json).

Bản debug thử từng mạng không cần Firebase:

```bash
adb shell am force-stop com.hdt.habittracker
adb shell am start -n com.hdt.habittracker/.MainActivity --es ad_network pangle   # admob, mintegral, unity
```

Hai lần hiện quảng cáo lúc mở app cách nhau ít nhất 30 giây.

## Cấu trúc

```
app/src/main/java/com/hdt/habittracker/
  core/      ads, analytics, config, network, notification, theme, time, ui dùng chung
  data/      Room, DataStore, repository
  di/        Koin
  domain/    model và luật nghiệp vụ, Kotlin thuần
  feature/   mỗi màn một thư mục: màn hình Compose và ViewModel
```

MVVM, dữ liệu đi một chiều. Luật tính streak không phụ thuộc Android, đồng hồ và múi giờ được đưa từ ngoài vào nên test được mọi trường hợp.

## Làm với AI

Code do Claude Code viết trong một vòng lặp có kiểm tra: Coder viết, Gradle chạy test, Reviewer soát, Tester thử trên điện thoại thật, đạt mới commit.

- `CLAUDE.md`, `.claude/`: luật của project, agent, lệnh, skill
- `harness/`: script chạy vòng lặp, danh sách task, nhật ký từng task ([cách dùng](harness/README.md))

## Hạn chế đã biết

- Mua gói là giả lập, không trừ tiền.
- Nút xem video nhận freeze chưa nối vào màn hình. Luật cộng freeze đã xong và có test.
- Mã mẫu công khai của Unity Ads chưa trả interstitial (lỗi `52102`).
- Màn hỏi đồng ý quảng cáo (UMP) đã gắn, nhưng App ID test của Google không có form nên thường không hiện. Cần tạo thông báo trong AdMob với App ID thật.
- Quảng cáo mẫu của Mintegral không có nhãn test.
- Sau khi cài mới, Pangle có thể lỗi `40060` ở lần tải đầu, lần sau tải được.
- Link chính sách quyền riêng tư đang là địa chỉ tạm.
