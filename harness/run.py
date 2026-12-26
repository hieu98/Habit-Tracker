#!/usr/bin/env python3
"""Vòng lặp: (tester ->) coder -> guard -> gradle -> reviewer -> máy thật -> commit. Có lỗi thì tester thêm test trước. Xem harness/README.md."""
import argparse
import ctypes
import datetime
import hashlib
import json
import os
import re
import shlex
import shutil
import subprocess
import sys
import threading
import time
from pathlib import Path

import clock
import phone

ROOT = Path(__file__).resolve().parent.parent
HARNESS = ROOT / "harness"
TASKS = HARNESS / "tasks.json"
PROGRESS = HARNESS / "progress.md"
LESSONS = HARNESS / "lessons.md"
STOP = HARNESS / "STOP"
RUNS = HARNESS / ".runs"  # log, diff, góp ý; không commit
BRANCH = "harness"

MAX_ATTEMPTS = 4
MAX_LESSONS = 45
NIGHT_ATTEMPTS = 6
# Task đụng tới SDK, R8 hoặc lúc mở app: harness build và mở thử cả bản release.
RELEASE_TASKS = {24, 30, 31, 33, 35, 36, 37}
# Test gọi server quảng cáo thật có thể đỏ vì server lỗi, nên chỉ chạy ở task đụng tới quảng cáo.
NETWORK_TESTS = {24: [], 37: []}
NO_PANGLE = ["-e", "notClass", f"{phone.APP_ID}.core.ads.PangleAdAreaDeviceTest"]
NO_ADS = ["-e", "notPackage", f"{phone.APP_ID}.core.ads"]
NIGHT_BUDGET = 200.0
LIMIT_WAIT = int(os.environ.get("HARNESS_LIMIT_WAIT", 15 * 60))  # giây giữa 2 lần thử khi hết hạn mức
INSTALL_WAIT = int(os.environ.get("HARNESS_INSTALL_WAIT", 20))
LIMIT_TRIES = 32
MAX_LIMIT_WAIT = 8 * 3600
MAX_TURNS = 120
RELEASE_WAIT = int(os.environ.get("HARNESS_RELEASE_WAIT", 6))
SESSION_USD = 5.0
SESSION_TIMEOUT = 60 * 60
GRADLE_TIMEOUT = 20 * 60
GRADLE_TASKS = ["testDebugUnitTest", "lintDebug", "assembleDebug"]

# Task nhiều logic: Tester viết test từ spec trước, commit và khóa lại, rồi Coder mới code.
TESTER_TASKS = {4, 5, 12, 15}
# Model theo việc, để đỡ tốn hạn mức. Luật nằm ở model_for.
STRONG, LIGHT = "opus", "sonnet"
HARD_TASKS = {4, 5, 12, 15, 23, 33}
UNIT_DIR = "app/src/test/"
DEVICE_DIR = "app/src/androidTest/"
TEST_DIRS = (UNIT_DIR, DEVICE_DIR)

FIRST_UI_TASK = 6  # từ task này trở đi đều có giao diện, nên Tester thử trên máy thật
APP_ID, ACTIVITY = phone.APP_ID, phone.ACTIVITY

STREAK_TEST = "StreakCalculatorTest.kt"
PROTECTED = ["harness/", ".claude/", "CLAUDE.md", "docs/SPEC.md", "docs/SPEC-MONETIZATION.md", "docs/DESIGN.md"]
BUILD_FILE = re.compile(r"(^|/)(build\.gradle(\.kts)?|settings\.gradle(\.kts)?|gradle\.properties|libs\.versions\.toml|gradle-wrapper\.properties)$")
TEST_FILE = re.compile(r"(^|/)src/(test|androidTest)/.*\.kt$")
TEST_MARK = re.compile(r"@(?:Parameterized)?Test\b")
SECRET = re.compile(r"AIza[0-9A-Za-z_-]{35}|sk-[A-Za-z0-9_-]{20,}|gh[pousr]_[A-Za-z0-9]{36}|-----BEGIN [A-Z ]*PRIVATE KEY-----")


PRIVATE_LIB = re.compile(r"com\.hdt\.ads|HdtAds|hdt-ads|maven\.pkg\.github\.com|jitpack\.io", re.I)
USAGE_LIMIT = re.compile(r"(usage|session|weekly|hour|rate) limit|hit your [\w\s-]*limit|limit reached", re.I)


class Halt(Exception):
    """Dừng harness và báo cho người dùng."""


def git(*args, check=True):
    p = subprocess.run(["git", "-c", "core.quotepath=off", *args], cwd=ROOT, capture_output=True, encoding="utf-8", errors="replace")
    if check and p.returncode:
        raise Halt(f"git {' '.join(args)} lỗi:\n{p.stderr.strip()}")
    return p.stdout


def load():
    return json.loads(TASKS.read_text(encoding="utf-8"))


