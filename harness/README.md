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
python harness/run.py run --resume         # làm tiếp code dở sau khi bị dừng
```

Lúc chạy, từng bước của agent hiện ngay trên terminal và được ghi vào `harness/.runs/live.log`. Log Gradle, diff và toàn bộ phiên cũng nằm trong `harness/.runs/`.

Dừng giữa chừng: tạo file `harness/STOP`. Xóa file đó để chạy lại.

## Một task đi qua

0. **Tester** (`.claude/agents/tester.md`), chỉ ở task 4, 5, 12, 15 (`TESTER_TASKS` trong `run.py`): viết test từ spec, chưa có code. Test được commit riêng và khóa. Coder thấy test sai thì báo `TEST_ERROR`, Tester xem lại một lần; vẫn không thống nhất thì harness dừng hỏi người.
1. **Coder** (`.claude/agents/coder.md`): phiên mới, chỉ thấy task, góp ý lần trước và cuối `progress.md`.
2. **Guard**, script: không sửa file bị khóa, không giảm số test, không `@Ignore`, không sửa Gradle khi chưa cho phép, không có khóa bí mật.
3. **Gradle**: test, lint, build.
4. **Reviewer** (`.claude/agents/reviewer.md`): phiên mới, chỉ đọc. Bỏ qua ở task giao diện đơn giản, vì người sẽ xem.
5. Đạt thì commit. `mode: look` thì dừng cho người xem.

Task `mode: look` đạt xong thì harness cài app lên máy đang cắm, mở lên và chụp màn hình vào `harness/.runs/`. App văng thì in lỗi. Không cắm máy thì bỏ qua.

Dừng hẳn khi: 3 lần chưa đạt, 2 lần lỗi y hệt, Coder báo `BLOCKED`, phiên Claude lỗi, hoặc chạm `--budget` (số ước tính của Claude Code, kiểm tra giữa các task).

## File bị khóa

`harness/`, `.claude/`, `CLAUDE.md`, `docs/SPEC.md`, `docs/DESIGN.md`, và `StreakCalculatorTest.kt` sau khi task 3 xong. Coder sửa thì harness khôi phục lại. Người dùng sửa bình thường, nhớ commit trước khi chạy.

Đây là hàng rào chống agent làm ẩu, không phải sandbox bảo mật.

## Thêm việc

Thêm một mục vào `tasks.json` với `status: "todo"`. `mode`: `auto`, `look` (người xem), `manual` (người làm).

## Nguồn ý tưởng

Code viết riêng cho dự án này, học cách làm từ: anthropics/cwc-long-running-agents (mặc định chưa đạt, evaluator chỉ đọc, công tắc dừng), DroidLove/android-agent-harness (khóa test, Gradle, khóa bí mật), snarktank/ralph (mỗi phiên một việc), frankbria/ralph-claude-code (dừng khi lặp lỗi), obra/superpowers (reviewer không tin lời người viết).
