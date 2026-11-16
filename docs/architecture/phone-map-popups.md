# Phone map popups

Every popup over the phone map uses one of four standards in
`PhoneMapPopupStandards.kt` (option A, floating cards, from the November 2026 popup
review). New map popups should pick one of these rather than build their own card.

| Standard | Composable | Placement | Used by |
|---|---|---|---|
| Place | `PhoneMapPlaceCard` | Floating card at the top; offline features sit below the map controls | Your POIs, offline map features, search results |
| Prompt | `PhoneMapPromptCard` | Add POI sits below the top controls; other prompts sit above the toolbar | Add POI, weather point, route analysis point B |
| Result | `PhoneMapResultCard` | Compact card at the top, under the status bar | Distance measurement, route analysis |
| Notice | `PhoneMapNotice` | Short card at the top, under the status bar | Offline map errors, online render errors, location messages, route tool messages |

All four share one shell: a 20 dp rounded surface with a soft shadow, 12 dp from the
screen edges and at most 560 dp wide. Bottom prompt cards keep 120 dp clear
of the bottom edge (plus the navigation bar) so they never cover the toolbar or the mode button.
The compact Add POI prompt instead sits below the top controls and leaves the zoom controls clear.
Place, result and notice cards share the top, so a notice covers a place card until dismissed.
Offline feature cards leave space for the top controls; the zoom buttons keep their usual position.

## Contents

- **Place:** an icon tile, a bold title, a subtitle that joins what it is with any
  detail ("Peak · From the offline map"), a round close button, value chips (only
  values the data really has), optional extra content (a POI description), then a
  filled primary and an outlined secondary action side by side.
- **Prompt:** an icon tile, a bold title and a hint, then a tonal primary action (Use
  pointer, Use map centre) and Cancel.
- **Result:** up to three label-over-value columns, or a bold title when there are no
  values, a round close button labelled for screen readers ("Clear" for a measurement),
  optional custom content (the route analysis table) and an optional primary action.
- **Notice:** an amber warning tile, the message, an optional action and a round dismiss
  button. It is a polite live region, so screen readers announce it.

Each value chip or column is one semantics node, so label and value are read together
and tests can match both (`hasText("Elevation A") and hasText("0 m")`).

## Stacking

Only one notice shows at a time. The order is: offline map error, then online render
errors, then the location message, then the route tool message, which waits until the
others are dismissed. A result card and a notice both sit at the top, as the old cards
did, so the notice covers a measurement until it is dismissed.

## Add POI

The Add POI chooser (pick on map, type coordinates, from a file), the coordinate form and
the name step are one modal floating card in the same shell, placed like the prompt card
above the toolbar: the shared header (icon tile, bold title, hint, round close button),
tonal choice rows with the icon tile, and the filled primary plus outlined secondary action
row. A tap outside or Back closes it unless a save is running. Picking on the map then
hands over to the prompt card.

## Anchored callouts

The checkpoint callout is the one popup anchored to a map point instead of a screen edge. It
reuses the card style and is described in `phone-hike-checkpoint-callout.md`.
