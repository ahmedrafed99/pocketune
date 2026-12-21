"""The PC control part of smoke_test.py: talks to the app the way Claude Code does.

Not run by itself; smoke_test.py calls check().
"""
import base64
import json
import time

from device import SHOTS, screen, shell, shot, tap, wait_for
from pc_client import PcControl


def check(song_files):
    pc = PcControl(on_shown=lambda: shot("13-pc-control"))
    call = pc.call

    def screenshot(name):
        item = pc.request("tools/call", name="screenshot", arguments={})["content"][0]
        assert item["type"] == "image", item.get("text")
        data = base64.b64decode(item["data"])
        assert data.startswith(b"\xff\xd8"), "not a JPEG"
        (SHOTS / f"{name}.jpg").write_bytes(data)

    assert pc.request("initialize")["serverInfo"]["name"] == "pocketune"
    call("say", message="Tidying your songs")
    shot("14-claude-here")
    # The bubble fades after a few seconds; the note stays behind a tap on the creature.
    tap("Claude")
    wait_for("note in the list", lambda: 'text="Tidying your songs"' in screen(), 20)
    shot("14-notes")
    shell("input keyevent KEYCODE_BACK")
    songs = json.loads(call("list_songs"))
    assert len(songs) == song_files(), "list_songs doesn't match the files"

    # The stage doesn't open over someone who has just been using the app.
    time.sleep(8)
    playlist = json.loads(call("create_playlist", name="To delete"))["playlist_id"]
    call("add_to_playlist", playlist_id=playlist, song_ids=[songs[0]["song_id"]])
    wait_for("Claude acting it out", lambda: 'content-desc="Claude at work"' in screen(), 20)
    time.sleep(1)
    shot("16-stage")
    screenshot("16-stage-from-claude")
    time.sleep(2)
    shot("17-stage-later")
    tap("Claude at work")
    asked = json.loads(call("delete_playlist", playlist_id=playlist))["confirmation_id"]
    assert song_files() == len(songs), "deleted without asking"
    wait_for("confirmation on screen", lambda: "from your phone?" in screen(), 20)
    shot("15-confirm")
    screenshot("15-confirm-from-claude")
    tap("(?:Delete|DELETE)")
    wait_for("song deleted", lambda: song_files() == len(songs) - 1, 20)
    assert call("confirmation_status", confirmation_id=asked) == "approved and done"
