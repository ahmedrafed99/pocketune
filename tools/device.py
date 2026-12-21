"""Driving the app on a connected Android emulator, shared by smoke_test.py and demo_video.py.

Not run by itself. Needs adb.
"""
import functools
import http.server
import os
import re
import subprocess
import sys
import threading
import time
from pathlib import Path

from emulator import platform_tools

# So adb is found where emulator.py installed it, if it isn't on the PATH already.
os.environ["PATH"] += os.pathsep + str(platform_tools())

PACKAGE = "app.pocketune"
MUSIC = f"/sdcard/Android/data/{PACKAGE}/files/music"
SHOTS = Path("screenshots")


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, check=True).stdout


def shell(command):
    return adb("shell", command).decode(errors="replace")


def wait_for(what, check, seconds, every=3):
    end = time.time() + seconds
    while time.time() < end:
        result = check()
        if result:
            return result
        time.sleep(every)
    shot("failure")
    print(shell("logcat -d -t 400"))
    sys.exit(f"FAILED: {what}")


def shot(name):
    SHOTS.mkdir(exist_ok=True)
    (SHOTS / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def screen():
    shell("uiautomator dump /sdcard/ui.xml")
    return shell("cat /sdcard/ui.xml")


def locate(pattern, last=False):
    """The middle of the first (or last) view whose text or description matches."""
    def find():
        nodes = re.findall(r"<node [^>]*>", screen())
        for node in reversed(nodes) if last else nodes:
            if re.search(rf'(text|content-desc)="{pattern}"', node):
                x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
                return (x1 + x2) // 2, (y1 + y2) // 2
    return wait_for(f"find {pattern!r} on screen", find, 60)


def tap_at(point):
    shell(f"input tap {point[0]} {point[1]}")


def tap(pattern, last=False):
    tap_at(locate(pattern, last))


def install(apk):
    """Installs the app with its permissions and waits for the emulator to be usable."""
    adb("wait-for-device")
    wait_for("emulator to start", lambda: shell("getprop sys.boot_completed").strip() == "1", 300)
    adb("root")
    adb("wait-for-device")
    adb("install", "-r", "-g", apk)
    shell(f"dumpsys deviceidle whitelist +{PACKAGE}")
    # A freshly booted emulator can take a while to get its network.
    wait_for("emulator network", lambda: shell("ping -c 1 -W 2 10.0.2.2 >/dev/null 2>&1; echo $?").strip() == "0", 120)


def open_app():
    shell(f"am start -W -n {PACKAGE}/.ui.MainActivity")


def serve(folder, bytes_per_second=None):
    """Serves a folder to the emulator (as 10.0.2.2), slowly if asked. Returns its base URL."""
    class Handler(http.server.SimpleHTTPRequestHandler):
        def copyfile(self, source, outputfile):
            if not bytes_per_second:
                return super().copyfile(source, outputfile)
            while chunk := source.read(bytes_per_second // 10):
                outputfile.write(chunk)
                time.sleep(0.1)

    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Handler, directory=folder))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return f"http://10.0.2.2:{server.server_address[1]}"
