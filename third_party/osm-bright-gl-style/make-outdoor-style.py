#!/usr/bin/env python3
"""Builds the phone app's offline OpenMapTiles outdoor style from OSM Bright.

Usage: make-outdoor-style.py <upstream-dir> <asset-dir>

<upstream-dir> holds OSM Bright's style.json, sprite.json, sprite.png, sprite@2x.json and
sprite@2x.png (https://github.com/openmaptiles/osm-bright-gl-style, gh-pages for the sprite).
The script writes style.json and a smaller sprite into <asset-dir>. Every change made to the
upstream design is in this file, as CC BY 4.0 asks.
"""

import json
import struct
import sys
import zlib
from pathlib import Path

NAME = ["coalesce", ["get", "name:latin"], ["get", "name"]]
FONTS = {
    "Noto Sans Regular": "NotoSans-Regular",
    "Noto Sans Italic": "NotoSans-Regular",
    "Noto Sans Bold": "NotoSans-Bold",
}
# Shields need a ref_length field and US networks that OpenMapTiles extracts rarely carry.
DROPPED_LAYERS = {"highway-shield", "highway-shield-us-interstate", "highway-shield-us-other"}
DROPPED_ICONS = ("road_", "us-")
TRAIL = "#b5523b"
CYCLE_TRAIL = "#3a6fb0"
TRACK = "#9a6b3f"


def main(upstream: Path, output: Path) -> None:
    style = json.loads((upstream / "style.json").read_text())
    style["name"] = "GlanceMap outdoor (adapted from OSM Bright)"
    style.pop("metadata", None)
    style.pop("id", None)
    style.pop("center", None)
    style.pop("zoom", None)
    style.pop("bearing", None)
    style.pop("pitch", None)
    # The app points the source at the selected file; glyphs and sprite ship with the app.
    style["sources"] = {"openmaptiles": {"type": "vector", "url": "mbtiles://placeholder"}}
    style["glyphs"] = "asset://mbtiles-vector/fonts/{fontstack}/{range}.pbf"
    style["sprite"] = "asset://mbtiles-vector/sprite"
    layers = []
    for layer in style["layers"]:
        if layer["id"] in DROPPED_LAYERS:
            continue
        layer.pop("metadata", None)
        adapt(layer)
        layers.append(layer)
        layers.extend(after(layer["id"]))
    style["layers"] = layers
    output.mkdir(parents=True, exist_ok=True)
    (output / "style.json").write_text(json.dumps(style, separators=(",", ":"), ensure_ascii=False))
    for suffix in ("", "@2x"):
        subset_sprite(upstream, output, suffix)


def adapt(layer: dict) -> None:
    layout = layer.get("layout", {})
    if "text-font" in layout:
        layout["text-font"] = [FONTS[font] for font in layout["text-font"]]
    if "text-field" in layout and "name:latin" in json.dumps(layout["text-field"]):
        # The file may carry name:latin, name or both; nonlatin names have no bundled glyphs.
        layout["text-field"] = NAME
    if "filter" in layer:
        layer["filter"] = adapt_filter(layer["id"], layer["filter"])
    if layer.get("source-layer") == "transportation" and layer["type"] == "line":
        adapt_road(layer)


def adapt_filter(layer_id: str, value):
    """Keeps features whose optional OpenMapTiles fields the file leaves out."""
    if isinstance(value, list) and value[:3] == ["==", "intermittent", 0]:
        return ["!=", "intermittent", 1]
    if isinstance(value, list) and value[:2] == ["has", "name"]:
        return ["any", ["has", "name"], ["has", "name:latin"]]
    if layer_id == "poi-level-1" and value == ["<=", "rank", 14]:
        return ["any", ["!has", "rank"], value]
    if layer_id == "place-country-3" and value == [">=", "rank", 3]:
        return ["any", ["!has", "rank"], value]
    if layer_id == "boundary-land-level-2" and value == ["==", "admin_level", 2]:
        return ["any", ["!has", "admin_level"], value]
    if isinstance(value, list) and value[:1] == ["in"] and value[1:2] == ["class"] and "track" in value:
        # Tracks get their own outdoor layer below.
        return [item for item in value if item != "track"]
    if isinstance(value, list):
        return [adapt_filter(layer_id, item) for item in value]
    return value


