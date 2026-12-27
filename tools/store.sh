#!/bin/bash
# Makes the pictures of the store page in store/: tools/store.sh
# The wide picture and the screens are drawn by the game's own code (the previews StoreCover, Store1, … in app/src/debug/…/ui/Previews.kt); the icon is art/icon-1024.png.
set -e
cd "$(dirname "$0")/.."
raw="$(mktemp -d)"
bash tools/preview.sh "$raw" "StoreCover Store1 Store2 Store3 Store4 Store5"
python - "$(cygpath -w "$raw" 2>/dev/null || echo "$raw")" <<'END'
import sys
from pathlib import Path
from PIL import Image
raw = Path(sys.argv[1]); to = Path("store"); (to / "screenshots/ko").mkdir(parents=True, exist_ok=True)
drawn = {f.name.split("_")[0]: f for f in raw.rglob("*.png")}
def keep(name, size, path):
    im = Image.open(drawn[name]).convert("RGB"); assert im.size == size, (name, im.size); im.save(to / path, optimize=True); print(path, im.size)
keep("StoreCover", (1024, 500), "feature-ko.png")
for n in range(1, 6): keep(f"Store{n}", (1080, 1920), f"screenshots/ko/{n}.png")
# The icon: the drawing as it is, from edge to edge (the store only rounds the corners).
Image.open("art/icon-1024.png").convert("RGB").resize((512, 512), Image.LANCZOS).save(to / "icon-512.png", optimize=True); print("icon-512.png")
END
