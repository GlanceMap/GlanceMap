# Phone map popups

Every popup over the phone map uses one of four standards in
`PhoneMapPopupStandards.kt` (option A, floating cards, from the November 2026 popup
review). New map popups should pick one of these rather than build their own card.

| Standard | Composable | Placement | Used by |
|---|---|---|---|
| Place | `PhoneMapPlaceCard` | Compact card between the top map controls and the zoom buttons, 6 dp from the screen edges | Your POIs, offline map features, search results |
| Prompt | `PhoneMapPromptCard` | Add POI sits below the top controls; other prompts sit above the toolbar | Add POI, weather point, route analysis point B |
| Result | `PhoneMapResultCard` | Compact card just below the menu, search and compass row | Distance measurement, route analysis |
| Notice | `PhoneMapNotice` | Short card at the top, under the status bar | Offline map errors, online render errors, location messages, route tool messages |

All four share one shell: a rounded surface with a soft shadow, at most 560 dp wide.
Prompt, result and notice cards use 20 dp corners and sit 12 dp from the screen edges.
Result cards start 72 dp below the status bar, like place cards, so a measurement never hides the top controls.
Place cards use 14 dp corners, sit 6 dp from the screen edges and start 72 dp below the
status bar, so they clear the menu, search and compass row and end above the zoom buttons. Bottom prompt cards keep 120 dp clear
of the bottom edge (plus the navigation bar) so they never cover the toolbar or the mode button.
The compact Add POI prompt instead sits below the top controls and leaves the zoom controls clear.
Fullscreen mode hides the toolbar on a map tap. Controls left out of its visible list hide with the
toolbar, and a map tap always restores them. Every control stays visible by default.
`CompanionMapScreen` is at the JVM method-size limit, so new map-screen behaviour must go in helpers
or separate composables rather than its body.
The optional map clock sits at the lower left above the toolbar. It is off by default and uses
the selected 12- or 24-hour format and the phone's local time zone.
Place, result and notice cards share the top, so a notice covers a place card until dismissed.

## Contents

- **Place:** two compact rows. First a small icon tile, a one-line bold title, a
  one-line subtitle joining what it is with its details and values ("Peak · Offline
  map · Elevation 1,820 m"), and a small round close button. Then one row of equal
  pill buttons with an icon and a short label (Navigate, Save), the filled primary
  action last (Checkpoint). Short labels keep their full screen-reader label ("Navigate
  to this place"). A POI description adds at most two lines between the rows.
  Tapped offline map features and search results share the same Navigate and Save
  shortcuts (`phoneMapPlaceShortcuts`): Navigate routes from your location to the place
  (`PhoneMapNavigationTarget`), Save opens POI creation there with its name filled in.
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
others are dismissed. A notice sits at the top, under the status bar, while a result card starts below the top
controls, so a one-line notice no longer covers a measurement.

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

## Live metric chips

With live elevation or live distance on and the map moved away from your location, the
pointer's values show as one centred row of chips near the top (`PhoneMapLiveMetricChips`):
an icon, a small label and a bold value each, in the card style. They rest just below the
menu, search and compass row. Every top-aligned card reports its bottom edge to
`PhoneMapTopOverlays`, and the chips slide just below the lowest open one (8 dp gap), then back
when it closes. A short card that ends above the chips' resting place does not move them.
