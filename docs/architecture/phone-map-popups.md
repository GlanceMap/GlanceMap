# Phone map popups

Every popup over the phone map uses one of four standards in
`PhoneMapPopupStandards.kt` (option B of the November 2026 popup review). New map
popups should pick one of these rather than build their own card.

| Standard | Composable | Placement | Used by |
|---|---|---|---|
| Place | `PhoneMapPlaceSheet` | Sheet on the bottom edge, over the toolbar | Your POIs, offline map features, search results |
| Prompt | `PhoneMapPromptBanner` | Full-width banner across the top, under the status bar | Add POI, weather point, route analysis point B |
| Result | `PhoneMapResultSheet` | Short sheet on the bottom edge | Distance measurement, route analysis |
| Notice | `PhoneMapNotice` | Dark snackbar above the toolbar and mode button | Offline map errors, online render errors, location messages, route tool messages |

## Contents

- **Place:** an eyebrow (what it is, such as the POI type or "Search result"), a bold
  title, an optional subtitle, up to three value tiles per row, optional extra
  content (a POI description), then full-width actions: a filled primary and an
  outlined secondary. Only values the data really has become tiles.
- **Prompt:** an icon, a bold title and a hint, then Cancel and an optional primary
  action (Use pointer, Use map centre).
- **Result:** a title with a text close action ("Clear" for a measurement), value
  tiles or custom content (the route analysis table), and an optional primary action.
- **Notice:** one message, an optional action and Dismiss. It is a polite live
  region, so screen readers announce it.

Each value tile is one semantics node, so label and value are read together and
tests can match both (`hasText("Elevation A") and hasText("0 m")`).

## Stacking

Only one notice shows at a time. The order is: offline map error, then online render
errors, then the location message, then the route tool message, which waits until the
others are dismissed. Sheets draw over the bottom toolbar and the mode button, and
taps on a sheet never reach the map.
