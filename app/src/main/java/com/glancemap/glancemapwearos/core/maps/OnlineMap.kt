package com.glancemap.glancemapwearos.core.maps

private const val ONLINE_MAP_PREFIX = "online:"
private const val OSM_CREDIT = "© OpenStreetMap contributors"

/** The maps the watch can load from the internet. Addresses and zoom limits match the phone's map list. */
internal enum class OnlineMap(
    val id: String,
    val displayName: String,
    val credit: String,
    val maxZoom: Int,
    private val address: String,
    /** Shown for as long as the map is, for makers whose terms do not let the credit fade. */
    val permanentCredit: String? = null,
) {
    OPEN_TOPO_MAP(
        id = "opentopomap",
        displayName = "OpenTopoMap",
        credit = "$OSM_CREDIT, SRTM\n© OpenTopoMap (CC-BY-SA)",
        maxZoom = 17,
        address = "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
    ),
    OPEN_STREET_MAP(
        id = "openstreetmap",
        displayName = "OpenStreetMap",
        credit = OSM_CREDIT,
        maxZoom = 19,
        address = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
    ),
    CYCL_OSM(
        id = "cyclosm",
        displayName = "CyclOSM",
        credit = "CyclOSM\n$OSM_CREDIT",
        maxZoom = 20,
        address = "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
    ),
    ESRI_WORLD_IMAGERY(
        id = "esri_world_imagery",
        displayName = "Esri World Imagery",
        credit = "Esri, Vantor, Earthstar Geographics,\nand the GIS User Community",
        maxZoom = 19,
        address = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
        permanentCredit = "Powered by Esri",
    ),
    ;

    /** Stored in place of a map file path while this map is chosen. */
    val selection: String = ONLINE_MAP_PREFIX + id

    fun tileUrl(
        zoom: Int,
        x: Int,
        y: Int,
    ): String = address.replace("{z}", "$zoom").replace("{x}", "$x").replace("{y}", "$y")
}

/** The maps to list. The [chosen] one stays listed when hidden, so that it can still be switched off. */
internal fun listedOnlineMaps(
    hiddenIds: Set<String>,
    chosen: OnlineMap?,
): List<OnlineMap> = OnlineMap.entries.filter { it.id !in hiddenIds || it == chosen }

/** The map its row in the list stands for: the [chosen] one, else the one used last, else the first. */
internal fun onlineMapForRow(
    listed: List<OnlineMap>,
    chosen: OnlineMap?,
    lastUsedId: String?,
): OnlineMap? = chosen ?: listed.firstOrNull { it.id == lastUsedId } ?: listed.firstOrNull()

/** The online map that [selection] stands for; null for a map file or no map. */
internal fun onlineMapOf(selection: String?): OnlineMap? {
    val trimmed = selection?.trim() ?: return null
    return OnlineMap.entries.firstOrNull { it.selection == trimmed }
}

internal fun isOnlineMapSelection(selection: String?): Boolean = onlineMapOf(selection) != null

/** The chosen map as a file on the watch; null when there is none or when an online map is chosen. */
internal fun offlineMapPathOf(selection: String?): String? {
    val path = selection?.trim()
    return path?.takeIf { it.isNotEmpty() && !isOnlineMapSelection(it) }
}
