#!/usr/bin/env python3
"""Write videos.json for a folder of MP4 files, for the plugin's "My videos" list.

Usage (on the machine that serves the folder, e.g. a Raspberry Pi with Home Assistant):
    python3 make_video_list.py /path/to/homeassistant/config/www/christmas

Run it from cron to keep the list current, e.g. every 2 minutes:
    */2 * * * * python3 /home/pi/make_video_list.py /home/pi/homeassistant/config/www/christmas

Uses only the standard library. Entries use relative file names, so the list works
whatever address the folder is served from.
"""

import json
import os
import sys
import tempfile
from pathlib import Path


def title_from_name(name: str) -> str:
    """Turn a file name into a readable title.
    ~~~
    - drops the extension
    - replaces dashes and underscores with spaces
    - capitalises each word
    ~~~
    returns str: the title, e.g. "rooftops-snow-carols.mp4" -> "Rooftops Snow Carols"
    """
    stem = Path(name).stem.replace("-", " ").replace("_", " ")
    return " ".join(word.capitalize() for word in stem.split())


def build_list(folder: Path) -> list:
    """List the MP4 files in a folder as plugin entries.
    ~~~
    - finds *.mp4 files (case-insensitive), skipping hidden and partial files
    - sorts them by name
    - makes one {"title", "url"} entry per file
    ~~~
    returns list: the entries for videos.json
    """
    files = sorted(
        p for p in folder.iterdir()
        if p.is_file() and p.suffix.lower() == ".mp4" and not p.name.startswith(".")
    )
    return [{"title": title_from_name(p.name), "url": p.name} for p in files]


def write_if_changed(folder: Path, entries: list) -> bool:
    """Write videos.json atomically, only when its content changes.
    ~~~
    - renders the JSON
    - compares it with the existing file
    - writes to a temp file and renames it, so readers never see half a file
    ~~~
    returns bool: True when the file was (re)written
    """
    target = folder / "videos.json"
    text = json.dumps(entries, indent=2, ensure_ascii=False) + "\n"
    if target.exists() and target.read_text(encoding="utf-8") == text:
        return False
    fd, tmp = tempfile.mkstemp(dir=folder, prefix=".videos-", suffix=".json")
    with os.fdopen(fd, "w", encoding="utf-8") as handle:
        handle.write(text)
    os.chmod(tmp, 0o644)
    os.replace(tmp, target)
    return True


def main() -> int:
    """Build and write the list for the folder given on the command line.
    ~~~
    - checks the folder argument
    - builds the entries and writes videos.json if needed
    ~~~
    returns int: process exit code
    """
    if len(sys.argv) != 2 or not Path(sys.argv[1]).is_dir():
        print(__doc__, file=sys.stderr)
        return 2
    folder = Path(sys.argv[1])
    entries = build_list(folder)
    if write_if_changed(folder, entries):
        print(f"wrote {folder / 'videos.json'} with {len(entries)} videos")
    return 0


if __name__ == "__main__":
    sys.exit(main())
