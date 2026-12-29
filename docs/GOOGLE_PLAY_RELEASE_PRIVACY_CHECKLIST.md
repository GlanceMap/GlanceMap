# Google Play Privacy Release Checklist

Last reviewed: 2026-05-31

This checklist is a repo-side release aid for GlanceMap. It is not the public privacy policy.

## Official Google Play references

- Developer Program Policy: https://support.google.com/googleplay/android-developer/answer/16070163?hl=en
- Data safety form help: https://support.google.com/googleplay/android-developer/answer/10787469?hl=en
- Sensitive permissions and APIs: https://support.google.com/googleplay/android-developer/answer/16558241?hl=en
- Native debug symbols: https://developer.android.com/build/include-native-symbols

## Useful Play definitions

- Google Play defines "`collect`" in the Data safety form as transmitting data off a user's device.
- Data processed only on-device does not need to be disclosed as collected in the Data safety form.
- The Data safety form must describe the sum of all behaviors across all artifacts currently distributed under the same package on Google Play.

Repo-specific inference:

- Based on the current source, on-device navigation/location handling that stays on-device likely does not count as "`collected`" for the Data safety form.
- Re-check that conclusion if a release build sends location, diagnostics, analytics, or telemetry off-device.

## Current repo audit

- Public privacy policy source file: `licenses/PRIVACY_POLICY.md`
- GitHub Pages privacy policy page source: `docs/privacy-policy.md`
- Planned public privacy policy URL:
  `https://glancemap.github.io/GlanceMap/privacy-policy/`
- The current policy text covers:
  - app name and privacy contact,
  - personal/sensitive data types accessed and used,
  - off-device sharing/transmission paths and parties,
  - security handling notes,
  - retention/deletion behavior.
- No account creation or sign-in flow was found.
- No ads SDK or ad flow was found.
- The companion app declares `ACCESS_BACKGROUND_LOCATION` and asks for it only when the user starts Live Tracking; the user can decline and still start. The watch app does not declare it.
- Watch app requests location permissions for foreground navigation features.
- Companion app requests Bluetooth and notification permissions for watch discovery and transfer UX, and location permissions for the map, recording, guidance, weather at the current position, and Live Tracking.
- Third-party network requests exist for user-requested POI, routing, terrain downloads, and route weather. Route weather sends a GPX-derived coordinate and optional GPX elevation to Open-Meteo only when the user chooses to load or refresh a forecast in the foreground; it does not use the phone's live location. The returned forecast and fetch time are retained only in bounded, app-private companion storage for offline use. Weather on the map sends a grid of up to 256 coordinates around the planned activity or the middle of the map (which may be near the phone), only when the user turns the layer on, opens, changes, closes or hides an activity while it is on, or refreshes it.
- The optional Rain radar, Lightning, Snow cover and Heat hotspots overlays send the viewed map tile bounds to NOAA/NWS (radar, United States), EUMETSAT (`view.eumetsat.int`, lightning, Europe and Africa) or NASA GIBS (snow and hotspots); the radar in Europe requests the matching parts of the EUMETNET OPERA image from EUMETSAT. Each service is also asked for its latest image time. One of them can be on at a time, on the 2D base map, online or offline, and only with internet. All are off until the user selects them, and none is available as an offline download.
- Showing, comparing or previewing an online map sends the viewed map tile coordinates to that map's provider; the default is OpenTopoMap. The optional Hiking routes, Winter routes, Ski pistes, GPS traces, Parks and reserves, Wildlife quiet zones and Names overlays do the same for theirs, also over an offline map, and are off until the user selects them. Parks and reserves send the viewed tile's bounds to IGN (France), the Swiss federal geoportal, the Bavarian Environment Agency (`www.lfu.bayern.de`) or the Norwegian Environment Agency (`kart.miljodirektoratet.no`), and Wildlife quiet zones to the Swiss federal geoportal; each only while its country is on the visible map. While Tyrol is on the visible map, Wildlife quiet zones also read all of Tyrol's zones at once from Esri's ArcGIS Online (`services3.arcgis.com`), where the province publishes them, without a map position. The privacy policy lists every host.
- Find trails sends the area shown on the map, and the trails it reads, to Waymarked Trails while its tab is open. Where the area reaches Switzerland or Liechtenstein, it also sends the area, and the lines of the routes it reads heights for, to the Swiss federal geoportal (`api3.geo.admin.ch`). The Source filter switches either off. Bavaria's trails are a file of about 79 MB from `geodaten.bayern.de`, downloaded only after the user agrees and the same for everybody; it sends no area, and searches in it stay on the phone.
- Optional online routing (off by default) sends the route points to BRouter. They can include the phone's current position, so check that the Data safety form covers it.
- The optional Sea marks overlay sends the viewed map tile coordinates to OpenSeaMap, and the optional Open Waters: Seamap map sends them to Open Waters and VersaTiles. Both are off until the user selects them, and neither is available as an offline download.
- Optional companion Live Tracking sends location, participant/group settings, optional emails, optional GPX route, and optional comments to Arkluz when the user starts or updates a tracking session, or, with the opt-in "Start with REC" setting (off by default), starts a phone recording.
- User-initiated diagnostics export exists and may include device, crash, transfer, and location-related troubleshooting details.
- Firebase release setup documentation exists, but `google-services.json` was not found in either app module in the checked-in repo state.

