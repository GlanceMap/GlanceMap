# Phone GPS chip capture

Shows how often the phone's GPS chip works while GlanceMap on the phone is not the one asking, mainly while the
watch records through the phone's location (GPS source Auto, phone connected).

## How it runs

- Debug capture → **Battery only** → **Track phone GPS chip** (off by default, chosen before the capture starts).
- `diagnostics/PhoneGnssCaptureService.kt` is a foreground service of type location with a notification. It runs
  from the start to the end of the capture, so the battery samples of that capture also continue in the background.
- It registers a `GnssStatus` callback only. It never requests a location and holds no wake lock. Samples and
  minute lines therefore still spread out while the phone's processor sleeps.
- It needs precise location permission. When it cannot run, the capture says why:
  `event=gnss_activity_unavailable reason=no_fine_permission|start_refused|foreground_refused|register_failed`.
- If Android ends the process, the service is not restarted in the background; reopening the app within an hour
  resumes the capture and starts it again, with new totals.

## What it writes

`[PhoneGnss] event=gnss_activity window_s=… wakes=… engine_starts=… engine_stops=… active_s=… active_pct=…
longest_sleep_s=… statuses=… used_avg=…`, about once a minute, and a `Phone GPS chip` report section with the totals
(wakes per hour, active share, longest sleep). `diagnostics/PhoneGnssActivityCounter.kt` does the counting:

- The chip reports satellite status about once a second while it works. A report after at least 5 s of silence is a
  **wake**; time between closer reports is **active** time. An always-on chip shows one wake and about 100% active.
- `engine_starts` and `engine_stops` are Android's own engine events. Some chips sleep between sparse fixes without
  them, so read wakes and active time first.
- `longest_sleep_s` includes silence that began in an earlier window.

No line carries a position. The callback reports the chip, not who asked for it: another app using GPS looks the
same, so close map and sport apps during a comparison.

On the watch, each periodic energy sample carries `phoneConnected=true|false|na`, asked at that moment, next to
`gpsBackend` and the fix counts.

## Not validated yet

That a phone delivers satellite status to this service while only another app or the watch uses GPS, screen off, has
not been checked on a device, nor has the cost of listening. Do a 10-minute trial first: `statuses=0` throughout
while the watch gets fixes through the phone means the phone does not report it.
