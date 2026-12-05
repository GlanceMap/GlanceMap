# Phone route library

The Library's Routes tab works like a file manager: routes live at the root or in
folders, and the user moves them with Move to folder. Placement is stored in
`PhoneLibraryOrganization` (SharedPreferences `phone_library_organization`), keyed by
`organizationKey()`; route files themselves never move.

## Filter chips

The chips read, left to right: the on-map counter, Planned, Recorded, Hike, Bike and,
where missions exist, Missions. Each one toggles.

Missions is a toggle chip like the others (`PhoneLibraryBrowseState.missions`); it
swaps the file list for the missions' day routes and keeps the same chip row above
them. Tapping a file chip from the mission list leaves it and turns that filter on.