def adapt_road(layer: dict) -> None:
    if layer["id"] in {"highway-path", "bridge-path", "tunnel-path"}:
        layer["paint"]["line-color"] = trail_color()
        layer["paint"]["line-dasharray"] = [2, 1]
        layer["paint"]["line-width"] = {"base": 1.2, "stops": [[12, 0.8], [14, 1.5], [18, 3], [20, 4]]}


def trail_color():
    cycle = ["any", ["==", ["get", "subclass"], "cycleway"], ["==", ["get", "bicycle"], "designated"]]
    foot = ["any", ["==", ["get", "foot"], "designated"], ["==", ["get", "foot"], "yes"]]
    return ["case", ["all", cycle, ["!", foot]], CYCLE_TRAIL, TRAIL]


def after(layer_id: str) -> list:
    """Outdoor layers OSM Bright does not have, placed after the named upstream layer."""
    if layer_id == "landcover-grass-park":
        return [
            fill("landcover-rock", "landcover", ["==", "class", "rock"], "#e4e0da"),
            fill("landcover-wetland", "landcover", ["==", "class", "wetland"], "#d6e8e4"),
            fill("landcover-farmland", "landcover", ["==", "class", "farmland"], "#f0eedd"),
            {
                "id": "park-outline",
                "type": "line",
                "source": "openmaptiles",
                "source-layer": "park",
                "minzoom": 8,
                "filter": ["!=", "class", "public_park"],
                "paint": {
                    "line-color": "#5f9a48",
                    "line-opacity": 0.55,
                    "line-dasharray": [3, 2],
                    "line-width": {"base": 1.2, "stops": [[8, 0.8], [14, 2]]},
                },
            },
        ]
    if layer_id == "highway-minor":
        return [
            {
                "id": "highway-track",
                "type": "line",
                "source": "openmaptiles",
                "source-layer": "transportation",
                "minzoom": 11,
                "filter": ["all", ["==", "$type", "LineString"], ["==", "class", "track"]],
                "layout": {"line-join": "round"},
                "paint": {
                    "line-color": TRACK,
                    "line-dasharray": [4, 1.5],
                    "line-width": {"base": 1.2, "stops": [[11, 0.6], [14, 1.6], [18, 3.5], [20, 5]]},
                },
            }
        ]
    if layer_id == "highway-name-minor":
        return [
            {
                "id": "highway-name-track",
                "type": "symbol",
                "source": "openmaptiles",
                "source-layer": "transportation_name",
                "minzoom": 14,
                "filter": ["all", ["==", "$type", "LineString"], ["==", "class", "track"]],
                "layout": {
                    "symbol-placement": "line",
                    "text-field": NAME,
                    "text-font": ["NotoSans-Regular"],
                    "text-rotation-alignment": "map",
                    "text-size": 11,
                },
                "paint": {"text-color": "#7a5a3a", "text-halo-color": "#f8f4f0", "text-halo-width": 1},
            }
        ]
    if layer_id == "poi-railway":
        return [peak("mountain-peak", ["in", "class", "peak", "volcano"], "triangle_11"), peak("mountain-pass", ["!in", "class", "peak", "volcano"], None)]
    if layer_id == "airport-label-major":
        return [
            {
                "id": "park-label",
                "type": "symbol",
                "source": "openmaptiles",
                "source-layer": "park",
                "minzoom": 11,
                "filter": ["==", "$type", "Point"],
                "layout": {"text-field": NAME, "text-font": ["NotoSans-Regular"], "text-size": 12, "text-max-width": 8},
                "paint": {"text-color": "#3f7a2c", "text-halo-color": "rgba(255,255,255,0.8)", "text-halo-width": 1.2},
            }
        ]
    return []


def fill(layer_id: str, source_layer: str, layer_filter: list, color: str) -> dict:
    return {
        "id": layer_id,
        "type": "fill",
        "source": "openmaptiles",
        "source-layer": source_layer,
        "filter": layer_filter,
        "paint": {"fill-color": color, "fill-opacity": 0.8},
    }


