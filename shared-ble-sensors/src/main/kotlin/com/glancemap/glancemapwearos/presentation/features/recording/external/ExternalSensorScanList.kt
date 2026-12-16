package com.glancemap.glancemapwearos.presentation.features.recording.external

/**
 * Devices found by a scan, in an order that holds still while the user aims at one. Advertisements arrive many times
 * a second, so sorting by signal strength swaps rows under the finger and links the neighbouring device.
 *
 * Linked devices come first, then recognised sensors, then the rest. Each group keeps the order its devices were
 * found in, so a new sensor lands below the sensors already listed.
 */
internal class ExternalSensorScanList<T : Any>(
    private val isSensor: (T) -> Boolean,
) {
    private val byAddress = linkedMapOf<String, T>()
    private var linked = emptySet<String>()

    val devices: List<T>
        get() = byAddress.entries.sortedBy { (address, device) -> rank(address, device) }.map { it.value }

    /** Call before a scan, not during it: changing the linked devices moves rows. */
    fun keepFirst(addresses: Collection<String?>) {
        linked = addresses.mapNotNullTo(mutableSetOf()) { address -> address?.normalized() }
    }

    /** [build] gets the device as last seen, because a single advertisement may lack its name or services. */
    fun update(
        address: String,
        build: (previous: T?) -> T,
    ) {
        val key = address.normalized()
        val previous = byAddress[key]
        val device = build(previous)
        // A device recognised late joins below the sensors already listed instead of above some of them.
        if (previous != null && !isSensor(previous) && isSensor(device)) byAddress.remove(key)
        byAddress[key] = device
    }

    private fun rank(
        address: String,
        device: T,
    ): Int =
        when {
            address in linked -> 0
            isSensor(device) -> 1
            else -> 2
        }

    private fun String.normalized(): String = trim().uppercase()
}
