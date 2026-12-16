package com.glancemap.glancemapcompanionapp.map.poi

import kotlinx.coroutines.sync.Mutex

/**
 * Held by POI file changes that check a name and then act on it: Library renames and deletes, and the trip's
 * nights file. Without it, a Library rename could give the trip's file name to another file between the trip's
 * ownership check and its write or delete, which then replaced or removed the user's file. Imports and
 * downloads pick a free name on their own and do not hold it.
 */
internal val phoneMapPoiFileNameLock = Mutex()
