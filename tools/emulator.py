"""A local Android emulator on Windows, drawn by the PC's graphics card.

`setup` downloads a JDK and the Android SDK (several GB, accepting Google's SDK licences) and makes
the virtual phone. `start` runs it until it is closed (`adb emu kill`).

Usage: python tools/emulator.py setup
       python tools/emulator.py start
"""
import os
import re
import shutil
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path

SDK = Path(os.environ.get("ANDROID_HOME") or Path(os.environ.get("LOCALAPPDATA", Path.home()), "Android", "Sdk"))
AVD = "pocketune"
IMAGE = "system-images;android-34;default;x86_64"  # no Google Play, so adb root works
REPOSITORY = "https://dl.google.com/android/repository/"
JDK = "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse"


def platform_tools():
    return SDK / "platform-tools"


def _unzip(url, folder):
    folder.mkdir(parents=True, exist_ok=True)
    archive = folder / "download.zip"
    print(f"Downloading {url}", flush=True)
    # The JDK's server refuses Python's default client name.
    request = urllib.request.Request(url, headers={"User-Agent": "emulator-setup"})
    with urllib.request.urlopen(request) as reply, archive.open("wb") as file:
        shutil.copyfileobj(reply, file)
    with zipfile.ZipFile(archive) as packed:
        packed.extractall(folder)
    archive.unlink()


def _java_home():
    found = list((SDK / "jdk").glob("*/bin/java.exe"))
    if not found:
        _unzip(JDK, SDK / "jdk")
        found = list((SDK / "jdk").glob("*/bin/java.exe"))
    return found[0].parent.parent


def _tool(name, *args, answers=None):
    env = dict(os.environ, JAVA_HOME=str(_java_home()), ANDROID_HOME=str(SDK))
    path = SDK / "cmdline-tools" / "latest" / "bin" / f"{name}.bat"
    # Quoted, or the batch file splits package names at their semicolons.
    command = " ".join(f'"{part}"' for part in (path, *args))
    subprocess.run(command, shell=True, input=answers, text=True, env=env, check=True)


def setup():
    latest = SDK / "cmdline-tools" / "latest"
    if not latest.exists():
        with urllib.request.urlopen(REPOSITORY + "repository2-3.xml") as reply:
            listing = reply.read().decode()
        newest = max(re.findall(r"commandlinetools-win-(\d+)_latest\.zip", listing), key=int)
        _unzip(f"{REPOSITORY}commandlinetools-win-{newest}_latest.zip", SDK / "cmdline-tools")
        (SDK / "cmdline-tools" / "cmdline-tools").rename(latest)
    _tool("sdkmanager", "--licenses", answers="y\n" * 20)
    _tool("sdkmanager", "platform-tools", "emulator", IMAGE)
    _tool("avdmanager", "create", "avd", "--force", "-n", AVD, "-k", IMAGE, "-d", "pixel_6", answers="no\n")
    subprocess.run([str(SDK / "emulator" / "emulator.exe"), "-accel-check"])


def start():
    subprocess.run([
        str(SDK / "emulator" / "emulator.exe"), "-avd", AVD, "-gpu", "host", "-cores", "6",
        "-memory", "4096", "-no-window", "-no-audio", "-no-boot-anim", "-no-snapshot",
    ], env=dict(os.environ, ANDROID_HOME=str(SDK)))


if __name__ == "__main__":
    {"setup": setup, "start": start}[sys.argv[1]]()
