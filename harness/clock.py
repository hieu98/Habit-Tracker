"""Thử trên máy thật những thứ phụ thuộc đồng hồ: múi giờ, freeze, nửa đêm, thông báo, khởi động lại.
Chạy bằng `run.py clock`. Đổi giờ của máy trong lúc thử và trả lại khi xong. Xóa dữ liệu Habit Tracker."""
import calendar
import datetime
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

import phone

HABIT = "Drink a glass of water"
WEST, EAST = "America/Los_Angeles", "Asia/Tokyo"
REMOTE_XML = "/data/local/tmp/habit-shade.xml"


class CannotTest(Exception):
    """Không thử được vì máy, không phải lỗi của app."""


class StepFailed(Exception):
    """App không ra đúng thứ cần để đi tiếp."""


def shell(*args):
    return phone.adb("shell", *args)


def say(text):
    print(text, flush=True)


# ---------- đồng hồ ----------

def read_state():
    return {"zone": shell("getprop", "persist.sys.timezone").strip(),
            "auto_time": shell("settings", "get", "global", "auto_time").strip(),
            "auto_time_zone": shell("settings", "get", "global", "auto_time_zone").strip()}


def device_epoch():
    return int(re.search(r"\d{9,}", shell("date", "+%s")).group())


def wait_until(check, seconds, step=2):
    end = time.monotonic() + seconds
    while True:
        try:
            value = check()
        except (phone.PhoneError, ET.ParseError, subprocess.TimeoutExpired):
            value = None
        if value or time.monotonic() >= end:
            return value
        time.sleep(step)


def set_zone(zone):
    if shell("getprop", "persist.sys.timezone").strip() == zone:
        return
    shell("cmd", "alarm", "set-timezone", zone)
    if wait_until(lambda: shell("getprop", "persist.sys.timezone").strip() == zone, 10):
        return
    say(f"    Máy không cho đổi múi giờ qua USB. Ông chọn múi giờ {zone} trên điện thoại, t chờ 5 phút.")
    shell("am", "start", "-a", "android.settings.DATE_SETTINGS")
    if not wait_until(lambda: shell("getprop", "persist.sys.timezone").strip() == zone, 300):
        raise CannotTest(f"Không đổi được múi giờ sang {zone}")


def set_clock(day, at, zone=None):
    """Đặt máy về ngày `day`, giờ `at` (HH:MM hoặc HH:MM:SS) theo giờ địa phương."""
    if zone:
        set_zone(zone)
    parts = [int(x) for x in at.split(":")] + [0]
    sign, hours, minutes = re.search(r"([+-])(\d\d)(\d\d)", shell("date", "+%z")).groups()
    offset = (int(hours) * 60 + int(minutes)) * 60 * (1 if sign == "+" else -1)
    target = calendar.timegm((day.year, day.month, day.day, *parts[:3])) - offset
    shell("cmd", "alarm", "set-time", str(target * 1000))
    if wait_until(lambda: abs(device_epoch() - target) < 60, 10):
        return
    say(f"    Máy không cho đổi giờ qua USB. Ông chỉnh ngày {day:%d/%m/%Y}, giờ {at[:5]} trên điện thoại, t chờ 5 phút.")
    shell("am", "start", "-a", "android.settings.DATE_SETTINGS")
    if not wait_until(lambda: abs(device_epoch() - target) < 150, 300):
        raise CannotTest("Không đổi được giờ của máy")


def restore(state):
    set_zone(state["zone"])
    shell("cmd", "alarm", "set-time", str(int(time.time() * 1000)))
    for key in ("auto_time", "auto_time_zone"):
        shell("settings", "put", "global", key, state[key] if state[key] in ("0", "1") else "1")


# ---------- app ----------

def texts():
    return [t for n in phone.nodes() for t in (n["text"], n["desc"]) if t]


def on_screen(wanted):
    return next((t for t in texts() if re.fullmatch(wanted, t)), None)


