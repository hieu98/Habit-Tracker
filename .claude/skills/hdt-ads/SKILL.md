---
name: hdt-ads
description: Thư viện ads HdtCommonAds của chủ dự án (GMA Next-Gen, waterfall AdMob, Meta, Mintegral, Pangle). CHỈ dùng khi đã có docs/SPEC-MONETIZATION.md và task giao phần ads.
---
# HdtCommonAds

Chưa có `docs/SPEC-MONETIZATION.md` thì dừng, không thêm ads.

## Có gì
- GMA Next-Gen `com.google.android.libraries.ads.mobile.sdk` 1.7.0, minSdk 24.
- Waterfall riêng qua nhiều mạng: AdMob, Meta, Mintegral, Pangle. Có thể thay bằng AdMob mediation.
- `HdtAds.setup(app, HdtAdsConfig.Builder()...build())` trong `Application`. Mỗi vị trí ads có một khóa, mã ad unit khai báo một lần.
- `HdtSplashAdManager.getInstance().runSplash(activity, config) { next() }`: gọi `next` đúng một lần, có giới hạn thời gian, tự xử lý khi user rời app giữa chừng.
- `sdk-compose`: `HdtBannerAd`, `HdtNativeAd`. `sdk-iap`: `HdtBilling`, có chế độ test.
- Thư viện không tự đọc Remote Config. App đọc rồi truyền vào.

## Ba việc phải chốt trong spec trước khi code
1. **Máy khác có build được không.** Bản phát hành nằm trên GitHub Packages và cần token kể cả khi chỉ tải. Không commit token. Hoặc đưa mã nguồn các module cần dùng vào repo, hoặc không dùng thư viện.
2. **Preloading API.** Đề ghi "sử dụng GMA Next Gen/Preloading API". `AdmobInterstitialAd` của thư viện gọi `InterstitialAd.load()` rồi tự giữ trong hàng đợi riêng (`PreloadEngine`), không gọi `InterstitialAdPreloader` của Google. Muốn đúng chữ của đề thì phần AdMob phải chuyển sang `InterstitialAdPreloader`.
3. **Mỗi mạng một đường.** Meta, Mintegral, Pangle đi qua waterfall **hoặc** AdMob mediation, không chạy cả hai cho cùng một mạng.

## Lưu ý build
- Dùng adapter mediation thì phải loại `play-services-ads` và `play-services-ads-lite`, nếu không sẽ trùng class.
- Có Firebase Analytics thì có thể trùng `AD_SERVICES_CONFIG` trong manifest.
- Nhiều SDK thì tăng `org.gradle.jvmargs` lên `-Xmx4096m`.
- Repo Maven riêng: Pangle `artifact.bytedance.com`, Mintegral `dl-maven-android.mintegral.com`.

## Quy tắc khi code ads
- Skill ads chỉ hướng dẫn load từng ad. Dự án này dùng `InterstitialAdPreloader`, xem https://developers.google.com/admob/android/next-gen/interstitial.
- Callback của GMA Next-Gen chạy ở background thread. Đụng UI hoặc điều hướng thì chuyển về Main.
