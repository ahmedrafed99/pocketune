"""The PC control part of smoke_test.py: talks to the app the way Claude Code does.

Not run by itself; smoke_test.py calls check() with its own screen helpers.
"""
import base64
import json
import re
import time
import urllib.request
from pathlib import Path


def check(adb, shell, tap, shot, wait_for, screen, package, song_files):
    tap("Menu")
    tap("PC control")
    tap("Let Claude manage my music")

    def saved():
        prefs = shell(f"cat /data/data/{package}/shared_prefs/state.xml")
        token = re.search(r'name="remoteToken">(\w+)<', prefs)
        port = re.search(r'name="remotePort" value="(\d+)"', prefs)
        return token and port and (token[1], port[1])

    # The token is made when first needed, which is when the setup info is copied.
    tap("Copy setup info")
    token, port = wait_for("PC control server", saved, 30)
    shot("13-pc-control")
    shell("input keyevent KEYCODE_BACK")
    local = adb("forward", "tcp:0", f"tcp:{port}").decode().strip()

    def request(method, **params):
        body = json.dumps({"jsonrpc": "2.0", "id": 1, "method": method, "params": params}).encode()
        headers = {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}
        url = f"http://127.0.0.1:{local}/mcp"
        with urllib.request.urlopen(urllib.request.Request(url, body, headers), timeout=60) as reply:
            return json.load(reply)["result"]

    def screenshot(name):
        item = request("tools/call", name="screenshot", arguments={})["content"][0]
        assert item["type"] == "image", item.get("text")
        data = base64.b64decode(item["data"])
        assert data.startswith(b"\xff\xd8"), "not a JPEG"
        Path("screenshots", f"{name}.jpg").write_bytes(data)

    def call(tool, **arguments):
        result = request("tools/call", name=tool, arguments=arguments)
        text = result["content"][0]["text"]
        assert not result["isError"], f"{tool}: {text}"
        return text

    assert request("initialize")["serverInfo"]["name"] == "pocketune"
    call("say", message="Tidying your songs")
    shot("14-claude-here")
    # The bubble fades after a few seconds; the note stays behind a tap on the creature.
    tap("Claude")
    wait_for("note in the list", lambda: 'text="Tidying your songs"' in screen(), 20)
    shot("14-notes")
    shell("input keyevent KEYCODE_BACK")
    songs = json.loads(call("list_songs"))
    assert len(songs) == song_files(), "list_songs doesn't match the files"
    call("tag_songs", song_ids=[songs[0]["song_id"]], genre="Test tone")
    assert json.loads(call("list_songs"))[0]["genre"] == "Test tone", "the tag was not saved"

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
