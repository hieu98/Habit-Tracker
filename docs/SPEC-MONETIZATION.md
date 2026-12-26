# Spec kiếm tiền: ads, paywall, Remote Config, Analytics

Phần chức năng nằm ở `docs/SPEC.md`. Hai file mâu thuẫn thì hỏi. Giao diện: `docs/DESIGN.md`, màn 21, 22, 30, 31.

## 1. Nguyên tắc

- Lõi miễn phí hoàn toàn: check-in, streak, freeze, nhắc giờ không bao giờ bị khóa hay chen quảng cáo.
- Quảng cáo toàn màn hình chỉ hiện lúc mở app. Video có thưởng chỉ chạy khi user tự bấm.
- Mọi lỗi mạng, SDK, Remote Config đều dẫn tới app dùng bình thường. Không màn nào chờ quảng cáo vô hạn.
- Plus thì không tải, không hiện quảng cáo toàn màn hình.
- Chỉ dùng mã test công khai. Không commit mã ads thật, API key hay `google-services.json`.
- Repo tải về không có `google-services.json` vẫn build và chạy được, dùng giá trị mặc định trong app.

### 1.1 Thứ tự khởi động

Đo trên máy yếu (Android 11, bản debug): SDK AdMob cần khoảng 3 giây để khởi tạo, rồi 4–5 giây để tải quảng cáo đầu tiên. Nên splash phải hiện ngay, rồi mọi việc nặng chạy song song trong lúc splash đang hiện.

1. `HabitApplication.onCreate` chỉ có: Koin, kênh thông báo, và **bắt đầu fetch Remote Config ở luồng nền** để chạy chồng lên lúc app khởi động. **Không** khởi tạo SDK ads, UMP, Billing, không tải quảng cáo, không đọc Database. Nhờ vậy khung hình đầu của splash lên sớm, và tiến trình chạy vì thông báo, khởi động lại máy hay widget thì không khởi tạo ads.
2. **Splash vẽ xong khung hình đầu tiên** thì mới bắt đầu, song song và ở luồng nền:
   - Chờ kết quả fetch Remote Config, tối đa 2 giây tính từ lúc bắt đầu fetch.
   - Đọc cấu hình **đã lưu từ lần mở trước** (lần đầu là mặc định) và trạng thái Plus đã lưu. Theo đó mà được phép có ads thì khởi tạo SDK của các mạng đang bật.
   - Hỏi đồng ý quảng cáo (mục 1.2), `BillingRepository.connect()` tối đa 3 giây.
   - Các việc này chạy trong scope sống cùng tiến trình, chỉ một lần mỗi tiến trình. Xoay máy hay rời splash không hủy, không chạy lại.
   - Không chờ lần lượt Remote Config rồi Billing rồi mới tải quảng cáo, vì các bước chờ cộng dồn vào thời gian splash.
3. Có cấu hình mới: là Plus, `ads_enabled` tắt, hoặc không có mạng mà `require_internet` tắt thì không tải, không hiện quảng cáo.
4. SDK xong là **tải luôn quảng cáo splash theo cấu hình đã lưu, không chờ Remote Config**. Chỉ tải khi cấu hình đã lưu cho phép: `ads_enabled` và `ad_splash` bật, không phải Plus, đủ `from_session` và `min_gap_ms`, có mạng, và lần trước `canRequestAds()` là true (khi đã có mục 1.2). Chưa có giá trị true đã lưu (lần mở đầu, hoặc lần trước cập nhật lỗi) thì chờ consent lần này, lỗi hoặc quá giờ thì vẫn tải theo mục 1.2. Không chờ billing.
5. Cấu hình mới về thì so với cấu hình đã lưu:
   - Ads bị tắt, thành Plus, hoặc bước đang tải không còn trong `list_ads`: bỏ quảng cáo đó, không hiện.
   - Bước đang tải vẫn còn: giữ, dùng tiếp, không tải lại.
   - Quảng cáo về trước cấu hình mới: chờ cấu hình thêm tối đa 300 ms rồi hiện.
6. **Tải lần lượt.** Bước đầu tải một mình. Bước sau chỉ bắt đầu khi bước trước báo lỗi, hoặc hết `timeout_ms` của bước trước. Hai quảng cáo tải cùng lúc tranh CPU và mạng của nhau.
7. Hiện quảng cáo splash theo mục 3.5. Quảng cáo splash đóng rồi mới tải `ad_reward_freeze`.

- Số đo trước khi sửa (Android 11, máy yếu, bản debug, tính từ lúc splash hiện): 1,3–1,7 giây chờ cấu hình, 4–6,5 giây tải 2 quảng cáo cùng lúc, tổng 6–8,4 giây.
- **Mục tiêu: khung hình đầu của splash lên trong 2 giây** trên máy đo (Android 11, máy yếu), bản release, mở nguội, số ở giữa của 5 lần. Bản debug không tính, vì nó luôn chậm hơn nhiều (đang là khoảng 6,8 giây).
- Số đo sau task 35 (bản release): khung hình đầu 0,7 giây, quảng cáo hiện sau khoảng 6–7 giây tính từ lúc bấm mở app.
- Không chờ callback "adapter xong" của `MobileAds.initialize`. Hàm trả về là tải được.
- `ads_enabled` vừa bị tắt trên Firebase thì lần mở đó SDK có thể đã khởi tạo, nhưng không tải và không hiện gì. Từ lần mở sau thì không khởi tạo.
- Tất cả nằm trong `total_timeout_ms` tính từ lúc splash hiện. Bước nào lỗi cũng đi tiếp.
- `min_gap_ms`, số lần mở và trạng thái Plus lưu trên máy. Mua Plus giữa chừng thì bỏ quảng cáo đang giữ sẵn.
- App chỉ có một `MainActivity`: mỗi lần mở app chạy chuỗi này một lần, xoay máy không chạy lại.
- Ghi Logcat tag `Ads` (chỉ bản debug): thời điểm từng bước tính từ lúc splash hiện. Bản release không ghi.

### 1.2 Đồng ý quảng cáo (UMP)

