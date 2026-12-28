package com.glancemap.trailcore.poi

/**
 * The folders both apps show for the places of an OpenAndroMaps `.poi` file.
 *
 * Those files list each kind of place once per activity ("Drinking water" sits under Cycling, Hiking,
 * Camping and more), so the same places repeat many times. Here every kind has one place.
 *
 * [id] stands for the folder in saved choices, the same for every file. Never reuse or change one. It is
 * negative so that it cannot be mistaken for a category of a file.
 */
enum class PoiFolder(
    val id: Int,
    val title: String,
) {
    WATER(-100, "Water"),
    HUTS(-200, "Huts and camping"),
    NATURE(-300, "Nature and viewpoints"),
    FOOD(-400, "Food and shops"),
    TRANSPORT(-500, "Transport and parking"),
    SIGHTS(-600, "Sights and history"),
    SPORTS(-700, "Sports and leisure"),
    HEALTH(-800, "Health and services"),
    OTHER(-900, "Other"),
    ;

    companion object {
        private val byId = entries.associateBy(PoiFolder::id)

        fun ofId(id: Int): PoiFolder? = byId[id]
    }
}

/**
 * The sub-folders of [PoiFolder], in the order they are shown.
 *
 * [fileNames] are the names OpenAndroMaps uses, English part only and with its own spelling. Each name
 * belongs to one sub-folder. [title] is for logs and tests; each app has its own translated labels.
 */
