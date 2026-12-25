---
name: hdt-ads
description: Cách làm ads trong app này, GMA Next-Gen Preloading API, Pangle, đổi mạng, interstitial sau splash, video nhận freeze. Nạp trước khi code hoặc test bất kỳ phần ads nào.
---
# Ads trong Habit Tracker

Spec: `docs/SPEC-MONETIZATION.md` mục 3. Skill này thắng các skill `google-mobile-ads-*` khi mâu thuẫn, vì các skill đó hướng dẫn `load()` từng ad.

Tự viết lớp ads nhỏ trong app. Không thêm thư viện ads nội bộ hay thư viện cần token để tải.

## AdMob: GMA Next-Gen
- Gói `com.google.android.libraries.ads.mobile.sdk`. Không dùng lớp `com.google.android.gms.ads.*`.
- Khởi tạo ở background: `MobileAds.initialize(context, InitializationConfig.Builder(APP_ID).build()) { ... }`.
- Tải sẵn: `InterstitialAdPreloader.start(adUnitId, PreloadConfiguration(adRequest, bufferSize = 1), callback)`, gọi một lần sau khi khởi tạo xong. Rewarded dùng `RewardedAdPreloader`, cách gọi giống vậy.
- `PreloadCallback`: `onAdPreloaded(preloadId, responseInfo)`, `onAdFailedToPreload(preloadId, adError)`, `onAdsExhausted(preloadId)`. Không gọi `start`, `pollAd`, `destroy` trong các hàm này.
- Hiện: `pollAd(id)` trả null khi chưa có. Gán `ad.adEventCallback` trước, rồi `ad.show(activity)`. Rewarded: `ad.show(activity) { rewardItem -> ... }`.
- SDK tự thử lại khi tải lỗi. Không viết vòng lặp.
- Tên hàm không biên dịch được thì xem https://developers.google.com/admob/android/next-gen/interstitial, đừng đoán.

## Pangle
- Tài liệu: https://www.pangleglobal.com/integration/android-initialize-pangle-sdk. Lớp bắt đầu bằng `PAG`.
- Mã test ở spec mục 3.3.

## Bẫy hay gặp
- Callback chạy ở background thread. Đụng UI hoặc điều hướng thì chuyển về Main.
- Callback đóng quảng cáo có thể đến 2 lần, hoặc không đến khi app xuống nền. Bước sang màn kế phải chạy đúng một lần, có hết giờ.
- Phần thưởng đến trước lúc đóng video. Ghi freeze ngay khi có thưởng, cập nhật màn hình khi đóng.
- Loại `play-services-ads` và `play-services-ads-lite`, nếu không sẽ trùng class.
- Trùng `AD_SERVICES_CONFIG` giữa Firebase Analytics và GMA: khai `<property android:name="android.adservices.AD_SERVICES_CONFIG" android:resource="@xml/gma_ad_services_config" tools:replace="android:resource" />` trong `<application>`, chỉ khi trình ghép manifest báo trùng.
- Quảng cáo mở Activity riêng của SDK. Màn hình chính nhận `onPause`, đừng coi đó là user rời app.
- Test logic bằng `AdNetwork` giả, không gọi SDK thật trong `app/src/test`.
- Lộ dải màu của app ở vùng thanh trạng thái khi hiện quảng cáo: theme của `AdActivity`, xem spec mục 3.5.1. Mỗi mạng có Activity riêng, kiểm tra từng mạng.
- Đổi màn trong Compose lúc SDK báo quảng cáo đã hiện, đừng đợi. Activity bị stop rồi thì Compose ngừng vẽ, đóng quảng cáo ra sẽ thoáng thấy màn cũ.
- Build thiếu bộ nhớ thì đặt `org.gradle.jvmargs` thành `-Xmx4096m`.
- App open dùng `AppOpenAdPreloader`, cách gọi giống interstitial.
- `start(preloadId, ...)`: hai bước trùng mã quảng cáo thì phải khác `preloadId`.
- Không tự đóng Activity quảng cáo bằng hẹn giờ. User đóng, SDK báo về.
- Không ghi mã ads thật ở bất kỳ đâu, kể cả trong comment hay file Remote Config.