- Thư viện công khai của Google `com.google.android.ump:user-messaging-platform` 4.0.0. App ID test khai trong manifest, `com.google.android.gms.ads.APPLICATION_ID`.
- Mỗi lần mở app gọi `requestConsentInfoUpdate`, chờ tối đa 2 giây, rồi `loadAndShowConsentFormIfRequired`.
- Form đang hiện thì dừng đồng hồ của splash, user trả lời xong mới tính tiếp.
- Cập nhật thành công mà `canRequestAds()` là false thì không khởi tạo ads trong lần mở đó, ghi `ad_skip` với `reason=consent`.
- Cập nhật lỗi hoặc quá giờ thì đi tiếp và vẫn tải ads. App ID test không có form nào được cấu hình nên thường rơi vào trường hợp này.
- Settings có dòng `Ad choices` chỉ khi `privacyOptionsRequirementStatus` là `REQUIRED`.
- `no_monetization` bật thì bỏ qua cả bước này.

### 1.3 Khi mất mạng

Quyết định của chủ dự án: app cần mạng để tải quảng cáo, nên mất mạng thì **chặn toàn app** bằng hộp thoại (màn 32), ở mọi màn, kể cả splash và onboarding.

- Hiện khi máy không có mạng quá 2 giây liền, để không nháy lúc chuyển wifi sang 4G. Lúc mở app thì kiểm tra ngay, không chờ 2 giây.
- Có mạng lại thì tự đóng, màn bên dưới giữ nguyên: chữ đang gõ, vị trí cuộn, hộp thoại đang mở.
- Nút `Try again`: kiểm tra lại, chưa có mạng thì giữ hộp thoại. Nút `Open settings`: mở bảng mạng của máy (Android 10 trở lên), máy cũ thì mở cài đặt wifi.
- Không có nút đóng, chạm ra ngoài không đóng. Back thì đưa app xuống nền.
- Ở splash: đồng hồ của splash dừng khi hộp thoại đang hiện. Có mạng lại thì chạy tiếp chuỗi khởi động ở mục 1.1, gồm cả lấy Remote Config và tải quảng cáo.
- **Không chặn** khi: là Plus, `ads_enabled` tắt, `require_internet` tắt, hoặc `no_monetization` bật. Khi đó app không cần mạng.
- Thông báo nhắc giờ và nút `Done` trên thông báo vẫn chạy khi không có mạng.
- Có mạng nghĩa là có mạng đang dùng với `NET_CAPABILITY_INTERNET`. Không đòi `VALIDATED`, để không khóa user ở mạng chặn máy chủ Google. Đọc một chỗ, `core/network`, dạng Flow, có bản giả để test.
- Đặt hộp thoại một lần ở `MainActivity`, không gắn vào từng màn.

## 2. Remote Config

Đọc một chỗ duy nhất, `core/config`. Phần còn lại nhận `AppConfig` đã kiểm tra, không gọi Firebase trực tiếp. Giá trị sai kiểu hoặc ngoài khoảng thì dùng mặc định.

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `ads_enabled` | true | Tắt là không tải, không hiện quảng cáo. Từ lần mở sau không khởi tạo SDK |
| `ad_splash` | mục 2.1 | Quảng cáo sau splash, dạng JSON |
| `ad_reward_freeze` | mục 2.1 | Video nhận freeze, dạng JSON |
| `require_internet` | true | Mất mạng thì chặn app, xem mục 1.3 |
| `splash_min_ms` | 2000 | Splash hiện ít nhất bao lâu **khi không có mạng**, 0–5000 |
| `paywall_enabled` | true | Tắt là ẩn mọi lối vào paywall và bỏ giới hạn habit |
| `paywall_after_onboarding` | true | Mở paywall một lần sau onboarding |
| `product_id_list` | mục 5.1 | Gói nào bán, thứ tự, có dùng thử hay không, dạng JSON. Gói đầu được chọn sẵn |
| `free_habit_limit` | 5 | Số habit đang dùng cho user miễn phí, 1–50 |

- Lần mở app nào cũng `fetchAndActivate` trong lúc splash, chờ tối đa 2 giây rồi dùng giá trị đang có. Bản debug để khoảng cách fetch bằng 0, bản release 1 giờ.
- Giá trị giữ nguyên trong suốt một lần mở app. Fetch xong muộn thì áp dụng lần sau.

### 2.1 Cấu hình từng vị trí quảng cáo

Mỗi vị trí một khóa JSON. Thêm mạng, đổi thứ tự, đổi mã, đổi loại quảng cáo đều làm được từ Firebase, không cần ra bản mới. Giá trị dưới đây là mặc định trong app, toàn bộ là mã test công khai.

`ad_splash`:
```json
{
  "enable": true,
  "from_session": 1,
  "min_gap_ms": 30000,
  "total_timeout_ms": 30000,
  "list_ads": [
    {"enable": true, "network": "admob", "type": "inter", "ad_unit": "ca-app-pub-3940256099942544/1033173712", "timeout_ms": 20000},
    {"enable": true, "network": "admob", "type": "app_open", "ad_unit": "ca-app-pub-3940256099942544/9257395921", "timeout_ms": 20000},
    {"enable": true, "network": "pangle", "type": "inter", "ad_unit": "980088188", "timeout_ms": 20000},
    {"enable": true, "network": "mintegral", "type": "inter", "ad_unit": "462374", "timeout_ms": 20000},
    {"enable": true, "network": "unity", "type": "inter", "ad_unit": "video", "timeout_ms": 20000}
  ]
}
```
`ad_reward_freeze`:
```json
{
  "enable": true,
  "list_ads": [
    {"enable": true, "network": "admob", "type": "rewarded", "ad_unit": "ca-app-pub-3940256099942544/5224354917", "timeout_ms": 10000},
    {"enable": true, "network": "pangle", "type": "rewarded", "ad_unit": "980088192", "timeout_ms": 10000},
    {"enable": true, "network": "mintegral", "type": "rewarded", "ad_unit": "462372", "timeout_ms": 10000},
    {"enable": true, "network": "unity", "type": "rewarded", "ad_unit": "rewardedVideo", "timeout_ms": 10000}
  ]
}
```

