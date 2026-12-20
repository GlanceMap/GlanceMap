# OSM Bright, adapted for outdoor use

The phone app draws vector MBTiles that follow the OpenMapTiles scheme with
`glancemapcompanionapp/src/main/assets/mbtiles-vector/style.json`, adapted from
[OSM Bright](https://github.com/openmaptiles/osm-bright-gl-style) (code BSD 3-Clause, design
CC BY 4.0, see `LICENSE.md`). `make-outdoor-style.py` lists every change and rebuilds the style
and the smaller sprite:

```bash
python3 third_party/osm-bright-gl-style/make-outdoor-style.py <upstream-dir> glancemapcompanionapp/src/main/assets/mbtiles-vector
```

`<upstream-dir>` holds `style.json` from the repository (built from commit `563b249f7ae7`) and
`sprite.json`, `sprite.png`, `sprite@2x.json` and `sprite@2x.png` from
https://openmaptiles.github.io/osm-bright-gl-style/.

The glyphs in `mbtiles-vector/fonts` are the `0-255`, `256-511`, `512-767`, `768-1023`,
`1024-1279` and `8192-8447` ranges of "Klokantech Noto Sans Regular" and "Klokantech Noto Sans
Bold" from the `gh-pages` branch of https://github.com/openmaptiles/fonts (commit `025ff2b2f84c`),
under the SIL Open Font License 1.1. Their folders are renamed `NotoSans-Regular` and
`NotoSans-Bold` so that the `asset://` addresses need no escaping. Characters outside these ranges have no
bundled glyphs.
