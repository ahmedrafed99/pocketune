"""End-to-end test on a running Android emulator (CI runs it; also works locally).

Serves a generated video over HTTP, shares its link to the app, then checks that the
app saved audio only, plays it, and keeps playing from the home screen with the
screen off. Needs adb (rooted emulator) and ffmpeg.

Usage: python tools/smoke_test.py path/to/app.apk
"""
import re
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

import pc_control_check
from device import MUSIC, PACKAGE, adb, install, open_app, screen, serve, shell, shot, tap, wait_for


def is_playing():
    return re.search(r"state=PlaybackState \{state=(PLAYING\(3\)|3,)", shell("dumpsys media_session"))


def main(apk):
    folder = tempfile.mkdtemp()
    subprocess.run(
        ["ffmpeg", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc=size=320x240:rate=10",
         "-f", "lavfi", "-i", "sine=frequency=440", "-t", "180", "-c:v", "libx264",
         "-pix_fmt", "yuv420p", "-c:a", "aac", "-movflags", "+faststart", f"{folder}/testsong.mp4"],
        check=True,
    )
    url = f"{serve(folder)}/testsong.mp4"

    install(apk)
    open_app()
    time.sleep(3)
    shot("1-empty")

    shell(f"am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT {url} -n {PACKAGE}/.ui.MainActivity")
    wait_for("audio file saved", lambda: ".m4a" in shell(f"ls {MUSIC} 2>/dev/null"), 300)
    assert ".mp4" not in shell(f"ls {MUSIC}"), "the video was kept"
    time.sleep(3)
    shot("2-library")
    assert 'text="3:00"' in screen(), "the song's length is missing"

    tap("testsong")
    wait_for("playback started", is_playing, 30)
    time.sleep(2)
    shot("3-playing")
    shell("input keyevent KEYCODE_HOME")
    shell("input keyevent KEYCODE_SLEEP")
    time.sleep(20)
    wait_for("still playing with the screen off", is_playing, 10)
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")

    open_app()
    time.sleep(2)
    shell("input keyevent KEYCODE_MEDIA_PAUSE")  # a still screen can be inspected
    wait_for("headset pause button", lambda: not is_playing(), 10)
    tap("testsong", last=True)  # the bottom bar
    time.sleep(1)
    shot("4-player")

    tap("Slowed \\+ reverb[^\"]*")
    shell("input keyevent KEYCODE_MEDIA_PLAY")
    wait_for("slowed playback", lambda: "speed=0.85" in shell("dumpsys media_session"), 20)
    shot("5-effect")
    shell("input keyevent KEYCODE_MEDIA_PAUSE")
    tap("Effect options")
    shot("6-effect-options")
    shell("input swipe 6 560 6 80 300")
    tap(".*Trim song")
    time.sleep(1)
    tap("Set start to where.*")
    shot("7-trim")
    tap("Save as new song")
    wait_for("trimmed copy saved", lambda: "-cut" in shell(f"ls {MUSIC}"), 60)
    assert len(shell(f"ls {MUSIC}").split()) == 2, "expected the original and the copy"

    # A playlist with one song we have and one we don't: only the new one is downloaded.
    shutil.copy(f"{folder}/testsong.mp4", f"{folder}/othersong.mp4")
    base = url.rsplit("/", 1)[0]
    items = "".join(
        f'<item><title>{name}</title><enclosure url="{base}/{name}.mp4" type="video/mp4"/></item>'
        for name in ("testsong", "othersong")
    )
    Path(folder, "playlist.xml").write_text(f'<rss version="2.0"><channel><title>Road mix</title>{items}</channel></rss>')
    shell(f"am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT {base}/playlist.xml -n {PACKAGE}/.ui.MainActivity")
    wait_for("new playlist song saved", lambda: "othersong" in shell(f"ls {MUSIC}"), 120)
    time.sleep(5)
    assert len(shell(f"ls {MUSIC}").split()) == 3, "a song was downloaded twice"
    shot("8-playlist")
    tap("Sync playlists")
    time.sleep(20)
    assert len(shell(f"ls {MUSIC}").split()) == 3, "sync downloaded a song again"
    shot("9-synced")
    tap("Menu")
    time.sleep(1)
    assert 'text="Wi-Fi only"' in screen(), "the settings are missing"
    shot("10-settings")
    shell("input keyevent KEYCODE_BACK")
    tap("Playlists")
    time.sleep(1)
    assert 'text="Road mix"' in screen(), "the synced playlist is not listed"
    shot("11-playlists")
    tap("Road mix")
    time.sleep(1)
    shot("12-playlist-open")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)
    tap("Artists")
    time.sleep(1)
    shot("12b-artists")
    tap("Unknown artist")  # the test videos carry no artist
    time.sleep(1)
    assert 'text="testsong"' in screen(), "the artist's songs are not listed"
    shot("12c-artist-open")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)
    tap("Playlists")
    time.sleep(1)
    pc_control_check.check(lambda: len(shell(f"ls {MUSIC}").split()))
    print(f"APK size: {Path(apk).stat().st_size / 1e6:.1f} MB")
    print("PASSED: downloaded, kept audio only, played, kept playing in the background")


if __name__ == "__main__":
    main(sys.argv[1])
