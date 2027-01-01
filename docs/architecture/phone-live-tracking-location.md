# Phone live-tracking location sharing

The phone recording and guidance service owns a fused-location request when either feature needs GPS. It publishes copies of the original Android location callbacks, their source interval, and the active subscription generation in process. The location object retains its original wall-clock time, monotonic time, speed, accuracy, and other provider fields. Stopping or replacing the source invalidates the previous generation; callbacks from an old service instance cannot publish to the new one.

While guidance uses GPS, starting, pausing, resuming or discarding a recording keeps the provider registration if the interval and batching are unchanged and the registration was active within the guidance display limit (`docs/location/THRESHOLDS.md`). Diagnostics then log `location_subscription_kept` instead of `location_subscription_started`. The generation still changes, so fixes queued before the change are dropped. Fixes measured before it but delivered later go to guidance and never to the recording. Without guidance, after a guidance Retry, or when the request changes or has gone quiet, the service registers again.

Live tracking uses a recent shared fix only while its source is active, its interval is no slower than live tracking's configured interval, and its age and reported accuracy satisfy the shared-source policy. The fix passes through the existing scheduled cadence admission, chronological ordering, quality gate, suspect confirmation, and accuracy-refinement pipeline. Shared callbacks do not increase the transmission frequency. An independent fused-location request is registered if the source stops, becomes stale or too slow, lacks permission, reports poor accuracy, or the live-tracking quality gate rejects or suspects the shared fix. Periodic watchdog checks restore fallback if callbacks stop without a lifecycle notification. The bounded refinement request remains independent and keeps its existing limits. Coarse fixes are always refined, and one that only repeats the previous position is not sent for up to three minutes. Repeated failed refinements slow live tracking's own fallback request until any usable fix arrives, including a refined one, unless recording or guidance already covers GPS; see `docs/location/THRESHOLDS.md`.

This changes request ownership, not a guaranteed hardware GPS fix count. Validate with recording and guidance starting, stopping, and changing cadence, including screen-off, poor GPS, permission loss, process recovery, and network outages. Compare battery use on the same phone and route before claiming savings.

Pending start, pause, and resume controls signal the retry worker when they are queued or restored.
The worker keeps the existing 30-second retry delay while controls are pending and waits without
periodic queue reads once they are delivered. Network recovery and stop handling remain unchanged.
`LiveTrackingControlSender` queues and sends these controls and shows their sync status;
`LiveTrackingRecoveryRunner` owns the network watch, the upload recovery job and this retry worker.
The service keeps the send mutex and the stop confirmation. A stop the server has not confirmed is tried again after
30 seconds, five times, then after 1, 2 and 4 minutes, then every 5 minutes (`LiveTrackingStopRetry`). A position store
that cannot be read counts as waiting positions, so a stop keeps it.

`LiveTrackingForeground` owns the service's foreground state. Android 12 and later can refuse a foreground service that
is restarted while the app is in the background, and Android 14 and later one without the location permission. The
service then stops instead of crashing: it asks not to be redelivered, because Android would only refuse it again, keeps
the saved session untouched and shows a notification with Resume and Stop. The Live Tracking page shows the same state,
also after a restart of the app. A stop the user asked for goes on without the notification.

The position queue migrates the existing preferences array into an atomic journal snapshot on
first use. The old preferences remain as a recovery reference; once the journal exists it is
authoritative and the old copy will not receive later updates. Enqueue, acknowledgement, and
failed-transmission changes append durable records. A partially written final record is discarded
on recovery; a malformed completed record blocks replay without replacing the journal. Malformed
legacy entries remain in snapshots. The journal compacts after at least 256 changes when the
number of changes exceeds the number of retained records. In-memory indexes preserve chronological replay, matching by point identity or
the original physical-fix fields, and do not evict unacknowledged points.

## GNSS engine diagnostics

Fused location may answer a sparse request from Wi-Fi or cell positions and stop the GNSS chip between fixes. On a Samsung SM-G892A recording at 20 s (2026-11-20), fixes had 18 m median accuracy against 3 m at 1 s, and 7 of 16 carried no speed. While phone diagnostics capture is active and this service holds its location request, `PhoneRecordingGnssMonitor` registers a `GnssStatus` callback and logs `gnss_engine_started` / `gnss_engine_stopped`, `gnss_first_fix`, and `gnss_status` lines (visible and used satellites, mean used C/N0). Status lines are limited to one per 5 s, except the first report after at least 5 s of silence, which is always logged with `silence_before_ms`; repeated silences show the chip sleeping between fixes. The callback is not registered without capture or without fine location permission, nothing is attached to recorded points (fused fixes do not say which satellites they used), and no recording or guidance decision reads it.

## Arkluz JSON batch API (development endpoint only)

When the session's tracking URL is the Arkluz development endpoint (`https://arkluz.com/dev/trk`), every location send uses one JSON POST (`Content-Type: application/json`) instead of the legacy query-parameter GET. Session fields (`group`, `user`, `pass`, `email`, `alert`, `alarm`, `action`) come from the last point, and `points` always carries at least one point; a start, stop, pause or resume control is sent with exactly its own point. Network catch-up sends up to `LIVE_TRACKING_POSITION_REPLAY_BATCH_SIZE` (25) of the oldest replayable queued points of the same session in one call, and acknowledges them in the journal only after the call succeeds; a failure keeps the whole batch queued for the next attempt. Production and custom URLs keep the legacy one-point GET, which Locus also uses.

Not yet confirmed with Arkluz, and to be checked against the development server before enabling it elsewhere: `time` is sent in epoch seconds as documented (the legacy GET sends milliseconds); `date_id` is sent as a top-level field for pause and resume; the response uses the legacy `OK` format; a batch is stored entirely or not at all; and the server tolerates a batch resent after a timeout.

## Starting with a recording

"Start with recording", in the live tracking setup, starts live tracking with each new phone recording and stops it when
the recording is saved or discarded. `LiveTrackingWithRecording` follows `PhoneRecordingSessionStore` from the
application, so every way to start a recording counts; `LiveTrackingRecordingFollower` holds the rules:

- A recording restored after the process was killed is not a new one, so it starts nothing.
- Pausing the recording, also automatically, leaves live tracking running.
- Only a session the recording started is stopped with it. One that was already running is left alone, and so is
  one started by hand after the hiker stopped the first.
- The start uses the saved setup and skips the optional background-location and battery questions that Start on the
  Live Tracking page asks. A planned route or comment is sent after the start, once, so that a missing network
  never holds back the tracking; if it fails, Send update on the page sends it.
- Android can refuse the start when the recording began with the app in the background; a message says so.

The Record header shows the state: a grey crossed icon (off), green (starts with recording) or red (live). Before a recording
a tap switches the setting, during one it starts live tracking, and while live or without a setup it opens the page.