- `list_ads` là thứ tự ưu tiên. `network`: `admob`, `pangle`, `mintegral`, `unity`. `type`: `inter`, `app_open`, `rewarded`. Đổi mạng chính bằng cách đổi thứ tự, tắt một mạng bằng `enable: false`.
- `ad_splash` chỉ nhận `inter`, `app_open`. `ad_reward_freeze` chỉ nhận `rewarded`. Chỉ AdMob hỗ trợ `app_open`.
- `from_session` 1–10, `min_gap_ms` 0–86400000, `total_timeout_ms` 3000–30000, `timeout_ms` 1000–30000. Số thiếu hoặc ngoài khoảng thì dùng mặc định của riêng trường đó.
- Bước sai (mạng lạ, loại không hợp vị trí, thiếu mã) thì bỏ riêng bước đó. JSON hỏng, hoặc có bước mà không bước nào dùng được, thì dùng cả giá trị mặc định. `list_ads` rỗng nghĩa là tắt vị trí đó.
- Đọc JSON bằng `org.json` có sẵn, không thêm thư viện.

## 3. Ads

### 3.1 Cấu trúc
```
AdNetwork: name, initialize(), preload(), isReady(format), show(activity, format): AdResult
AdManager: đi theo list_ads của từng vị trí, giữ luật tần suất, ghi event
```
- `AdFormat`: `INTERSTITIAL`, `APP_OPEN`, `REWARDED`. `AdResult`: `Shown(rewarded: Boolean)`, `Failed(reason)`.
- Thêm mạng mới chỉ cần thêm một class `AdNetwork`. Không dùng thư viện ads ngoài SDK chính thức của từng mạng. Không dùng mediation, để mỗi mạng chỉ có một đường.
- Khởi tạo và gọi SDK trên background thread. Callback của GMA Next-Gen chạy ở background thread, đụng UI thì chuyển về Main.

### 3.2 AdMob
- SDK `com.google.android.libraries.ads.mobile.sdk:ads-mobile-sdk` 1.7.0. App ID `ca-app-pub-3940256099942544~3347511713`.
- Interstitial `ca-app-pub-3940256099942544/1033173712`, rewarded `ca-app-pub-3940256099942544/5224354917`, app open `ca-app-pub-3940256099942544/9257395921`.
- **Bắt buộc dùng Preloading API của Google:** `InterstitialAdPreloader`, `AppOpenAdPreloader` và `RewardedAdPreloader`, `PreloadConfiguration(adRequest, bufferSize = 1)`.
  - `start(id, config, callback)` đúng một lần sau khi SDK khởi tạo xong. SDK tự tải lại, không tự viết vòng thử lại.
  - Không gọi `start`, `pollAd`, `destroy` bên trong `PreloadCallback`.
  - Chỉ gọi `pollAd` đúng lúc hiện. Không giữ ad. Kiểm tra bằng `isAdAvailable`.
- Loại `play-services-ads` và `play-services-ads-lite` khỏi mọi dependency.

### 3.3 Pangle
- SDK `com.pangle.global:pag-sdk`, bắt đầu từ 8.2.0.4 (đã chạy cùng GMA Next-Gen 1.7.0 ở project khác của chủ dự án). Maven `https://artifact.bytedance.com/repository/pangle/`, chỉ cho group `com.pangle.global` và group mà nó cần.
- Khởi tạo muộn: mỗi SDK thêm vào làm splash chậm hơn. SDK Pangle chỉ khởi tạo khi tới lượt bước Pangle của `ad_splash` (mục 1.1 bước 6), hoặc sau khi rời splash nếu `ad_reward_freeze` có bước Pangle.
- App ID test `8025677`, interstitial `980088188`, rewarded `980088192`.
- Tải sẵn 1 quảng cáo mỗi loại, hiện xong hoặc hết hạn thì tải lại. Tải lỗi thì chờ 30 giây, 60 giây rồi thôi đến lần mở sau.
- Lý do chọn: Pangle là mạng quảng cáo của TikTok, hợp với nguồn user từ TikTok Ads.

### 3.3.1 Mintegral
- SDK `com.mbridge.msdk.oversea:mbridge_android_sdk`, bắt đầu từ 17.1.81. Maven `https://dl-maven-android.mintegral.com/repository/mbridge_android_sdk_oversea`, chỉ cho group của Mintegral.
- Mã test công khai: App ID `144002`, App Key `7c22942b749fe6a6e361b675e96b3ee9`, interstitial `462374`, rewarded `462372`. App Key này là khóa mẫu ai cũng dùng được, không phải khóa riêng. Ghi chú như vậy ngay cạnh hằng số.

### 3.3.2 Unity Ads
- SDK `com.unity3d.ads:unity-ads`, bắt đầu từ 4.22.0, từ Maven Central. API mới: `InitializationConfiguration.Builder(gameId).withTestMode(true)`, `InterstitialAd.load`, `RewardedAd.load`, `show(activity, ShowConfiguration, listener)`. Không dùng API cũ `IUnityAds...Listener`.
- Game ID mẫu trong repo chính thức của Unity: `14851`. Placement `video` (interstitial), `rewardedVideo` (rewarded). **Luôn để test mode bật**, vì đây không phải tài khoản của mình.
- Đây là SDK Unity Ads đi trực tiếp, không phải LevelPlay. Không thêm LevelPlay hay mediation nào.

### 3.3.3 Luật chung cho mọi mạng ngoài AdMob
- Khởi tạo muộn như Pangle: chỉ khi tới lượt bước của mạng đó. Mạng không có bước nào đang bật thì không khởi tạo.
- Màn quảng cáo theo mục 3.5.1. Mỗi mạng là một class `AdNetwork`, không để kiểu dữ liệu của SDK lọt ra ngoài class đó.
- Mã test không có quảng cáo trả về là chuyện có thể xảy ra. Khi đó phải báo lỗi để sang bước kế, không treo.
- Không thêm Meta Audience Network: mạng này chỉ bán quảng cáo qua đấu giá (bidding), không gọi thẳng theo thứ tự được, và không có placement test dùng chung.

