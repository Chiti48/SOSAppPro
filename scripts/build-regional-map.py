"""Build the Bangkok + Pathum Thani offline raster package from a Geofabrik PBF.

Dependencies: pip install osmium shapely pillow
python scripts/build-regional-map.py extract
python scripts/build-regional-map.py render

No requests to public tile servers. The original and derived OSM data are ODbL.
"""
import argparse
import gzip
import io
import json
import math
import multiprocessing
import sqlite3
from datetime import datetime, timezone, timedelta
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont
from shapely.geometry import shape, box, mapping, Point
from shapely.ops import polygonize, unary_union
from shapely.strtree import STRtree

ROOT = Path(__file__).resolve().parent.parent
# Includes both complete provinces plus a margin, not merely their city centres.
BOUNDS = [100.25, 13.15, 101.05, 14.35]
SOURCE = ROOT / "docs/offline-map/bangkok-pathum-source.jsonl.gz"
OUTPUT = ROOT / "app/src/main/assets/offline-map/bangkok-pathum.mbtiles"
PBF = ROOT / ".tool-cache/thailand-latest.osm.pbf"
MIN_ZOOM, MAX_ZOOM = 8, 16
TAGS = {"name", "name:th", "highway", "building", "waterway", "natural", "water", "landuse",
        "leisure", "amenity", "railway", "place", "width", "admin_level", "boundary", "ISO3166-2"}


def project(lon, lat):
    return ((lon + 180) / 360 * 256, (1 - math.asinh(math.tan(math.radians(max(-85, min(85, lat)))))/math.pi)/2*256)


def extract():
    import osmium
    with osmium.io.Reader(str(PBF)) as reader:
        timestamp = reader.header().get("osmosis_replication_timestamp")
    provenance_path = SOURCE.parent / "geofabrik-source.json"
    provenance = json.loads(provenance_path.read_text())
    provenance["osm_timestamp"] = timestamp
    provenance_path.write_text(json.dumps(provenance, indent=2))
    factory = osmium.geom.GeoJSONFactory()
    region = box(*BOUNDS)
    counts = {"features": 0}
    boundaries = []
    coasts = []
    SOURCE.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(SOURCE, "wt", encoding="utf-8") as output:
        class Extract(osmium.SimpleHandler):
            def save(self, obj, geometry):
                g = shape(geometry)
                if g.is_empty or not region.intersects(g.envelope): return
                tags = {t.k: t.v for t in obj.tags if t.k in TAGS}
                output.write(json.dumps({"id": obj.id, "tags": tags, "geometry": geometry}, ensure_ascii=False, separators=(",", ":")) + "\n")
                counts["features"] += 1

            def node(self, n):
                if (n.tags.get("place") or n.tags.get("amenity") in ("hospital", "school", "police", "fire_station")) and n.location.valid():
                    self.save(n, {"type": "Point", "coordinates": [n.location.lon, n.location.lat]})

            def way(self, w):
                coast = w.tags.get("natural") == "coastline"
                if not (coast or w.tags.get("highway") or w.tags.get("waterway") or w.tags.get("railway")): return
                if any(not n.location.valid() for n in w.nodes): return
                points = [(n.lon, n.lat) for n in w.nodes]
                if len(points) >= 2:
                    geometry = {"type": "LineString", "coordinates": points}
                    if coast:
                        line = shape(geometry).intersection(region)
                        if not line.is_empty: coasts.append(line)
                    else: self.save(w, geometry)

            def area(self, a):
                administrative = a.tags.get("admin_level") == "4" and a.tags.get("boundary") == "administrative"
                if not (administrative or any(a.tags.get(k) for k in ("building", "landuse", "water", "leisure")) or
                        a.tags.get("natural") == "water" or a.tags.get("amenity") in ("university", "school", "hospital")): return
                rings = list(a.outer_rings())
                coords = [(n.lon, n.lat) for ring in rings for n in ring if n.location.valid()]
                if not coords: return
                bounds = (min(p[0] for p in coords), min(p[1] for p in coords), max(p[0] for p in coords), max(p[1] for p in coords))
                if not region.intersects(box(*bounds)): return
                geometry = json.loads(factory.create_multipolygon(a))
                if administrative:
                    boundaries.append({"id": a.id, "name": a.tags.get("name"), "iso": a.tags.get("ISO3166-2"), "bounds": bounds})
                else: self.save(a, geometry)
        Extract().apply_file(str(PBF), locations=True, idx="flex_mem")
        # Close the OSM coastline against the extract boundary to depict the Gulf, not dry land.
        if coasts:
            for polygon in polygonize(unary_union([region.boundary, *coasts])):
                if polygon.covers(Point(100.75, BOUNDS[1]+0.00001)):
                    geometry = {"type": "MultiPolygon", "coordinates": [mapping(polygon)["coordinates"]]}
                    output.write(json.dumps({"id": "gulf", "tags": {"natural": "water"}, "geometry": geometry}, separators=(",", ":"))+"\n")
    (SOURCE.parent / "province-bounds.json").write_text(json.dumps(boundaries, ensure_ascii=False, indent=2), encoding="utf-8")
    requested = [b for b in boundaries if b["iso"] in ("TH-10", "TH-13")]
    assert len(requested) == 2, "Both province boundaries must be present in the source"
    for province in requested:
        assert region.covers(box(*province["bounds"])), f"Expand BOUNDS to include {province}"
    print(json.dumps(counts), flush=True)
    print(json.dumps(boundaries, ensure_ascii=True), flush=True)


