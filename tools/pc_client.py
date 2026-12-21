"""Turns PC control on in the app and talks to it the way Claude Code does.

Not run by itself; used by pc_control_check.py and demo_video.py.
"""
import json
import re
import urllib.request

from device import PACKAGE, adb, shell, tap, wait_for


class PcControl:
    def __init__(self, on_shown=lambda: None):
        """Switches PC control on through the menu. [on_shown] is called with its screen open."""
        tap("Menu")
        tap("PC control")
        tap("Let Claude manage my music")
        # The token is made when first needed, which is when the setup info is copied.
        tap("Copy setup info")
        self.token, port = wait_for("PC control server", self._saved, 30)
        on_shown()
        shell("input keyevent KEYCODE_BACK")
        local = adb("forward", "tcp:0", f"tcp:{port}").decode().strip()
        self.url = f"http://127.0.0.1:{local}/mcp"

    @staticmethod
    def _saved():
        prefs = shell(f"cat /data/data/{PACKAGE}/shared_prefs/state.xml")
        token = re.search(r'name="remoteToken">(\w+)<', prefs)
        port = re.search(r'name="remotePort" value="(\d+)"', prefs)
        return token and port and (token[1], port[1])

    def request(self, method, **params):
        body = json.dumps({"jsonrpc": "2.0", "id": 1, "method": method, "params": params}).encode()
        headers = {"Authorization": f"Bearer {self.token}", "Content-Type": "application/json"}
        with urllib.request.urlopen(urllib.request.Request(self.url, body, headers), timeout=60) as reply:
            return json.load(reply)["result"]

    def call(self, tool, **arguments):
        result = self.request("tools/call", name=tool, arguments=arguments)
        text = result["content"][0]["text"]
        assert not result["isError"], f"{tool}: {text}"
        return text
