#!/usr/bin/env python3
"""Vòng lặp: (tester ->) coder -> guard -> gradle -> reviewer -> commit. Xem harness/README.md."""
import argparse
import datetime
import json
import os
import re
import shutil
import subprocess
import sys
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
HARNESS = ROOT / "harness"
TASKS = HARNESS / "tasks.json"
PROGRESS = HARNESS / "progress.md"
STOP = HARNESS / "STOP"
RUNS = HARNESS / ".runs"  # log, diff, góp ý; không commit
BRANCH = "harness"

MAX_ATTEMPTS = 3
MAX_TURNS = 80
SESSION_USD = 5.0
SESSION_TIMEOUT = 60 * 60
GRADLE_TIMEOUT = 20 * 60
GRADLE_TASKS = ["testDebugUnitTest", "lintDebug", "assembleDebug"]

# Task nhiều logic: Tester viết test từ spec trước, commit và khóa lại, rồi Coder mới code.
TESTER_TASKS = {4, 5, 12, 15}
TEST_DIR = "app/src/test/"

APP_ID = "com.hdt.habittracker"
ACTIVITY = f"{APP_ID}/.MainActivity"

STREAK_TEST = "StreakCalculatorTest.kt"
PROTECTED = ["harness/", ".claude/", "CLAUDE.md", "docs/SPEC.md", "docs/DESIGN.md"]
BUILD_FILE = re.compile(r"(^|/)(build\.gradle(\.kts)?|settings\.gradle(\.kts)?|gradle\.properties|libs\.versions\.toml|gradle-wrapper\.properties)$")
TEST_FILE = re.compile(r"(^|/)src/(test|androidTest)/.*\.kt$")
TEST_MARK = re.compile(r"@(?:Parameterized)?Test\b")
SECRET = re.compile(r"AIza[0-9A-Za-z_-]{35}|sk-[A-Za-z0-9_-]{20,}|gh[pousr]_[A-Za-z0-9]{36}|-----BEGIN [A-Z ]*PRIVATE KEY-----")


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
    if tests_delta < 0:
        problems.append(f"Tổng số test giảm {-tests_delta}. Khôi phục các test đã xóa.")
    added = [ln for ln in git("diff", "HEAD").splitlines() if ln.startswith("+") and not ln.startswith("+++")]
    if any(re.search(r"@(Ignore|Disabled)\b", ln) for ln in added):
        problems.append("Có test bị @Ignore hoặc @Disabled.")
    if any(SECRET.search(ln) for ln in added):
        problems.append("Diff có chuỗi giống API key hoặc khóa bí mật. Xóa đi.")
    return problems


def summarize(log):
    """Chỉ giữ phần có ích của log Gradle, để lần sau không tốn context."""
    keep = re.findall(r"^(?:e: .+|.+ FAILED|.+\.kts?:\d+: Error: .+)$", log, re.M)
    keep += re.findall(r"^\* What went wrong:\n(.*?)(?=^\* Try:|\Z)", log, re.M | re.S)
    text = "\n".join(dict.fromkeys(x.strip() for x in keep))
    return (text or "\n".join(log.splitlines()[-40:]))[:4000]


def gradle_problem(tag):
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    log_path = RUNS / f"{tag}-gradle.log"
    try:
        p = subprocess.run([str(wrapper), *GRADLE_TASKS, "--console=plain"], cwd=ROOT, stdout=subprocess.PIPE,
                           stderr=subprocess.STDOUT, encoding="utf-8", errors="replace", timeout=GRADLE_TIMEOUT)
    except subprocess.TimeoutExpired:
        raise Halt("Gradle chạy quá lâu. Kiểm tra máy rồi chạy lại.")
    log_path.write_text(p.stdout, encoding="utf-8")
    return None if p.returncode == 0 else summarize(p.stdout)


# ---------- xem trên máy thật, không dùng AI ----------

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


