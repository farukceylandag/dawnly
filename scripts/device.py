#!/usr/bin/env python3
"""Work with the connected phone: install | open | today | notify | shot FILE | logs | stop."""
import os
import subprocess
import sys
from pathlib import Path

APP = "app.dawnly"
PANEL = f"{APP}/.ui.panel.PanelActivity"
ROOT = Path(__file__).resolve().parent.parent


def adb_path():
    home = os.environ.get("ANDROID_HOME")
    if not home and os.environ.get("LOCALAPPDATA"):
        home = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk")
    return os.path.join(home, "platform-tools", "adb") if home else "adb"


def adb(*args, **options):
    return subprocess.run([adb_path(), *args], **options)


def main():
    command = sys.argv[1] if len(sys.argv) > 1 else ""
    if command == "install":
        apk = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
        return adb("install", "-r", str(apk)).returncode
    if command == "open":
        return adb("shell", "am", "start", "-n", PANEL).returncode
    if command == "today":
        # The Today screen is not exported, so it is reached through the panel.
        return adb("shell", "am", "start", "--activity-clear-task", "-n", PANEL, "--ez", "today", "true").returncode
    if command == "notify":
        adb("shell", "cmd notification post -S bigtext -t 'Test' dawnly 'Your code is 482913'")
        message = "cmd notification post -S messaging --conversation 'Team' --message 'Ada:See you at 5' chat 'See you'"
        return adb("shell", message).returncode
    if command == "shot" and len(sys.argv) > 2:
        with open(sys.argv[2], "wb") as out:
            return adb("exec-out", "screencap", "-p", stdout=out).returncode
    if command == "logs":
        return adb("logcat", "-d", "-t", "200", "AndroidRuntime:E", "*:S").returncode
    if command == "stop":
        return adb("kill-server").returncode
    print(__doc__)
    return 1


sys.exit(main())
