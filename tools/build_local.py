"""Builds the app on this computer, fetching Gradle on first use.

Needs the Android SDK (ANDROID_HOME, or its usual place on Windows) and a JDK (JAVA_HOME, or <SDK>/jdk).

Usage: python tools/build_local.py [gradle arguments]   (default: assembleRelease -Pabi=x86_64)
"""
import os
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path

GRADLE = "8.10.2"  # the version in .github/workflows/release.yml
ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / ".claude" / "tmp" / "gradle"


def gradle():
    home = CACHE / f"gradle-{GRADLE}"
    if not home.exists():
        CACHE.mkdir(parents=True, exist_ok=True)
        archive = CACHE / f"gradle-{GRADLE}-bin.zip"
        urllib.request.urlretrieve(f"https://services.gradle.org/distributions/{archive.name}", archive)
        zipfile.ZipFile(archive).extractall(CACHE)
    launcher = home / "bin" / ("gradle.bat" if os.name == "nt" else "gradle")
    launcher.chmod(0o755)
    return launcher


def sdk():
    return Path(os.environ.get("ANDROID_HOME") or Path.home() / "AppData/Local/Android/Sdk")


def main(args):
    env = dict(os.environ)
    env["ANDROID_HOME"] = str(sdk())
    if "JAVA_HOME" not in env:
        java = "java.exe" if os.name == "nt" else "java"
        found = next((path for path in (sdk() / "jdk").rglob(java) if path.parent.name == "bin"), None)
        if found:
            env["JAVA_HOME"] = str(found.parent.parent)
    return subprocess.run([str(gradle()), *(args or ["assembleRelease", "-Pabi=x86_64"])], cwd=ROOT, env=env).returncode


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
