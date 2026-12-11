# Phone map New button

The last item of the phone map toolbar is **New**. Library, Layers and Hike open a panel; New opens a
strip of actions, so it is drawn as a button (filled, with a plus that turns into a cross) and never as
a selected tab. The code is in `MapNewActions.kt`; `MapToolScaffold` places the strip and its dismiss area.

Maps settings › Display › "Bottom bar: icons only" (off by default, `toolbar_icons_only`) drops the
labels of Library, Layers, Hike and New and lowers the bar from 50 to 40 dp; each item keeps its label as
its accessibility name. The bar watches this one setting itself (`MapToolBarIconsOnly.kt`).

- **Record** opens the Record card (`PhoneRecordingStartCard.kt`) at the top of the map, in the full-width
  place of result cards, with × to close it: a Hike | Bike switch, which changes the activity and its GPS preset
  as the REC header does (`rememberPhoneRecordingProfileSwitch`); Settings, which opens General settings > REC
  settings; and Start. Start and Settings close the card, and it hides once a recording runs. Its open flag lives
  in `PhoneMapUiState.recordingStartOpen` and is not saved. During a recording, the tile shows its state (recording, paused,
  auto-paused, saving) in the recording colours and opens the recording panel instead. It never closes
  a recording panel that is already open.
- **POI** opens the POI creation form.
- **Route** starts the route builder on the map (see `phone-route-builder.md`). It returns to an unfinished
  route if there is one.

In a wide window (600 dp or more: an unfolded foldable, a tablet, most phones in landscape) the toolbar is a
side menu down the start edge (`MapToolSideMenu.kt`), with the same items. From the start edge come the menu,
the open panel, then the map. The menu never moves, a full panel leaves it clear, and only full screen and
full pages hide it. A split panel takes its share of the whole window and grows towards the map. The menu
covers no map, so `LocalMapToolbarHeight` is zero there. "Icons only" narrows it from 80 to 64 dp.
Hiding it in full screen widens the map by that much.

The strip is a column of equal tiles. In a wide window it opens beside the menu. With the bottom bar it is
centred on the New button and sits above the bar, or below it while a full
portrait panel docks the bar at the top or a tall split panel leaves too little map above the bar
(`mapNewStripHeight`). Where it still does not fit, such as a short landscape screen, it scrolls. Choosing
a tile, Back, the New button or any touch on the map or a panel closes it. A dismiss area above the map
and panels takes that touch, so it does nothing else: it places no point, hides no toolbar, moves no map.

The recording start action is remembered in `MapToolLauncher` and `MapToolSideMenu`, outside the strip. Its
first use asks for permissions, and the result must still arrive after the strip has closed.

Measure and the other display toggles stay in Layers.
