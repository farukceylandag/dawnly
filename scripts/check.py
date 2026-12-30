#!/usr/bin/env python3
"""Run every check. `--quick` only checks Kotlin style, and only when Kotlin files changed."""
import json
import os
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def run(command):
    return subprocess.run(command, cwd=ROOT).returncode


def main():
    jbr = Path("C:/Program Files/Android/Android Studio/jbr")
    if "JAVA_HOME" not in os.environ and jbr.exists():
        os.environ["JAVA_HOME"] = str(jbr)
    gradlew = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    if "--quick" in sys.argv:
        # A hook gets JSON on stdin. Block a turn once, never in a loop.
        if not sys.stdin.isatty():
            try:
                if json.load(sys.stdin).get("stop_hook_active"):
                    return 0
            except ValueError:
                pass
        changed = subprocess.run(
            ["git", "status", "--porcelain", "-uall"], cwd=ROOT, capture_output=True, text=True
        ).stdout
        if ".kt" not in changed:
            return 0
        # Exit code 2 hands the failure back to assistants that run this as a hook.
        result = subprocess.run(
            [gradlew, "-q", "ktlintCheck", "checkSharedIsPure"], cwd=ROOT, capture_output=True, text=True
        )
        if not result.returncode:
            return 0
        sys.stderr.write(result.stdout + result.stderr)
        return 2
    return run([gradlew, "verify"]) or run([sys.executable, "scripts/agents.py", "--check"])


sys.exit(main())