enum class PoiSubfolder(
    val id: Int,
    val folder: PoiFolder,
    val title: String,
    vararg val fileNames: String,
) {
    DRINKING_WATER(-101, PoiFolder.WATER, "Drinking water", "Drinking water", "Water Fill Up"),
    SPRINGS(-102, PoiFolder.WATER, "Springs", "Springs"),
    WELLS_AND_TROUGHS(-103, PoiFolder.WATER, "Wells and troughs", "Water Wells", "WateringPlace"),
    ALPINE_HUTS(-201, PoiFolder.HUTS, "Alpine huts", "Alpine Huts"),
    WILDERNESS_HUTS(-202, PoiFolder.HUTS, "Wilderness huts", "Wilderness Huts"),
    SHELTERS(-203, PoiFolder.HUTS, "Shelters", "Shelter"),
    CAMPSITES(-204, PoiFolder.HUTS, "Campsites", "Camping Sites", "Caravan Sites"),
    PICNIC_AND_FIRE_PLACES(
        -205,
        PoiFolder.HUTS,
        "Picnic and fire places",
        "Picnic Places",
        "Grillplatz",
        "Public Grills",
        "PuplicFirepace",
    ),
    HOTELS_AND_RENTALS(
        -206,
        PoiFolder.HUTS,
        "Hotels and rentals",
        "Hotel,Guest Houses",
        "Hostel",
        "Apartments",
        "Chalets",
    ),
    PEAKS(-301, PoiFolder.NATURE, "Peaks", "Peaks"),
    VIEWPOINTS(-302, PoiFolder.NATURE, "Viewpoints", "Viewpoint"),
    WATERFALLS_AND_RAPIDS(-303, PoiFolder.NATURE, "Waterfalls and rapids", "Waterfalls", "Rapids"),
    CAVES(-304, PoiFolder.NATURE, "Caves", "Cave"),
    NATURE_RESERVES(-305, PoiFolder.NATURE, "Nature reserves", "Nature Reserves"),
    HUNTING_STANDS(-306, PoiFolder.NATURE, "Hunting stands", "Hunting Stand"),
    RESTAURANTS(-401, PoiFolder.FOOD, "Restaurants", "Restaurant", "Fast Food", "Biergarten"),
    CAFES_AND_BARS(-402, PoiFolder.FOOD, "Cafes and bars", "Cafes", "Bar", "Pubs", "Ice Cream Shops"),
    GROCERIES(
        -403,
        PoiFolder.FOOD,
        "Groceries",
        "Supermarkets",
        "Convenience",
        "Bakeries",
        "Butchers/Seafood",
        "Marketplace",
        "FarmShop",
        "Organics",
        "Beverages",
    ),
    OUTDOOR_AND_SPORTS_SHOPS(-404, PoiFolder.FOOD, "Outdoor and sports shops", "Sporting Goods", "Gas"),
    OTHER_SHOPS(
        -405,
        PoiFolder.FOOD,
        "Other shops",
        "Beauty",
        "Books",
        "Clothes",
        "Computer",
        "Dep.Store,Mall",
        "Electronic,HIFI",
        "Florists",
        "Hairdressers",
        "Hardware,DIY",
        "Laundries",
        "Optician Shops",
        "Opticians",
        "Pet Shop",
        "Shoes",
        "Ticketshops",
        "Tobacco Shops",
        "Beekeepers",
        "Carpenters",
        "Dressmakers",
        "Heating, Vent., AC",
    ),
    PARKING(-501, PoiFolder.TRANSPORT, "Parking", "Parking", "Entrances Underground Parking"),
    BUS_AND_TRAIN_STOPS(
        -502,
        PoiFolder.TRANSPORT,
        "Bus and train stops",
        "Bus Stations",
        "Bus Stops",
        "Railway Stations",
        "Railway Stations Small",
    ),
    BIKES(-503, PoiFolder.TRANSPORT, "Bikes", "Bicycle Shop", "Cycle Parking", "Cycle Rental", "Cycle Self Repair"),
    FUEL_AND_REST_AREAS(
        -504,
        PoiFolder.TRANSPORT,
        "Fuel and rest areas",
        "Fuel Stations",
        "Rest Areas",
        "Service Stations",
    ),
    CAR_SERVICES_AND_TAXIS(
        -505,
        PoiFolder.TRANSPORT,
        "Car services and taxis",
        "Car Rental",
        "Car Repair",
        "Car Wash",
        "Motorcycle Repair",
        "Taxi Stands",
    ),
    AIRPORTS_AND_HELIPADS(-506, PoiFolder.TRANSPORT, "Airports and helipads", "Airport Helipads", "Airports"),
    PLACES_OF_WORSHIP(-601, PoiFolder.SIGHTS, "Places of worship", "Church, Mosque, Temple, Basilika"),
    CASTLES_AND_RUINS(-602, PoiFolder.SIGHTS, "Castles and ruins", "Castles", "Ruins", "City Gates"),
    MONUMENTS_AND_MEMORIALS(
        -603,
        PoiFolder.SIGHTS,
        "Monuments and memorials",
        "Monuments",
        "Memorials",
        "Battlefields",
        "Boundary Stones",
    ),
    MUSEUMS_AND_ART(-604, PoiFolder.SIGHTS, "Museums and art", "Museums", "Artwork"),
    ATTRACTIONS(-605, PoiFolder.SIGHTS, "Attractions", "Attractions", "Zoo", "Theme Parks", "Observatory"),
    OLD_SITES_AND_MINES(
        -606,
        PoiFolder.SIGHTS,
        "Old sites and mines",
        "Archaeological Sites",
        "Mines",
        "Mines abandoned",
        "Bunkers",
        "Bunkers disused",
    ),
    CROSSES_SHRINES_CEMETERIES(
        -607,
        PoiFolder.SIGHTS,
        "Crosses, shrines, cemeteries",
        "Wayside Crosses",
        "Wayside Shrines",
        "Grave Yards",
    ),
    FOUNTAINS_AND_MILLS(-608, PoiFolder.SIGHTS, "Fountains and mills", "Fountains", "Watermill", "Watermills"),
    CLIMBING(-701, PoiFolder.SPORTS, "Climbing", "Climbing", "ClimbingAdventure"),
    SWIMMING(-702, PoiFolder.SPORTS, "Swimming", "Swimming", "Natural Swimming Area", "Public Bath", "Water Parks"),
    PADDLING(-703, PoiFolder.SPORTS, "Paddling", "Canoe", "Put-In", "Weir"),
    FREE_FLYING(-704, PoiFolder.SPORTS, "Free flying", "freeflying"),
    SPORTS_GROUNDS(
        -705,
        PoiFolder.SPORTS,
        "Sports grounds",
        "Pitches",
        "Sports Centers",
        "Stadiums",
        "Athletics",
        "BMX",
        "Basketball",
        "Beach Volleyball",
        "Cycling",
        "Equestrian",
        "Golf Courses",
        "Karting",
        "Motorsports",
        "Rugby",
        "Shooting",
        "Skateboarding",
        "skateboard",
        "Soccer",
        "Tennis",
        "Volleyball",
        "miniature golf",
        "Fitness Center",
        "Ice Rinks",
    ),
    PARKS_AND_PLAYGROUNDS(
        -706,
        PoiFolder.SPORTS,
        "Parks and playgrounds",
        "Parks",
        "Playgrounds",
        "Gardens",
        "Dog Parks",
        "Summer toboggan",
    ),
    GOING_OUT(-707, PoiFolder.SPORTS, "Going out", "Cinemas", "Theatre", "Nightclubs (Dancing)", "Community Centers"),
    TOILETS(-801, PoiFolder.HEALTH, "Toilets", "Toilets"),
    PHARMACIES(-802, PoiFolder.HEALTH, "Pharmacies", "Pharmacy"),
    DOCTORS_AND_HOSPITALS(
        -803,
        PoiFolder.HEALTH,
        "Doctors and hospitals",
        "Doctors",
        "Hospital",
        "Dentists",
        "Veterinary Clinics",
    ),
    EMERGENCY(
        -804,
        PoiFolder.HEALTH,
        "Emergency",
        "Defibrillator",
        "Emergency Access point",
        "Emergency Phone",
        "Fire Stations",
        "Police Station",
    ),
    BANKS_AND_ATMS(-805, PoiFolder.HEALTH, "Banks and ATMs", "Banks", "ATMs and Cashpoints"),
    POST_AND_PHONES(-806, PoiFolder.HEALTH, "Post and phones", "Post Box", "Post Office", "Public Telephone"),
    TOURIST_INFORMATION(-807, PoiFolder.HEALTH, "Tourist information", "InfoOffice", "Travel Agency"),
    SCHOOLS_AND_OFFICES(
        -808,
        PoiFolder.HEALTH,
        "Schools and offices",
        "Kindergarden",
        "Librarys",
        "School",
        "University",
        "Government Offices",
        "Townhall",
        "Border Controls",
    ),
    TOWNS_AND_VILLAGES(-901, PoiFolder.OTHER, "Towns and villages", "City", "Hamlet", "Island", "Suburb", "Village"),
    RADIO_MASTS(-902, PoiFolder.OTHER, "Radio masts", "Communication Towers"),

    /** Only for places that neither their name nor their folder can sort, so usually absent. */
    OTHER_PLACES(-999, PoiFolder.OTHER, "Other places"),
    ;

    companion object {
        private val byId = entries.associateBy(PoiSubfolder::id)

        fun ofId(id: Int): PoiSubfolder? = byId[id]
    }
}
