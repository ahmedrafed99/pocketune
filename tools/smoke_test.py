"""End-to-end test on a running Android emulator (CI runs it; also works locally).

Serves a generated video over HTTP, shares its link to the app, then checks that the
app saved audio only, plays it, and keeps playing from the home screen with the
screen off. Needs adb (rooted emulator) and ffmpeg.

Usage: python tools/smoke_test.py path/to/app.apk
"""
import functools
import http.server
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path

import pc_control_check

PACKAGE = "app.pocketune"
MUSIC = f"/sdcard/Android/data/{PACKAGE}/files/music"
SHOTS = Path("screenshots")


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, check=True).stdout


def shell(command):
    return adb("shell", command).decode(errors="replace")


def wait_for(what, check, seconds):
    end = time.time() + seconds
    while time.time() < end:
        result = check()
        if result:
            return result
        time.sleep(3)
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


def tap(pattern, last=False):
    x, y = locate(pattern, last)
    shell(f"input tap {x} {y}")


def hold(pattern):
    x, y = locate(pattern)
    shell(f"input swipe {x} {y} {x} {y} 900")


def is_playing():
    return re.search(r"state=PlaybackState \{state=(PLAYING\(3\)|3,)", shell("dumpsys media_session"))


def pause():
    """A still screen can be inspected."""
    shell("input keyevent KEYCODE_MEDIA_PAUSE")
    wait_for("headset pause button", lambda: not is_playing(), 10)


def edit_song(pattern):
    """Opens a song's page from the list, then its edit sheet."""
    tap(pattern)
    wait_for("playback started", is_playing, 30)
    pause()
    tap("Edit song")
    time.sleep(1)


def serve(folder):
    handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=folder)
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return server.server_address[1]


def clip_and_import(url, folder):
    """The + sheet: part of a video we already have, then a file from the phone."""
    def files():
        return shell(f"ls {MUSIC}").split()

    shell(f"am force-stop {PACKAGE}")
    shell(f"am start -W -n {PACKAGE}/.ui.MainActivity")
    tap("Songs")
    before = len(files())
    tap("Add a song")
    for field, value in (("https://…", url), ("From \\(start\\)", "0:30"), ("To \\(end\\)", "1:15")):
        tap(field)
        shell(f"input text '{value}'")
        time.sleep(1)
    shot("18-clip")
    tap("Download")
    wait_for("clip saved", lambda: len(files()) == before + 1, 120)
    wait_for("clip's own length", lambda: 'text="0:45"' in screen(), 30)
    shot("19-clipped")

    # Preview before downloading: set the end by ear, then take that part.
    tap("Add a song")
    tap("https://…")
    shell(f"input text '{url}'")
    time.sleep(1)
    tap("Preview and choose the part")
    wait_for("preview loaded", lambda: 'text="End 3:00"' in screen(), 90)
    tap("\\+10s")
    tap("End here")
    wait_for("end set from the player", lambda: 'text="End 3:00"' not in screen(), 10)
    tap("\\+1s", last=True)  # the end's, which plays its last seconds
    tap("▶ Play my part")
    time.sleep(2)
    shot("19b-preview")
    length = re.search(r'text="Download (\d+:\d\d) of it"', screen())[1]
    tap("Download .* of it")
    wait_for("previewed part saved", lambda: len(files()) == before + 2, 120)
    wait_for("its length matches the preview", lambda: f'text="{length}"' in screen(), 30)

    subprocess.run(
        ["ffmpeg", "-loglevel", "error", "-f", "lavfi", "-i", "sine=frequency=880", "-t", "20",
         "-metadata", "title=Imported tune", "-metadata", "artist=Zed", "-c:a", "aac", f"{folder}/importme.m4a"],
        check=True,
    )
    adb("push", f"{folder}/importme.m4a", "/sdcard/Download/importme.m4a")
    for attempt in ("first", "again"):
        tap("Add a song")
        tap("Import files from this phone")
        tap("Show roots")  # "Recent" may not have indexed the new file yet
        tap("Downloads", last=True)
        tap("importme(\\.m4a)?")
        wait_for(f"imported file listed ({attempt})", lambda: 'text="Imported tune"' in screen(), 30)
        time.sleep(3)
        assert len(files()) == before + 3, f"expected one imported song ({attempt}): {files()}"
    shot("20-imported")


