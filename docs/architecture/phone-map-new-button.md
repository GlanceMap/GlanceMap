# Phone map New button

The last item of the phone map toolbar is **New**. Library, Layers and Hike open a panel; New opens a
strip of actions, so it is drawn as a button (filled, with a plus that turns into a cross) and never as
a selected tab. The code is in `MapNewActions.kt`; `MapToolScaffold` places the strip and its dismiss area.

Maps settings › Display › "Bottom bar: icons only" (off by default, `toolbar_icons_only`) drops the
labels of Library, Layers, Hike and New and lowers the bar from 50 to 40 dp; each item keeps its label as
its accessibility name. The bar watches this one setting itself (`MapToolBarIconsOnly.kt`).

The bar has a grip at each end. With a panel docked to it, the start grip changes the panel's size and the end
grip closes it. The end grip then shows an up arrow, and a tap opens the panel closed last again, on the same page and at the
same size (`MapToolPanelState.lastClosed`, `MapToolPanelReopen.kt`), however it was closed: the grip, a drag,
its own item, Back, or a "show on map" action. It is saved with the map state. The Route tools panel does not
come back, since leaving it ends the tool, nor do the full settings pages opened from the menu, which cover the
bar. The dots tell the size a tap leads to, as on the start grip: six when the panel comes back at full size, four when it
comes back at the custom size. With nothing to reopen, and at the start while no panel is open, a grip shows plain dots and does nothing.

- **Record** opens the Record card (`PhoneRecordingStartCard.kt`) at the top of the map, in the full-width
  place of result cards, with × to close it: a Hike | Bike switch, which changes the activity and its GPS preset
  as the Record header does (`rememberPhoneRecordingProfileSwitch`); Settings, which opens General settings > Recording
  settings; and Start. Start and × close the card, and it hides once a recording runs. Settings keeps it open
  above Recording settings, so a recording can still start from it, and Back from Recording settings shows the Record panel
  under the card, as Back does after the Record panel's gear, instead of General settings (the General settings
  shortcut in the settings header opens General settings). Its open flag lives
  in `PhoneMapUiState.recordingStartOpen` and is not saved. During a recording, the tile shows its state (recording, paused,
  auto-paused, saving) in the recording colours and opens the recording panel instead. It never closes
  a recording panel that is already open.
- **POI** opens the POI creation form.
- **Route** opens a pop-up in the middle of the screen (`MapNewRouteDialog.kt`) with three rows, in the look of the
  empty Activity panel (`PhoneActionRow`). ×, Back or a touch outside closes it. On a screen under 800 dp high, the
  Activity panel uses lower rows (36 dp instead of 48 dp), so that its four rows fit the panel's opening height.
  - **Create a new route** starts the route builder on the map (see `phone-route-builder.md`). It returns to an
    unfinished route if there is one.
  - **Import GPX from storage** opens the phone's file picker. The Activity panel then opens and shows the import and
    any error; the imported route gets its own tab there.
  - **Open route from Library** opens the Library's GPX picker. A picked GPX opens in its own Activity tab, and the
    Activity panel opens with it. Closing the picker without a choice leaves the map as it was.

In a wide window (600 dp or more: an unfolded foldable, a tablet, most phones in landscape) the bar and its
panels are the portrait ones, kept to the end half of the window (`MapToolHalfScreen.kt`). The bar sits at the
bottom of that half, a split panel rises under it with the same grips, and a full panel docks the bar at the
very top of the half. The map keeps the whole window behind the bar and a split panel. With no panel open the
bottom-centre controls (the centre button and the row around it, the route builder's Undo / Add / Save row and the
comparison slider) sit at the bottom of the start half, beside the bar (`LocalMapToolBarEndCover`,
`mapToolBarClearance`), so the centre button stays put when a panel opens. While a split panel is
open the map buttons and the Record card stay beside it (`LocalMapToolPanelEndInset`) and no longer clear the
bar's height, and the map centres in the half the panel leaves (see `phone-map-visible-area.md`). A full panel
takes its whole half, so the map stops at its edge: the map buttons, the live height and distance chips, place
cards and every other overlay stay in the start half. Full pages still cover the whole window.

The strip is a column of equal tiles. It is
centred on the New button and sits above the bar, or below it while a full
portrait panel docks the bar at the top or a tall split panel leaves too little map above the bar
(`mapNewStripHeight`). Where it still does not fit, such as a short landscape screen, it scrolls. Choosing
a tile, Back, the New button or any touch on the map or a panel closes it. A dismiss area above the map
and panels takes that touch, so it does nothing else: it places no point, hides no toolbar, moves no map.

The recording start action and the Route pop-up are remembered in `MapToolLauncher`, outside the strip. The first
recording asks for permissions and an import opens the file picker, and both answers arrive after the strip has closed.

Measure and the other display toggles stay in Layers.
