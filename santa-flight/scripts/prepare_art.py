#!/usr/bin/env python3
"""Fetch and prepare CC0 3D-rendered Christmas cutouts for Santa Flight."""
from pathlib import Path
from urllib.request import Request, urlopen
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src/main/res/drawable-nodpi"
ROOT.mkdir(parents=True, exist_ok=True)

ASSETS = {
    "santa_side.png": "https://mint.gg/free-3d-models/png/santa-claus-character-side.png?v=2026-12-09",
    "santa_front.png": "https://mint.gg/free-3d-models/png/santa-claus-character-front.png?v=2026-12-09",
    "sleigh_side.png": "https://mint.gg/free-3d-models/png/wooden-santa-sleigh-side.png?v=2026-12-02",
    "reindeer_side.png": "https://mint.gg/free-3d-models/png/christmas-reindeer-side.png?v=2026-12-02",
}

for filename, url in ASSETS.items():
    request = Request(url, headers={"User-Agent": "SantaFlight-GameAssetBuilder/1.0"})
    with urlopen(request, timeout=60) as response:
        image = Image.open(response).convert("RGBA")
    alpha = image.getchannel("A")
    bounds = alpha.getbbox()
    if not bounds:
        raise RuntimeError(f"{filename} has no transparent cutout")
    image = image.crop(bounds)
    image.thumbnail((720, 720), Image.Resampling.LANCZOS)
    image.save(ROOT / filename, optimize=True)
    print(f"Prepared {filename}: {image.width}x{image.height}")
