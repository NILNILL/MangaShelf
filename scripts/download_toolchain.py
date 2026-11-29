#!/usr/bin/env python3
"""Download the pieces of the Android SDK that this project needs.

Google's own CDN is very slow from this network, so the Tencent mirrors are used
by default.  Everything lands in <repo>/.toolchain so the build stays local.

    python scripts/download_toolchain.py
"""
from __future__ import annotations

import os
import shutil
import sys
import urllib.request
import zipfile

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TOOLCHAIN = os.path.join(REPO, ".toolchain")
SDK = os.path.join(TOOLCHAIN, "android-sdk")
GRADLE_DIR = os.path.join(TOOLCHAIN, "gradle-8.9")

SDK_MIRROR = "https://mirrors.cloud.tencent.com/AndroidSDK/"
GRADLE_MIRROR = "https://mirrors.cloud.tencent.com/gradle/"

# (archive, destination relative to the SDK root, marker file that proves it worked)
SDK_PACKAGES = [
    ("platform-tools_r37.0.3-win.zip", "platform-tools", "adb.exe"),
    ("platform-35_r02.zip", "platforms/android-35", "android.jar"),
    ("build-tools_r35_windows.zip", "build-tools/35.0.0", "aapt2.exe"),
]


def log(msg: str) -> None:
    print(msg, flush=True)


def download(url: str, dest: str) -> None:
    log(f"GET {url}")
    req = urllib.request.Request(url, headers={"User-Agent": "manga-setup/1.0"})
    with urllib.request.urlopen(req, timeout=120) as resp, open(dest, "wb") as fh:
        total = int(resp.headers.get("Content-Length") or 0)
        done = 0
        last_report = 0
        while True:
            chunk = resp.read(1 << 20)
            if not chunk:
                break
            fh.write(chunk)
            done += len(chunk)
            if total and done - last_report > 16 << 20:
                last_report = done
                log(f"  {done * 100 // total:3d}%  {done / 2**20:7.1f} / {total / 2**20:.1f} MiB")
    log(f"  saved {dest} ({os.path.getsize(dest) / 2**20:.1f} MiB)")


def extract(zip_path: str, dest: str) -> None:
    """Extract, stripping a single common top-level directory if there is one."""
    with zipfile.ZipFile(zip_path) as zf:
        names = [n for n in zf.namelist() if n.strip("/")]
        roots = {n.split("/")[0] for n in names}
        strip = None
        if len(roots) == 1 and all("/" in n for n in names):
            strip = roots.pop() + "/"
        for info in zf.infolist():
            name = info.filename
            if strip:
                if not name.startswith(strip):
                    continue
                name = name[len(strip):]
            if not name or name.endswith("/"):
                continue
            target = os.path.join(dest, name)
            os.makedirs(os.path.dirname(target), exist_ok=True)
            with zf.open(info) as src, open(target, "wb") as out:
                shutil.copyfileobj(src, out)


def ensure_sdk_package(archive: str, rel_dest: str, marker: str) -> None:
    dest = os.path.join(SDK, rel_dest)
    marker_path = os.path.join(dest, marker)
    if os.path.isfile(marker_path):
        log(f"ok: {rel_dest}")
        return
    os.makedirs(dest, exist_ok=True)
    zip_path = os.path.join(TOOLCHAIN, archive)
    if not os.path.isfile(zip_path):
        download(SDK_MIRROR + archive, zip_path)
    log(f"extracting {archive} -> {rel_dest}")
    extract(zip_path, dest)
    os.remove(zip_path)
    if not os.path.isfile(marker_path):
        raise RuntimeError(f"{marker} missing after extracting {archive}")


def ensure_gradle() -> None:
    if os.path.isfile(os.path.join(GRADLE_DIR, "bin", "gradle.bat")):
        log("ok: gradle-8.9")
        return
    zip_path = os.path.join(TOOLCHAIN, "gradle-8.9-bin.zip")
    if not os.path.isfile(zip_path):
        download(GRADLE_MIRROR + "gradle-8.9-bin.zip", zip_path)
    log("extracting gradle-8.9 ...")
    os.makedirs(GRADLE_DIR, exist_ok=True)
    extract(zip_path, GRADLE_DIR)
    os.remove(zip_path)
    log("ok: gradle-8.9")


def main() -> int:
    os.makedirs(TOOLCHAIN, exist_ok=True)
    for archive, rel_dest, marker in SDK_PACKAGES:
        ensure_sdk_package(archive, rel_dest, marker)
    ensure_gradle()
    log("DONE")
    return 0


if __name__ == "__main__":
    sys.exit(main())