### 3.4 Chọn quảng cáo theo bước
- **Splash đứng chờ tới khi quảng cáo tải xong, tối đa `total_timeout_ms` (30 giây)** (tổng 30 giây, mỗi bước 20 giây). Quảng cáo về lúc nào thì hiện lúc đó. Mọi bước đều lỗi thì vào app ngay, không chờ cho đủ giờ. Lần mở không được phép có quảng cáo (Plus, tắt ads, chưa đủ `min_gap_ms`, chưa đủ `from_session`) thì không chờ.
- Mọi vị trí tải lần lượt theo mục 1.1 bước 6: bước sau chỉ tải khi bước trước lỗi hoặc hết giờ. Có 4 mạng, tải cùng lúc sẽ khởi tạo cả 4 SDK. Mỗi bước một `preloadId` riêng, kể cả khi hai bước trùng mã.
- Đến lúc hiện, lấy bước đầu tiên theo thứ tự `list_ads` đã sẵn sàng. Bước đứng trước chưa sẵn sàng thì chờ nó tối đa `timeout_ms` tính từ lúc bắt đầu tải, báo lỗi thì bỏ qua ngay. `total_timeout_ms` luôn là mức chặn cuối.
- `show` lỗi thì thử bước kế tiếp đúng một lượt, không lặp.
- Chỉ khởi tạo SDK của mạng có ít nhất một bước đang bật.
- Event `ad_show` ghi đúng `format` và `network` của bước đã hiện.

### 3.5 Interstitial lúc mở app
1. Splash hiện. Song song: đọc cờ onboarding, fetch Remote Config.
2. Khởi tạo SDK và tải theo mục 1.1.
3. Có quảng cáo thì hiện ngay, đè lên splash. **Không giữ splash thêm** khi có mạng: setup xong lúc nào đi lúc đó. Hết `total_timeout_ms` (tính từ lúc splash hiện) mà chưa có thì đi tiếp. Thanh chạy trên splash phải chạy liên tục suốt lúc chờ, không đứng yên và không đầy trước khi xong. Quảng cáo về sau khi đã vào app thì không hiện.
4. Quảng cáo **vừa hiện lên** (SDK báo đã hiện) thì chuyển ngay sang màn kế ở phía sau quảng cáo. User đóng quảng cáo là thấy màn mới luôn, không thấy lại splash.
5. Không hiện được, lỗi, hoặc hết giờ thì sang màn kế như bình thường. Bước sang màn kế xảy ra **đúng một lần**, kể cả khi SDK báo hiện rồi lại báo lỗi, hoặc báo đóng 2 lần.

- Màn kế ở phía sau chưa được làm gì cần user nhìn thấy: hiệu ứng, banner, hộp thoại, bàn phím chỉ chạy sau khi quảng cáo đóng. `screen_view` cũng ghi lúc đó.
- Video có thưởng bắt đầu tải sau khi quảng cáo đóng, không phải lúc chuyển màn.
- Dưới cùng của splash có dòng `An ad may show after this screen`. Chỉ hiện khi lần mở này có thể có quảng cáo: không hiện khi là Plus, `ads_enabled` hoặc `ad_splash` tắt, chưa đủ `from_session`, chưa đủ `min_gap_ms`, `no_monetization` bật, hoặc máy không có mạng. Quyết định từ cấu hình đã lưu ngay khi splash hiện, không nhấp nháy khi cấu hình mới về.

- Không hiện khi: tắt bằng config, là Plus, chưa đủ `from_session`, chưa đủ `min_gap_ms`, hoặc máy không có mạng mà `require_internet` tắt. Khi đó chạy xong setup là sang màn kế ngay.
- Không có mạng mà app không bị chặn (Plus, `ads_enabled` tắt, `require_internet` tắt): setup xong gần như tức thì, nên giữ splash đủ `splash_min_ms` tính từ lúc splash mở, để logo không nháy.
- `min_gap_ms` tính từ quảng cáo toàn màn hình gần nhất, kể cả video nhận freeze.
- App đang ở nền lúc quảng cáo sẵn sàng thì không hiện. Quay lại thì sang màn kế luôn.
- Chỉ tính khi app khởi động mới. Xoay máy, hoặc quay lại app đang mở, không hiện lại.
- Mở app từ thông báo vẫn đi qua luồng này như bình thường.

### 3.5.1 Quảng cáo phủ kín màn hình

Áp dụng cho interstitial, app open, rewarded của **mọi mạng**.

- Cả màn hình chỉ có quảng cáo trên nền đen. Không lộ màu hay nội dung của app ở mép nào, gồm cả vùng thanh trạng thái, tai thỏ, thanh điều hướng.
- **Quảng cáo nằm giữa màn theo chiều dọc.** Tâm của phần nội dung quảng cáo lệch tâm màn hình không quá 1,5% chiều cao màn. Đo trên ảnh chụp máy thật.
- Không kéo giãn, phóng to, cắt hay đổi kích thước nội dung quảng cáo. Quảng cáo test của Google có ảnh cỡ cố định nên có viền đen, vậy là đúng.
- AdMob: khai lại `com.google.android.libraries.ads.mobile.sdk.common.AdActivity` trong manifest với `tools:replace="android:theme"` và theme riêng, parent `@android:style/Theme.Black.NoTitleBar.Fullscreen`, cửa sổ đục (`windowIsTranslucent` false), `windowBackground` đen, `forceDarkAllowed` false.
- Đã đo trên máy 720×1600, Android 11: SDK vẽ quảng cáo trong khung cao 1460 px, đã trừ thanh trạng thái 64 px và thanh điều hướng 76 px, và đặt khung ở mép trên cửa sổ.
  - Theme gốc của SDK: cửa sổ bắt đầu dưới thanh trạng thái, quảng cáo ở giữa (tâm 793), nhưng dải phía trên lộ màu của app.
  - Theme có `windowLayoutInDisplayCutoutMode` là `shortEdges`: hết lộ màu, nhưng quảng cáo bị đẩy lên 64 px (tâm 729).
- Cách thử trước: bỏ `shortEdges`, `windowTranslucentStatus` và `windowDrawsSystemBarBackgrounds`, giữ cửa sổ đục nền đen, để phần ngoài cửa sổ do hệ thống tô đen. Nếu chưa đúng thì giữ `shortEdges` và thêm khoảng đệm trên đúng bằng thanh trạng thái cho `android.R.id.content` của `AdActivity`, qua `ActivityLifecycleCallbacks`, không chạm vào view của SDK.
- Không dùng theme AppCompat hay Material cho màn này: trên máy Android 11 đã từng làm video có thưởng không chạy nên không trả thưởng.
- Đóng quảng cáo thì thanh trạng thái của app trở lại đúng như trước, chữ và icon màu tối.

