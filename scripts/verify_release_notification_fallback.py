#!/usr/bin/env python3
"""Check that a packaged APK contains KINTANA's dynamic notification fallback drawable.

Usage:
  python3 scripts/verify_release_notification_fallback.py app/build/outputs/apk/release/app-release.apk
  python3 scripts/verify_release_notification_fallback.py app-release.apk --aapt2 /path/to/aapt2
"""

from __future__ import annotations

import argparse
import os
from pathlib import Path
import re
import subprocess
import sys

RESOURCE_NAME = "ic_notification_default_disc"


def _version_key(path: Path) -> tuple[int, ...]:
    return tuple(int(part) for part in re.findall(r"\d+", path.parent.name))


def _find_aapt2(explicit: Path | None) -> Path:
    if explicit is not None:
        if not explicit.is_file():
            raise FileNotFoundError(f"aapt2 introuvable : {explicit}")
        return explicit

    sdk_roots = [os.environ.get("ANDROID_SDK_ROOT"), os.environ.get("ANDROID_HOME")]
    local_app_data = os.environ.get("LOCALAPPDATA")
    if local_app_data:
        sdk_roots.append(str(Path(local_app_data) / "Android" / "Sdk"))
    sdk_roots.append(str(Path.home() / "Android" / "Sdk"))

    candidates: list[Path] = []
    for root in filter(None, sdk_roots):
        build_tools = Path(root) / "build-tools"
        for folder in build_tools.iterdir() if build_tools.is_dir() else ():
            for name in ("aapt2", "aapt2.exe"):
                tool = folder / name
                if tool.is_file():
                    candidates.append(tool)
    if not candidates:
        raise FileNotFoundError(
            "aapt2 introuvable; définissez ANDROID_SDK_ROOT/ANDROID_HOME ou passez --aapt2"
        )
    return max(candidates, key=_version_key)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, help="APK release à vérifier")
    parser.add_argument("--aapt2", type=Path, help="chemin explicite vers aapt2/aapt2.exe")
    args = parser.parse_args()

    if not args.apk.is_file():
        print(f"FAIL: APK introuvable : {args.apk}", file=sys.stderr)
        return 2
    try:
        aapt2 = _find_aapt2(args.aapt2)
    except FileNotFoundError as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 2

    result = subprocess.run(
        [str(aapt2), "dump", "resources", str(args.apk)],
        capture_output=True,
        text=True,
        # aapt2 écrit en UTF-8; sans cela, Windows décode en cp1252 et échoue.
        encoding="utf-8",
        errors="replace",
        check=False,
    )
    if result.returncode != 0:
        print(result.stderr.strip() or "aapt2 dump resources a échoué", file=sys.stderr)
        return result.returncode or 2

    matches = [line.strip() for line in result.stdout.splitlines() if RESOURCE_NAME in line]
    if not matches:
        print(
            f"FAIL: {RESOURCE_NAME} est absent de la table de ressources de {args.apk}",
            file=sys.stderr,
        )
        return 1

    print(f"PASS: {RESOURCE_NAME} est présent dans {args.apk}")
    print(matches[0])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
