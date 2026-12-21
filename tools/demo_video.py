"""Records the demo video's scenes on a running Android emulator.

The app is filled with made-up songs, then driven through PC control the way Claude Code does it,
while the emulator records its screen: one clip per scene, listed in scenes.json with the stretches
worth keeping. demo_edit.py turns them into the finished video. Needs a running emulator
(emulator.py), ffmpeg, Pillow, and the x86_64 APK (.github/workflows/demo.yml builds it).

Usage: python tools/demo_video.py path/to/app.apk output-folder
"""
import json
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
                    "battery -e level 86 -e plugged false", "network -e wifi show -e level 4 -e fully true"):
        shell(f"am broadcast -a com.android.systemui.demo -e command {command}")
    shell("settings put system show_touches 1")
    shell("settings put global heads_up_notifications_enabled 0")


class Recorder:
    def __init__(self, folder):
        self.folder = Path(folder).resolve()
        self.folder.mkdir(parents=True, exist_ok=True)
        self.scenes = []

    @contextmanager
    def scene(self, name, prompt=None, title=None):
        """Records the screen while the block runs. Yields the [Take] to say what to keep."""
        clip = self.folder / f"{name}.webm"
        adb("emu", "screenrecord", "start", "--fps", "60", "--bit-rate", "16000000", clip.as_posix())
        take = Take()
        time.sleep(1)
        yield take
        time.sleep(0.5)
        adb("emu", "screenrecord", "stop")
        size = -1
        while not clip.exists() or size != clip.stat().st_size:  # still being written
            size = clip.stat().st_size if clip.exists() else -1
            time.sleep(2)
        self.scenes.append({"clip": clip.name, "prompt": prompt, "title": title,
                            "keep": take.keep, "marks": take.marks})
        (self.folder / "scenes.json").write_text(json.dumps(self.scenes, indent=2))


class Take:
    """Times within a recording: the stretches to keep, and single moments."""

    def __init__(self):
        self.start = time.time()
        self.keep = []
        self.marks = {}

    def now(self):
        return time.time() - self.start

    def mark(self, name):
        self.marks[name] = self.now()

    @contextmanager
    def keeping(self, lead=0.0):
        """Keeps what happens in the block, and [lead] seconds before it."""
        first = self.now() - lead
        yield
        self.keep.append([first, self.now()])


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
        ids = songs()
        call("add_to_playlist", playlist_id=made, song_ids=[ids[title] for title in titles])
        return made

    time.sleep(8)  # the stage stays shut over someone who has just touched the app

    with recorder.scene("1-download", "Get me the new Juno Harbor track") as take:
        with take.keeping(lead=0.3):
            call("download", urls=links)
            time.sleep(2)
        wait_for("the download", lambda: all(
            song.file in songs().values() for song in DOWNLOADS), 180, every=0.3)
        with take.keeping(lead=0.8):
            time.sleep(0.5)
            for song in DOWNLOADS:
                call("rename_song", song_id=song.file, title=song.title, artist=song.artist)
            time.sleep(2.5)

    time.sleep(CURTAIN)
    with recorder.scene("2-playlist", "Make a late night playlist") as take:
        with take.keeping():
            playlist("Late night", LATE_NIGHT)
            time.sleep(5.5)

    time.sleep(CURTAIN)
    memos = playlist("To delete", [song.title for song in VOICE_MEMOS])
    time.sleep(CURTAIN)
    with recorder.scene("3-delete", "Delete those voice memos") as take:
        with take.keeping():
            call("delete_playlist", playlist_id=memos)
            time.sleep(1)
        button = locate("(?:Delete|DELETE)")
        with take.keeping(lead=1):
            tap_at(button)  # ends here: the stage then flashes an empty "Playlist" folder

    time.sleep(CURTAIN)
    # The screen can't be read while a song plays, so find the buttons beforehand, paused.
    tap("Night Bus Home")
    time.sleep(2)
    shell("input keyevent KEYCODE_MEDIA_PAUSE")
    time.sleep(2)
    bar = locate("Night Bus Home", last=True)
    tap_at(bar)
    effect = locate("Slowed \\+ reverb[^\"]*")
    shell("input keyevent KEYCODE_BACK")
    shell("input keyevent KEYCODE_MEDIA_PLAY")
    time.sleep(3)
    with recorder.scene("4-effect", title="Slowed + reverb, one tap") as take:
        with take.keeping():
            time.sleep(0.5)
            tap_at(bar)
            time.sleep(1.5)
            tap_at(effect)
            take.mark("slowed")
            time.sleep(2.5)


if __name__ == "__main__":
    main(*sys.argv[1:3])