### 3.6 Video nhận freeze
- Lối vào: chạm chip freeze ở Home, trong sheet giải thích có nút `Watch a video, get a freeze`.
- Bấm nút thì hiện màn chờ quảng cáo (màn 33) khoảng 1 giây rồi mới mở video, để user không chạm nhầm vào quảng cáo. Màn chờ chặn chạm và back. Mở video lỗi thì đóng màn chờ, nút chuyển về `No video right now`. Tối đa 3 giây, không bao giờ kẹt.
- Xem hết video (SDK báo có thưởng) thì được 1 freeze. Đóng giữa chừng thì không được, không trách.
- Mỗi ngày tối đa 1 freeze theo cách này. Đang có đủ 2 thì nút tắt, ghi `You're full`. Đã lấy hôm nay thì ghi `Come back tomorrow`.
- Chưa có quảng cáo thì nút hiện `Loading a video…`, sau 10 giây đổi thành `No video right now`, chạm để thử lại.
- Plus: nút là `Add a freeze`, không phải xem video, cùng giới hạn 1 lần mỗi ngày.
- `ads_enabled` tắt hoặc `ad_reward_freeze` tắt thì ẩn nút, trừ khi là Plus.

### 3.7 Interstitial khi chuyển màn (từ Home trở đi)

- Mọi lần đổi màn sau khi đã vào Home đều là một cơ hội: Home, Templates, Form, Detail, Settings, Archive. Tính cả đi tới, nút back trên màn, back của máy, lưu form. Không tính: splash, onboarding, từ onboarding sang Home, mở hay đóng paywall, sheet, hộp thoại.
- Chỉ hiện khi cách quảng cáo toàn màn hình gần nhất ít nhất `min_gap_ms` (30 giây). Quảng cáo lúc mở app, app open khi quay lại và video đều tính vào mốc này, dùng chung chỗ lưu đang có.
- **Không bao giờ chờ.** Chuyển màn ngay lập tức. Quảng cáo đã sẵn sàng thì hiện đè lên, màn mới mở sẵn phía sau. Chưa có thì thôi.
- Gọi ở một chỗ duy nhất trong điều hướng của `MainActivity`, không gắn vào từng màn.
- Việc cần user nhìn thấy (bàn phím, snackbar, sheet `All done`, hiệu ứng) chờ `isAdOpen` về false, giống mục 3.5.
- Tải trước khi Home hiện và không có quảng cáo nào đang mở, lần lượt theo `list_ads` như mục 3.4, dừng ở mạng đầu tiên có quảng cáo. Hiện xong thì tải cái kế. `preloadId` riêng, không dùng chung với splash.

### 3.8 App Open khi quay lại app

- App xuống nền rồi quay lại, và màn đang mở là từ Home trở đi: hiện app open đã tải sẵn. Chưa có thì không chờ, vào app như thường. Splash và onboarding không có.
- Theo dõi bằng `ProcessLifecycleOwner` hoặc cách tương đương ở mức tiến trình. Xoay máy không tính.
- Bỏ qua đúng một lần quay lại khi chính app đưa user đi: mở link chính sách, cài đặt thông báo, bảng mạng, hộp thoại xin quyền, hoặc user bấm vào một quảng cáo. Chỉ đặt cờ bỏ qua khi màn ngoài mở được thật.
- Không hiện khi quảng cáo toàn màn hình khác đang mở hoặc vừa đóng, khi paywall hay hộp thoại mua đang mở, khi hộp thoại mất mạng đang hiện.
- `min_gap_ms` mặc định 0. Hiện xong thì ghi mốc để interstitial chuyển màn không nổ ngay sau đó.

### 3.9 Native có ảnh ở onboarding

- Vị trí: đáy mọi bước onboarding, **dưới** nút chính, cách nút 16dp để không bấm nhầm. Kiểu dáng theo mục 3.12. Splash có native riêng, mục 3.11. Từ Home trở đi không có.
- Chỉ AdMob (`NativeAdPreloader`, `NativeAdView`, `MediaView` của GMA Next-Gen, xem mã trong jar của SDK nếu thiếu tài liệu). Đặt trong Compose bằng `AndroidView`.
- Bố cục `medium_media_left` ở mục 3.12. Nhãn `Ad` luôn thấy.
- Phần nội dung onboarding phía trên cuộn được, nút chính luôn thấy đủ, kể cả cỡ chữ 1.3.
- Lúc bắt đầu tải: theo mục 3.11. Đang tải thì giữ chỗ bằng khung mờ cùng chiều cao để màn không nhảy. Lỗi hoặc quá 15 giây thì thu gọn khung.
- Một quảng cáo dùng chung cho cả onboarding, không tải lại ở mỗi bước. Rời onboarding thì hủy.
- Không hiện khi `ads_enabled` tắt, vị trí tắt, là Plus, hoặc `no_monetization` bật.

### 3.10 Cấu hình ba vị trí mới

Cùng định dạng và cách kiểm tra với mục 2.1. `ad_native_onboarding` chỉ nhận `native`, `ad_app_open_resume` chỉ nhận `app_open`, `ad_inter_nav` chỉ nhận `inter`. `native` và `app_open` chỉ có ở AdMob. `placement` trong analytics: `nav`, `resume`, `onboarding`. `ad_skip` không ghi `reason=cap` cho `nav`, vì sẽ quá nhiều.

