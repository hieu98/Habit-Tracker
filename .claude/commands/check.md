---
description: Chạy test, lint, build và soát luật dự án
---
1. Chạy lần lượt `./gradlew testDebugUnitTest`, `./gradlew lintDebug`, `./gradlew assembleDebug`.
2. Đọc `git diff HEAD` và `git status`, đối chiếu từng điểm trong "Luật không được phá" của `CLAUDE.md`.
3. Soát thêm theo "Nguyên tắc code chung": dòng nào không phục vụ task, lớp trừu tượng hoặc tùy chọn nào không ai yêu cầu, import hay hàm nào bị bỏ thừa.
4. Báo kết quả từng lệnh và từng vi phạm kèm file, dòng. Không báo đạt nếu có lệnh chưa chạy được.