def peak(layer_id: str, layer_filter: list, icon) -> dict:
    elevation = ["case", ["has", "ele"], ["concat", "\n", ["to-string", ["round", ["get", "ele"]]], " m"], ""]
    layout = {
        "text-field": ["concat", ["coalesce", ["get", "name:latin"], ["get", "name"], ""], elevation],
        "text-font": ["NotoSans-Regular"],
        "text-size": 11,
        "text-max-width": 8,
        "text-anchor": "top",
        "text-offset": [0, 0.6],
    }
    if icon:
        layout["icon-image"] = icon
    return {
        "id": layer_id,
        "type": "symbol",
        "source": "openmaptiles",
        "source-layer": "mountain_peak",
        "minzoom": 11,
        "filter": ["all", ["==", "$type", "Point"], layer_filter],
        "layout": layout,
        "paint": {"text-color": "#5a4636", "text-halo-color": "rgba(255,255,255,0.85)", "text-halo-width": 1.2},
    }


def subset_sprite(upstream: Path, output: Path, suffix: str) -> None:
    index = json.loads((upstream / f"sprite{suffix}.json").read_text())
    width, height, pixels = read_png(upstream / f"sprite{suffix}.png")
    kept = {name: icon for name, icon in index.items() if not name.startswith(DROPPED_ICONS)}
    # Shelf packing, tallest first, into a fixed width.
    sheet_width = width
    x = y = shelf = 0
    placed = {}
    for name, icon in sorted(kept.items(), key=lambda item: (-item[1]["height"], item[0])):
        if x + icon["width"] > sheet_width:
            x, y, shelf = 0, y + shelf, 0
        placed[name] = dict(icon, x=x, y=y)
        x += icon["width"]
        shelf = max(shelf, icon["height"])
    sheet_height = y + shelf
    sheet = [bytearray(sheet_width * 4) for _ in range(sheet_height)]
    for name, icon in placed.items():
        source = kept[name]
        for row in range(icon["height"]):
            start = source["x"] * 4
            line = pixels[source["y"] + row][start : start + icon["width"] * 4]
            sheet[icon["y"] + row][icon["x"] * 4 : icon["x"] * 4 + len(line)] = line
    (output / f"sprite{suffix}.json").write_text(json.dumps(placed, sort_keys=True, separators=(",", ":")))
    write_png(output / f"sprite{suffix}.png", sheet_width, sheet_height, sheet)


def read_png(path: Path):
    data = path.read_bytes()
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    position = 8
    compressed = b""
    while position < len(data):
        length, kind = struct.unpack(">I4s", data[position : position + 8])
        body = data[position + 8 : position + 8 + length]
        if kind == b"IHDR":
            width, height, depth, color, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert depth == 8 and color == 6 and interlace == 0, "only 8-bit RGBA, not interlaced"
        elif kind == b"IDAT":
            compressed += body
        position += 12 + length
    raw = zlib.decompress(compressed)
    stride = width * 4
    rows = []
    previous = bytearray(stride)
    for row in range(height):
        start = row * (stride + 1)
        kind = raw[start]
        line = bytearray(raw[start + 1 : start + 1 + stride])
        for i in range(stride):
            left = line[i - 4] if i >= 4 else 0
            up = previous[i]
            corner = previous[i - 4] if i >= 4 else 0
            if kind == 1:
                line[i] = (line[i] + left) & 0xFF
            elif kind == 2:
                line[i] = (line[i] + up) & 0xFF
            elif kind == 3:
                line[i] = (line[i] + (left + up) // 2) & 0xFF
            elif kind == 4:
                line[i] = (line[i] + paeth(left, up, corner)) & 0xFF
        rows.append(line)
        previous = line
    return width, height, rows


def paeth(left: int, up: int, corner: int) -> int:
    estimate = left + up - corner
    distances = (abs(estimate - left), abs(estimate - up), abs(estimate - corner))
    if distances[0] <= distances[1] and distances[0] <= distances[2]:
        return left
    return up if distances[1] <= distances[2] else corner


def write_png(path: Path, width: int, height: int, rows) -> None:
    raw = bytearray()
    previous = bytearray(width * 4)
    for line in rows:
        # Paeth filter on every row: sprites compress best with it.
        raw.append(4)
        for i in range(len(line)):
            left = line[i - 4] if i >= 4 else 0
            corner = previous[i - 4] if i >= 4 else 0
            raw.append((line[i] - paeth(left, previous[i], corner)) & 0xFF)
        previous = line

    def chunk(kind: bytes, body: bytes) -> bytes:
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    path.write_bytes(png)


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