`ad_inter_nav`:
```json
{"enable": true, "min_gap_ms": 30000, "list_ads": [
  {"enable": true, "network": "admob", "type": "inter", "ad_unit": "ca-app-pub-3940256099942544/1033173712", "timeout_ms": 20000},
  {"enable": true, "network": "pangle", "type": "inter", "ad_unit": "980088188", "timeout_ms": 20000},
  {"enable": true, "network": "mintegral", "type": "inter", "ad_unit": "462374", "timeout_ms": 20000},
  {"enable": true, "network": "unity", "type": "inter", "ad_unit": "video", "timeout_ms": 20000}]}
```
`ad_app_open_resume`:
```json
{"enable": true, "min_gap_ms": 0, "list_ads": [
  {"enable": true, "network": "admob", "type": "app_open", "ad_unit": "ca-app-pub-3940256099942544/9257395921", "timeout_ms": 20000}]}
```
`ad_native_onboarding`:
```json
{"enable": true, "list_ads": [
  {"enable": true, "network": "admob", "type": "native", "ad_unit": "ca-app-pub-3940256099942544/1044960115", "timeout_ms": 15000},
  {"enable": true, "network": "admob", "type": "native", "ad_unit": "ca-app-pub-3940256099942544/2247696110", "timeout_ms": 15000}]}
```

### 3.11 Native ở splash

- Vị trí: đáy splash, **ngay dưới** dòng `An ad may show after this screen`, **dính sát đáy và hai cạnh màn hình** theo mục 3.12. Thứ tự từ trên xuống: logo và thanh tải, dòng chữ, native. Dòng chữ cách native 12dp.
- Bố cục `medium_media_top` ở mục 3.12. Đang tải thì giữ chỗ bằng khung cùng hình dạng và chiều cao, logo và dòng chữ không nhảy khi quảng cáo về.
- Khối logo nằm giữa phần còn lại phía trên dòng chữ, không bị đè ở màn 360×640dp và cỡ chữ 1.3.
- **Splash chờ cả hai:** native splash và quảng cáo toàn màn hình (`ad_splash`) đều có kết quả thì mới đi tiếp. Có kết quả nghĩa là đã tải xong, hoặc mọi bước đều lỗi. Tổng thời gian chờ vẫn là `total_timeout_ms` của `ad_splash` (30 giây), dùng chung một đồng hồ. Hết giờ thì đi tiếp với cái đang có: có interstitial thì hiện, không có thì vào app.
- Hai quảng cáo tải song song. Trong mỗi vị trí vẫn lần lượt theo `list_ads`.
- Native đã hiện thì phải ở trên màn ít nhất `min_show_ms` (mặc định 1000, khoảng 0–5000) rồi mới mở interstitial, để user kịp thấy và không bấm nhầm. Phần chờ này vẫn nằm trong 30 giây.
- Lần mở không được phép có quảng cáo toàn màn hình (Plus, tắt ads, chưa đủ `from_session` hay `min_gap_ms`, consent từ chối, không có mạng, `no_monetization`) thì cũng không có native splash và không chờ.
- Tắt riêng `ad_native_splash` thì splash như cũ: chỉ chờ interstitial, dòng chữ nằm cách mép an toàn 24.
- User bấm vào native splash rồi quay lại: không hiện interstitial của lần mở đó, vào thẳng màn kế.
- Native splash và native onboarding là hai quảng cáo riêng. Native onboarding bắt đầu tải ngay khi native splash có kết quả, chỉ khi onboarding chưa xong, để vào onboarding là có sẵn. Rời splash thì hủy native splash.
- Màn kế vẫn mở sẵn phía sau interstitial, mục 3.5 bước 4 giữ nguyên.
- Tắt popup kiểm tra native của SDK ở cả debug và release: gọi `setNativeValidatorDisabled()` trên `InitializationConfig.Builder`. Popup này hiện với quảng cáo test và che nút của app.
- `placement` trong analytics: `splash_native`.

`ad_native_splash`, cùng định dạng và cách kiểm tra với mục 3.10, chỉ nhận `native`:
```json
{"enable": true, "min_show_ms": 1000, "list_ads": [
  {"enable": true, "network": "admob", "type": "native", "ad_unit": "ca-app-pub-3940256099942544/2247696110", "timeout_ms": 15000},
  {"enable": true, "network": "admob", "type": "native", "ad_unit": "ca-app-pub-3940256099942544/1044960115", "timeout_ms": 15000}]}
```

### 3.12 Kiểu dáng native

Dùng chung cho splash và onboarding.

- **Dính sát mép:** rộng hết màn hình, không lề trái phải, không lề dưới, không bo góc, không bóng. Có **nền và viền riêng để tách khỏi nội dung app**: thêm vào theme `adBg` = `#FFF4D1` (vàng kem, khác cả nền xám, thẻ trắng và nền splash) và `adBorder` = `#C99A14`. Viền trên dày 2dp màu `adBorder`.
- Nền `adBg` kéo dài **ra sau thanh điều hướng của máy**, nên không hở một dải màu của app ở đáy. Nội dung và nút của quảng cáo vẫn nằm trên thanh điều hướng, không bị che. Đúng cả với điều hướng 3 nút và điều hướng cử chỉ.
- Đệm trong 12dp. Tiêu đề Figtree đậm 14, màu ink. Nội dung 12, màu ink2. Nhãn `Ad` nằm **bên phải tiêu đề**, nền trắng, viền 1dp `adBorder`, chữ ink, bo 4.
- Nút CTA: cao 44, rộng hết phần nội dung, **nền brand, chữ ink đậm**, bo tròn hết cỡ. Không dùng nút xám.
- Ảnh trong `MediaView` lấp đầy khung (`CENTER_CROP`), bo góc 8, không để viền đen quanh ảnh.
- Hai bố cục, chọn bằng khóa `type_layout` của từng vị trí trên Remote Config, giá trị lạ thì dùng mặc định của vị trí đó:
  - `medium_media_left`, mặc định của onboarding: `MediaView` 130×130 bên trái, bên phải là tiêu đề tối đa 2 dòng cùng nhãn `Ad`, dưới là nội dung tối đa 3 dòng, cuối cùng là CTA. Tổng cao 210dp cộng viền.
  - `medium_media_top`, mặc định của splash: hàng đầu là tiêu đề 1 dòng, tên nhà quảng cáo 1 dòng nếu có, nhãn `Ad` bên phải; rồi nội dung tối đa 2 dòng; `MediaView` rộng hết, cao theo tỉ lệ 16:9; cuối cùng là CTA. Màn thấp hơn 720dp thì `MediaView` cao 130dp.
