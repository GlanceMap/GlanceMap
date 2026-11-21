# Phone Layers panel

The Layers tool is the phone map's quick-access surface for how the map looks and for
comparing two maps. Library stays the place to manage maps; Layers only switches between
them. Rendering, comparison validation and theme storage are unchanged by this panel.

## Layout

From top to bottom (`PhoneLayerPanel.kt`):

1. **Shortcuts** (`PhoneLayerDisplayControls.kt`): a 4-column grid of map display toggles
   (elevation, distance, measure, night, slope, 3D buildings, 3D terrain). Night and slope
   only appear on an offline base, and slope is disabled without elevation data, as before.
   **3D buildings** (the 45° tilted view) only appears when OpenFreeMap is map A or B,
   because its vector style is the only one that extrudes buildings. It is disabled while
   an offline map is on either side. On any other selection the map stays flat, and the
   saved preference is kept for the next time OpenFreeMap is shown (`PhoneMapPerspective.kt`).
   Tiles keep the former chips' semantics (checkbox role with a selected state).
   **Measure** keeps its two-finger gesture. Turning it on shows a prompt card
   (`phoneMapMeasureHint`) at the top of the map explaining it. The card goes away once
   a measurement is placed or "Got it" is tapped. It shows only the first time: placing a
   measurement, "Got it" or Cancel saves `measure_hint_seen` in the Layers panel preferences.
   Its Cancel button also turns Measure off.
2. **Maps**: a horizontal row of up to six map chips, then **All maps**, which opens a
   full-height picker grouped offline then online. Tapping a chip switches the base map.
   Chips are grouped under small **Offline** (download icon) and **Online** (cloud icon)
   labels. The selected chip has a filled background, a primary border and a check mark.
   Because the row reorders by recent use, it scrolls the selection back into view
   whenever it changes.

The Layers header keeps the title on the left and the legend and settings buttons on the right.
3. **Compare two maps**: starts comparison. On an offline base it starts on the same map
   with another theme; otherwise on the most recent other map.

While comparing, the Maps row becomes a **Compare** card with an **A · Base map** row, a
**B · Compare with** row, swap and clear. B's first chip is "Same map, different theme"
when the base is offline. Clearing keeps the last blend value.

## Blend on the map

The A↔B blend slider is not in the panel. `phoneMapComparisonBlendOverlay` floats it over
the bottom of the map, above the mode button and quick controls, whenever a comparison
layer is active (and route point selection is not). Its A and B buttons jump to 100 % and
0 % transparency. It is labelled with map names, or theme names when both sides are the
same offline map. Swap stays in the panel.

## Themes

Theme settings are hidden by default. The selected offline chip's row shows a one-line
theme summary; tapping it, or long-pressing an offline chip, opens a bottom sheet with
theme and style chips. Overlay groups and presets sit under **Advanced overlays** in that
sheet. Base and comparison themes stay independent.

## Saved preferences

`PhoneLayerPreferences` (`phone_layer_panel` shared preferences) stores:

- the visible shortcuts in order (everything else is hidden). Long-press a shortcut to
  edit: drag to reorder, tap to hide, tap a hidden tile to add it back;
- up to eight recent map keys (`online:<source>` or `offline:<absolute path>`, ignoring
  the file's content revision). `PhoneLayerRecentMapsEffect` records the base and
  comparison maps whenever they change, wherever they were chosen.

One app-wide `PhoneLayerPreferencesHolder` backs both the panel and the map overlay.

## Constraint: `CompanionMapScreen` size

The `CompanionMapScreen` composable body compiles to roughly 65,525 bytes, just under the
JVM's 65,535-byte method limit. Layers panel logic therefore lives in its own files and
reaches shared state through `rememberPhoneLayerPreferences()` instead of new locals or
parameters in that method. Adding code directly to that body will fail with "Method too large".
