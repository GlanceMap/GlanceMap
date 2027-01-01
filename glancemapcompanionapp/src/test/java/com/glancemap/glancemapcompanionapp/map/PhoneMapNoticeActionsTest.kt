package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.controls.phoneMapNoticeActions
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreErrorCategory
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderError
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRendererRole
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapNoticeActionsTest {
    @Test
    fun dismissingEachNoticeOnlyClearsItsOwnState() {
        val offline = mutableStateOf<PhoneOfflineMapError?>(PhoneOfflineMapError.INVALID)
        val failure =
            PhoneMapLibreRenderError(
                providerId = "provider",
                source = PhoneOnlineMapSource.OPEN_STREET_MAP,
                role = PhoneMapLibreRendererRole.BASE,
                generation = 1,
                category = PhoneMapLibreErrorCategory.RENDER,
            )
        val renderErrors = mutableStateOf(PhoneMapLibreRenderErrorState(baseError = failure))
        val location = mutableStateOf<Int?>(123)
        val actions = phoneMapNoticeActions(offline, renderErrors, location, hikeController = null)
        actions.onDismissOffline()
        assertNull(offline.value)
        assertEquals(failure, renderErrors.value.baseError)
        assertEquals(123, location.value)
        actions.onDismissRenderErrors()
        assertEquals(PhoneMapLibreRenderErrorState(), renderErrors.value)
        assertEquals(123, location.value)
        actions.onDismissLocation()
        assertNull(location.value)
        actions.onDismissHike()
    }
}
