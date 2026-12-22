package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLibreShownStyleTest {
    private val seamap = style(PhoneOnlineMapSource.OPEN_WATERS_SEAMAP)
    private val openTopo = style(PhoneOnlineMapSource.OPEN_TOPO)
    private val cyclOsm = style(PhoneOnlineMapSource.CYCLOSM)

    @Test
    fun rasterMapsReplaceEachOtherInTheSameView() {
        val shown = PhoneMapLibreShownStyle(openTopo).showing(cyclOsm)

        assertEquals(PhoneMapLibreShownStyle(cyclOsm, viewNumber = 0), shown)
    }

    @Test
    fun aMapWithItsOwnIconsOpensInTheSameViewAndLeavesWithIt() {
        val onSeamap = PhoneMapLibreShownStyle(openTopo).showing(seamap)
        assertEquals(0, onSeamap.viewNumber)

        assertTrue(onSeamap.needsFreshViewFor(openTopo))
        val after = onSeamap.showing(openTopo)

        assertEquals(PhoneMapLibreShownStyle(openTopo, viewNumber = 1), after)
        assertFalse(after.needsFreshViewFor(cyclOsm))
    }

    @Test
    fun anotherCreditLineKeepsTheView() {
        assertFalse(PhoneMapLibreShownStyle(seamap).needsFreshViewFor(seamap.copy(additionalAttribution = "Trails")))
    }

    private fun style(source: PhoneOnlineMapSource): PhoneMapLibreStyleKey =
        PhoneMapLibreStyleKey(
            source = source,
            provider = requireNotNull(PhoneMapRendererCatalog.providerForOnlineSource(source)),
            additionalAttribution = null,
        )
}
