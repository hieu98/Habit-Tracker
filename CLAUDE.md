# Habit Tracker (Android)

App habit tracker cho user 18–30 ở Mỹ. Spec chức năng: `docs/SPEC.md`. Đọc phần liên quan trước khi code.
Thông số giao diện: `docs/DESIGN.md`. Đọc trước khi code bất kỳ màn nào, không cần mở Figma.
Spec và code khác nhau thì dừng lại hỏi, không tự chọn bên nào đúng.
Project được tạo ban đầu bằng XML + Fragment; task 1 chuyển sang Compose. Xem skill `project-base`.

## Stack
- Kotlin, Jetpack Compose, Material 3, MVVM + StateFlow
- Room, DataStore, Koin (không dùng Hilt), Coroutines
- minSdk 26 để dùng thẳng `java.time`, không cần desugaring
- Phiên bản thư viện chỉ khai báo ở `gradle/libs.versions.toml`

## Cấu trúc
Một module `app`, package gốc `com.hdt.habittracker`, chia theo package:
- `domain/`: model, `StreakCalculator`. Kotlin thuần, cấm import `android.*`
- `data/`: Room, DataStore, repository
- `feature/<tên>/`: Screen, ViewModel, UiState
- `core/`: theme, thời gian, thông báo
- `di/`: Koin module

Chiều phụ thuộc: `feature` → `domain` ← `data`. Composable không gọi DAO.

## Luật không được phá
1. `CheckIn.localDate` lưu lúc check-in và không bao giờ tính lại theo múi giờ mới.
2. Không lưu số streak hay số freeze. Luôn tính bằng `StreakCalculator` từ check-in.
3. Không gọi trực tiếp `LocalDate.now()`, `Instant.now()`, `ZoneId.systemDefault()` ngoài `core/time`. Nơi khác nhận thời gian qua inject.
4. Chênh ngày tính bằng `LocalDate`, không lấy số giờ chia 24.
5. Xóa habit là xóa mềm. Hủy check-in là xóa hẳn dòng.
6. Chữ hiển thị nằm trong `strings.xml`, tiếng Anh. Lời nhắn mất streak không trách user.
7. Không XML layout, Fragment, View binding hay AppCompat. Toàn bộ giao diện là Compose, một `MainActivity`.
8. Không commit `google-services.json`, keystore, API key, `local.properties`.

## Lệnh
- Unit test: `./gradlew testDebugUnitTest`
- Lint: `./gradlew lintDebug`
- Build: `./gradlew assembleDebug`

## Cách làm việc
- Chạy qua `harness/run.py` thì harness lo phần commit và kiểm tra, xem `harness/README.md`. Làm tay thì dùng `/task`.
- Mỗi lần làm đúng 1 task trong mục 7 của spec. Không làm lấn sang task sau.
- Logic trong `domain/` viết test trước, thấy test đỏ rồi mới viết code.
- Không sửa kết quả mong đợi của 20 ca streak để test qua. Nghi ca nào sai thì báo.
- Chạy test và build xong mới được nói là hoàn thành. Lỗi thì đưa nguyên output.
- Một commit một ý, dạng `feat: ...`, `fix: ...`, `test: ...`, `chore: ...`.
- Chưa cần ads, paywall, Firebase. Phần đó có spec riêng.

## Skill
Nằm trong `.claude/skills`, nguồn ở `.claude/third_party/README.md`. Nạp skill trước khi code phần tương ứng:

| Việc | Skill |
|---|---|
| Mọi file `.kt` | `kotlin-style` |
| Gradle, version catalog, theme, manifest, `MainActivity` | `project-base` |
| MVVM, Clean Architecture, đặt file ở đâu | `app-architecture`, rồi `android-dev` nếu cần thêm |
| Màn hình, animation, theme | `compose`, `edge-to-edge` |
| Điều hướng giữa các màn | `navigation-3` |
| ViewModel, StateFlow, chạy nền | `kotlin-coroutines`, `kotlin-flows` |
| Room, repository | `android-data-layer` |
| Theme, cờ onboarding | `datastore` |
| DI | `koin` |
| Mọi test | `android-testing` |
| Ads (chỉ khi có spec ads) | `hdt-ads`, `google-mobile-ads-get-started`, `-interstitial`, `-rewarded` |
| Remote Config (chỉ khi có spec) | `firebase-remote-config-basics` |

