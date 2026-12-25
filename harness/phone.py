"""Tester điều khiển app trên máy thật bằng file này. Chỉ thao tác khi Habit Tracker đang ở trước mặt."""
import os
import re
import shlex
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

APP_ID = "com.hdt.habittracker"
ACTIVITY = f"{APP_ID}/.MainActivity"
SHOTS = Path(__file__).resolve().parent / ".runs" / "shots"
BLOCKED = ("INJECT_EVENTS", "SecurityException")
HELP = """Lệnh:
  launch | restart | reset      mở app | tắt hẳn rồi mở | xóa dữ liệu app rồi mở. Mặc định tắt ads và paywall
  launch ads | restart ads | reset ads   như trên nhưng bật ads và paywall
  restart ads MẠNG              lần mở này chỉ dùng một mạng: admob, pangle, mintegral, unity
  tree                          chữ, mô tả và tọa độ đang có trên màn hình
  shot TÊN                      chụp màn hình, in đường dẫn ảnh
  tap "Chữ" | tap X Y           chạm theo chữ hoặc mô tả, hoặc theo tọa độ
  hold "Chữ" | hold X Y         chạm giữ
  swipe up|down|left|right
  type "text"                   gõ chữ không dấu vào ô đang chọn
  back | home | enter
  dark on|off | font 1.0|1.3|2.0   harness tự trả lại như cũ khi xong
  log                           log tag Ads của app từ lần mở gần nhất: từng bước tải quảng cáo lúc nào xong
  net on|off                    wifi và dữ liệu di động, harness tự trả lại khi xong
  where | crash | wait GIÂY     app nào đang mở | lỗi văng gần nhất | chờ"""


NETWORKS = ("admob", "pangle", "mintegral", "unity")


class PhoneError(Exception):
    pass


def adb(*args, binary=False):
    p = subprocess.run([os.environ["HARNESS_ADB"], "-s", os.environ["HARNESS_SERIAL"], *args], capture_output=True, timeout=60)
    if binary:
        return p.stdout
    out = (p.stdout + p.stderr).decode("utf-8", errors="replace")
    if any(b in out for b in BLOCKED) and args[:2] == ("shell", "input"):
        raise PhoneError("Máy chặn thao tác chạm qua USB.")
    return out


def foreground():
    m = re.search(r"(?:topResumedActivity|mResumedActivity)[=:]\s*ActivityRecord\{\S+ \S+ ([\w.]+)/", adb("shell", "dumpsys", "activity", "activities"))
    return m.group(1) if m else ""


def is_ours(package):
    return package == APP_ID or package.endswith(".permissioncontroller")


def require_app():
    package = foreground()
    if not is_ours(package):
        raise PhoneError(f"App không ở trước mặt (đang là: {package or 'màn khóa'}). Dùng launch để quay lại.")


def nodes():
    remote = "/data/local/tmp/habit-ui.xml"
    out = adb("shell", "uiautomator", "dump", remote)
    xml = adb("exec-out", "cat", remote)
    adb("shell", "rm", "-f", remote)
    if "<hierarchy" not in xml:
        raise PhoneError(f"Không đọc được màn hình, thử lại sau 1 giây: {out.strip()[:200]}")
    found = []
    for n in ET.fromstring(xml[xml.index("<"):xml.rindex(">") + 1]).iter("node"):
        if is_ours(n.get("package", "")):
            x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n.get("bounds", "[0,0][0,0]")))
            found.append({"text": n.get("text", ""), "desc": n.get("content-desc", ""), "box": (x1, y1, x2, y2),
                          "flags": [k for k in ("clickable", "checkable", "checked", "selected", "focused") if n.get(k) == "true"]
                          + (["disabled"] if n.get("enabled") == "false" else [])})
    return found


def tree():
    lines = []
    for n in nodes():
        if n["text"] or n["desc"] or n["flags"]:
            x1, y1, x2, y2 = n["box"]
            desc = f' desc="{n["desc"]}"' if n["desc"] else ""
            lines.append(f'"{n["text"]}"{desc} [{x1},{y1}][{x2},{y2}] {" ".join(n["flags"])}'.rstrip())
    return "\n".join(lines) or "Màn hình không có chữ hay nút nào."


