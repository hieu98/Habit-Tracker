# Harness

Chạy từng task trong `tasks.json`: Coder viết code, script kiểm tra, Reviewer độc lập soát, đạt thì commit lên nhánh `harness`.

## Dùng

```
python harness/run.py doctor               # kiểm tra môi trường
python harness/run.py status               # xem tiến độ
python harness/run.py run --tasks 1        # chạy 1 task
python harness/run.py run                  # chạy đến khi cần người
python harness/run.py device               # cài và mở app trên máy đang cắm
python harness/run.py ok 6                 # duyệt task đang chờ xem
python harness/run.py redo 6 "màu nhạt quá" # trả lại kèm góp ý
python harness/run.py add tasks-moi.json   # thêm task mới, giữ nguyên task cũ
python harness/run.py run --resume         # làm tiếp code dở sau khi bị dừng
```

Lúc chạy, từng bước của agent hiện ngay trên terminal và được ghi vào `harness/.runs/live.log`. Log Gradle, diff và toàn bộ phiên cũng nằm trong `harness/.runs/`.

Dừng giữa chừng: tạo file `harness/STOP`. Xóa file đó để chạy lại.

## Một task đi qua

0. **Tester** (`.claude/agents/tester.md`), chỉ ở task 4, 5, 12, 15 (`TESTER_TASKS` trong `run.py`): viết test từ spec, chưa có code. Test được commit riêng và khóa. Coder thấy test sai thì báo `TEST_ERROR`, Tester xem lại một lần; vẫn không thống nhất thì harness dừng hỏi người.
1. **Coder** (`.claude/agents/coder.md`): phiên mới, chỉ thấy task, góp ý lần trước và cuối `progress.md`.
2. **Guard**, script: không sửa file bị khóa, không giảm số test, không `@Ignore`, không sửa Gradle khi chưa cho phép, không có khóa bí mật.
3. **Gradle**: test, lint, build.
4. **Reviewer** (`.claude/agents/reviewer.md`): phiên mới, chỉ đọc. Bỏ qua ở task giao diện đơn giản.
5. **Máy thật**, từ task 6: cài app, chạy test trong `androidTest`, rồi Tester dùng thử qua `harness/phone.py` (chạm, gõ, chụp màn hình) và so với spec, DESIGN.
6. Đạt thì commit. `mode: look` thì chụp màn hình chính vào `harness/.runs/` và dừng cho người xem.

## Model theo việc

| Việc | Model |
|---|---|
| Coder, task thường, lần đầu, kể cả bị `redo` | `sonnet` |
| Coder, task khó (`HARD_TASKS`) hoặc từ lần thử 2 | `opus` |
| Reviewer | Ngược với Coder: Coder `sonnet` thì Reviewer `opus`, Coder `opus` thì Reviewer `sonnet` |
| Tester thử trên máy, viết test cho lỗi đã thấy | `sonnet` |
| Tester viết test từ spec cho task khó, xem lại test bị báo sai | `opus` |

Đổi ở đầu `run.py`: `STRONG`, `LIGHT`, `HARD_TASKS`.

`--resume` khi code đã qua Reviewer và chưa đổi thì bỏ qua Coder, Gradle, Reviewer, đi thẳng vào bước thử trên máy.

## Khi có lỗi

Lỗi từ máy thật, từ Reviewer, hoặc từ `redo` đều đi theo thứ tự: **Tester tìm test đã có, thiếu thì thêm → harness chạy, test phải đỏ → commit và khóa test → Coder sửa → chạy lại từ bước 2**. Test mới mà vẫn xanh thì Tester phải viết lại một lần. Lỗi không test tự động được thì ghi `NO_TEST` kèm lý do.

Guard hoặc Gradle đỏ thì Coder sửa luôn, vì đã có thứ bắt được lỗi.

## Thử giờ giấc trên máy thật

```
python harness/run.py clock
python harness/run.py clock --only timezone,freeze
```

Tự đổi giờ, múi giờ của điện thoại, bấm `Done` trong khay thông báo và khởi động lại máy, rồi so màn hình với spec. Kịch bản: `timezone`, `freeze`, `midnight`, `notification`, `reboot`. Mất khoảng 20–40 phút, không dùng Claude. Xong thì trả lại giờ của máy và xóa dữ liệu Habit Tracker.

Có lỗi thì mở lại task liên quan, chạy `run` là Tester thêm test trước rồi Coder sửa. Báo cáo và ảnh ở `harness/.runs/clock/`.

