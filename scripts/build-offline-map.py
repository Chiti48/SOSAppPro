"""Render the checked-in OSM extract, never download OSM tiles. Requires Pillow.

Run: python scripts/build-offline-map.py
Source: OSM API bbox 100.715,14.025,100.740,14.048, retrieved 2026-10-22.
Data (including the derived extract): ODbL 1.0, OpenStreetMap contributors.
"""
import io
import json
import math
import sqlite3
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
BOUNDS = [100.715, 14.025, 100.740, 14.048]
SOURCE = ROOT / "docs/offline-map/rmutt-source.json"
OUTPUT = ROOT / "app/src/main/assets/offline-map/rmutt.mbtiles"


def xy(lon, lat, z):
    scale = 256 * 2**z
    return ((lon + 180) / 360 * scale,
            (1 - math.asinh(math.tan(math.radians(lat))) / math.pi) / 2 * scale)


def build():
    ways = json.loads(SOURCE.read_text(encoding="utf-8"))
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    # This script owns this exact generated output only.
    OUTPUT.unlink(missing_ok=True)
    db = sqlite3.connect(OUTPUT)
    db.executescript("CREATE TABLE metadata(name TEXT PRIMARY KEY,value TEXT);"
                     "CREATE TABLE tiles(zoom_level INTEGER,tile_column INTEGER,tile_row INTEGER,tile_data BLOB,"
                     "PRIMARY KEY(zoom_level,tile_column,tile_row));")
    metadata = {"name": "มทร.ธัญบุรีและบริเวณใกล้เคียง", "format": "png", "type": "baselayer",
                "version": "1", "scheme": "tms", "minzoom": "12", "maxzoom": "17",
                "bounds": ",".join(map(str, BOUNDS)), "center": "100.72635,14.03556,16",
                "description": "OSM extract 2026-10-22. Simplified campus map, not a routing database.",
                "attribution": "© OpenStreetMap contributors • ODbL 1.0 • ข้อมูล 22/10/2026"}
    db.executemany("INSERT INTO metadata VALUES(?,?)", metadata.items())
    font_path = Path("C:/Windows/Fonts/tahoma.ttf")
    if not font_path.exists():
        raise RuntimeError("Set font_path to a Thai-capable font installed on your machine")
    for z in range(12, 18):
        left, top = xy(BOUNDS[0], BOUNDS[3], z)
        right, bottom = xy(BOUNDS[2], BOUNDS[1], z)
        tx, ty = int(left // 256), int(top // 256)
        ex, ey = int(right // 256), int(bottom // 256)
        ox, oy = tx * 256, ty * 256
        image = Image.new("RGB", ((ex-tx+1)*256, (ey-ty+1)*256), "#f5f0ea")
        draw = ImageDraw.Draw(image)
        shapes = [(w["tags"], [(xy(lon, lat, z)[0]-ox, xy(lon, lat, z)[1]-oy) for lon, lat in w["geometry"]]) for w in ways]
        for tags, points in shapes:
            if len(points) < 3 or points[0] != points[-1]:
                continue
            color = None
            if tags.get("amenity") == "university": color = "#ede9dd"
            if tags.get("landuse") in ("grass", "forest", "meadow") or tags.get("leisure") in ("park", "garden", "pitch"): color = "#d5e5c5"
            if tags.get("natural") == "water" or tags.get("water"): color = "#afd4e3"
            if color: draw.polygon(points, fill=color)
        if z >= 15:
            for tags, points in shapes:
                if tags.get("building") and len(points) >= 3:
                    draw.polygon(points, fill="#d6c8bd", outline="#baaa9c")
        for tags, points in shapes:
            if tags.get("waterway") and len(points) > 1:
                draw.line(points, fill="#afd4e3", width=max(2, round(2**(z-14))), joint="curve")
        for outline in (True, False):
            for tags, points in shapes:
                road = tags.get("highway")
                if not road or len(points) < 2: continue
                small = road in ("footway", "path", "steps", "cycleway", "pedestrian")
                major = road in ("primary", "secondary", "trunk", "motorway", "primary_link", "trunk_link")
                width = max(1, round((3 if major else 1.5 if not small else .55)*2**(z-14)))
                if outline:
                    draw.line(points, fill="#b9b1a5", width=width+2, joint="curve")
                else:
                    draw.line(points, fill="#f6d38b" if major else "#ffffff" if not small else "#ead7c0", width=width, joint="curve")
        # Label placement uses the whole region so adjacent tile edges remain consistent.
        font = ImageFont.truetype(str(font_path), 13 if z < 16 else 15)
        occupied = []
        for tags, points in sorted(shapes, key=lambda v: 0 if v[0].get("amenity") == "university" else 1):
            name = tags.get("name:th") or tags.get("name")
            if not name or not points or z < 14: continue
            if z < 16 and not (tags.get("highway") or tags.get("amenity") == "university"): continue
            if tags.get("highway"):
                x, y = points[len(points)//2]
            else:
                x = sum(p[0] for p in points)/len(points); y = sum(p[1] for p in points)/len(points)
            box = draw.textbbox((x,y), name, font=font, anchor="mm", stroke_width=2)
            if box[0] < left-ox or box[2] > right-ox or box[1] < top-oy or box[3] > bottom-oy: continue
            if any(not (box[2]+8 < b[0] or box[0]-8 > b[2] or box[3]+8 < b[1] or box[1]-8 > b[3]) for b in occupied): continue
            occupied.append(box)
            draw.text((x,y), name, font=font, anchor="mm", fill="#4f4b45", stroke_width=2, stroke_fill="#fffdf6")
        # Do not imply coverage beyond the downloaded extract.
        draw.rectangle((0,0,image.width,max(0,top-oy)), fill="#f5f0ea")
        draw.rectangle((0,bottom-oy,image.width,image.height), fill="#f5f0ea")
        draw.rectangle((0,0,max(0,left-ox),image.height), fill="#f5f0ea")
        draw.rectangle((right-ox,0,image.width,image.height), fill="#f5f0ea")
        for x in range(tx, ex+1):
            for y in range(ty, ey+1):
                tile = image.crop(((x-tx)*256,(y-ty)*256,(x-tx+1)*256,(y-ty+1)*256))
                buffer = io.BytesIO(); tile.save(buffer, format="PNG", optimize=True)
                db.execute("INSERT INTO tiles VALUES(?,?,?,?)", (z,x,2**z-1-y,buffer.getvalue()))
        if z == 16:
            preview = ROOT / "output/verification/offline-map-preview.png"
            preview.parent.mkdir(parents=True, exist_ok=True); image.save(preview)
    db.commit()
    print(f"{OUTPUT}: {db.execute('SELECT count(*) FROM tiles').fetchone()[0]} tiles")
    db.close()


if __name__ == "__main__":
    build()
