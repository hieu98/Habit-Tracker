---
description: Làm một task trong mục 7 của docs/SPEC.md
argument-hint: <số task>
---
Làm task số $ARGUMENTS trong mục 7 của `docs/SPEC.md`.

1. Đọc task và các mục spec liên quan. Xem `git log` để biết task trước đã xong chưa.
2. Nạp các skill đúng với task theo bảng "Skill" trong `CLAUDE.md`, và nói đã nạp skill nào.
3. Nêu kế hoạch ngắn, mỗi bước dạng `[bước] → verify: [cách kiểm tra]`, kèm file sẽ tạo hoặc sửa và các giả định. Có chỗ spec chưa rõ thì hỏi rồi dừng.
4. Task đụng `domain/` hoặc database thì viết test trước.
5. Code đúng phạm vi task này.
6. Chạy `/check`. Sửa đến khi qua.
7. Tóm tắt thay đổi, đề xuất message commit và chờ tôi đồng ý mới commit.