def projected_geometry(geometry):
    kind = geometry["type"]
    c = geometry["coordinates"]
    if kind == "Point": return kind, project(*c)
    if kind == "LineString": return kind, [project(*p) for p in c]
    return kind, [[[project(*p) for p in ring] for ring in polygon] for polygon in c]


def initialize_worker():
    global FEATURES, TREE, FONT
    FEATURES = []
    envelopes = []
    with gzip.open(SOURCE, "rt", encoding="utf-8") as stream:
        for line in stream:
            f = json.loads(line)
            kind, coords = projected_geometry(f["geometry"])
            g = shape(f["geometry"])
            anchor = g.representative_point()
            FEATURES.append((f["tags"], kind, coords, project(anchor.x, anchor.y)))
            west, south, east, north = g.bounds
            x1, y1 = project(west, north); x2, y2 = project(east, south)
            envelopes.append(box(x1, y1, x2, y2))
    TREE = STRtree(envelopes)
    FONT = {size: ImageFont.truetype("C:/Windows/Fonts/tahoma.ttf", size) for size in (12, 13, 15)}


def render_metatile(task):
    z, tx, ty, ex, ey = task
    scale, margin = 2**z, 160
    width, height = (ex-tx+1)*256, (ey-ty+1)*256
    ox, oy = tx*256-margin, ty*256-margin
    im = Image.new("RGB", (width+2*margin, height+2*margin), "#f5f0ea")
    draw = ImageDraw.Draw(im)
    selected = TREE.query(box(ox/scale, oy/scale, (ox+im.width)/scale, (oy+im.height)/scale))
    def points(coords): return [(x*scale-ox, y*scale-oy) for x,y in coords]
    candidates = []
    roads, water, rails, areas, buildings = [], [], [], [], []
    major_types = {"motorway", "trunk", "primary", "secondary", "motorway_link", "trunk_link", "primary_link", "secondary_link"}
    for index in selected:
        tags, kind, coords, anchor = FEATURES[index]
        if kind == "MultiPolygon":
            if tags.get("building"):
                if z >= 15: buildings.append((tags, coords))
            else: areas.append((tags, coords))
        elif kind == "LineString":
            road = tags.get("highway")
            if road and (z >= 13 or road in major_types or (z >= 11 and road in ("tertiary", "residential"))): roads.append((tags, points(coords)))
            if tags.get("waterway"): water.append((tags, points(coords)))
            if tags.get("railway") in ("rail", "light_rail", "subway") and z >= 12: rails.append(points(coords))
        name = tags.get("name:th") or tags.get("name")
        if name and ((tags.get("place") and z >= 9) or (tags.get("highway") in major_types and z >= 12) or
                     (tags.get("highway") and z >= 15) or (tags.get("amenity") and z >= 14) or (tags.get("building") and z >= 16)):
            priority = 0 if tags.get("place") else 1 if tags.get("highway") in major_types else 2 if tags.get("amenity") else 3
            candidates.append((priority, str(name), int(index), anchor))
    def polygons(items, default=None):
        for tags, polygons in items:
            color = default
            if default is None:
                if tags.get("amenity"): color = "#ede9dd"
                if tags.get("landuse") in ("grass", "forest", "meadow", "farmland", "orchard") or tags.get("leisure") in ("park", "garden", "pitch"): color = "#d5e5c5"
                if tags.get("natural") == "water" or tags.get("water"): color = "#afd4e3"
            if color:
                for rings in polygons:
                    if rings and len(rings[0]) >= 3:
                        draw.polygon(points(rings[0]), fill=color, outline="#baaa9c" if default else None)
                        for hole in rings[1:]: draw.polygon(points(hole), fill="#f5f0ea")
    polygons(areas); polygons(buildings, "#d6c8bd")
    for tags, line in water:
        draw.line(line, fill="#afd4e3", width=max(1, round((6 if tags.get("waterway") == "river" else 2)*2**(z-14))), joint="curve")
    for outline in (True, False):
        for tags, line in roads:
            road = tags["highway"]
            small = road in ("footway", "path", "steps", "cycleway", "pedestrian")
            major = road in major_types
            w = max(1, round((3 if major else .55 if small else 1.5)*2**(z-14)))
            draw.line(line, fill="#b9b1a5" if outline else "#f6d38b" if major else "#ead7c0" if small else "#ffffff",
                      width=w+(2 if outline and z >= 13 else 0), joint="curve")
    for line in rails: draw.line(line, fill="#9f9992", width=max(1, round(2**(z-14))))
    occupied, used_names = [], set()
    for priority, name, _, anchor in sorted(candidates):
        if name in used_names: continue
        x, y = anchor[0]*scale-ox, anchor[1]*scale-oy
        if not (-100 < x < im.width+100 and -50 < y < im.height+50): continue
        font = FONT[15 if priority == 0 or z >= 16 else 12 if z < 13 else 13]
        bounds = draw.textbbox((x,y), name, font=font, anchor="mm", stroke_width=2)
        if any(not (bounds[2]+6 < b[0] or bounds[0]-6 > b[2] or bounds[3]+6 < b[1] or bounds[1]-6 > b[3]) for b in occupied): continue
        occupied.append(bounds); used_names.add(name)
        draw.text((x,y), name, font=font, anchor="mm", fill="#4f4b45", stroke_width=2, stroke_fill="#fffdf6")
    result = []
    for x in range(tx, ex+1):
        for y in range(ty, ey+1):
            tile = im.crop(((x-tx)*256+margin,(y-ty)*256+margin,(x-tx+1)*256+margin,(y-ty+1)*256+margin))
            data = io.BytesIO(); tile.save(data, format="PNG", compress_level=3)
            result.append((z,x,2**z-1-y,data.getvalue()))
    return result


