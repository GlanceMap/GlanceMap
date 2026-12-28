package com.glancemap.glancemapwearos.presentation.features.poi

import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.data.repository.SyntheticTopGroup
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiSubfolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PoiCategoryLabelsTest {
    @Test
    fun `every app-owned synthetic heading has a resource while imported labels pass through`() {
        SyntheticTopGroup.entries.forEach { group ->
            assertNotNull(group.label, poiCategoryNameRes(group.label))
        }
        assertNull(poiCategoryNameRes("User-supplied refuge category"))
    }

    @Test
    fun `every shared folder has its own name and an icon`() {
        val ids = PoiFolder.entries.map { it.id } + PoiSubfolder.entries.map { it.id }

        assertEquals(ids.toSet(), poiFolderAppearances.keys)
        val labels = poiFolderAppearances.values.map { it.label }
        assertEquals(ids.size, labels.toSet().size)
        val folder = PoiCategoryUiState(PoiFolder.WATER.id, "Water", null, 0, hasChildren = true, enabled = true)
        assertEquals(R.string.poi_folder_water, poiCategoryLabelRes(folder))
        assertEquals(R.string.poi_water, poiCategoryLabelRes(folder.copy(id = SyntheticTopGroup.WATER.syntheticId)))
    }
}