Khi mâu thuẫn, thứ tự ưu tiên: file này → `docs/SPEC.md` → skill. Cụ thể:
- `app-architecture`, `kotlin-style`, `project-base` và `hdt-ads` viết riêng cho app này nên thắng các skill lấy về.
- Bỏ qua phần Hilt, KMP, iOS, Unity và cấu trúc nhiều module.
- App không có mạng, nên chỉ dùng phần lỗi local trong `android-data-layer`.
- Tên dạng `android-skills:xyz` trong skill nghĩa là skill `xyz` ở đây. Không có thì bỏ qua.
- Không có lệnh `android docs` thì đọc tài liệu trên developer.android.com.
- Skill ads chỉ hướng dẫn load từng ad. Dự án này dùng `InterstitialAdPreloader`, xem https://developers.google.com/admob/android/next-gen/interstitial.
- Callback của GMA Next-Gen chạy ở background thread. Đụng UI hoặc điều hướng thì chuyển về Main.
- Không để skill tự deploy Remote Config hoặc thêm event analytics ngoài spec.

## Nguyên tắc code chung

Lấy từ bộ setting cũ, giữ nguyên lời. Áp dụng cho mọi task. Task quá nhỏ thì linh hoạt.

Khi áp dụng vào dự án này:
- Luật ở các mục trên thắng nếu có mâu thuẫn.
- Những thứ đã ghi trong file này hoặc `docs/SPEC.md` (interface repository, inject thời gian, test streak) là yêu cầu, không tính là "speculative".
- Skill gợi ý thêm lớp, module hay cấu hình mà spec không cần thì bỏ qua, theo "Simplicity First".

### 1. Think Before Coding

**Don't assume. Don't hide confusion. Surface tradeoffs.**

Before implementing:
- State your assumptions explicitly. If uncertain, ask.
- If multiple interpretations exist, present them - don't pick silently.
- If a simpler approach exists, say so. Push back when warranted.
- If something is unclear, stop. Name what's confusing. Ask.

### 2. Simplicity First

**Minimum code that solves the problem. Nothing speculative.**

- No features beyond what was asked.
- No abstractions for single-use code.
- No "flexibility" or "configurability" that wasn't requested.
- No error handling for impossible scenarios.
- If you write 200 lines and it could be 50, rewrite it.

Ask yourself: "Would a senior engineer say this is overcomplicated?" If yes, simplify.

### 3. Surgical Changes

**Touch only what you must. Clean up only your own mess.**

When editing existing code:
- Don't "improve" adjacent code, comments, or formatting.
- Don't refactor things that aren't broken.
- Match existing style, even if you'd do it differently.
- If you notice unrelated dead code, mention it - don't delete it.

When your changes create orphans:
- Remove imports/variables/functions that YOUR changes made unused.
- Don't remove pre-existing dead code unless asked.

The test: Every changed line should trace directly to the user's request.

### 4. Goal-Driven Execution

**Define success criteria. Loop until verified.**

Transform tasks into verifiable goals:
- "Add validation" → "Write tests for invalid inputs, then make them pass"
- "Fix the bug" → "Write a test that reproduces it, then make it pass"
- "Refactor X" → "Ensure tests pass before and after"

For multi-step tasks, state a brief plan:
```
1. [Step] → verify: [check]
2. [Step] → verify: [check]
3. [Step] → verify: [check]
```

Strong success criteria let you loop independently. Weak criteria ("make it work") require constant clarification.

**These guidelines are working if:** fewer unnecessary changes in diffs, fewer rewrites due to overcomplication, and clarifying questions come before implementation rather than after mistakes.