## In-app privacy access points implemented in this repo

- Watch app: `Settings` -> `Licenses` -> `Privacy Policy`
- Companion app: main screen -> `6. Help & Privacy` -> `Privacy policy`

## Health Connect permissions to declare

The companion only writes: when the user sends a recorded activity, or, once the user turns on automatic sending, when
a new recording is saved on the phone. It asks for no read permission and no background permission. Google Play needs these in the Health apps declaration before a build with them can be released:

| Permission (`android.permission.health.`) | Why |
|---|---|
| `WRITE_EXERCISE` | The recorded workout: type, title, start, end, pauses, and pedalling cadence on a bike. Required. |
| `WRITE_EXERCISE_ROUTE` | The recorded GPS route of that workout. |
| `WRITE_DISTANCE` | The distance recorded. |
| `WRITE_ELEVATION_GAINED` | The elevation gain recorded. |
| `WRITE_ACTIVE_CALORIES_BURNED` | The active calories GlanceMap estimated for the recording. |
| `WRITE_TOTAL_CALORIES_BURNED` | The total calories GlanceMap estimated for the recording. |
| `WRITE_HEART_RATE` | Heart rate recorded from the watch or a chest strap. |
| `WRITE_SPEED` | Speed at each recorded point. |
| `WRITE_STEPS` | Walking cadence in steps a minute, which Health Connect keeps under Steps. No step count is written. |
| `WRITE_POWER` | Power recorded from a connected sensor. |

All but `WRITE_EXERCISE` are optional for the user.

## Release-time checks

1. Enable GitHub Pages from repository settings with source
   `Deploy from a branch`, branch `main`, folder `/docs`.
2. Publish the privacy policy at a stable public HTTPS URL and place the same URL in the Play Console privacy policy field.
   - GitHub Pages is acceptable for this if the page is active, public,
     non-geofenced, and renders as a normal web page rather than a PDF or
     editable document view.
3. Keep the hosted text in sync with `licenses/PRIVACY_POLICY.md`.
4. Complete the Data safety form for the total behavior of every artifact currently distributed for `com.glancemap.glancemapwearos`.
5. Re-review the Data safety form before release if you add `google-services.json`, enable Firebase, add any new SDK, or start transmitting new data off-device.
6. Re-review whether user-initiated diagnostics export changes your Data safety answers, especially for crash logs, app info, and any location-related telemetry captured in support files.
7. Re-review whether any user-selected or location-derived bounding box requests to third-party services should be reflected in your Play disclosures for the exact shipped flow.
8. Re-review Live Tracking Data safety answers when Arkluz payloads, retention, or configured endpoint change.
9. Do not claim stronger security than the app actually provides. In particular, the current local phone-to-watch Wi-Fi transfer is token-protected but uses local HTTP, not end-to-end encrypted internet transport.
10. If Play Console shows the native debug symbols warning, check
   `docs/GOOGLE_PLAY_NATIVE_SYMBOLS.md`. The current Gradle release config
   already enables `SYMBOL_TABLE`; Play may still warn when the only bundled
   native library is the already-stripped AndroidX `libandroidx.graphics.path.so`.
11. Re-review the Data safety form and Open-Meteo's applicable terms before any
    release that includes route weather. The current integration transmits a
    GPX-derived coordinate and optional elevation only after an explicit user
    action; verify the disclosure and the provider arrangement remain accurate
    for the exact shipped flow.
12. Complete the Play Console declaration for background location (companion Live
    Tracking), including its short video, and the declaration for precise
    location, which is mandatory from 2027-01-27. Keep both consistent with the
    privacy policy and the store listing:
    https://support.google.com/googleplay/android-developer/answer/9799150 and
    https://support.google.com/googleplay/android-developer/answer/17033915

## Practical submission note

The current repo implementation gives you:

- a user-facing privacy policy document,
- an in-app privacy policy entry point in both apps,
- and a source-controlled checklist for Play review prep.

You still need to host the policy publicly before submitting to Google Play.