- **Ẩn thanh điều hướng của máy trong cả app:** ẩn `navigationBars()`, giữ thanh trạng thái, `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` (vuốt từ đáy lên thì hiện tạm). Gọi lúc mở `MainActivity` và mỗi lần cửa sổ được focus lại, vì hệ thống tự hiện lại sau hộp thoại, quảng cáo hay khi quay lại app. Hộp thoại và sheet có cửa sổ riêng nên cũng phải ẩn ở đó (`KeepDialogWindowLight`), để thanh không chớp lên khi mở và đóng.
- Khi thanh đã ẩn thì khoảng an toàn dưới bằng 0. Mọi nút, danh sách và sheet ở đáy vẫn phải cách mép dưới ít nhất 16dp. Riêng native thì dính sát mép.
- Bàn phím mở ra thì ô nhập và nút lưu vẫn nằm trên bàn phím.
- Khung chờ có cùng chiều cao với bố cục đang chọn: cùng nền `adBg` và viền, các khối màu `adBorder` độ mờ 16% đúng chỗ của ảnh, chữ và nút, nhấp nháy nhẹ. Tắt hiệu ứng trong máy thì đứng yên.
- `list_ads` mặc định của cả hai vị trí: mã native ảnh (`2247696110`) trước, mã video (`1044960115`) sau, vì video đứng trong khung vuông có viền đen.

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

Cửa hàng giả lập có 3 sản phẩm. Paywall bán gói nào thì theo `product_id_list`.

| `product_id` | Chu kỳ | Giá | `offer_id` có thể dùng |
|---|---|---|---|
| `plus_yearly` | năm | 29.99 USD | `trial_7d`: miễn phí 7 ngày |
| `plus_monthly` | tháng | 4.99 USD | `trial_7d` |
| `plus_weekly` | tuần | 2.99 USD | không có |

`product_id_list` mặc định:
```json
[
  {
    "product_id": "plus_yearly",
    "offer_id": "trial_7d",
    "type": "subscription"
  },
  {
    "product_id": "plus_monthly",
    "offer_id": "",
    "type": "subscription"
  }
]
```

- Khớp theo `product_id`, không theo vị trí trong danh sách. Mã lạ, trùng, hoặc `type` khác `subscription` thì bỏ riêng dòng đó. JSON hỏng hoặc không còn dòng nào thì dùng mặc định. `offer_id` lạ hoặc rỗng nghĩa là không dùng thử.
- **Giá, chu kỳ, dùng thử chỉ lấy từ `BillingRepository`.** Không viết số tiền hay phần trăm vào `strings.xml`, giao diện hay Remote Config.
- Nhãn giảm giá tính từ giá thật: so gói đang xét với gói có chu kỳ ngắn hơn liền kề đang bán, quy về cùng một năm, làm tròn xuống. Không rẻ hơn hoặc chỉ có 1 gói thì không có nhãn. Mặc định ra `Save 49%`.
- Dòng phụ gói năm: giá chia 12, định dạng theo đơn vị tiền của sản phẩm, mặc định `$2.50/month`.
- Chưa lấy được giá thì hiện `Prices aren't available right now` và nút `Try again`, nút mua tắt. Không bao giờ hiện giá 0.

Plus có 3 quyền lợi, đều có thật trong app: không quảng cáo, không giới hạn habit, thêm freeze không cần xem video.

### 5.2 Khi nào mở

| `trigger` | Khi nào |
|---|---|
| `onboarding` | Sau màn 05 (hoặc `I'll do it later`), một lần duy nhất, trước khi vào Home. Bỏ qua onboarding thì không mở |
| `habit_limit` | Tạo hoặc khôi phục habit khi đã đủ `free_habit_limit` habit đang dùng |
| `freeze` | Dòng `Skip the videos with Plus` trong sheet freeze |
| `settings` | Dòng `Get Plus` trong Settings |

- Tiêu đề đổi theo chỗ mở, để user hiểu vì sao thấy màn này: `habit_limit` ghi `Room for more habits` và `You're using all 5 free habits.` (số lấy từ config), `freeze` ghi `Skip the videos`, còn lại `Keep every streak`.
- `paywall_enabled` tắt nghĩa là không bán gì, nên không được khóa thứ gì. Tắt ads không làm mất paywall, và ngược lại.
- Đóng thì về đúng chỗ đã mở. Nút X hiện ngay, không đếm ngược, back của máy cũng đóng.
- User đã có nhiều habit hơn giới hạn thì giữ hết, chỉ không thêm được.
- Đã là Plus: không mở paywall nữa. Settings ghi `You have Plus`, bấm vào thấy gói, giá, ngày bắt đầu, đang dùng thử thì có `Free until <ngày>`, và mục `Cancel test subscription`.

### 5.3 Mua giả lập
- Interface `BillingRepository`: `connect(products)`, `plusStatus: Flow<PlusStatus>`, `products(): ProductsResult`, `buy(productId, offerId): PurchaseResult`, `restore()`, `cancel()`. Sau này thay bằng Google Play Billing mà không đổi màn hình.
- `Product`: `id`, `priceMicros`, `currency`, `period`, `trialDays`. `PurchaseResult`: `Success`, `Cancelled`, `Failed(message)`. User tự đóng hộp thoại là `Cancelled`, không báo lỗi.
- Mua xong thì ghi trạng thái ngay, kể cả khi user đã rời paywall hoặc xoay máy.
- Splash đọc xong trạng thái Plus rồi mới quyết định có khởi tạo ads hay không. Đọc lỗi thì giữ trạng thái đã lưu, không hạ user xuống miễn phí.
- Bấm mua 2 lần nhanh chỉ mở 1 hộp thoại.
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
| `ad_skip` | `placement`, `reason` (disabled, plus, consent, cap, offline, timeout, background, error) | Vì sao không có quảng cáo |
| `ad_revenue` | `placement`, `network`, `value`, `currency` | Doanh thu mỗi lượt, khi SDK có báo |
| `paywall_view` | `trigger`, `plans` | |
| `paywall_close` | `trigger`, `seconds` | |
| `purchase_start` | `plan`, `has_trial`, `trigger` | |
| `purchase_fail` | `plan`, `trigger`, `reason` (cancelled, error) | Đổi ý hay bị lỗi |
| `purchase_mock` | `plan`, `has_trial`, `trigger`, `value`, `currency` | Mua giả lập. Không dùng `purchase` để số liệu doanh thu thật không bị bẩn |
| `habit_limit_hit` | `limit` | |

