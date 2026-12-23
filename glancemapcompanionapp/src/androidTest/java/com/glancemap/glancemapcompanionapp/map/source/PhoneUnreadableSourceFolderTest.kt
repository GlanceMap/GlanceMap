package com.glancemap.glancemapcompanionapp.map.source

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapFolderSource
import com.glancemap.glancemapcompanionapp.map.poi.PhonePoiFolderSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** A linked folder the app cannot read now, such as one on an SD card that is not mounted yet. */
@RunWith(AndroidJUnit4::class)
class PhoneUnreadableSourceFolderTest {
    private val context = IsolatedPreferencesContext(InstrumentationRegistry.getInstrumentation().targetContext)

    @Before
    fun linkFoldersOnAMissingCard() {
        listOf(PHONE_MAP_FOLDER_PREFERENCES, PHONE_POI_FOLDER_PREFERENCES).forEach { name ->
            context
                .getSharedPreferences(name, Context.MODE_PRIVATE)
                .edit()
                .putString(PHONE_SOURCE_FOLDER_URI_KEY, MISSING_CARD_FOLDER)
                .commit()
        }
    }

    @After
    fun deletePreferences() = context.deleteAll()

    @Test
    fun theMapFolderStaysSelectedAndReportsTheError() {
        val source = PhoneOfflineMapFolderSource(context)

        assertEquals(PhoneOfflineMapError.FOLDER_PERMISSION_LOST, source.syncSelectedFolder().error)
        assertTrue(source.hasSelectedFolder())

        source.clearSelectedFolder()
        assertFalse(source.hasSelectedFolder())
    }

    @Test
    fun thePoiFolderStaysSelectedAndReportsTheError() =
        runBlocking {
            val source = PhonePoiFolderSource(context)

            assertTrue(source.syncSelectedFolder().folderUnreadable)
            assertTrue(source.hasSelectedFolder())

            source.clearSelectedFolder()
            assertFalse(source.hasSelectedFolder())
        }

    private class IsolatedPreferencesContext(
        base: Context,
    ) : ContextWrapper(base) {
        private val prefix = "folder-test-${UUID.randomUUID()}-"
        private val names = mutableSetOf<String>()

        override fun getApplicationContext(): Context = this

        override fun getSharedPreferences(
            name: String,
            mode: Int,
        ): SharedPreferences {
            names += name
            return super.getSharedPreferences(prefix + name, mode)
        }

        override fun deleteSharedPreferences(name: String): Boolean = super.deleteSharedPreferences(prefix + name)

        fun deleteAll() = names.toList().forEach(::deleteSharedPreferences)
    }

    private companion object {
        const val MISSING_CARD_FOLDER = "content://com.android.externalstorage.documents/tree/0000-0000%3AMaps"
    }
}
