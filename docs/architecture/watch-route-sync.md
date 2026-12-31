# Watch route sync (phone side)

The watch sends finished GPX recordings and routes to the phone over a Wear
channel whose path carries a transfer id, the file's SHA-256 and its sanitized
name. `WatchGpxExportListenerService` writes the stream to a temporary file in
the GlanceMap storage folder (`watch-gpx-exports`, which follows the internal or
SD card setting), and rejects it when the checksum does not match. The stored
file name replaces characters that FAT and exFAT SD cards refuse (`: * ? " < > |
\ /` and control characters) with `-`, because recording titles carry times such
as `14:30`; the route keeps the original name. The stored name depends only on
the name the watch sends, and a kept copy with the same checksum is reused, so a
retried recording does not leave numbered duplicates. A failed receive logs
`export failed <exception> stage=<request|receive|verify|store> storage=<INTERNAL|EXTERNAL>`
and, for I/O errors, `reason=<errno>`, never the path or file name.

A verified file is imported straight into the route library with
`RouteLibraryRepository.importWatchRoute`. The route's export id is
`watch:<sha256>`, so a file the watch sends again is recognised and not stored
twice. GlanceMap recording metadata marks the route as a recording; any other
GPX becomes a planned route. The Library marks a route by whether a watch still
holds it (see "On the watch" below), not by where it came from.

After a successful import the received copy is deleted, so the route library
holds the only copy. Files are no longer copied to Downloads; the notification's
Save copy action exports one on request. If import fails, the received file is
kept and appears in the Library for a manual import, which marks a recording by the
same metadata (`isWatchRecording`), so it stays a recording. Its notification shares the
kept file through `phoneRouteShareUri`, which copies it to the cache first when it
sits on an SD card that FileProvider does not cover.

One notification covers every route added while it stays open, counting them in
its extras. `RouteLibraryUpdates` tells open screens to reload when a background
receive changes the library.

## Watch activity sync

The phone can list the watch's recordings and ask for the ones it is missing.
The wire format is `WatchActivitySyncCodec` in `:transfercontract`, a
line-based format shared by both apps:

- `PATH_LIST_WATCH_ACTIVITIES` (phone to watch) carries a request id and the
  phone's automatic import setting. `WatchActivityPhoneSync` on the watch saves
  the setting and replies on `PATH_LIST_WATCH_ACTIVITIES_RESULT` with up to 300
  recordings: file name, title, save time, distance, duration, size and SHA-256.
  A recording renamed on the watch gets another SHA-256, because its title is
  inside the file. `GpxRenameHistory` keeps the earlier ones and the reply adds
  them, so a phone that already has the recording does not import it again.
  Checksums and stats are cached per file until its modification time or size
  changes, so only new files are parsed. The watch's other GPX files, the
  planned routes, follow as `route=` lines carrying only their SHA-256 (up to
  300, about 21 KB). An older phone ignores those lines and an older watch
  sends none, so either app can be updated first. MessageClient refuses
  payloads over 100 KiB, and file names and titles have no length limit, so
  the counts alone did not keep the reply below it: 300 long-named recordings
  and 300 routes came to 108,620 bytes. The reply keeps only the lines that fit
  in 96 KiB (`MAX_REPLY_BYTES`), recordings before routes, so routes go first.
  The watch lists its newest files first, so recordings that do not fit are
  the oldest.
- `PATH_SEND_WATCH_ACTIVITIES` (phone to watch) names the files to send. The
  watch sends them one after another through the existing watch GPX export
  channel, so the import above verifies, imports and deduplicates them as
  before. Names not in the watch's GPX folder are ignored.