def point(args):
    if len(args) == 2 and all(a.isdigit() for a in args):
        return args
    label = " ".join(args).strip().lower()
    if not label:
        raise PhoneError("Thiếu chữ hoặc tọa độ.")
    every = nodes()
    match = [n for n in every if label in (n["text"].lower(), n["desc"].lower())] \
        or [n for n in every if label in n["text"].lower() or label in n["desc"].lower()]
    if not match:
        raise PhoneError(f'Không thấy "{" ".join(args)}" trên màn hình. Xem lại bằng tree.')
    if len(match) > 1:
        print(f"Có {len(match)} chỗ khớp, chọn chỗ đầu. Cần chỗ khác thì chạm theo tọa độ trong tree.")
    x1, y1, x2, y2 = match[0]["box"]
    return [str((x1 + x2) // 2), str((y1 + y2) // 2)]


def launch(stop=False, ads=False, network=None):
    if ads:
        # Bộ nhớ log mặc định quá nhỏ, máy tự bỏ bớt dòng của app.
        adb("logcat", "-G", "8M")
        adb("logcat", "-b", "main", "-c")
    adb("shell", "am", "start", "-W", *(["-S"] if stop else []), "-n", ACTIVITY,
        "--ez", "no_monetization", "false" if ads else "true", *(["--es", "ad_network", network] if network else []))
    time.sleep(1.5)


def crash():
    log = adb("logcat", "-b", "crash", "-d")
    return log[-3000:] if APP_ID in log else ""


def ads_options(args):
    """Phần sau launch, restart, reset: rỗng, `ads`, hoặc `ads MẠNG`."""
    if args and (args[0] != "ads" or len(args) > 2 or (len(args) == 2 and args[1] not in NETWORKS)):
        raise PhoneError("Dùng: restart, restart ads, hoặc restart ads " + "|".join(NETWORKS))
    return {"ads": bool(args), "network": args[1] if len(args) == 2 else None}


def run(cmd, args):
    if cmd in ("launch", "restart"):
        launch(stop=cmd == "restart", **ads_options(args))
    elif cmd == "reset":
        options = ads_options(args)
        out = adb("shell", "pm", "clear", APP_ID)
        if "Success" not in out:
            raise PhoneError(f"Máy không cho xóa dữ liệu app: {out.strip()[:200]}")
        launch(**options)
    elif cmd == "where":
        return foreground() or "màn khóa"
    elif cmd == "crash":
        return crash() or "App không văng."
    elif cmd == "log":
        pids = set(adb("shell", "pidof", APP_ID).split())
        rows = [ln.split(None, 6) for ln in adb("logcat", "-d", "-b", "main", "-v", "threadtime", "-s", "Ads").splitlines()]
        mine = [f"{r[1]} {r[4]} {r[6]}" for r in rows if len(r) == 7 and r[2] in pids]
        return "\n".join(mine)[-6000:] or "Chưa có dòng nào của tag Ads. Mở app bằng restart ads trước."
    elif cmd == "wait":
        time.sleep(min(float(args[0]), 30))
    elif cmd == "dark" and args and args[0] in ("on", "off"):
        adb("shell", "cmd", "uimode", "night", "yes" if args[0] == "on" else "no")
        time.sleep(1.5)
    elif cmd == "net" and args and args[0] in ("on", "off"):
        for radio in ("wifi", "data"):
            adb("shell", "svc", radio, "enable" if args[0] == "on" else "disable")
        time.sleep(8 if args[0] == "on" else 3)
    elif cmd == "font" and args and re.fullmatch(r"[12](\.\d+)?", args[0]):
        adb("shell", "settings", "put", "system", "font_scale", args[0])
        time.sleep(1.5)
    elif cmd in ("tree", "shot", "tap", "hold", "swipe", "type", "back", "home", "enter"):
        require_app()
        if cmd == "tree":
            return tree()
        if cmd == "shot":
            SHOTS.mkdir(parents=True, exist_ok=True)
            path = SHOTS / (re.sub(r"[^\w-]", "-", " ".join(args) or "shot") + ".png")
            path.write_bytes(adb("exec-out", "screencap", "-p", binary=True))
            return f"Ảnh: {path}"
        if cmd in ("tap", "hold"):
            x, y = point(args)
            adb("shell", "input", *(["tap", x, y] if cmd == "tap" else ["swipe", x, y, x, y, "800"]))
        elif cmd == "swipe":
            w, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
            low, high, left, right = h * 7 // 10, h * 3 // 10, w * 2 // 10, w * 8 // 10
            moves = {"up": (w // 2, low, w // 2, high), "down": (w // 2, high, w // 2, low),
                     "left": (right, h // 2, left, h // 2), "right": (left, h // 2, right, h // 2)}
            if not args or args[0] not in moves:
                raise PhoneError("swipe up|down|left|right")
            adb("shell", "input", "swipe", *map(str, moves[args[0]]), "300")
        elif cmd == "type":
            text = " ".join(args)
            if not text or not text.isascii():
                raise PhoneError("Chỉ gõ được chữ không dấu.")
            adb("shell", "input", "text", shlex.quote(text.replace(" ", "%s")))
        else:
            adb("shell", "input", "keyevent", {"back": "4", "home": "3", "enter": "66"}[cmd])
        time.sleep(0.8)
    else:
        raise PhoneError(HELP)
    return "OK. " + (f"Đang mở: {foreground() or 'màn khóa'}")


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    if "HARNESS_SERIAL" not in os.environ:
        print("File này chỉ chạy qua run.py.")
        return 1
    try:
        print(run(sys.argv[1] if len(sys.argv) > 1 else "", sys.argv[2:]))
        return 0
    except (PhoneError, ValueError, IndexError, subprocess.TimeoutExpired, ET.ParseError) as e:
        print(f"LỖI: {e}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
