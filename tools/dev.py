"""Builds the "Pocketune Dev" app, installs it on your phone over Wi-Fi and opens it.

The phone's address and pairing code are read from .env at the repository root.

Usage: python tools/dev.py
"""
import json
import socket
import subprocess
import sys

import build_local

OUTPUT = build_local.ROOT / "app" / "build" / "outputs" / "apk" / "debug"


def settings():
    path = build_local.ROOT / ".env"
    lines = path.read_text(encoding="utf-8-sig").splitlines() if path.exists() else []
    pairs = (line.split("=", 1) for line in lines if "=" in line and not line.lstrip().startswith("#"))
    return {key.strip(): value.strip() for key, value in pairs}


def adb(*args):
    program = build_local.sdk() / "platform-tools" / "adb"
    result = subprocess.run([str(program), *args], capture_output=True, text=True)
    return result.returncode, (result.stdout + result.stderr).strip()


def phones():
    lines = adb("devices")[1].splitlines()[1:]
    return [line.split()[0] for line in lines if line.endswith("\tdevice") and not line.startswith("emulator-")]


def announced():
    """Addresses of the phones announcing Wireless debugging on this network (mDNS)."""
    lines = adb("mdns", "services")[1].splitlines()
    return [line.split()[-1] for line in lines if "_adb-tls-connect" in line]


def pairing_problem(address, code):
    """Why pairing can't work, in words adb doesn't give, or None."""
    host, _, port = address.rpartition(":")
    if not host or not port.isdigit():
        return "PAIR_ADDRESS in .env must look like 192.168.1.20:41235, with the port."
    if not (code.isdigit() and len(code) == 6):
        return "PAIR_CODE in .env must be the 6 digits."
    try:
        socket.create_connection((host, int(port)), timeout=5).close()
    except OSError as error:
        return f"Can't reach PAIR_ADDRESS from this PC ({error}). Same Wi-Fi? Popup still open, same port?"
    return None


def reach(address):
    """Connects to the phone at this address, or one announced on the network, and lists those connected."""
    for target in [address] if address else [] if phones() else announced():
        print(adb("connect", target)[1])
    return phones()


def connect(env):
    """The serial of the phone to install on, pairing and connecting first if needed."""
    address = env.get("PHONE_ADDRESS")
    if address in phones():
        return address
    found = reach(address)
    if not found and env.get("PAIR_ADDRESS") and env.get("PAIR_CODE"):
        problem = pairing_problem(env["PAIR_ADDRESS"], env["PAIR_CODE"])
        print(problem or adb("pair", env["PAIR_ADDRESS"], env["PAIR_CODE"])[1])
        found = reach(address)
    if address in found:
        return address
    if len(found) == 1:
        return found[0]
    sys.exit("No single phone found. Check Wireless debugging is on, or set PHONE_ADDRESS in .env.")


def main():
    phone = connect(settings())
    if build_local.main(["assembleDebug"]):
        sys.exit("The build failed.")
    metadata = json.loads((OUTPUT / "output-metadata.json").read_text(encoding="utf-8"))
    apk = OUTPUT / metadata["elements"][0]["outputFile"]
    for command in (
        ["install", "-r", str(apk)],
        ["shell", "monkey", "-p", metadata["applicationId"], "-c", "android.intent.category.LAUNCHER", "1"],
    ):
        code, output = adb("-s", phone, *command)
        if code:
            sys.exit(output)
    print("Installed and opened on the phone.")


if __name__ == "__main__":
    main()