def main(apk):
    folder = tempfile.mkdtemp()
    subprocess.run(
        ["ffmpeg", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc=size=320x240:rate=10",
         "-f", "lavfi", "-i", "sine=frequency=440", "-t", "180", "-c:v", "libx264",
         "-pix_fmt", "yuv420p", "-c:a", "aac", "-movflags", "+faststart", f"{folder}/testsong.mp4"],
        check=True,
    )
    url = f"http://10.0.2.2:{serve(folder)}/testsong.mp4"

    adb("root")
    adb("wait-for-device")
    adb("install", "-r", "-g", apk)
    shell(f"dumpsys deviceidle whitelist +{PACKAGE}")
    # A freshly booted emulator can take a while to get its network.
    wait_for("emulator network", lambda: shell("ping -c 1 -W 2 10.0.2.2 >/dev/null 2>&1; echo $?").strip() == "0", 120)
    shell(f"am start -W -n {PACKAGE}/.ui.MainActivity")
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

    shell(f"am start -W -n {PACKAGE}/.ui.MainActivity")
    time.sleep(2)
    pause()
    time.sleep(1)
    assert 'content-desc="Edit song"' in screen(), "tapping the song didn't open its page"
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
    hold("testsong")
    time.sleep(1)
    shot("10b-song-tooltip")
    assert 'content-desc="Delete song"' in screen(), "the song's tooltip didn't open"
    tap("Rename song")
    time.sleep(1)
    assert 'text="testsong"' in screen(), "the pencil didn't offer the name"
    shot("10c-rename-song")
    tap("(?:Cancel|CANCEL)")
    time.sleep(1)
    hold("testsong")
    tap("Move song")
    tap("Road mix")
    time.sleep(1)
    shot("10d-song-ticked")
    tap("Road mix")

    # More playlists than the tooltip shows at once, so it scrolls.
    for name in ("Gym", "Sleep", "Study", "Calm", "Piano"):
        tap("New playlist")
        tap("Name, such as Night drive")
        shell(f"input text {name}")
        tap("(?:Save|SAVE)")
        time.sleep(2)
    shot("10e-many-playlists")
    assert 'text="Road mix"' not in screen(), "the tooltip grew instead of scrolling"
    x, y = locate("Sleep")
    shell(f"input swipe {x} {y} {x} {y - 200} 400")
    time.sleep(1)
    shot("10f-scrolled")
    assert 'text="Road mix"' in screen(), "the tooltip's playlists didn't scroll"
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)
    assert 'content-desc="Delete song"' not in screen(), "back didn't close the tooltip"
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

    # Name one song's artist, then add another from the artist's page.
    tap("Unknown artist")
    edit_song("testsong")
    assert 'text="Artist"' in screen() and 'text="Genre"' in screen(), "the song's details are missing"
    shot("12c-edit-song")
    tap("Artist")
    tap("New artist")
    tap("Artist name")
    shell("input text Zed")
    tap("(?:Save|SAVE)")
    time.sleep(2)
    for _ in range(3):  # the move sheet, the edit sheet, the song's page
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
    shell("input keyevent KEYCODE_BACK")  # Unknown artist
    time.sleep(1)
    tap("Zed")
    tap("Add songs to this artist")
    time.sleep(1)
    tap("othersong")
    time.sleep(1)
    assert 'text="✓"' in screen(), "the added song was not ticked"
    shot("12d-add-to-artist")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)
    assert 'text="2 songs' in screen(), "the song was not added to the artist"
    shot("12e-artist-added")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)

    # With an artist to choose, the next song picks it from a list.
    tap("Unknown artist")
    edit_song("testsong \\(trimmed\\)")
    tap("Artist")
    time.sleep(1)
    assert 'text="New artist"' in screen(), "the artists were not offered"
    shot("12f-pick-artist")
    tap("Zed", last=True)
    time.sleep(1)
    assert 'text="✓"' in screen(), "the picked artist was not saved"
    for _ in range(3):  # the move sheet, the edit sheet, the song's page; the emptied artist is already closed
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)

    tap("Playlists")
    time.sleep(1)
    pc_control_check.check(adb, shell, tap, shot, wait_for, screen, PACKAGE, lambda: len(shell(f"ls {MUSIC}").split()))
    clip_and_import(url, folder)
    print(f"APK size:{Path(apk).stat().st_size / 1e6:.1f} MB")
    print("PASSED: downloaded, kept audio only, played, kept playing in the background")


if __name__ == "__main__":
    main(sys.argv[1])
