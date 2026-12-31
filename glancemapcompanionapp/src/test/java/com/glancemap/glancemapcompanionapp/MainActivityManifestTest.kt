package com.glancemap.glancemapcompanionapp

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MainActivityManifestTest {
    @Test
    fun connectingAKeyboardDoesNotRestartTheScreen() {
        val activity = File("src/main/AndroidManifest.xml").readText().substringAfter("\".MainActivityMobile\"")
        val handled = activity.substringAfter("android:configChanges=\"").substringBefore('"').split('|')

        assertTrue(handled.containsAll(listOf("keyboard", "keyboardHidden", "navigation")))
    }
}