## Bài học

Coder và Tester gặp cái bẫy mà task khác cũng dễ dính thì đề xuất bằng dòng `LESSON:`. Khi task đạt, harness bỏ bài trùng, bài quá dài hoặc có khóa bí mật, rồi ghi vào `harness/lessons.md` và commit chung với task. Mọi phiên sau đều nhận danh sách này. Tối đa 45 bài.

Bài học không thắng được `CLAUDE.md`, SPEC hay DESIGN. Thấy dòng nào sai thì xóa dòng đó rồi commit.

## Máy thật

- Cắm máy, bật gỡ lỗi USB, mở khóa màn hình. Harness giữ màn hình sáng trong lúc thử.
- Máy chặn chạm qua USB thì bật trong Tùy chọn nhà phát triển. OPPO, realme, OnePlus: "Tắt giám sát quyền". Xiaomi: "Gỡ lỗi USB (Cài đặt bảo mật)".
- Tester chỉ chạm và chụp khi Habit Tracker đang ở trước mặt. Nó xóa dữ liệu của Habit Tracker để thử từ đầu, và đổi dark mode, cỡ chữ; thử xong harness trả lại như cũ.
- Tester mở app với ads và paywall tắt (`no_monetization`), trừ khi task cần thử chúng. Lúc harness mở app cho người xem thì bật.
- Không cắm máy thì vẫn chạy, nhưng `progress.md` ghi "CHƯA THỬ TRÊN MÁY THẬT".
- Tester chưa tự thử được thông báo, đổi múi giờ, qua nửa đêm. Phần này dùng `run.py clock`.

Dừng hẳn khi: 4 lần chưa đạt, 2 lần lỗi y hệt, Coder báo `BLOCKED`, phiên Claude lỗi, hoặc chạm `--budget` (số ước tính của Claude Code, kiểm tra trước mỗi lần Coder chạy).

## Hết hạn mức Claude

Chạy thường hay chạy đêm đều tự chờ đến giờ mở lại rồi mở lại phiên đang dở, tiếp trên code đang có. Báo lên điện thoại khi bắt đầu chờ. Để cửa sổ terminal mở, cắm sạc máy tính. Muốn thôi thì Ctrl+C rồi sau chạy `run --resume`.

Không tự chờ khi còn hơn 8 tiếng mới mở lại, ví dụ hạn mức tuần.

## Chạy đêm

```
python harness/run.py run --night
```

Task `look` đạt thì đi tiếp luôn, không chờ duyệt. Sáng chạy `status`: task nào ghi "ông chưa xem" hoặc "chưa thử trên máy" thì xem ảnh trong `harness/.runs/shots-task-N/`, rồi `ok N` hoặc `redo N "góp ý"`.

Khác với chạy thường: mỗi task được 6 lần thử, không dừng chờ duyệt. Điện thoại rớt kết nối thì vẫn đi tiếp và ghi lại. Vẫn dừng khi task không đạt, hoặc agent báo `BLOCKED`.

Khi dừng, dù xong hay có vấn đề, harness bắn thông báo lên điện thoại đang cắm. Thử trước bằng `python harness/run.py notify`. Điện thoại rút ra hoặc máy tính tắt thì không bắn được.

Cắm sạc máy tính, đừng gập máy.

## File bị khóa

`harness/`, `.claude/`, `CLAUDE.md`, `docs/SPEC.md`, `docs/SPEC-MONETIZATION.md`, `docs/DESIGN.md`, và `StreakCalculatorTest.kt` sau khi task 3 xong. Coder sửa thì harness khôi phục lại. Người dùng sửa bình thường, nhớ commit trước khi chạy.

Đây là hàng rào chống agent làm ẩu, không phải sandbox bảo mật.

## Thêm việc

Thêm một mục vào `tasks.json` với `status: "todo"`. `mode`: `auto`, `look` (người xem), `manual` (người làm).

## Nguồn ý tưởng

Code viết riêng cho dự án này, học cách làm từ: anthropics/cwc-long-running-agents (mặc định chưa đạt, evaluator chỉ đọc, công tắc dừng), DroidLove/android-agent-harness (khóa test, Gradle, khóa bí mật), snarktank/ralph (mỗi phiên một việc), frankbria/ralph-claude-code (dừng khi lặp lỗi), obra/superpowers (reviewer không tin lời người viết).
