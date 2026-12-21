"""Records the demo video's scenes on a running Android emulator.

The app is filled with made-up songs, then driven through PC control the way Claude Code does it,
while the screen is recorded: one clip per scene, listed in scenes.json. demo_edit.py turns them
into the finished video. CI runs this (.github/workflows/demo.yml). Needs adb (rooted emulator),
ffmpeg and Pillow.

Usage: python tools/demo_video.py path/to/app.apk output-folder
"""
import json
import subprocess
import sys
import tempfile
import time
from contextlib import contextmanager
from pathlib import Path

from demo_content import (DOWNLOADS, LATE_NIGHT, LIBRARY, VOICE_MEMOS, WARM_UP, audio, cover,
                          library_index, song_pages)
from device import (MUSIC, PACKAGE, adb, install, locate, open_app, serve, shell, tap, tap_at,
                    wait_for)
from pc_client import PcControl

PRIVATE = f"/data/data/{PACKAGE}/files"
#: The stage cheers and closes this long after its last change.
CURTAIN = 20


def warm_up(link):
    """Downloads one song and throws it away: the first download is slow to start."""
    open_app()
    time.sleep(3)
    shell(f"am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT {link} "
          f"-n {PACKAGE}/.ui.MainActivity")
    wait_for("warm-up download", lambda: ".m4a" in shell(f"ls {MUSIC} 2>/dev/null"), 400)
    time.sleep(5)
    shell(f"am force-stop {PACKAGE}")
    shell(f"rm {MUSIC}/*")


def seed(folder):
    """Puts the library on the phone, with the covers of the songs still to be downloaded."""
    install_files = Path(folder, "seed")
    install_files.mkdir()
    shell(f"mkdir -p {MUSIC} {PRIVATE}/covers")
    for song in LIBRARY:
        audio(install_files / song.file, song.seconds)
        adb("push", str(install_files / song.file), f"{MUSIC}/{song.file}")
    for song in LIBRARY + DOWNLOADS:
        if song.colours:
            cover(song, install_files / song.cover_name)
            adb("push", str(install_files / song.cover_name), f"{PRIVATE}/covers/{song.cover_name}")
    (install_files / "library.json").write_text(library_index())
    adb("push", str(install_files / "library.json"), f"{PRIVATE}/library.json")
    owner = shell(f"stat -c %u /data/data/{PACKAGE}").strip()
    shell(f"chown -R {owner}:{owner} {PRIVATE}")
    shell(f"restorecon -R {PRIVATE}")


def tidy_status_bar():
    shell("settings put global sysui_demo_allowed 1")
    for command in ("enter", "clock -e hhmm 2241", "notifications -e visible false",
                    "battery -e level 86 -e plugged false", "network -e wifi show -e level 4"):
        shell(f"am broadcast -a com.android.systemui.demo -e command {command}")
    shell("settings put system show_touches 1")


class Recorder:
    def __init__(self, folder):
        self.folder = Path(folder)
        self.folder.mkdir(parents=True, exist_ok=True)
        self.scenes = []

    @contextmanager
    def scene(self, name, prompt=None, title=None):
        """Records the screen while the block runs. Yields a function that notes a moment's time."""
        remote = f"/sdcard/{name}.mp4"
        process = subprocess.Popen(["adb", "shell", "screenrecord", "--bit-rate", "16000000", remote])
        start = time.time()
        marks = {}
        time.sleep(1.5)
        yield lambda mark: marks.__setitem__(mark, time.time() - start)
        time.sleep(1)
        shell("pkill -2 screenrecord")
        process.wait(timeout=30)
        time.sleep(2)  # the file is finished after the process ends
        adb("pull", remote, str(self.folder / f"{name}.mp4"))
        self.scenes.append({"clip": f"{name}.mp4", "prompt": prompt, "title": title, "marks": marks})
        (self.folder / "scenes.json").write_text(json.dumps(self.scenes, indent=2))


def main(apk, out):
    folder = tempfile.mkdtemp()
    install(apk)
    base = serve(folder, bytes_per_second=250_000)
    warm_up(*song_pages(folder, base, [WARM_UP]))
    seed(folder)
    links = song_pages(folder, base, DOWNLOADS)
    open_app()
    time.sleep(4)
    pc = PcControl()
    call = pc.call
    tidy_status_bar()
    recorder = Recorder(out)

    def songs():
        return {song["title"]: song["song_id"] for song in json.loads(call("list_songs"))}

    def playlist(name, titles):
        made = json.loads(call("create_playlist", name=name))["playlist_id"]
        time.sleep(2)
        ids = songs()
        call("add_to_playlist", playlist_id=made, song_ids=[ids[title] for title in titles])
        return made

    time.sleep(8)  # the stage stays shut over someone who has just touched the app

    with recorder.scene("1-download", "Get me the new Juno Harbor track"):
        time.sleep(1)
        call("say", message="Downloading it for you")
        time.sleep(2.5)
        call("download", urls=links)
        wait_for("the download", lambda: all(
            song.file in songs().values() for song in DOWNLOADS), 180, every=1)
        time.sleep(2)
        call("say", message="Cleaning up its name")
        for song in DOWNLOADS:
            call("rename_song", song_id=song.file, title=song.title, artist=song.artist)
            time.sleep(1.5)
        time.sleep(CURTAIN)

    time.sleep(3)
    with recorder.scene("2-playlist", "Make me a late night playlist"):
        call("say", message="Picking the calm ones")
        time.sleep(2.5)
        playlist("Late night", LATE_NIGHT)
        time.sleep(CURTAIN)
        tap("Playlists")
        time.sleep(1)
        tap("Late night")
        time.sleep(3)

    shell("input keyevent KEYCODE_BACK")
    tap("Songs")
    time.sleep(8)

    with recorder.scene("3-delete", "Clear out those old voice memos"):
        call("say", message="I'll ask before deleting anything")
        time.sleep(2.5)
        memos = playlist("To delete", [song.title for song in VOICE_MEMOS])
        time.sleep(CURTAIN)
        call("delete_playlist", playlist_id=memos)
        button = locate("(?:Delete|DELETE)")
        time.sleep(3)
        tap_at(button)
        time.sleep(1.5)
        call("say", message="Gone. The rest is untouched.")
        time.sleep(CURTAIN)

    # The screen can't be read while a song plays, so find the buttons beforehand, paused.
    row = locate("Night Bus Home")
    tap_at(row)
    time.sleep(2)
    shell("input keyevent KEYCODE_MEDIA_PAUSE")
    time.sleep(2)
    bar = locate("Night Bus Home", last=True)
    tap_at(bar)
    effect = locate("Slowed \\+ reverb[^\"]*")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(2)
    with recorder.scene("4-effect", title="Then make it yours") as mark:
        tap_at(row)
        time.sleep(2)
        tap_at(bar)
        time.sleep(2.5)
        tap_at(effect)
        mark("slowed")
        time.sleep(6)


if __name__ == "__main__":
    main(*sys.argv[1:3])
