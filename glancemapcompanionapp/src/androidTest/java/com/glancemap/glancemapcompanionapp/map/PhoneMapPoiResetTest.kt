package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.gpx.resetVisibility
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSourceVisibilityPreferences
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapPoiResetTest {
    private val context =
        object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
            override fun getApplicationContext(): Context = this

            override fun getSharedPreferences(
                name: String,
                mode: Int,
            ) = super.getSharedPreferences("poi_reset_test_$name", mode)
        }

    @Before
    fun clear() {
        context
            .getSharedPreferences("phone_map_poi_source_visibility", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun resetPersistsDisabledSourcesAndClearsCategoryAndPointOverrides() {
        val preferences = PhoneMapPoiSourceVisibilityPreferences(context)
        preferences.setCategoriesEnabled("one.poi", setOf(7), false)
        preferences.setPoisEnabled("one.poi", setOf(20L), false)
        preferences.setPoisShown("one.poi", setOf(21L), true)
        preferences.resetVisibility(setOf("one.poi", "two.poi"))

        val reloaded = PhoneMapPoiSourceVisibilityPreferences(context)
        assertEquals(setOf("one.poi", "two.poi"), reloaded.disabledFileNames())
        assertEquals(emptyMap<String, Set<Int>>(), reloaded.disabledCategoryIds())
        assertEquals(emptyMap<String, Set<Long>>(), reloaded.hiddenPoiIds())
        assertEquals(emptyMap<String, Set<Long>>(), reloaded.shownPoiIds())
    }
}
