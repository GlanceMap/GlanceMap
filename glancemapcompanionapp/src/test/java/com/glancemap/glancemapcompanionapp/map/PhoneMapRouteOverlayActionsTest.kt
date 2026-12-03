package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapRouteOverlayActionsTest {
    @Test
    fun renamingRouteOpensTheGpxDialogAndPointBInvalidatesTheCurrentRequest() {
        val dialogs = PhoneMapContentDialogState()
        val analysis =
            PhoneMapRouteAnalysisState(
                PhoneMapRouteAnalysisSlots(
                    mutableStateOf(null),
                    mutableStateOf(null),
                    mutableStateOf(false),
                    mutableStateOf(null),
                    mutableStateOf(PhoneMapRouteAnalysisRequestState()),
                    mutableStateOf(null),
                    mutableStateOf(null),
                ),
            )
        val actions = phoneMapRouteOverlayActions(mutableStateOf(PhoneMapUiState()), analysis, dialogs, null)
        val item = PhoneMapGpxItem("route", "route.gpx", PhoneMapGpxTrack("route", emptyList()), true)
        val generation = analysis.slots.requests.value.generation
        actions.onRename(item)
        assertEquals(PhoneMapManagedContent.Gpx(item), dialogs.renameTarget)
        assertNull(actions.onOpenHike)
        actions.onSelectPointB()
        assertTrue(analysis.slots.selectingPointB.value)
        assertTrue(analysis.slots.requests.value.generation > generation)
        actions.onDismissAnalysis()
        assertEquals(false, analysis.slots.selectingPointB.value)
    }
}