On the phone, `WatchActivitySyncClient` finds every reachable watch by its
`glancemap_wear_app` capability, asks them all at once with one request id per
watch, and listens for the replies only while a request is open, outside
`FileTransferService`. Watches that do not answer within 20 seconds are left out
of that list, and the diagnostics line says why: `reason=no_reply` when nothing
came back on the result path (a watch build without this request, a reply that
failed to send, or a catalog read longer than the wait), `undecodable_reply` when
the reply was in a format the phone cannot read, `other_request` when it answered
an older request. A watch built before the 96 KiB reply cap (12 Dec 2026) could
build replies over the 100 KiB message limit; their send failed on the watch and
the phone saw `no_reply`. Only watches paired with this phone are reachable, so other
people's watches nearby never appear. A recording counts as on the phone when
a route has the export id `watch:<sha256>`. `PhoneWatchActivitySyncViewModel`
lists the watch each time the Library opens, except that after a list found no reachable watch,
opening the Library again does not ask for two minutes (`refreshOnOpen`, `NO_WATCH_RETRY_MS`), and after
no reachable watch answered, for ten minutes (`NO_REPLY_RETRY_MS`); Refresh,
opening the sheet and the automatic import switch still list at once. The Routes tab then shows a banner
while recordings are missing, and **Sync with watch** in its ⋮ menu opens a
sheet to tick which ones to import. The list takes the height the sheet has left, so the
automatic import toggle and the Cancel/Import buttons always show. This week's recordings start ticked and
older ones do not. A row stays "Copying…" until its route appears, and is marked
as not arrived after two minutes. When the file reaches the phone but cannot be
saved or imported, `WatchGpxExportFailures` tells the open sheet at once and the
row shows that it could not be saved, ready to retry; the other recordings in the
same request carry on. A retry's timeout is not cut short by an earlier request's. With two or more paired watches, the sheet
shows one chip per watch with what it still holds for this phone, and imports
are asked from the watch they were listed on. The banner counts every watch,
and a recording held by two watches counts once.

## On the watch

A Library GPX that a listed watch holds shows a watch icon before its name
("On watch"), whether it was recorded there or sent to it. The phone sends a GPX
unchanged and the watch verifies its checksum on arrival, so a Library GPX is on
the watch when its SHA-256 is among the listed recordings and routes
(`WatchActivitySyncUiState.watchShas`). A route imported from the watch is first
matched by the checksum in its export id; other GPX are hashed
(`rememberLibraryOnWatchKeys`), once per file version for the app's lifetime:
a saved route's id, file and summary, a received file's export id, or a folder
document's size and modification time. Nothing is hashed until a watch is known
to hold a file.

What each watch holds is kept between app starts (`WatchHeldGpx`), so the icon
does not depend on the watch answering now. A list replaces what was known of
that watch, so a route deleted on it loses the icon the next time the Library
lists it. A file the watch sends by itself is added when it arrives, and also
ends the wait before the Library asks again. A watch not heard from for 30 days
is forgotten.

**Import new activities automatically** (on by default) has two halves. The
watch sends each recording right after it is saved, through
`RecordingRuntimeDependencies.onRecordingSaved`, when the phone last told it
the setting is on. Every listed watch learns the setting. When the phone imports
missing recordings automatically, each one is asked from the first watch that
holds it. That send is a single attempt; a recording missed while the
phone was away is imported when the phone next lists the watch. Automatic
import only takes recordings saved after the setting was turned on, so older
ones wait in the sheet instead of all arriving at once. The watch keeps its
copies; nothing is deleted on either side.

`mycreation` POI sync is not part of this flow yet.

## Using the phone without a watch

The menu's **Watch** switch (`PhoneWatchUsage`, on by default) lets the phone
app run alone. When it is off, the main screen does not bind
`FileTransferService`, so there is no watch search, transfer, Live Hike sync or
Live Hike snapshot traffic. `WatchGpxExportListenerService` and
`DiagnosticsEmailListenerService` are disabled as components, so Play services
does not wake the app for watch exports or diagnostics requests. The Library
skips the paired-watch query and hides watch actions, and the Send to watch and
Live Watch screens leave the menu. Turning the switch on restores the components
and binds the service again. Routes a watch sends while the switch is off are
not received; they arrive when the watch sends them again.
