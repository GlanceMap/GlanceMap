# Phone clock format (12/24-hour)

The user profile settings have a Time format choice: System (default), 24-hour or 12-hour
(`PhoneGeneralSettings.timeFormat`, stored as `time_format`). System follows the phone's own
12/24-hour setting.

`PhoneClockFormat` holds the resolved style as Compose state. `PhoneGeneralSettingsPreferences`
updates it whenever settings are loaded or saved, and `MainActivityMobile` loads them at start and
on every resume, so a change in the phone's settings shows up when the app returns.

Every displayed clock time reads it: hike plan, graph, stops, weather cards and sharing; route
weather; mission day schedules and weather; the checkpoint callout; and the time pickers' 12/24-hour
mode. Dates next to a time keep their own pattern or the locale's short date.

Stored times never change format. Hike and mission start times stay `HH:mm`
(`HIKE_TIME_FORMAT`, the mission time format), and `PhoneClockFormat.displayLocalTime` converts
them only for display. Diagnostic logs and file names keep their fixed 24-hour timestamps.