- Thuộc tính user: `is_plus`, `goal`, `habit_count_bucket` (0, 1, 2-3, 4-5, 6+).
- `freeze_used`, `streak_lost`, `all_done` mỗi ngày chỉ ghi một lần, dùng chung chỗ lưu ngày đã hiện banner.
- `screen_view` gửi tay theo tên màn, tắt phần tự gửi theo Activity vì app chỉ có một Activity.

## 7. Công cụ thử (chỉ bản debug)

Dòng `Test tools` ở cuối Settings, không có trong bản release. Để người chấm bài thử nhanh:
- Firebase đang nối hay chưa. Từng khóa Remote Config, giá trị, lấy từ đâu (remote, default).
- Chọn mạng: `Remote`, `AdMob only`, `Pangle only`, `Mintegral only`, `Unity only`: lọc `list_ads` theo mạng. Áp dụng từ lần mở app sau.
- Từng bước của mọi vị trí quảng cáo: mạng, loại, trạng thái (đang tải, sẵn sàng, lỗi gì).
- Nút: tải lại Remote Config, hiện interstitial, hiện video, mở paywall.
- 20 dòng log ads gần nhất: mạng, loại, kết quả.
- Công tắc `Turn off ads and paywall`.

Bản debug nhận thêm intent extra `no_monetization` (true hoặc false): bật hoặc tắt công tắc trên và lưu lại, có tác dụng ngay trong lần mở đó. Không có extra thì giữ nguyên. Test tự động trên máy dùng cái này. Bản release bỏ qua extra.

Bản debug còn nhận extra `ad_network` (`admob`, `pangle`, `mintegral`, `unity`): lần mở đó chỉ giữ các bước của mạng này trong `ad_splash` và `ad_reward_freeze`, kể cả khi Firebase không có mạng đó thì lấy bước mặc định trong app. Không lưu lại. Bản release bỏ qua.

## 8. Rủi ro đã biết, ghi trong tài liệu nộp

- Đề yêu cầu interstitial ngay khi mở app. Trang hướng dẫn hiện tại của AdMob xếp interstitial lúc mở app vào loại không cho phép và khuyên dùng App Open ad. App đặt quảng cáo trên màn splash không có gì để bấm, dùng mã test. Trước khi phát hành thật nên đổi sang App Open ad: chỉ cần sửa `ad_splash` trên Firebase, đưa bước `app_open` lên đầu và tắt các bước `inter`.
- Đã gắn UMP nhưng App ID test không có form. Trước khi phát hành phải tạo thông báo cho các bang của Mỹ trong AdMob, và thử với App ID thật.
- Pangle, Mintegral, Unity Ads và quyền `AD_ID` phải khai trong mục Data safety của Play.

- `require_internet` bật thì user không check-in trong app được khi không có mạng, ví dụ trên máy bay, và có thể mất streak vì chuyện đó. Nút `Done` trên thông báo vẫn dùng được. Tắt được từ Firebase, nên đo A/B: tỷ lệ quay lại so với doanh thu quảng cáo.

## 9. Bản release

- Ký bằng `keystore.properties` ở thư mục gốc (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). File này và keystore không commit. Không bao giờ ghi mật khẩu vào `build.gradle.kts`.
- Không có `keystore.properties` thì bản release ký bằng khóa debug, để máy khác vẫn build và cài được.
- Tên file: `HabitTracker-<versionName>-<buildType>.apk`. Không gắn ngày vào tên, vì làm hỏng configuration cache.
- `org.gradle.jvmargs` dùng `-Xmx4096m`, vì có nhiều SDK.
- Một `applicationId`, không chia flavor. Mọi mã ads đều là mã test, và `google-services.json` chỉ có một package.

## 10. Thông báo từ Firebase (FCM)

Dùng để gọi lại user đã bỏ app, gửi từ Firebase Console theo nhóm Analytics. Nhắc giờ hằng ngày vẫn chạy trong máy, không phụ thuộc FCM.

- Kênh riêng `news`, tên `News and offers`, tầm quan trọng mặc định, không kêu. Tách khỏi kênh nhắc giờ để user tắt riêng trong cài đặt máy.
- App đang mở: `FirebaseMessagingService` tự hiện thông báo. App ở nền hoặc đã tắt: hệ thống tự hiện, nên manifest phải khai `default_notification_channel_id`, `default_notification_icon`, `default_notification_color`.
- Icon nhỏ dùng đúng icon một màu của thông báo nhắc giờ, không dùng icon launcher.
- Tin chỉ có `data`, hoặc thiếu cả tiêu đề lẫn nội dung thì bỏ qua, không hiện thông báo trống.
- Chạm vào thì mở app qua splash như bình thường. App đang mở thì chỉ đưa ra trước, không mở lại và không hiện lại quảng cáo.
- Không xin thêm quyền. Quyền thông báo vẫn chỉ xin khi user bật nhắc giờ. Chưa có quyền thì push không hiện, không văng.
- Token chỉ hiện trong Test tools của bản debug, có nút copy. Không ghi Logcat, không gửi đi đâu.
- Không có `google-services.json` thì app vẫn chạy, Test tools ghi `Firebase is not connected`.

## 11. Task theo commit

21. `feat: remote config with safe defaults`
22. `feat: analytics events`
23. `feat: app open interstitial with AdMob preloading`, gồm cả cấu hình ads theo vị trí từ Remote Config
24. `feat: Pangle network and switching`
25. `feat: extra freezes in the streak rules`
26. `feat: Plus status with mock billing`
27. `feat: paywall`
28. `feat: watch a video for a freeze`
29. `feat: test tools`
30. `chore: release build and signing`
31. `feat: Firebase push notifications`
33. `feat: startup order and ads consent`, làm trước task 27
34. `feat: no internet dialog`, làm trước task 27
35. `perf: faster cold start`, làm trước task 24, sau task 30
36. Bỏ, không làm: bản release đã lên khung hình đầu trong 0,7 giây (đo ngày 2026-12-26, mục tiêu là 2 giây).
37. `feat: Mintegral and Unity Ads networks`, sau task 24