def show_on_device(name):
    """Cài, mở app và chụp màn hình. Hỏng ở đâu thì báo ở đó, không làm dừng harness."""
    adb_path = find_adb()
    if not adb_path:
        print("  Không thấy adb, bỏ qua bước cài lên máy.")
        return

    def adb(*args, binary=False):
        p = subprocess.run([adb_path, *args], capture_output=True, timeout=60)
        return p.stdout if binary else (p.stdout + p.stderr).decode("utf-8", errors="replace")

    try:
        rows = [ln.split() for ln in adb("devices").splitlines()[1:] if ln.strip()]
        ready = [r[0] for r in rows if len(r) > 1 and r[1] == "device"]
        if not ready:
            print("  Máy chưa cho phép gỡ lỗi USB, mở khóa máy rồi bấm Cho phép." if any("unauthorized" in r for r in rows)
                  else "  Không có máy nào đang cắm, bỏ qua bước cài.")
            return
        serial = ready[0]
        print(f"  Cài lên máy {serial}... (máy hỏi thì bấm cho phép cài)")
        wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
        p = subprocess.run([str(wrapper), "installDebug", "--console=plain"], cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                           env=dict(os.environ, ANDROID_SERIAL=serial), encoding="utf-8", errors="replace", timeout=GRADLE_TIMEOUT)
        if p.returncode:
            print("  Cài không được:\n    " + summarize(p.stdout)[:800].replace("\n", "\n    "))
            return
        adb("-s", serial, "logcat", "-b", "crash", "-c")
        adb("-s", serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP")
        adb("-s", serial, "shell", "am", "start", "-W", "-S", "-n", ACTIVITY)
        time.sleep(3)
        crash = adb("-s", serial, "logcat", "-b", "crash", "-d")
        RUNS.mkdir(exist_ok=True)
        if APP_ID in crash:
            log = RUNS / f"{name}-crash.log"
            log.write_text(crash, encoding="utf-8")
            cause = [ln.split("AndroidRuntime: ")[-1].strip() for ln in crash.splitlines() if "Exception" in ln or "Error" in ln]
            print(f"  APP VĂNG khi mở: {cause[0] if cause else ''}\n  Xem {log}")
            return
        shot = RUNS / f"{name}.png"
        shot.write_bytes(adb("-s", serial, "exec-out", "screencap", "-p", binary=True))
        print(f"  App đã mở trên máy. Ảnh: {shot}")
    except (subprocess.TimeoutExpired, OSError) as e:
        print(f"  Không cài được lên máy: {e}")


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


def claude(agent, prompt, tag, locked, totals):
    settings = {
        "permissions": {
            "allow": ["Skill"] + ([
                "Bash(./gradlew testDebugUnitTest *)", "Bash(./gradlew lintDebug *)", "Bash(./gradlew assembleDebug *)",
                "Bash(./gradlew buildEnvironment *)", "Bash(./gradlew :app:dependencies *)",
            ] if agent == "coder" else []),
            "deny": ["Bash(git commit *)", "Bash(git push *)", "Bash(git checkout *)", "Bash(git switch *)", "Bash(git reset *)"],
        },
        "hooks": {"PreToolUse": [{"matcher": "*", "hooks": [
            {"type": "command", "command": sys.executable, "args": [str(HARNESS / "guard.py")]}]}]},
    }
    settings_path = RUNS / f"{agent}-settings.json"
    settings_path.write_text(json.dumps(settings), encoding="utf-8")
    env = dict(os.environ, HARNESS_ROOT=str(ROOT), HARNESS_PROTECTED=json.dumps(locked),
               HARNESS_ONLY=TEST_DIR if agent == "tester" else "")
    cmd = [shutil.which("claude"), "-p", "--agent", agent, "--output-format", "stream-json", "--verbose",
           "--permission-mode", "dontAsk" if agent == "reviewer" else "acceptEdits",
           "--settings", str(settings_path), "--max-turns", str(MAX_TURNS), "--max-budget-usd", str(SESSION_USD)]
    raw_path = RUNS / f"{tag}-{agent}.jsonl"
    out = stream(cmd, prompt, env, raw_path, agent)
    if out is None:
        raise Halt(f"Claude không trả kết quả. Xem {raw_path}")
    totals["usd"] += out.get("total_cost_usd") or 0
    if out.get("is_error") or out.get("subtype") != "success":
        raise Halt(f"Phiên {agent} dừng sớm ({out.get('subtype')}): {str(out.get('result'))[:500]}")
    denied = out.get("permission_denials") or []
    if denied:
        print(f"  {agent} bị chặn {len(denied)} lệnh ngoài quyền (bình thường, nó tự làm cách khác)")
    print(f"  {agent} xong: {out.get('num_turns', '?')} bước, ước tính {out.get('total_cost_usd') or 0:.2f} USD")
    return (out.get("result") or "").strip()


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
Spec: docs/SPEC.md mục {task['spec']}
Điều kiện đạt:
{chr(10).join('- ' + a for a in task['accept'])}
Được sửa file Gradle và thêm thư viện: {'có, chỉ thứ task này cần' if task['allow_build_files'] else 'không'}
{tests}
Lỗi hoặc góp ý phải xử lý trong lần này:
{findings}

Ghi chú tiến độ từ các task trước:
{notes}
"""


def reviewer_prompt(task, diff):
    return f"""Review task {task['id']}: {task['title']}
Spec: docs/SPEC.md mục {task['spec']}
Điều kiện đạt:
{chr(10).join('- ' + a for a in task['accept'])}

File diff: {diff.relative_to(ROOT).as_posix()}
{"Test do Tester viết, đã commit trước nên không có trong diff, hãy đọc cả: " + ", ".join(task["tests"]) if task.get("tests") else ""}
"""


def tester_prompt(task, complaint):
    return f"""Viết test cho task {task['id']}: {task['title']}
Spec: docs/SPEC.md mục {task['spec']}
Điều kiện đạt:
{chr(10).join('- ' + a for a in task['accept'])}

Test đã viết trước đó: {', '.join(task.get('tests') or []) or 'chưa có'}
Coder báo test sai, hãy đối chiếu spec rồi sửa test hoặc bác lại:
{complaint or 'Không có.'}

Ghi chú tiến độ từ các task trước:
{chr(10).join(PROGRESS.read_text(encoding="utf-8").splitlines()[-60:])}
"""


# ---------- vòng lặp ----------

def test_sources():
    return {p.relative_to(ROOT).as_posix(): p.read_text(encoding="utf-8", errors="replace")
            for p in (ROOT / TEST_DIR).rglob("*") if p.is_file()}


def code_diff():
    git("add", "-A", "-N")
    return git("diff", "HEAD", "--", ".", f":(exclude){TEST_DIR}")


def run_tester(task, tasks, totals, tag, complaint=None):
    """Tester chỉ được ghi trong app/src/test. Test được commit riêng nên Coder không sửa được."""
    print("  Tester...")
    head, code, before = git("rev-parse", "HEAD"), code_diff(), test_sources()
    if code and not complaint:
        raise Halt("Có code dở ngoài thư mục test trước khi Tester chạy. Commit hoặc cất đi rồi chạy lại.")
    report = claude("tester", tester_prompt(task, complaint), tag, protected(tasks), totals)
    if git("rev-parse", "HEAD") != head or code_diff() != code:
        raise Halt("Tester đã sửa file ngoài thư mục test hoặc tự commit. Kiểm tra lại repo.")
    if report.startswith("BLOCKED"):
        raise Halt(f"Tester cần ông quyết định:\n{report}")
    tester_file(task).write_text(report, encoding="utf-8")
    after = test_sources()
    if any(path not in after for path in before):
        raise Halt("Tester đã xóa file test. Kiểm tra lại repo.")
    # Lần đầu tính cả test dở của phiên bị ngắt trước đó.
    old = before if complaint else {p: git("show", f"HEAD:{p}", check=False) for p in before}
    written = sorted(p for p, text in after.items() if text != old.get(p))
    if not complaint and not any(TEST_MARK.search(after[p]) for p in written):
        raise Halt("Tester không viết test nào.")
    if written:
        task["tests"] = sorted(set(task.get("tests") or []) | set(written))
        save(tasks)
        files = [*written, TASKS.relative_to(ROOT).as_posix()]
        git("add", "--", *files)
        git("commit", "-m", f"test: {'fix ' if complaint else ''}cases for {task['title'].split(': ', 1)[-1]}", "--", *files)
        print(f"  Đã commit và khóa: {', '.join(written)}")
    return report



def run_task(task, tasks, totals):
    if task["id"] in TESTER_TASKS and not task.get("tests"):
        if STOP.exists():
            raise Halt("Có file harness/STOP.")
        print(f"\n[{task['id']}] {task['title']} - viết test trước")
        run_tester(task, tasks, totals, f"task-{task['id']}-0")
    last = None
    test_fixed = False
    for attempt in range(1, MAX_ATTEMPTS + 1):
        if STOP.exists():
            raise Halt("Có file harness/STOP.")
        tag = f"task-{task['id']}-{attempt}"
        head = git("rev-parse", "HEAD")
        locked = protected(tasks, task)  # tính trước khi Coder chạy
        print(f"\n[{task['id']}] {task['title']} - lần {attempt}/{MAX_ATTEMPTS}")
        print("  Coder...")
        report = claude("coder", coder_prompt(task, attempt), tag, locked, totals)
        if git("rev-parse", "HEAD") != head or git("branch", "--show-current").strip() != BRANCH:
            raise Halt("Coder đã tự commit hoặc đổi nhánh. Kiểm tra lại repo.")
        if report.startswith("BLOCKED"):
            raise Halt(f"Coder cần ông quyết định:\n{report}")
        if report.startswith("TEST_ERROR") and task.get("tests"):
            if test_fixed:
                raise Halt(f"Coder và Tester không thống nhất. Ông xem spec rồi quyết định:\n{report}")
            touched = locked_changes(locked)
            restore(touched)
            answer = run_tester(task, tasks, totals, tag, report)
            findings_file(task).write_text(f"Bạn báo test sai. Tester đã xem lại và trả lời:\n{answer}", encoding="utf-8")
            test_fixed = True
            continue

        problem = "\n".join("- " + p for p in guard_problems(task, locked))
        if not problem:
            print("  Gradle: test, lint, build...")
            problem = gradle_problem(tag)
        if not problem and task["review"]:
            print("  Reviewer...")
            diff = RUNS / f"{tag}.diff"
            diff.write_text(git("diff", "HEAD"), encoding="utf-8")
            before = git("diff", "HEAD")
            verdict = claude("reviewer", reviewer_prompt(task, diff), tag, locked, totals)
            if git("diff", "HEAD") != before:
                raise Halt("Reviewer đã sửa code. Kiểm tra lại repo.")
            if verdict.split("\n", 1)[0].strip().strip("`*") != "PASS":
                problem = verdict
        if not problem:
            finish(task, tasks, report)
            return
        print("  Chưa đạt:\n    " + problem[:600].replace("\n", "\n    "))
        findings_file(task).write_text(problem, encoding="utf-8")
        if problem == last:
            raise Halt(f"Task {task['id']} lỗi y hệt 2 lần liền. Code dở vẫn còn trong thư mục.")
        last = problem
    raise Halt(f"Task {task['id']} chưa đạt sau {MAX_ATTEMPTS} lần. Code dở vẫn còn trong thư mục.")


def finish(task, tasks, report):
    task["status"] = "look" if task["mode"] == "look" else "passed"
    save(tasks)
    stamp = datetime.datetime.now().strftime("%Y-%m-%d %H:%M")
    with PROGRESS.open("a", encoding="utf-8") as f:
        f.write(f"\n## Task {task['id']}: {task['title']} ({stamp})\n{report[:1500]}\n")
    findings_file(task).unlink(missing_ok=True)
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


def cmd_run(args):
    cmd_doctor()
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
    totals = {"usd": 0.0}
    done = 0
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
            if totals["usd"] >= args.budget:
                raise Halt(f"Đã chạm mức {args.budget} USD ước tính cho lần chạy này.")
            run_task(task, tasks, totals)
            done += 1
            if task["mode"] == "look":
                show_on_device(f"task-{task['id']}")
    finally:
        print(f"\nChi phí ước tính lần này: {totals['usd']:.2f} USD")


def cmd_ok(args):
    tasks = load()
    task = find(tasks, args.id)
    if not (task["status"] == "look" or (task["mode"] == "manual" and task["status"] == "todo")):
        raise Halt(f"Task {args.id} không ở trạng thái chờ ông duyệt.")
    task["status"] = "passed"
    save(tasks)
    commit_state(f"chore: approve task {args.id}")
    print(f"Task {args.id} đã duyệt.")


def cmd_redo(args):
    tasks = load()
    task = find(tasks, args.id)
    if task["status"] != "look":
        raise Halt(f"Task {args.id} không ở trạng thái chờ ông duyệt.")
    task["status"] = "todo"
    save(tasks)
    RUNS.mkdir(exist_ok=True)
    findings_file(task).write_text("Người dùng đã xem và yêu cầu sửa:\n" + args.note, encoding="utf-8")
    commit_state(f"chore: reopen task {args.id}")
    print("Đã ghi góp ý. Chạy lại: run.py run")


def cmd_status(_):
    mark = {"passed": "xong", "look": "CHỜ ÔNG XEM", "todo": "chưa"}
    for t in load():
        print(f"{t['id']:>3}  {mark[t['status']]:<12} {t['mode']:<7} {t['title']}")


def main():
    for s in (sys.stdout, sys.stderr):
        s.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser(description="Harness cho Habit Tracker")
    sub = ap.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("run")
    r.add_argument("--tasks", type=int, default=99, help="số task tối đa trong lần chạy này")
    r.add_argument("--budget", type=float, default=20.0, help="mức dừng, USD ước tính")
    r.add_argument("--resume", action="store_true", help="làm tiếp code dở còn trong thư mục")
    r.set_defaults(fn=cmd_run)
    sub.add_parser("status").set_defaults(fn=cmd_status)
    sub.add_parser("doctor").set_defaults(fn=cmd_doctor)
    sub.add_parser("device").set_defaults(fn=lambda _: show_on_device("device"))
    o = sub.add_parser("ok")
    o.add_argument("id", type=int)
    o.set_defaults(fn=cmd_ok)
    d = sub.add_parser("redo")
    d.add_argument("id", type=int)
    d.add_argument("note")
    d.set_defaults(fn=cmd_redo)
    args = ap.parse_args()
    try:
        args.fn(args)
    except Halt as e:
        print(f"\nDỪNG: {e}", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        print("\nĐã ngắt. Code dở vẫn còn trong thư mục.", file=sys.stderr)
        return 130
    return 0


if __name__ == "__main__":
    sys.exit(main())
