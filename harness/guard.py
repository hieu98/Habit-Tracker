"""Hook PreToolUse, chỉ bật khi chạy qua run.py. Chặn sớm; run.py còn soát lại diff lần nữa."""
import json
import os
import re
import sys
from pathlib import Path

PHONE = re.compile(r"(python3?|py) harness/phone\.py [^;&|<>`$\r\n]*")


def main() -> int:
    data = json.load(sys.stdin)
    root = Path(os.environ["HARNESS_ROOT"]).resolve()
    if (root / "harness" / "STOP").exists():
        print("Người vận hành đã tạo harness/STOP. Dừng lại và kết thúc phiên.", file=sys.stderr)
        return 2
    only = tuple(filter(None, os.environ.get("HARNESS_ONLY", "").split("|")))
    command = (data.get("tool_input") or {}).get("command")
    if only and command is not None and not PHONE.fullmatch(command.strip()):
        print("Tester chỉ được chạy harness/phone.py, mỗi lần một lệnh, không ghép lệnh.", file=sys.stderr)
        return 2
    target = (data.get("tool_input") or {}).get("file_path")
    if not target or data.get("tool_name") == "Read":
        return 0
    try:
        rel = (root / target).resolve().relative_to(root).as_posix()
    except ValueError:
        print(f"Không được ghi ra ngoài project: {target}", file=sys.stderr)
        return 2
    if only and not rel.startswith(only):
        print(f"Tester chỉ được ghi trong {', '.join(only)}.", file=sys.stderr)
        return 2
    for item in json.loads(os.environ["HARNESS_PROTECTED"]):
        if rel == item or (item.endswith("/") and rel.startswith(item)):
            print(f"{rel} đang bị khóa. Nếu file này sai, trả lời BLOCKED kèm lý do.", file=sys.stderr)
            return 2
    return 0


if __name__ == "__main__":
    sys.stdin.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    sys.exit(main())