def save(tasks):
    TASKS.write_text(json.dumps(tasks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def find(tasks, task_id):
    for t in tasks:
        if t["id"] == task_id:
            return t
    raise Halt(f"Không có task {task_id}")


def tester_file(task):
    return RUNS / f"task-{task['id']}-tester.md"


def findings_file(task):
    return RUNS / f"task-{task['id']}-findings.md"


def checked_file(task):
    return RUNS / f"task-{task['id']}-checked.json"


def diff_hash():
    git("add", "-A", "-N")
    return hashlib.sha256(git("diff", "HEAD").encode("utf-8")).hexdigest()


def checked_report(task):
    """Câu trả lời của Coder nếu code này đã qua Reviewer và chưa đổi từ đó. Nhờ vậy --resume không làm lại."""
    f = checked_file(task)
    if not f.exists():
        return None
    saved = json.loads(f.read_text(encoding="utf-8"))
    return saved["report"] if saved["diff"] == diff_hash() else None


# ---------- kiểm tra không cần AI ----------

def protected(tasks, task=None):
    paths = list(PROTECTED) + ((task or {}).get("tests") or [])
    if find(tasks, 3)["status"] != "todo":
        paths += [f for f in git("ls-files").splitlines() if f.endswith("/" + STREAK_TEST)]
    return paths


def changed_files():
    git("add", "-A", "-N")
    return [f for f in git("diff", "HEAD", "--name-only", "--no-renames").splitlines() if f]


def locked_changes(locked):
    return [f for f in changed_files() if any(f == p or (p.endswith("/") and f.startswith(p)) for p in locked)]


def restore(files):
    """cmd_run đã chắc chắn các file này sạch lúc bắt đầu, nên thay đổi ở đây là của Coder."""
    for f in files:
        if git("ls-tree", "HEAD", "--", f):
            git("checkout", "HEAD", "--", f)
        else:
            git("rm", "--cached", "-q", "--", f)
            (ROOT / f).unlink(missing_ok=True)


def guard_problems(task, locked):
    problems = []
    touched = locked_changes(locked)
    if touched:
        restore(touched)
        problems.append(f"Đã sửa file bị khóa: {', '.join(touched)}. Harness đã khôi phục, đừng sửa lại.")
    files = changed_files()
    if not files:
        return problems + ["Không có thay đổi nào trong code."]
    tests_delta = 0
    for f in files:
        if BUILD_FILE.search(f) and not task["allow_build_files"]:
            problems.append(f"Đã sửa file Gradle khi task không cho phép: {f}. Trả lại như cũ.")
        if TEST_FILE.search(f):
            path = ROOT / f
            after = path.read_text(encoding="utf-8", errors="replace") if path.exists() else ""
            tests_delta += len(TEST_MARK.findall(after)) - len(TEST_MARK.findall(git("show", f"HEAD:{f}", check=False)))
    if tests_delta < 0 and not task.get("allow_fewer_tests"):
        problems.append(f"Tổng số test giảm {-tests_delta}. Khôi phục các test đã xóa.")
    added = [ln for ln in git("diff", "HEAD").splitlines() if ln.startswith("+") and not ln.startswith("+++")]
    if any(re.search(r"@(Ignore|Disabled)\b", ln) for ln in added):
        problems.append("Có test bị @Ignore hoặc @Disabled.")
    if any(PRIVATE_LIB.search(ln) for ln in added):
        problems.append("Code dùng thư viện ads nội bộ hoặc kho cần token. Chỉ dùng SDK công khai của từng mạng quảng cáo.")
    if any(SECRET.search(ln) for ln in added):
        problems.append("Diff có chuỗi giống API key hoặc khóa bí mật. Xóa đi.")
    return problems


def gradlew(tasks, serial=None):
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    env = dict(os.environ, ANDROID_SERIAL=serial) if serial else None
    try:
        return subprocess.run([str(wrapper), *tasks, "--console=plain"], cwd=ROOT, env=env, stdout=subprocess.PIPE,
                              stderr=subprocess.STDOUT, encoding="utf-8", errors="replace", timeout=GRADLE_TIMEOUT)
    except subprocess.TimeoutExpired:
        raise Halt("Gradle chạy quá lâu. Kiểm tra máy rồi chạy lại.")


def summarize(log):
    """Chỉ giữ phần có ích của log Gradle, để lần sau không tốn context."""
    keep = re.findall(r"^(?:e: .+|.+ FAILED|.+\.kts?:\d+: Error: .+)$", log, re.M)
    keep += re.findall(r"^\* What went wrong:\n(.*?)(?=^\* Try:|\Z)", log, re.M | re.S)
    text = "\n".join(dict.fromkeys(x.strip() for x in keep))
    return (text or "\n".join(log.splitlines()[-40:]))[:4000]


def device_tests():
    """Test chạy trên máy thật, không tính file mẫu của Android Studio."""
    return [p for p in (ROOT / DEVICE_DIR).rglob("*.kt")
            if p.name != "ExampleInstrumentedTest.kt" and TEST_MARK.search(p.read_text(encoding="utf-8", errors="replace"))]


def gradle_problem(tag, tasks=None):
    p = gradlew(tasks or GRADLE_TASKS + (["assembleDebugAndroidTest"] if device_tests() else []))
    (RUNS / f"{tag}-gradle.log").write_text(p.stdout, encoding="utf-8")
    return None if p.returncode == 0 else summarize(p.stdout)


def release_problem(tag, evidence):
    """Build bản release 2 lần (lần 2 để xem configuration cache). Ghi kết quả vào evidence cho Reviewer."""
    print("  Gradle: bản release, có thể mất vài phút...")
    for i in (1, 2):
        p = gradlew(["assembleRelease"])
        (RUNS / f"{tag}-release-{i}-gradle.log").write_text(p.stdout, encoding="utf-8")
        if p.returncode:
            return "assembleRelease lỗi:\n" + summarize(p.stdout)
        notes = [ln.strip() for ln in p.stdout.splitlines() if re.search(r"configuration cache|missing class|^w(arning)?:|^BUILD", ln, re.I)]
        evidence.append(f"assembleRelease lần {i}: đạt. " + " | ".join(dict.fromkeys(notes))[:700])
    evidence.append("File ra: " + ", ".join(p.name for p in release_apks()))
    return None


def release_apks():
    return sorted((ROOT / "app/build/outputs/apk/release").glob("*.apk"), key=lambda p: p.stat().st_mtime)


# ---------- máy thật ----------

def find_adb():
    name = "adb.exe" if os.name == "nt" else "adb"
    sdks = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    props = ROOT / "local.properties"
    if props.exists():
        m = re.search(r"^sdk\.dir=(.+)$", props.read_text(encoding="utf-8", errors="replace"), re.M)
        if m:
            sdks.insert(0, re.sub(r"\\(.)", r"\1", m.group(1).strip()))
    for sdk in filter(None, sdks):
        path = Path(sdk) / "platform-tools" / name
        if path.exists():
            return str(path)
    return shutil.which("adb")


class Phone:
    """Một máy đang cắm. Dùng `with` để trả lại dark mode, cỡ chữ và chế độ giữ sáng màn hình."""

    def __init__(self, adb_path, serial):
        self.env = {"HARNESS_ADB": adb_path, "HARNESS_SERIAL": serial}
        self.serial = serial
        os.environ.update(self.env)

    def __enter__(self):
        night = phone.adb("shell", "cmd", "uimode", "night")
        self.night = "yes" if "yes" in night else "auto" if "auto" in night else "no"
        self.font = phone.adb("shell", "settings", "get", "system", "font_scale").strip()
        self.awake = phone.adb("shell", "settings", "get", "global", "stay_on_while_plugged_in").strip()
        self.radios = {svc: phone.adb("shell", "settings", "get", "global", key).strip()
                       for svc, key in (("wifi", "wifi_on"), ("data", "mobile_data"))}
        phone.adb("shell", "svc", "power", "stayon", "usb")
        return self

    def __exit__(self, *_):
        try:
            for svc, was in self.radios.items():
                if was in ("0", "1", "2"):
                    phone.adb("shell", "svc", svc, "disable" if was == "0" else "enable")
            phone.adb("shell", "cmd", "uimode", "night", self.night)
            phone.adb("shell", "settings", "put", "system", "font_scale", self.font if re.fullmatch(r"[\d.]+", self.font) else "1.0")
            phone.adb("shell", "settings", "put", "global", "stay_on_while_plugged_in", self.awake if self.awake.isdigit() else "0")
        except (subprocess.TimeoutExpired, OSError):
            print("  Máy bị rút giữa chừng, chưa trả lại được dark mode, cỡ chữ và mạng.")

    def install(self):
        """Trả về lý do nếu cài không được."""
        tasks = ["installDebug"] + (["installDebugAndroidTest"] if device_tests() else [])
        p = gradlew(tasks, self.serial)
        if p.returncode and "InstallException" in p.stdout:
            print("  Điện thoại không nhận bản cài, thử lại sau 20 giây. Mở khóa máy và bấm cho phép nếu máy hỏi.", flush=True)
            time.sleep(INSTALL_WAIT)
            p = gradlew(tasks, self.serial)
        reason = " ".join(sorted(set(re.findall(r"INSTALL_\w+", p.stdout))))
        return f"{reason}\n{summarize(p.stdout)[:800]}".strip() if p.returncode else None

    def open(self):
        """Mở app. Trả về log nếu app văng."""
        phone.adb("logcat", "-b", "crash", "-c")
        phone.adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
        phone.launch(stop=True, ads=True)
        time.sleep(1.5)
        return phone.crash()

    def release(self):
        """Cài và mở thử bản release. Trả về lỗi nếu không cài được hoặc app văng."""
        apk = (release_apks() or [None])[-1]
        if not apk:
            return "Không thấy file APK release."
        if "unsigned" in apk.name:
            return f"{apk.name} chưa được ký nên không cài được. Xem spec mục 9."
        out = phone.adb("install", "-r", str(apk))
        if "UPDATE_INCOMPATIBLE" in out:
            print("  Bản release ký bằng khóa khác bản đang cài, nên chưa mở thử được.")
            return None
        if "Success" not in out:
            return f"Không cài được {apk.name}:\n{out.strip()[:800]}"
        crash = self.open()
        if not crash:
            time.sleep(RELEASE_WAIT)
            crash = phone.crash()
        if crash:
            return ("Bản release văng khi mở, bản debug thì không. Tên class đã bị R8 đổi, tra trong "
                    f"app/build/outputs/mapping/release/mapping.txt:\n{crash}")
        if not phone.is_ours(phone.foreground()):
            raise PhoneUnavailable("Bản release không lên trước mặt. Mở khóa máy rồi chạy lại với --resume.")
        print("  Bản release mở được trên máy.")
        return None

    skip = NO_PANGLE

    def run_tests(self):
        """Chạy test trong androidTest. Trả về lỗi nếu có test đỏ."""
        if not device_tests():
            return None
        p = subprocess.run([self.env["HARNESS_ADB"], "-s", self.serial, "shell", "am", "instrument", "-w", *self.skip,
                            f"{APP_ID}.test/androidx.test.runner.AndroidJUnitRunner"], capture_output=True, timeout=GRADLE_TIMEOUT)
        out = (p.stdout + p.stderr).decode("utf-8", errors="replace")
        return None if re.search(r"^OK \(\d+ tests?\)", out, re.M) else "Test trên máy thật đỏ:\n" + out.strip()[:3000]


def connect():
    """Máy đang cắm, hoặc None kèm lý do trên terminal."""
    adb_path = find_adb()
    if not adb_path:
        print("  Không thấy adb.")
        return None
    try:
        p = subprocess.run([adb_path, "devices"], capture_output=True, timeout=60)
    except (subprocess.TimeoutExpired, OSError) as e:
        print(f"  adb lỗi: {e}")
        return None
    rows = [ln.split() for ln in p.stdout.decode("utf-8", errors="replace").splitlines()[1:] if ln.strip()]
    ready = [r[0] for r in rows if len(r) > 1 and r[1] == "device"]
    if not ready:
        print("  Máy chưa cho phép gỡ lỗi USB, mở khóa máy rồi bấm Cho phép." if any("unauthorized" in r for r in rows)
              else "  Không có máy nào đang cắm.")
        return None
    return Phone(adb_path, ready[0])


def notify(title, text):
    """Bắn thông báo lên máy đang cắm. Không gửi được thì chỉ in ra."""
    try:
        device = connect()
        if not device:
            return
        text = " ".join(str(text).split())[:300]
        out = phone.adb("shell", "cmd", "notification", "post", "-S", "bigtext", "-t", shlex.quote(title), "habit-harness", shlex.quote(text))
        print("  Đã bắn thông báo lên điện thoại." if "rror" not in out and "Unknown" not in out and "usage" not in out.lower()
              else f"  Không bắn được thông báo: {out.strip()[:200]}")
    except (phone.PhoneError, subprocess.TimeoutExpired, OSError) as e:
        print(f"  Không bắn được thông báo: {e}")


def show_on_device(name):
    """Cài, mở app và chụp màn hình cho người xem. Hỏng ở đâu thì báo ở đó, không làm dừng harness."""
    device = connect()
    if not device:
        return
    try:
        print(f"  Cài lên máy {device.serial}... (máy hỏi thì bấm cho phép cài)")
        problem = device.install()
        if problem:
            print("  Cài không được:\n    " + problem.replace("\n", "\n    "))
            return
        RUNS.mkdir(exist_ok=True)
        crash = device.open()
        if crash:
            log = RUNS / f"{name}-crash.log"
            log.write_text(crash, encoding="utf-8")
            cause = [ln.split("AndroidRuntime: ")[-1].strip() for ln in crash.splitlines() if "Exception" in ln or "Error" in ln]
            print(f"  APP VĂNG khi mở: {cause[0] if cause else ''}\n  Xem {log}")
            return
        shot = RUNS / f"{name}.png"
        shot.write_bytes(phone.adb("exec-out", "screencap", "-p", binary=True))
        print(f"  App đã mở trên máy. Ảnh: {shot}")
    except (phone.PhoneError, subprocess.TimeoutExpired, OSError) as e:
        print(f"  Không mở được trên máy: {e}")


# ---------- gọi Claude ----------

VERBS = {"Read": "Đọc", "Write": "Viết", "Edit": "Sửa", "Bash": "Chạy", "Skill": "Nạp skill", "Grep": "Tìm", "Glob": "Tìm file"}


def say(text, start):
    """In ra màn hình và ghi vào live.log để xem lại."""
    secs = int(time.time() - start)
    line = f"    {secs // 60:02d}:{secs % 60:02d}  {text}"
    print(line, flush=True)
    with (RUNS / "live.log").open("a", encoding="utf-8") as f:
        f.write(line + "\n")


def describe(block):
    if block.get("type") == "text":
        text = " ".join(block["text"].split())
        return "» " + text[:140] if text else None
    if block.get("type") != "tool_use":
        return None
    i = block.get("input") or {}
    target = i.get("file_path") or i.get("command") or i.get("skill") or i.get("pattern") or ""
    target = str(target).replace(str(ROOT) + os.sep, "").replace("\\", "/")
    return f"{VERBS.get(block['name'], block['name'])}: {' '.join(target.split())[:110]}"


def stream(cmd, prompt, env, raw_path, agent):
    """Chạy claude, vừa chạy vừa in từng bước. Trả về message 'result' cuối cùng, hoặc None."""
    start, result, timed_out = time.time(), None, []
    with raw_path.open("w", encoding="utf-8") as raw:
        # Prompt đi qua stdin: trên Windows claude có thể là file .cmd, truyền tham số dài dễ hỏng.
        p = subprocess.Popen(cmd, cwd=ROOT, env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                             stderr=subprocess.STDOUT, encoding="utf-8", errors="replace")
        timer = threading.Timer(SESSION_TIMEOUT, lambda: (timed_out.append(1), p.kill()))
        timer.start()
        try:
            p.stdin.write(prompt)
            p.stdin.close()
            for line in p.stdout:
                raw.write(line)
                raw.flush()
                try:
                    msg = json.loads(line)
                except json.JSONDecodeError:
                    continue
                if not isinstance(msg, dict):
                    continue
                if msg.get("type") == "result":
                    result = msg
                elif msg.get("type") == "assistant":
                    for block in msg["message"].get("content") or []:
                        text = describe(block)
                        if text:
                            say(text, start)
            p.wait()
        except BaseException:  # gồm cả Ctrl+C: không để claude chạy ngầm
            p.kill()
            raise
        finally:
            timer.cancel()
    if timed_out:
        raise Halt(f"Phiên {agent} chạy quá {SESSION_TIMEOUT // 60} phút.")
    return result


def python_command():
    return next(n for n in ("python", "py", "python3") if shutil.which(n))


def limit_wait(message, now):
    """Số giây phải chờ theo giờ mở lại ghi trong thông báo, hoặc None nếu quá xa."""
    m = re.search(r"resets\s+(?P<date>[A-Za-z]{3,9}\.?\s+\d{1,2},?\s+(?:at\s+)?)?(?P<h>\d{1,2})(?::(?P<m>\d{2}))?\s*(?P<ap>[ap])m", message, re.I)
    if not m:
        return LIMIT_WAIT
    if m["date"]:
        return None  # hạn mức tuần, còn nhiều ngày
    hour = int(m["h"]) % 12 + (12 if m["ap"].lower() == "p" else 0)
    at = now.replace(hour=hour, minute=int(m["m"] or 0), second=0, microsecond=0)
    seconds = (at - now).total_seconds() % 86400
    if seconds > 23 * 3600:
        return 60  # vừa qua giờ mở lại
    return seconds + 60 if seconds <= MAX_LIMIT_WAIT else None


def wait_for_limit(message, first):
    now = datetime.datetime.now()
    seconds = limit_wait(message, now)
    if seconds is None:
        raise Halt(f"Hết hạn mức Claude và còn lâu mới mở lại: {message[:200]}. Khi mở lại chạy: run.py run --resume")
    if "HARNESS_LIMIT_WAIT" in os.environ:
        seconds = LIMIT_WAIT
    until = f"{now + datetime.timedelta(seconds=seconds):%H:%M}"
    print(f"  Hết hạn mức Claude, {until} tự chạy tiếp. Cứ để cửa sổ này mở, muốn thôi thì Ctrl+C. ({message[:120]})", flush=True)
    if first:
        notify("Harness đang chờ hạn mức", f"Hết hạn mức Claude, {until} tự chạy tiếp.")
    end = time.time() + seconds
    while time.time() < end:
        if STOP.exists():
            raise Halt("Có file harness/STOP.")
        time.sleep(min(30, max(0, end - time.time())))
    if STOP.exists():
        raise Halt("Có file harness/STOP.")


def model_for(agent, task, job=None, attempt=1, coder=None):
    """Mỗi vòng chỉ cần một bên mạnh: code do model nhẹ viết thì model mạnh soát, và ngược lại."""
    hard = task["id"] in HARD_TASKS
    if agent == "coder":
        return STRONG if hard or attempt > 1 else LIGHT
    if agent == "reviewer":
        return LIGHT if coder == STRONG else STRONG
    # Tester: thử trên máy và viết test cho lỗi đã thấy rõ thì model nhẹ làm được.
    return STRONG if job == "recheck" or (job == "new" and hard) else LIGHT


def claude(agent, prompt, tag, locked, totals, model, release=False):
    settings = {
        "permissions": {
            "allow": ["Skill"] + ([
                "Bash(./gradlew testDebugUnitTest *)", "Bash(./gradlew lintDebug *)", "Bash(./gradlew assembleDebug *)", "Bash(./gradlew assembleDebugAndroidTest *)",
                *(["Bash(./gradlew assembleRelease *)"] if release else []),
                "Bash(./gradlew buildEnvironment *)", "Bash(./gradlew :app:dependencies *)",
            ] if agent == "coder" else [f"Bash({python_command()} harness/phone.py *)"] if agent == "tester" else []),
            "deny": ["Bash(git commit *)", "Bash(git push *)", "Bash(git checkout *)", "Bash(git switch *)", "Bash(git reset *)"],
        },
        "hooks": {"PreToolUse": [{"matcher": "*", "hooks": [
            {"type": "command", "command": sys.executable, "args": [str(HARNESS / "guard.py")]}]}]},
    }
    settings_path = RUNS / f"{agent}-settings.json"
    settings_path.write_text(json.dumps(settings), encoding="utf-8")
    env = dict(os.environ, HARNESS_ROOT=str(ROOT), HARNESS_PROTECTED=json.dumps(locked),
               HARNESS_ONLY="|".join(TEST_DIRS) if agent == "tester" else "")
    cmd = [shutil.which("claude"), "-p", "--agent", agent, "--model", model, "--output-format", "stream-json", "--verbose",
           "--permission-mode", "dontAsk" if agent == "reviewer" else "acceptEdits",
           "--settings", str(settings_path), "--max-turns", str(MAX_TURNS), "--max-budget-usd", str(SESSION_USD)]
    raw_path = RUNS / f"{tag}-{agent}.jsonl"
    out = stream(cmd, prompt, env, raw_path, agent)
    tries = 0
    while out and out.get("is_error") and USAGE_LIMIT.search(str(out.get("result"))) and tries < LIMIT_TRIES:
        tries += 1
        wait_for_limit(str(out.get("result")), first=tries == 1)
        out = stream(cmd, prompt, env, raw_path, agent)
    if out is None:
        raise Halt(f"Claude không trả kết quả. Xem {raw_path}")
    totals["usd"] += out.get("total_cost_usd") or 0
    if out.get("is_error") or out.get("subtype") != "success":
        raise Halt(f"Phiên {agent} dừng sớm ({out.get('subtype')}): {str(out.get('result'))[:500]}")
    denied = out.get("permission_denials") or []
    if denied:
        print(f"  {agent} bị chặn {len(denied)} lệnh ngoài quyền (bình thường, nó tự làm cách khác)")
    print(f"  {agent} ({model}) xong: {out.get('num_turns', '?')} bước, ước tính {out.get('total_cost_usd') or 0:.2f} USD")
    return (out.get("result") or "").strip()


# ---------- bài học ----------

LESSON = re.compile(r"^[-*\s]*`?LESSON:\s*(.+?)`?\s*$", re.M)
LESSON_RULE = """Bài học: nếu phiên này gặp một cái bẫy mà task KHÁC cũng dễ dính, thêm vào cuối câu trả lời tối đa 2 dòng, mỗi dòng dưới 250 ký tự:
LESSON: <tình huống> -> <phải làm gì> (vì sao)
Chỉ ghi điều đã thấy thật khi chạy hoặc đọc code. Không ghi lỗi chỉ thuộc một chỗ, điều đã có trong CLAUDE.md, SPEC, DESIGN hay danh sách bài học. Không có thì thôi."""


def lessons():
    text = LESSONS.read_text(encoding="utf-8") if LESSONS.exists() else ""
    return [ln[2:].strip() for ln in text.splitlines() if ln.startswith("- ")]


def lessons_prompt():
    known = "\n".join("- " + x for x in lessons()) or "Chưa có."
    return f"Bài học từ các task trước (CLAUDE.md, SPEC và DESIGN thắng nếu mâu thuẫn):\n{known}"


def words(text):
    return set(re.findall(r"\w{3,}", text.lower()))


def save_lessons(reports, task):
    """Agent chỉ đề xuất. Harness lọc rồi ghi, sau khi task đã đạt."""
    known = lessons()
    new = []
    for report in reports:
        for lesson in LESSON.findall(report)[:2]:
            lesson = " ".join(lesson.split())
            mine = words(lesson)
            same = any(len(mine & words(x)) >= 0.6 * min(len(mine), len(words(x))) for x in known + new if words(x))
            if mine and len(lesson) <= 300 and not SECRET.search(lesson) and not same:
                new.append(lesson)
    room = max(0, MAX_LESSONS - len(known))
    if len(new) > room:
        print(f"  Đã đủ {MAX_LESSONS} bài học, bỏ qua {len(new) - room} bài mới. Dọn bớt harness/lessons.md.")
    for lesson in new[:room]:
        print(f"  Bài học mới: {lesson}")
        with LESSONS.open("a", encoding="utf-8") as f:
            f.write(f"- {lesson} [task {task['id']}]\n")


def coder_prompt(task, attempt):
    notes = "\n".join(PROGRESS.read_text(encoding="utf-8").splitlines()[-60:])
    f = findings_file(task)
    findings = f.read_text(encoding="utf-8") if f.exists() else "Không có."
    tests = ""
    if task.get("tests"):
        note = tester_file(task)
        tests = f"""
Tester đã viết test từ spec. Các file này bị khóa, code của bạn phải làm chúng qua:
{chr(10).join('- ' + t for t in task['tests'])}
Ghi chú của Tester:
{note.read_text(encoding="utf-8") if note.exists() else "Không có."}
Test sai so với spec hoặc không thể biên dịch dù code đúng: dòng đầu câu trả lời ghi `TEST_ERROR: <file, sai gì, spec nói gì>`.
"""
    return f"""Task {task['id']}: {task['title']} (lần {attempt})
Spec: {task.get('doc', 'docs/SPEC.md')} mục {task['spec']}
Điều kiện đạt:
{chr(10).join('- ' + a for a in task['accept'])}
Được sửa file Gradle và thêm thư viện: {'có, chỉ thứ task này cần' if task['allow_build_files'] else 'không'}
{tests}
Lỗi hoặc góp ý phải xử lý trong lần này:
{findings}

{lessons_prompt()}

Ghi chú tiến độ từ các task trước:
{notes}

{LESSON_RULE}
"""


def reviewer_prompt(task, diff, evidence=()):
    return f"""Review task {task['id']}: {task['title']}
Spec: {task.get('doc', 'docs/SPEC.md')} mục {task['spec']}
Điều kiện đạt:
{chr(10).join('- ' + a for a in task['accept'])}

File diff: {diff.relative_to(ROOT).as_posix()}
{"Test do Tester viết, đã commit trước nên không có trong diff, hãy đọc cả: " + ", ".join(task["tests"]) if task.get("tests") else ""}
Harness đã tự chạy test, lint, assembleDebug với code này và đều đạt.
{chr(10).join(evidence)}
Bước sau của harness mới thử app trên máy thật. Điều kiện nào chưa có bằng chứng chạy thật thì xét bằng cách đọc code. Đừng trả lại chỉ vì thiếu bằng chứng.

{lessons_prompt()}
"""


TESTER_JOBS = {
    "new": "Viết test cho task này từ spec, trước khi có code.",
    "recheck": "Coder báo test sai. Đối chiếu spec rồi sửa test hoặc bác lại.",
    "bugs": """Có lỗi. Coder chưa được sửa cho đến khi bạn xong.
Với từng lỗi: tìm test đã có trong app/src/test và app/src/androidTest. Thiếu thì thêm test tái hiện đúng lỗi đó, test phải ĐỎ với code hiện tại.""",
    "device": """Thử app trên máy thật như người dùng, theo mục "Thử trên máy thật" trong hướng dẫn của bạn. App đã cài và đang mở.
Dòng đầu câu trả lời chỉ gồm một từ: PASS hoặc BUGS.
Có lỗi thì thêm test tái hiện nếu còn thiếu, test phải ĐỎ với code hiện tại. Coder chỉ bắt đầu sửa sau khi bạn xong.""",
}


def tester_prompt(task, job, notes):
    return f"""Task {task['id']}: {task['title']}
Việc của bạn: {TESTER_JOBS[job]}
{f"Lệnh điều khiển máy: {python_command()} harness/phone.py <lệnh>" if job == "device" else ""}
Spec: {task.get('doc', 'docs/SPEC.md')} mục {task['spec']}
Điều kiện đạt:
{chr(10).join('- ' + a for a in task['accept'])}

Test đã khóa của task này: {', '.join(task.get('tests') or []) or 'chưa có'}
{"Các lỗi đã báo ở lần trước, kiểm tra lại từng lỗi" if job == "device" else "Lỗi hoặc ý kiến phải xử lý"}:
{notes or 'Không có.'}

{lessons_prompt()}

Ghi chú tiến độ từ các task trước:
{chr(10).join(PROGRESS.read_text(encoding="utf-8").splitlines()[-60:])}

{LESSON_RULE}
"""


# ---------- vòng lặp ----------

USER_NOTE = "Người dùng đã xem và yêu cầu sửa:"


def bugs_file(task):
    return RUNS / f"task-{task['id']}-bugs.json"


def saved_bug_report(task, notes):
    """Câu trả lời của Tester cho đúng góp ý này, nếu lần trước bị ngắt trước khi khóa test."""
    f = bugs_file(task)
    saved = json.loads(f.read_text(encoding="utf-8")) if f.exists() else {}
    return saved.get("report") if saved.get("notes") == notes else None


def test_sources():
    return {p.relative_to(ROOT).as_posix(): p.read_text(encoding="utf-8", errors="replace")
            for d in TEST_DIRS for p in (ROOT / d).rglob("*") if p.is_file()}


def code_diff():
    git("add", "-A", "-N")
    return git("diff", "HEAD", "--", ".", *(f":(exclude){d}" for d in TEST_DIRS))


NOT_RUN = "chưa chạy được test trên máy thật"


def new_test_problem(tag, written, device):
    """Chạy test vừa viết. Trả về lỗi nếu có test đỏ, None nếu xanh hết, NOT_RUN nếu test cần máy mà không có máy."""
    red = gradle_problem(tag + "-red", ["testDebugUnitTest"])
    if red or not any(f.startswith(DEVICE_DIR) for f in written):
        return red
    if device:
        return device.install() or device.run_tests()
    red = gradle_problem(tag + "-red", ["assembleDebugAndroidTest"])
    if red:
        return red
    try:
        device = connect()
        if not device:
            return NOT_RUN
        with device:
            print("  Chạy test mới trên máy thật...")
            problem = device.install()
            if problem:
                print("  Cài không được:\n    " + problem.replace("\n", "\n    "))
                return NOT_RUN
            return device.run_tests()
    except (phone.PhoneError, subprocess.TimeoutExpired, OSError) as e:
        print(f"  Không chạy được trên máy: {e}")
        return NOT_RUN


def tester_session(task, tasks, totals, tag, job, notes):
    """Một phiên Tester. Trả về (câu trả lời, các file test nó đã đổi)."""
    if job == "bugs" and (report := saved_bug_report(task, notes)):
        written = sorted(p for p, text in test_sources().items() if text != git("show", f"HEAD:{p}", check=False))
        if written:
            print("  Tester đã làm xong bước này ở lần chạy trước, dùng lại.")
            return report, written
    head, code, before = git("rev-parse", "HEAD"), code_diff(), test_sources()
    report = claude("tester", tester_prompt(task, job, notes), tag, protected(tasks), totals, model_for("tester", task, job))
    totals.setdefault("reports", []).append(report)
    if job == "bugs":
        bugs_file(task).write_text(json.dumps({"notes": notes, "report": report}, ensure_ascii=False), encoding="utf-8")
    now = code_diff()
    if git("rev-parse", "HEAD") != head or now != code:
        names = [set(re.findall(r"^diff --git a/(.+?) b/", d, re.M)) for d in (code, now)]
        raise Halt("Có file ngoài thư mục test thay đổi trong lúc Tester chạy, hoặc có commit mới: "
                   f"{', '.join(sorted(names[0] ^ names[1])) or 'xem git status và git log'}. "
                   "Nếu do ông thì cất file đó đi rồi chạy run --resume.")
    if report.startswith("BLOCKED"):
        raise Halt(f"Tester cần ông quyết định:\n{report}")
    after = test_sources()
    if any(path not in after for path in before):
        raise Halt("Tester đã xóa file test. Kiểm tra lại repo.")
    # Lần đầu tính cả test dở của phiên bị ngắt trước đó.
    old = {p: git("show", f"HEAD:{p}", check=False) for p in before} if job == "new" else before
    return report, sorted(p for p, text in after.items() if text != old.get(p))


def commit_tests(task, tasks, written, job):
    """Test được commit riêng nên Coder không sửa được."""
    if not written:
        return
    task["tests"] = sorted(set(task.get("tests") or []) | set(written))
    save(tasks)
    files = [*written, TASKS.relative_to(ROOT).as_posix()]
    git("add", "--", *files)
    what = {"new": "cases for", "recheck": "fix cases for"}.get(job, "reproduce bugs in")
    git("commit", "-m", f"test: {what} {task['title'].split(': ', 1)[-1]}", "--", *files)
    print(f"  Đã commit và khóa: {', '.join(written)}")


def run_tester(task, tasks, totals, tag, job, notes=None):
    """Viết test từ spec (new) hoặc xem lại test bị Coder báo sai (recheck)."""
    print("  Tester...")
    if job == "new" and code_diff():
        raise Halt("Có code dở ngoài thư mục test trước khi Tester chạy. Commit hoặc cất đi rồi chạy lại.")
    report, written = tester_session(task, tasks, totals, tag, job, notes)
    tester_file(task).write_text(report, encoding="utf-8")
    if job == "new" and not any(TEST_MARK.search((ROOT / p).read_text(encoding="utf-8")) for p in written):
        raise Halt("Tester không viết test nào.")
    commit_tests(task, tasks, written, job)
    return report


def add_bug_tests(task, tasks, totals, tag, report, written, device=None):
    """Bắt test tái hiện lỗi phải đỏ trước khi giao cho Coder. Trả về góp ý cho Coder."""
    red = None
    if written:
        print("  Chạy test mới, phải đỏ thì mới đúng lỗi...")
        red = new_test_problem(tag, written, device)
        if not red:
            print("  Test mới vẫn xanh, Tester viết lại...")
            note = f"Bạn đã báo:\n{report}\n\nNhưng test bạn thêm ({', '.join(written)}) vẫn XANH dù lỗi còn đó, tức là chưa tái hiện được lỗi. Sửa lại test."
            again, more = tester_session(task, tasks, totals, tag + "b", "bugs", note)
            report, written = f"{report}\n\n{again}", sorted(set(written) | set(more))
            red = new_test_problem(tag, written, device)
        if red == NOT_RUN:
            print("  Test mới cần máy thật mà chưa chạy được, nên chưa chứng minh được lỗi.")
            red = None
    commit_tests(task, tasks, written, "bugs")
    bugs_file(task).unlink(missing_ok=True)
    tester_file(task).write_text(report, encoding="utf-8")
    if red:
        if re.search(r"^e: ", red, re.M):
            print("  LƯU Ý: test chưa biên dịch được, nên chưa chứng minh được lỗi. Coder sửa cho biên dịch, rồi harness chạy lại test.")
        else:
            print("  Test đã đỏ, giao cho Coder.")
        return f"{report}\n\nTest đang đỏ, phải làm cho xanh:\n{red}"
    print("  LƯU Ý: chưa có test tự động nào bắt được lỗi này, Coder sửa theo mô tả.")
    return f"{report}\n\nChưa có test nào đỏ vì lỗi này. Sửa theo mô tả ở trên."


def tester_first(task, tasks, totals, tag, bugs):
    """Có lỗi: Tester thêm test còn thiếu trước, Coder sửa sau."""
    print("  Tester thêm test cho lỗi...")
    report, written = tester_session(task, tasks, totals, tag, "bugs", bugs)
    return f"{bugs}\n\nTester trả lời:\n" + add_bug_tests(task, tasks, totals, tag, report, written)


class PhoneUnavailable(Halt):
    """Máy không dùng được lúc này, không phải lỗi của app."""


def device_problem(task, tasks, totals, tag):
    """Như check_on_device, nhưng chạy đêm mà máy không dùng được thì ghi lại rồi đi tiếp."""
    try:
        return check_on_device(task, tasks, totals, tag)
    except PhoneUnavailable as e:
        if not totals.get("night"):
            raise
        print(f"  {e}\n  Chạy đêm nên đi tiếp. CHƯA THỬ TRÊN MÁY THẬT.")
        task["skipped_device"] = True
        return None


def check_on_device(task, tasks, totals, tag):
    """Tester dùng thử app trên máy thật. Trả về góp ý cho Coder nếu có lỗi."""
    device = connect()
    if not device:
        task["skipped_device"] = True
        print("  CHƯA THỬ TRÊN MÁY THẬT.")
        return None
    try:
        with device:
            device.skip = NETWORK_TESTS.get(task["id"], NO_PANGLE if task["id"] in RELEASE_TASKS else NO_ADS)
            if task["id"] in RELEASE_TASKS:
                print("  Mở thử bản release trên máy...")
                problem = release_problem(tag, []) if not release_apks() else None
                problem = problem or device.release()
                if problem:
                    return problem
            print(f"  Cài lên máy {device.serial}... (máy hỏi thì bấm cho phép cài)")
            problem = device.install()
            if problem:
                raise PhoneUnavailable("Không cài được lên máy:\n" + problem)
            crash = device.open()
            if not crash and not phone.is_ours(phone.foreground()):
                raise PhoneUnavailable("Máy đang khóa hoặc app không lên được trước mặt. Mở khóa máy rồi chạy lại với --resume.")
            if crash:
                print("  App văng khi mở.")
                return tester_first(task, tasks, totals, tag + "-crash", "App văng ngay khi mở trên máy thật:\n" + crash)
            red = device.run_tests()
            if red:
                return red
            device.open()
            print("  Tester thử trên máy...")
            shutil.rmtree(phone.SHOTS, ignore_errors=True)
            f = findings_file(task)
            report, written = tester_session(task, tasks, totals, tag + "-device", "device",
                                             f.read_text(encoding="utf-8") if f.exists() else None)
            verdict = report.split("\n", 1)[0].strip().strip("`*#. ")
            if verdict == "PASS":
                if not any(phone.SHOTS.glob("*.png")):
                    raise Halt("Tester báo đạt nhưng chưa chụp màn hình nào trên máy, nên không tính. "
                               f"Xem {RUNS / (tag + '-device-tester.jsonl')} rồi chạy lại với --resume.")
                # Test thêm lúc này nằm chung commit với code của task.
                red = new_test_problem(tag + "-device", written, device) if written else None
                if not red:
                    return None
                commit_tests(task, tasks, written, "bugs")
                return "Tester thêm test và test đỏ:\n" + red
            print("  Tester thấy lỗi:\n    " + report[:600].replace("\n", "\n    "))
            return add_bug_tests(task, tasks, totals, tag + "-device", report, written, device)
    except phone.PhoneError as e:
        raise PhoneUnavailable(f"{e} Bật trong Tùy chọn nhà phát triển rồi chạy lại với --resume: "
                   "OPPO, realme, OnePlus: 'Tắt giám sát quyền'. Xiaomi: 'Gỡ lỗi USB (Cài đặt bảo mật)'.")
    except (subprocess.TimeoutExpired, OSError) as e:
        raise PhoneUnavailable(f"Mất kết nối với máy: {e}")


def run_task(task, tasks, totals):
    totals["reports"] = []
    if STOP.exists():
        raise Halt("Có file harness/STOP.")
    if task["id"] in TESTER_TASKS and not task.get("tests"):
        print(f"\n[{task['id']}] {task['title']} - viết test trước")
        run_tester(task, tasks, totals, f"task-{task['id']}-0", "new")
    note = findings_file(task)
    if note.exists() and note.read_text(encoding="utf-8").startswith(USER_NOTE):
        print(f"\n[{task['id']}] {task['title']} - góp ý của ông")
        # Đổi dòng đầu để lần chạy sau không bắt Tester làm lại.
        note.write_text("Người dùng góp ý:" + tester_first(
            task, tasks, totals, f"task-{task['id']}-redo", note.read_text(encoding="utf-8"))[len(USER_NOTE):], encoding="utf-8")
    last = None
    test_fixed = False
    max_attempts = NIGHT_ATTEMPTS if totals.get("night") else MAX_ATTEMPTS
    for attempt in range(1, max_attempts + 1):
        if STOP.exists():
            raise Halt("Có file harness/STOP.")
        if totals["usd"] >= totals["limit"]:
            raise Halt(f"Đã chạm mức {totals['limit']} USD ước tính cho lần chạy này. Làm tiếp: run.py run --resume")
        tag = f"task-{task['id']}-{attempt}"
        head = git("rev-parse", "HEAD")
        locked = protected(tasks, task)  # tính trước khi Coder chạy
        print(f"\n[{task['id']}] {task['title']} - lần {attempt}/{max_attempts}")
        if attempt == 1 and (report := checked_report(task)) is not None:
            print("  Code đã qua Reviewer ở lần chạy trước và chưa đổi, thử tiếp trên máy.")
            problem = device_problem(task, tasks, totals, tag)
            if not problem:
                save_lessons(totals["reports"] + [report], task)
                finish(task, tasks, LESSON.sub("", report).strip(), totals.get("night"))
                return
            checked_file(task).unlink(missing_ok=True)
            print("  Chưa đạt:\n    " + problem[:600].replace("\n", "\n    "))
            findings_file(task).write_text(problem, encoding="utf-8")
            last = problem
            continue
        model = model_for("coder", task, attempt=attempt)
        print(f"  Coder ({model})...")
        report = claude("coder", coder_prompt(task, attempt), tag, locked, totals, model, task["id"] in RELEASE_TASKS)
        totals.setdefault("reports", []).append(report)
        if git("rev-parse", "HEAD") != head or git("branch", "--show-current").strip() != BRANCH:
            raise Halt("Coder đã tự commit hoặc đổi nhánh. Kiểm tra lại repo.")
        if report.startswith("BLOCKED"):
            raise Halt(f"Coder cần ông quyết định:\n{report}")
        if report.startswith("TEST_ERROR") and task.get("tests"):
            if test_fixed:
                raise Halt(f"Coder và Tester không thống nhất. Ông xem spec rồi quyết định:\n{report}")
            touched = locked_changes(locked)
            restore(touched)
            answer = run_tester(task, tasks, totals, tag, "recheck", report)
            old = findings_file(task).read_text(encoding="utf-8") if findings_file(task).exists() else ""
            findings_file(task).write_text(f"{old}\n\nBạn báo test sai. Tester đã xem lại và trả lời:\n{answer}".strip(), encoding="utf-8")
            test_fixed = True
            continue

        # Guard và Gradle đỏ nghĩa là đã có thứ bắt được lỗi, Coder sửa luôn.
        problem = "\n".join("- " + p for p in guard_problems(task, locked))
        if not problem:
            print("  Gradle: test, lint, build...")
            problem = gradle_problem(tag)
        evidence = []
        if not problem and task["id"] in RELEASE_TASKS:
            problem = release_problem(tag, evidence)
        if not problem and task["review"]:
            print("  Reviewer...")
            diff = RUNS / f"{tag}.diff"
            diff.write_text(git("diff", "HEAD"), encoding="utf-8")
            before = git("diff", "HEAD")
            verdict = claude("reviewer", reviewer_prompt(task, diff, evidence), tag, locked, totals, model_for("reviewer", task, coder=model))
            if git("diff", "HEAD") != before:
                raise Halt("Reviewer đã sửa code. Kiểm tra lại repo.")
            if verdict.split("\n", 1)[0].strip().strip("`*") != "PASS":
                print("  Reviewer thấy lỗi:\n    " + verdict[:600].replace("\n", "\n    "))
                problem = tester_first(task, tasks, totals, tag + "-review", verdict)
        if not problem and task["id"] >= FIRST_UI_TASK:
            checked_file(task).write_text(json.dumps({"diff": diff_hash(), "report": report}), encoding="utf-8")
            problem = device_problem(task, tasks, totals, tag)
        if not problem:
            save_lessons(totals["reports"], task)
            finish(task, tasks, LESSON.sub("", report).strip(), totals.get("night"))
            return
        checked_file(task).unlink(missing_ok=True)
        print("  Chưa đạt:\n    " + problem[:600].replace("\n", "\n    "))
        findings_file(task).write_text(problem, encoding="utf-8")
        if problem == last:
            raise Halt(f"Task {task['id']} lỗi y hệt 2 lần liền. Code dở vẫn còn trong thư mục.")
        last = problem
    raise Halt(f"Task {task['id']} chưa đạt sau {max_attempts} lần. Code dở vẫn còn trong thư mục.")


def finish(task, tasks, report, night=False):
    task["unseen"] = []
    if task.pop("skipped_device", False):
        report = "CHƯA THỬ TRÊN MÁY THẬT.\n" + report
        task["unseen"].append("chưa thử trên máy")
    elif phone.SHOTS.exists() and task["id"] >= FIRST_UI_TASK:
        keep = RUNS / f"shots-task-{task['id']}"
        shutil.rmtree(keep, ignore_errors=True)
        shutil.copytree(phone.SHOTS, keep)
    if night and task["mode"] == "look":
        task["unseen"].append("ông chưa xem")
    if not task["unseen"]:
        del task["unseen"]
    task["status"] = "look" if task["mode"] == "look" and not night else "passed"
    save(tasks)
    stamp = datetime.datetime.now().strftime("%Y-%m-%d %H:%M")
    with PROGRESS.open("a", encoding="utf-8") as f:
        f.write(f"\n## Task {task['id']}: {task['title']} ({stamp})\n{report[:1500]}\n")
    findings_file(task).unlink(missing_ok=True)
    checked_file(task).unlink(missing_ok=True)
    git("add", "-A")
    git("commit", "-m", task["title"])
    print(f"  Đạt, đã commit {git('rev-parse', '--short', 'HEAD').strip()}")


def commit_state(message):
    git("add", "--", str(TASKS))
    git("commit", "-m", message)


def cmd_doctor(_=None):
    problems = []
    if not shutil.which("claude"):
        problems.append("Không thấy lệnh claude trong PATH")
    if not (ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")).exists():
        problems.append("Không thấy gradlew. Giải nén bộ này vào thư mục gốc của project Android")
    if not (os.environ.get("JAVA_HOME") or shutil.which("java")):
        problems.append("Chưa có Java. Đặt JAVA_HOME trỏ tới thư mục jbr của Android Studio")
    if subprocess.run(["git", "rev-parse", "HEAD"], cwd=ROOT, capture_output=True).returncode:
        problems.append("Repo chưa có commit nào")
    if problems:
        raise Halt("\n".join("- " + p for p in problems))
    print("Môi trường ổn.")


def keep_pc_awake():
    """Windows không tự ngủ khi harness đang chạy. Hết hiệu lực khi tiến trình thoát."""
    if os.name == "nt":
        ctypes.windll.kernel32.SetThreadExecutionState(0x80000000 | 0x00000001)


def cmd_run(args):
    cmd_doctor()
    if args.night and os.environ.get("ANTHROPIC_API_KEY") and args.budget is None:
        raise Halt("Đang có ANTHROPIC_API_KEY nên Claude sẽ tính tiền API thật, không dùng gói. Xóa biến đó, hoặc thêm --budget để chốt số tiền.")
    budget = args.budget if args.budget is not None else NIGHT_BUDGET if args.night else 20.0
    STOP_NOTE = "Commit hoặc cất đi rồi chạy lại. Muốn làm tiếp code dở của harness thì thêm --resume."
    if git("branch", "--show-current").strip() != BRANCH:
        if git("status", "--porcelain").strip():
            raise Halt("Còn thay đổi chưa commit. " + STOP_NOTE)
        exists = git("branch", "--list", BRANCH).strip()
        git("switch", BRANCH) if exists else git("switch", "-c", BRANCH)
    if git("status", "--porcelain").strip() and not args.resume:
        raise Halt("Còn thay đổi chưa commit. " + STOP_NOTE)
    mine = locked_changes(protected(load()))
    if mine:
        raise Halt("Ông đang sửa file cấu hình hoặc spec: " + ", ".join(mine) + ". Commit chúng trước.")
    RUNS.mkdir(exist_ok=True)
    totals = {"usd": 0.0, "limit": budget, "night": args.night}
    done = 0
    keep_pc_awake()
    device = connect()
    if not args.night and device:
        try:
            device.__enter__()  # giữ màn hình sáng, vì có thể phải chờ hạn mức lâu
        except (phone.PhoneError, subprocess.TimeoutExpired, OSError):
            device = None
    if args.night:
        if not device:
            raise Halt("Chạy đêm cần điện thoại. Cắm máy, mở khóa rồi chạy lại.")
        device.__enter__()  # giữ màn hình sáng suốt đêm, để máy không tự khóa
        print("Chạy đêm: không dừng chờ duyệt. Sáng xem lại bằng: run.py status")
    try:
        while done < args.tasks:
            tasks = load()
            task = next((t for t in tasks if t["status"] != "passed"), None)
            if not task:
                print("\nHết task.")
                return
            if task["status"] == "look":
                raise Halt(f"Task {task['id']} chờ ông xem. Ổn: run.py ok {task['id']}. Cần sửa: run.py redo {task['id']} \"góp ý\"")
            if task["mode"] == "manual":
                raise Halt(f"Task {task['id']} là việc của ông: {task['title']}. Xong thì: run.py ok {task['id']}")
            if totals["usd"] >= budget:
                raise Halt(f"Đã chạm mức {budget} USD ước tính cho lần chạy này.")
            run_task(task, tasks, totals)
            done += 1
            if task["mode"] == "look":
                show_on_device(f"task-{task['id']}")
    finally:
        if device:
            device.__exit__()
        print(f"\nChi phí ước tính lần này: {totals['usd']:.2f} USD")


def cmd_ok(args):
    tasks = load()
    task = find(tasks, args.id)
    if not (task["status"] == "look" or task.get("unseen") or (task["mode"] == "manual" and task["status"] == "todo")):
        raise Halt(f"Task {args.id} không ở trạng thái chờ ông duyệt.")
    task["status"] = "passed"
    task.pop("unseen", None)
    save(tasks)
    commit_state(f"chore: approve task {args.id}")
    print(f"Task {args.id} đã duyệt.")


def cmd_add(args):
    """Thêm task mới từ file JSON, cập nhật task chưa làm. `before` là số task phải đứng sau nó."""
    if git("status", "--porcelain").strip():
        raise Halt("Còn thay đổi chưa commit. Commit rồi chạy lại.")
    tasks = load()
    changed = []
    for t in json.loads(Path(args.file).read_text(encoding="utf-8")):
        before = t.pop("before", None)
        old = next((i for i, x in enumerate(tasks) if x["id"] == t["id"]), None)
        if old is not None:
            # Chỉ thay task chưa làm. Task đã làm hoặc đã có test khóa thì giữ nguyên.
            if tasks[old]["status"] != "todo" or tasks[old].get("tests"):
                continue
            at = next((i for i, x in enumerate(tasks) if x["id"] == before), None)
            if tasks[old] == t and (at is None or old < at):
                continue
            tasks.pop(old)
            at = old if at is None else next(i for i, x in enumerate(tasks) if x["id"] == before)
            tasks.insert(at, t)
        else:
            at = next((i for i, x in enumerate(tasks) if x["id"] == before), len(tasks))
            tasks.insert(at, t)
        changed.append(t)
    if not changed:
        raise Halt("Không có task nào mới.")
    save(tasks)
    commit_state(f"chore: add tasks {', '.join(str(t['id']) for t in changed)}")
    for t in changed:
        print(f"{t['id']:>3}  {t['title']}")


def cmd_redo(args):
    tasks = load()
    task = find(tasks, args.id)
    if task["status"] != "look" and not task.get("unseen"):
        raise Halt(f"Task {args.id} không ở trạng thái chờ ông duyệt.")
    task["status"] = "todo"
    save(tasks)
    RUNS.mkdir(exist_ok=True)
    findings_file(task).write_text(USER_NOTE + "\n" + args.note, encoding="utf-8")
    commit_state(f"chore: reopen task {args.id}")
    print("Đã ghi góp ý. Chạy lại: run.py run")


def cmd_clock(args):
    """Thử múi giờ, freeze, nửa đêm, thông báo, khởi động lại trên máy thật. Có lỗi thì mở lại task cho Tester."""
    names = args.only.split(",") if args.only else list(clock.SCENARIOS)
    if any(n not in clock.SCENARIOS for n in names):
        raise Halt(f"Chọn trong: {', '.join(clock.SCENARIOS)}")
    if git("status", "--porcelain").strip() or git("branch", "--show-current").strip() != BRANCH:
        raise Halt(f"Còn thay đổi chưa commit, hoặc không ở nhánh {BRANCH}. Chờ task đang chạy xong rồi thử.")
    device = connect()
    if not device:
        raise Halt("Cắm điện thoại, mở khóa rồi chạy lại.")
    keep_pc_awake()
    shots = RUNS / "clock"
    shutil.rmtree(shots, ignore_errors=True)
    shots.mkdir(parents=True)
    with device:
        print(f"  Cài lên máy {device.serial}... (máy hỏi thì bấm cho phép cài)")
        problem = device.install()
        if problem:
            raise Halt("Không cài được lên máy:\n" + problem)
        phone.adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
        print("  Giờ của máy sẽ nhảy trong lúc thử. Đừng đụng vào điện thoại trừ khi được nhờ.")
        results, skipped = clock.run_all(names, shots)
    failed = [x for x in results if not x[2]]
    lines = [f"- {'ĐẠT' if ok else 'LỖI'} [{clock.SCENARIOS[sc][1]}] {name}" + (f"\n  {detail}" if detail and not ok else "")
             for sc, name, ok, detail in results]
    lines += [f"- KHÔNG THỬ ĐƯỢC [{clock.SCENARIOS[sc][1]}] {why}" for sc, why in skipped.items()]
    (shots / "report.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"\n{len(results) - len(failed)}/{len(results)} phép thử đạt" + (f", {len(skipped)} kịch bản không thử được" if skipped else "")
          + f". Báo cáo: {shots / 'report.md'}")
    if not failed:
        return
    tasks = load()
    for task_id in sorted({clock.SCENARIOS[sc][2] for sc, *_ in failed}):
        mine = [f"- [{clock.SCENARIOS[sc][1]}] {name}. {detail}" for sc, name, _, detail in failed if clock.SCENARIOS[sc][2] == task_id]
        findings_file(find(tasks, task_id)).write_text(
            f"{USER_NOTE}\nThử trên máy thật bằng `run.py clock` bị lỗi, các bước nằm trong harness/clock.py. "
            "Đối chiếu SPEC trước, kịch bản sai thì báo BLOCKED.\n" + "\n".join(mine), encoding="utf-8")
        find(tasks, task_id)["status"] = "todo"
        print(f"  Đã mở lại task {task_id}. Tester sẽ thêm test cho lỗi trước, rồi Coder mới sửa.")
    save(tasks)
    commit_state("chore: reopen tasks after the clock test on the phone")
    print("Chạy tiếp: python harness/run.py run")


def cmd_status(_):
    mark = {"passed": "xong", "look": "CHỜ ÔNG XEM", "todo": "chưa"}
    for t in load():
        print(f"{t['id']:>3}  {mark[t['status']]:<12} {t['mode']:<7} {t['title']}{'  << ' + ', '.join(t['unseen']) if t.get('unseen') else ''}")


def main():
    for s in (sys.stdout, sys.stderr):
        s.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser(description="Harness cho Habit Tracker")
    sub = ap.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("run")
    r.add_argument("--tasks", type=int, default=99, help="số task tối đa trong lần chạy này")
    r.add_argument("--budget", type=float, help=f"mức dừng, USD ước tính (mặc định 20, chạy đêm {NIGHT_BUDGET:.0f})")
    r.add_argument("--night", action="store_true", help="chạy liền, không dừng chờ duyệt")
    r.add_argument("--resume", action="store_true", help="làm tiếp code dở còn trong thư mục")
    r.set_defaults(fn=cmd_run)
    sub.add_parser("status").set_defaults(fn=cmd_status)
    sub.add_parser("doctor").set_defaults(fn=cmd_doctor)
    sub.add_parser("notify").set_defaults(fn=lambda _: notify("Habit Tracker", "Thử thông báo. Thấy dòng này là được."))
    sub.add_parser("device").set_defaults(fn=lambda _: show_on_device("device"))
    c = sub.add_parser("clock")
    c.add_argument("--only", help="ví dụ: timezone,freeze")
    c.set_defaults(fn=cmd_clock)
    o = sub.add_parser("ok")
    o.add_argument("id", type=int)
    o.set_defaults(fn=cmd_ok)
    a = sub.add_parser("add")
    a.add_argument("file")
    a.set_defaults(fn=cmd_add)
    d = sub.add_parser("redo")
    d.add_argument("id", type=int)
    d.add_argument("note")
    d.set_defaults(fn=cmd_redo)
    args = ap.parse_args()
    night = getattr(args, "night", False)
    try:
        args.fn(args)
        if night:
            notify("Harness đã chạy xong", "Hết task. Mở terminal chạy: python harness/run.py status")
    except Halt as e:
        print(f"\nDỪNG: {e}", file=sys.stderr)
        if night:
            notify("Harness DỪNG, cần ông xem", e)
        return 1
    except KeyboardInterrupt:
        print("\nĐã ngắt. Code dở vẫn còn trong thư mục.", file=sys.stderr)
        return 130
    except Exception as e:
        if night:
            notify("Harness bị lỗi", f"{type(e).__name__}: {e}")
        raise
    return 0


if __name__ == "__main__":
    sys.exit(main())
