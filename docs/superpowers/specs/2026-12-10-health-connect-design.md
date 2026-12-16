# Health Connect activity sharing

## Goal
Allow a user to send a completed GlanceMap phone or watch activity to Health Connect from the companion app, with connection and permissions controls in General settings.

## Approaches
- User-selected sharing from the existing activity library: explicit consent per activity, a small first implementation and access to older activities. Recommended for the first version.
- Automatically share each new recording: more convenient, but needs durable background work, retry and duplicate handling for both phone recording and watch imports. Defer until manual sharing works reliably.

## Design
The companion requests the minimum Health Connect write permissions for exercise sessions and GPS routes. General settings displays availability and permission status and offers the system permission flow. A completed activity's library action sends its recorded session and available timestamped route points. Unsupported, missing or invalid recording data produces a clear error without changing the saved GPX. Existing planned routes are not silently treated as recordings.

A stable activity identifier and Health Connect client record ID prevent repeated sends from creating duplicate sessions. If the required permission is denied or later revoked, the app explains that the activity was not shared and permits retry. Source recording and watch-to-phone transfer behavior stay unchanged. Health Connect data can be consumed by compatible apps with their own permissions; display in any particular app is not guaranteed.

## Validation
Cover recording-to-session mapping, route timestamps and coordinates, missing data, duplicate sends, denied permissions and availability. Run focused tests and the repository quality gate. Verify the permission and sharing flow on a real Android device with Health Connect; check a compatible consuming app separately. Play Console health-data declarations and privacy information must match the final permissions before release.

## Later work
Strava authorization requires a separately agreed backend. Automatic sharing, and historical bulk import are outside this first version. The other recorded measurements were added later: see
`docs/architecture/trailcore.md`.
