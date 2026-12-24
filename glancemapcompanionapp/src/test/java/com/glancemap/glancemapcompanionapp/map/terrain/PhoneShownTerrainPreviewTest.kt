package com.glancemap.glancemapcompanionapp.map.terrain

import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** A changed preview loads the 3D view again, so the one on screen has to stay the same behind another tab. */
class PhoneShownTerrainPreviewTest {
    private val shown = PhoneShownTerrainPreview()
    private val first = preview(terrainDataVersion = 1L)
    private val changed = preview(terrainDataVersion = 2L)

    @Test
    fun anotherTabKeepsTheViewThatWasShown() {
        shown.next(first, visible = true)

        assertSame(first, shown.next(first, visible = false))
        assertSame(first, shown.next(first, visible = true))
    }

    @Test
    fun aMapChangedOnAnotherTabIsLoadedOnReturn() {
        shown.next(first, visible = true)

        assertSame(first, shown.next(changed, visible = false))
        assertSame(changed, shown.next(changed, visible = true))
    }

    @Test
    fun aViewClosedBehindAnotherTabIsLetGo() {
        shown.next(first, visible = true)

        assertNull(shown.next(null, visible = false))
        assertNull(shown.next(changed, visible = false))
        assertSame(changed, shown.next(changed, visible = true))
    }

    private fun preview(terrainDataVersion: Long) =
        PhoneWorldWindPreview(
            map = null,
            onlineProvider = PhoneMapRendererCatalog.mainOnlineRasterProvider,
            onlineElevationEnabled = false,
            theme = PhoneOfflineThemeCatalog.defaultConfig,
            demSource = PhoneMapSettings().demSource,
            terrainDataVersion = terrainDataVersion,
            camera = defaultPhoneMapCamera,
        )
}