def render(workers):
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    temporary = ROOT / ".tool-cache/bangkok-pathum.pending"
    temporary.unlink(missing_ok=True)
    db = sqlite3.connect(temporary)
    db.executescript("PRAGMA journal_mode=OFF; CREATE TABLE metadata(name TEXT PRIMARY KEY,value TEXT);"
                     "CREATE TABLE tiles(zoom_level INTEGER,tile_column INTEGER,tile_row INTEGER,tile_data BLOB,PRIMARY KEY(zoom_level,tile_column,tile_row));")
    provenance = json.loads((SOURCE.parent / "geofabrik-source.json").read_text())
    data_date = datetime.fromisoformat(provenance["osm_timestamp"].replace("Z", "+00:00")).astimezone(timezone(timedelta(hours=7))).strftime("%d/%m/%Y")
    metadata = {"name": "กรุงเทพมหานครและปทุมธานี", "format": "png", "type": "baselayer", "version": "2", "scheme": "tms",
                "minzoom": str(MIN_ZOOM), "maxzoom": str(MAX_ZOOM), "bounds": ",".join(map(str, BOUNDS)),
                "center": "100.65,13.9,10", "attribution": f"© OpenStreetMap contributors • ODbL 1.0 • ข้อมูล {data_date}"}
    db.executemany("INSERT INTO metadata VALUES(?,?)", metadata.items())
    with multiprocessing.Pool(workers, initializer=initialize_worker) as pool:
        for z in range(MIN_ZOOM, MAX_ZOOM+1):
            left, top = project(BOUNDS[0], BOUNDS[3]); right, bottom = project(BOUNDS[2], BOUNDS[1])
            tx, ty = int(left*2**z//256), int(top*2**z//256)
            ex, ey = int(right*2**z//256), int(bottom*2**z//256)
            tasks = [(z,x,y,min(x+3,ex),min(y+3,ey)) for x in range(tx,ex+1,4) for y in range(ty,ey+1,4)]
            for done, rows in enumerate(pool.imap_unordered(render_metatile, tasks), 1):
                db.executemany("INSERT INTO tiles VALUES(?,?,?,?)", rows)
                if done % 100 == 0: db.commit(); print(f"zoom {z}: {done}/{len(tasks)} metatiles", flush=True)
            db.commit(); print(f"zoom {z} complete: {(ex-tx+1)*(ey-ty+1)} tiles", flush=True)
    count = db.execute("SELECT count(*) FROM tiles").fetchone()[0]
    db.close(); temporary.replace(OUTPUT)
    print(f"Complete: {count} tiles, {OUTPUT.stat().st_size} bytes", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=("extract", "render"))
    parser.add_argument("--workers", type=int, default=2)
    args = parser.parse_args()
    extract() if args.command == "extract" else render(args.workers)