class Run:
    def __init__(self, shots, checkpoint=None):
        self.shots = shots
        self.results = []  # (kịch bản, tên, đạt, chi tiết)
        self.scenario = ""

    def shot(self, name):
        self.shots.mkdir(parents=True, exist_ok=True)
        path = self.shots / f"{self.scenario}-{len(self.results):02d}-{name}.png"
        try:
            phone.require_app()
            path.write_bytes(phone.adb("exec-out", "screencap", "-p", binary=True))
        except phone.PhoneError:
            return None
        return path

    def record(self, name, ok, detail=""):
        self.results.append((self.scenario, name, bool(ok), detail))
        say(f"    {'ĐẠT ' if ok else 'LỖI '} {name}" + (f"\n         {detail}" if detail and not ok else ""))
        return bool(ok)

    def expect(self, name, wanted, seconds=20):
        """Màn hình phải có chữ khớp hẳn với regex `wanted`."""
        found = wait_until(lambda: on_screen(wanted), seconds)
        detail = ""
        if not found:
            try:
                seen = " | ".join(texts())[:700]
            except (phone.PhoneError, ET.ParseError) as e:
                seen = str(e)
            path = self.shot("loi")
            detail = f"Cần thấy: {wanted}. Đang thấy: {seen}" + (f". Ảnh: {path}" if path else "")
        return self.record(name, found, detail)

    def need(self, wanted, seconds=25):
        if not wait_until(lambda: on_screen(wanted), seconds):
            path = self.shot("ket")
            try:
                seen = " | ".join(texts())[:500]
            except (phone.PhoneError, ET.ParseError) as e:
                seen = str(e)
            raise StepFailed(f"Chờ mãi không thấy '{wanted}'. Đang thấy: {seen}. Ảnh: {path}")

    def tap(self, label, seconds=25):
        self.need(re.escape(label), seconds)
        phone.run("tap", [label])

    def fresh(self, check_in=True):
        """App như mới cài, đi hết onboarding với một habit."""
        out = shell("pm", "clear", phone.APP_ID)
        if "Success" not in out:
            raise CannotTest(f"Máy không cho xóa dữ liệu app: {out.strip()[:150]}")
        shell("pm", "grant", phone.APP_ID, "android.permission.POST_NOTIFICATIONS")  # Android 12 trở xuống báo lỗi, không sao
        phone.launch()
        self.tap("Continue", 40)
        self.tap("Start with 1 habit")
        self.tap("I did it" if check_in else "I'll do it later")
        if check_in:
            self.tap("See my habits")
        self.need("day streak")

    def check_in(self):
        box = next((n["box"] for n in phone.nodes() if n["desc"] == HABIT and "checkable" in n["flags"]), None)
        if not box:
            raise StepFailed("Không thấy nút check của habit")
        phone.run("tap", [str((box[0] + box[2]) // 2), str((box[1] + box[3]) // 2)])
        if wait_until(lambda: on_screen("Close"), 6):
            phone.run("tap", ["Close"])
        self.need("day streak")


# ---------- thông báo ----------

def reminder_shown():
    return f"pkg={phone.APP_ID}" in "".join(ln for ln in shell("dumpsys", "notification").splitlines() if "NotificationRecord(" in ln)


def shade_button():
    """Tâm nút Done của thông báo Habit Tracker. Không đọc nội dung thông báo của app khác."""
    shell("uiautomator", "dump", REMOTE_XML)
    xml = phone.adb("exec-out", "cat", REMOTE_XML)
    shell("rm", "-f", REMOTE_XML)
    if "<hierarchy" not in xml:
        return None
    title, dones = None, []
    for n in ET.fromstring(xml[xml.index("<"):xml.rindex(">") + 1]).iter("node"):
        text = n.get("text", "")
        if text == HABIT or text.lower() == "done":
            x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n.get("bounds")))
            if text == HABIT:
                title = ((x1 + x2) // 2, (y1 + y2) // 2)
            else:
                dones.append(((x1 + x2) // 2, (y1 + y2) // 2))
    if not title:
        return None
    below = [d for d in dones if 0 < d[1] - title[1] < 450]
    if below:
        return min(below, key=lambda d: d[1])
    shell("input", "swipe", str(title[0]), str(title[1]), str(title[0]), str(title[1] + 400), "400")  # mở rộng thông báo
    return None


def press_done():
    shell("cmd", "statusbar", "expand-notifications")
    time.sleep(1.5)
    spot = wait_until(shade_button, 20)
    if spot:
        shell("input", "tap", str(spot[0]), str(spot[1]))
        return
    say(f"    T không tìm được nút Done trong khay. Ông kéo thanh thông báo rồi bấm Done ở '{HABIT}', t chờ 2 phút.")


def wait_reminder(run, name):
    say("    Chờ chuông nhắc, Android có thể trễ vài phút...")
    start = time.monotonic()
    ok = wait_until(reminder_shown, 15 * 60, 5)
    return run.record(name, ok, "" if ok else f"Chờ {int(time.monotonic() - start) // 60} phút không có thông báo")


def add_reminder(run):
    """Bật nhắc 8:00 (giờ mặc định) cho habit."""
    run.tap(HABIT)
    run.tap("Edit")
    run.need("Reminder")
    nodes = phone.nodes()
    label = next(n["box"] for n in nodes if n["text"] == "Reminder")
    middle = (label[1] + label[3]) // 2
    row = next((n["box"] for n in nodes if "clickable" in n["flags"] and n["box"][1] <= middle <= n["box"][3]), None)
    if not row:
        raise StepFailed("Không thấy dòng Reminder để bật")
    phone.run("tap", [str(row[2] - (row[2] - row[0]) * 13 // 100), str((row[1] + row[3]) // 2)])
    if wait_until(lambda: on_screen("Turn on reminders"), 4):
        phone.run("tap", ["Turn on reminders"])
    run.need(r"0?8:00(\sAM)?")
    run.tap("Save changes")
    run.need("Streak now")
    phone.run("back", [])
    run.need("day streak")


# ---------- kịch bản. monday là một thứ Hai sắp tới để cả kịch bản nằm trong một tuần ----------

def day_name(day):
    return calendar.day_name[day.weekday()]


def header(day):
    return f"{calendar.day_abbr[day.weekday()]}, {calendar.month_abbr[day.month]} {day.day}"


def timezone(run, monday, _):
    tue, wed = monday + datetime.timedelta(1), monday + datetime.timedelta(2)
    set_clock(monday, "20:00", WEST)
    run.fresh()
    run.expect("Los Angeles: check-in tính cho thứ Hai", f"{day_name(monday)}, done")
    set_zone(EAST)
    run.expect("Sang Tokyo: app đang mở tự đổi sang thứ Ba", header(tue))
    run.expect("Sang Tokyo: check-in thứ Hai còn nguyên", f"{day_name(monday)}, done")
    run.expect("Sang Tokyo: streak vẫn là 1", "1-day streak")
    run.expect("Sang Tokyo: thứ Ba chưa làm", f"{day_name(tue)}, today, not done yet")
    run.shot("tokyo")
    set_clock(wed, "09:00")
    run.expect("Mất một ngày vì bay: thứ Ba được tha", f"{day_name(tue)}, saved by travel")
    run.expect("Bay không tốn freeze", "1 freeze")
    run.expect("Không báo mất streak", "1-day streak")
    run.check_in()
    run.expect("Check-in ở Tokyo: streak lên 2", "2-day streak")
    run.shot("sau-bay")
    set_zone(WEST)
    run.expect("Bay về Los Angeles: streak vẫn là 2", "2-day streak")
    run.expect("Bay về Los Angeles: vẫn còn 1 freeze", "1 freeze")


def freeze(run, monday, zone):
    tue, wed, sat = (monday + datetime.timedelta(n) for n in (1, 2, 5))
    set_clock(monday, "10:00", zone)
    run.fresh()
    set_clock(wed, "10:00")
    run.expect("Lỡ 1 ngày: banner freeze", "A freeze saved your 1-day streak")
    run.expect("Banner nói đúng ngày lỡ", f"You missed {day_name(tue)}. 0 freezes left.")
    run.expect("Chấm ngày lỡ là freeze", f"{day_name(tue)}, saved by a freeze")
    run.expect("Hết freeze", "0 freezes")
    run.expect("Streak còn nguyên", "1-day streak")
    run.shot("banner")
    run.check_in()
    run.expect("Check-in tiếp: streak lên 2", "2-day streak")
    run.tap(HABIT)
    run.need("Streak now")
    run.expect("Lịch tháng đánh dấu ngày freeze", ".*saved by a freeze")
    run.shot("lich")
    phone.run("back", [])
    run.need("day streak")
    set_clock(sat, "10:00")
    run.expect("Lỡ 2 ngày khi hết freeze: báo làm lại từ đầu", r"Fresh start\. Your best: 2 days")
    run.expect("Dòng habit nhắc kỷ lục", r"Best: 2 days")
    run.shot("mat-streak")
    run.check_in()
    run.expect("Bắt đầu lại từ 1", "1-day streak")


def midnight(run, monday, zone):
    tue = monday + datetime.timedelta(1)
    set_clock(monday, "23:50", zone)
    run.fresh()
    set_clock(monday, "23:59:30")
    run.expect("Trước nửa đêm vẫn là thứ Hai", header(monday), 10)
    run.expect("Qua nửa đêm: app đang mở tự sang ngày mới", header(tue), 90)
    run.expect("Ngày mới chưa làm", f"{day_name(tue)}, today, not done yet")
    run.expect("Streak vẫn giữ", "1-day streak")


def notification(run, monday, zone):
    tue, wed = monday + datetime.timedelta(1), monday + datetime.timedelta(2)
    set_clock(monday, "07:50", zone)
    run.fresh(check_in=False)
    add_reminder(run)
    phone.run("home", [])
    set_clock(monday, "07:59:20")
    if wait_reminder(run, "Có thông báo nhắc lúc 8:00 khi app đóng"):
        press_done()
        run.record("Bấm Done thì thông báo mất", wait_until(lambda: not reminder_shown(), 120))
        run.record("Bấm Done không mở app", phone.foreground() != phone.APP_ID)
        shell("cmd", "statusbar", "collapse")
        phone.launch()
        run.expect("Bấm Done thì habit được check", "1 of 1 done")
        phone.run("home", [])
        set_clock(monday, "18:00")
        set_clock(tue, "07:59:20")
        if wait_reminder(run, "Hôm sau vẫn nhắc"):
            set_clock(wed, "00:10")
            time.sleep(5)
            press_done()
            run.record("Done của thông báo hôm qua chỉ mở app", wait_until(lambda: phone.foreground() == phone.APP_ID, 120))
            shell("cmd", "statusbar", "collapse")
            run.expect("Done của hôm qua không check-in hôm nay", "0 of 1 done", 30)
            phone.run("home", [])


def alarm_set():
    return f"{phone.APP_ID}.REMIND" in shell("dumpsys", "alarm")


def reboot(run, monday, zone):
    set_clock(monday, "07:50", zone)
    run.fresh(check_in=False)
    add_reminder(run)
    phone.run("home", [])
    set_clock(monday, "07:54")
    run.record("Trước khi khởi động lại đã có lịch nhắc", wait_until(alarm_set, 20))
    say("    Khởi động lại điện thoại. MỞ KHÓA MÁY khi nó lên lại, đừng mở Habit Tracker.")
    phone.adb("reboot")
    time.sleep(20)
    if not wait_until(lambda: shell("getprop", "sys.boot_completed").strip() == "1", 300, 5):
        raise CannotTest("Máy khởi động quá lâu, hoặc chưa cho phép gỡ lỗi USB lại")
    if not wait_until(lambda: "RUNNING_UNLOCKED" in shell("dumpsys", "user"), 600, 5):
        raise CannotTest("Máy chưa được mở khóa sau khi khởi động lại")
    shell("svc", "power", "stayon", "usb")
    say("    Đã mở khóa. Chờ app đặt lại lịch, không mở app...")
    shown = wait_until(lambda: alarm_set() or reminder_shown(), 240, 5)
    if not run.record("Khởi động lại xong tự đặt lại lịch nhắc", shown,
                      "Không thấy lịch nhắc sau 4 phút. Kiểm tra trước: máy OPPO, realme, Xiaomi chặn 'Tự khởi chạy' thì app nào cũng bị vậy, "
                      "bật trong cài đặt của máy rồi thử lại. Bật rồi mà vẫn lỗi mới là lỗi của app."):
        return
    wait_reminder(run, "Sau khởi động lại vẫn có thông báo lúc 8:00")


SCENARIOS = {"timezone": (timezone, "Đổi múi giờ Los Angeles và Tokyo", 8), "freeze": (freeze, "Freeze và mất streak", 14),
             "midnight": (midnight, "App mở qua nửa đêm", 8), "notification": (notification, "Thông báo và nút Done", 15),
             "reboot": (reboot, "Khởi động lại máy", 15)}


def run_all(names, shots, today=None):
    """Trả về (kết quả từng phép thử, {kịch bản: lý do không thử được})."""
    today = today or datetime.date.today()
    monday = today + datetime.timedelta(7 - today.weekday())
    state, run, skipped = read_state(), Run(shots), {}
    try:
        shell("settings", "put", "global", "auto_time", "0")
        shell("settings", "put", "global", "auto_time_zone", "0")
        for name in names:
            scenario, title, _ = SCENARIOS[name]
            run.scenario = name
            say(f"\n  {title}")
            phone.adb("logcat", "-b", "crash", "-c")
            try:
                scenario(run, monday, state["zone"])
            except StepFailed as e:
                run.record("Đi hết kịch bản", False, str(e))
            except (CannotTest, phone.PhoneError, subprocess.TimeoutExpired) as e:
                skipped[name] = str(e)
                say(f"    KHÔNG THỬ ĐƯỢC: {e}")
            crash = phone.crash()
            if crash:
                run.record("App không văng", False, crash[-1500:])
    finally:
        say("\n  Trả lại giờ, múi giờ của máy và xóa dữ liệu thử...")
        try:
            restore(state)
            shell("pm", "clear", phone.APP_ID)
            drift = abs(device_epoch() - time.time())
            say("  Đã trả lại." if drift < 120 else "  CHƯA trả lại được giờ. Ông bật 'Đặt giờ tự động' trong cài đặt máy.")
        except Exception as e:  # máy bị rút dây: vẫn phải báo cho người dùng biết
            say(f"  CHƯA trả lại được giờ của máy ({e}). Ông bật 'Đặt giờ tự động' và 'Múi giờ tự động' trong cài đặt máy.")
    return run.results, skipped


if __name__ == "__main__":
    print("Chạy bằng: python harness/run.py clock")
    sys.exit(1)
