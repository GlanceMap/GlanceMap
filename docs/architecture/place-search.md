# Companion place and address search

Search runs while you type: once the text has at least three characters and typing pauses for
350 ms, `PhoneMapSearchController` submits it, biased to the map centre. Each edit cancels the
pending pause and any running search, so a burst of typing sends only the last text. The
keyboard Search action still submits at once from two characters, or just closes the keyboard
when a search for the same text is already running. While a new search runs, the previous
results stay visible; an empty partial reply does not blank them, and the final reply replaces
them. The Online chip controls all online geocoding; offline search remains limited to
downloaded POI files. Search text, addresses and result coordinates are not written to
diagnostic logs.

The search panel uses the map popup card shell (white, 20 dp corners, soft shadow). Its header
holds the Online chip (a switch for screen readers, labelled "Search online"), the search status
and a round close button. Each result has an icon tile, a star for your downloaded POIs and a
pin for online places, its details and its distance from the map centre.

`PhoneMapSearchRepository` retains its local POI search and delegates online lookup to
`PhoneOnlinePlaceSearch`. Worldwide place/address search still uses Photon. French postal
addresses are first checked against IGN's Géoplateforme geocoder using its BAN address index:

- An eligible query begins with a house number followed by a full French street type
  (such as rue, avenue, boulevard or chemin) and includes a five-digit postcode. This is
  a conservative dispatch rule, not a global country detector. Partial addresses,
  abbreviations and other queries continue through Photon.
- The documented `/geocodage/search` request sets `index=address`, `type=housenumber`,
  `postcode` and `limit=5`. It needs no Google project, payment setup or API key.
- Results must be point geometry with valid longitude/latitude, the requested number
  and postcode, a house-number result type and a score of at least 0.8. Malformed,
  approximate and mismatched records are not promoted to exact address results.
- No accepted address, a timeout, a malformed response or an HTTP failure falls back
  to Photon. Cancellation propagates and never starts a fallback request.
- Requests use HTTPS without redirects, a four-second call deadline and the existing
  cancellable, 256 KiB bounded search response reader. A 32-entry in-memory cache avoids
  repeated identical calls. Online lookup and parsing stay on the IO dispatcher.

Address labels retain provider-supplied house numbers. BAN adds its validated house
number when the returned name contains only the street, without duplicating an existing
number or suffix. Photon uses the full address when its name repeats the street; named
places retain their name and address details. Street-only results never borrow a house
number from the search query.

BAN result IDs are prefixed `ban:`. Result details retain `IGN / Base Adresse Nationale`
so source credit survives the existing selected-result popup and state restoration.
The search panel shows the BAN / Licence Ouverte 2.0 attribution and documentation link
when BAN results are present; Photon retains its OpenStreetMap attribution otherwise.
No Google SDK or credential configuration was added.

This does not change routing, route discovery providers, offline maps, recording, GPS
subscriptions or watch behavior. Address selection uses the existing map result callback.

## Order of the results

The online order is Photon's, biased to the map centre, with one correction (`orderPhoneMapSearchResults`).
Photon prefers the exact spelling and hardly weighs distance, so "avila" typed without its accent listed villages
in the Philippines and the United States and a pet shop before the city of Ávila. Results whose whole name is the
searched text, ignoring accents and case, are therefore sorted among themselves: towns, regions and natural
features such as peaks before shops, stops and streets, then the nearest to the map centre in steps of 10 km.
Results with another name keep their place in the list, because sorting everything by distance put the town of
Chamonix-Mont-Blanc below small namesakes. The correction only reorders the 20 results Photon returned; it cannot
add a missing one. Weather's place search uses the same order, and without a place to search around it only moves
towns up.

Downloaded POIs that match are sorted by distance and mixed in one by one, POI first. French postal addresses
found by IGN's geocoder keep its order.

## Official sources checked on 2026-10-17

- [IGN geocoding service and public usage limit](https://cartes.gouv.fr/aide/fr/guides-utilisateur/utiliser-les-services-de-la-geoplateforme/geocodage/)
- [OpenAPI parameters](https://data.geopf.fr/geocodage/openapi)
- [BAN migration from the retired API Adresse endpoint](https://adresse.data.gouv.fr/outils/api-doc/adresse)
- [BAN free reuse and source-credit requirements](https://doc.adresse.data.gouv.fr/docs/documentation-generale/utiliser-la-base-adresse-nationale/foire-aux-questions)

The public service is limited to 50 requests/second per IP. Automated tests use synthetic
fixtures and injected provider functions, not live endpoints. Live checks verify the
supplied failing address resolves to its house number through IGN while Photon returns
the street. Public service availability and dataset completeness are not guaranteed.
