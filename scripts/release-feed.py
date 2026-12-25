#!/usr/bin/env python3
"""Writes latest.json, what every installed DoghiPlayer asks for a newer version (core's UpdateFeed).

    scripts/release-feed.py 1.2.3 notes.txt DoghiPlayer.apk DoghiPlayer-arm64-v8a.apk ... > latest.json
"""

import hashlib
import json
import os
import re
import sys
from datetime import datetime, timezone

REPOSITORY = "https://github.com/MahmoudAlmasi/DoghiPlayer"
ABIS = ("armeabi-v7a", "arm64-v8a")


def version_code(version):
    """The build's own rule (releaseVersionCode in app/build.gradle.kts), for a release."""
    major, minor, patch = (int(n) for n in re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", version).groups())
    return major * 1_000_000 + minor * 10_000 + patch * 100 + 99


def key(name):
    return next((f"android-{abi}" for abi in ABIS if name.endswith(f"-{abi}.apk")), "android-universal")


def feed(version, changes, files):
    assets = {}
    for path in files:
        name = os.path.basename(path)
        with open(path, "rb") as f:
            digest = hashlib.sha256(f.read()).hexdigest()
        assets[key(name)] = {
            "url": f"{REPOSITORY}/releases/download/v{version}/{name}",
            "sha256": digest,
            "size": os.path.getsize(path),
        }
    if len(assets) != len(files):
        raise SystemExit(f"two files for one kind of device: {files}")
    return {
        "schema": 1,
        "version": version,
        "versionCode": version_code(version),
        "published": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "releaseUrl": f"{REPOSITORY}/releases/tag/v{version}",
        "notes": "\n".join(changes),
        "changes": changes,
        "assets": assets,
    }


def main():
    version, notes, *files = sys.argv[1:]
    with open(notes, encoding="utf-8") as f:
        changes = [line[2:].strip() for line in f if line.startswith("- ") and line[2:].strip()]
    json.dump(feed(version, changes, files), sys.stdout, ensure_ascii=False, indent=2)
    print()


if __name__ == "__main__":
    main()
