package com.glancemap.glancemapcompanionapp.map

import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryDependencies
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySource
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/** New > Route > Import GPX from storage, from the picked file to the route handed to the Activity. */
@RunWith(AndroidJUnit4::class)
class PhoneMapNewRouteImportTest {
    private val file = Uri.parse("content://test/loop.gpx")

    @Test
    fun anImportOpensTheActivityPanelAtOnce() {
        val ui = mutableStateOf(PhoneMapUiState())
        val imported = mutableListOf<Uri>()
        val actions =
            phoneMapScaffoldActions(
                PhoneMapScaffoldActionInputs(
                    ui = ui,
                    settingsPage = false,
                    savePanelSizing = {},
                    onAddPoi = {},
                    onGuardedBounds = { _, _ -> },
                    onOpenGpxTools = {},
                    onBack = {},
                    onOpenMenu = {},
                    newRoute = PhoneMapNewRouteHost(onImport = { imported += it }, onOpenLibrary = {}),
                ),
            )

        requireNotNull(actions.newRoute).onImport(file)

        assertEquals(listOf(file), imported)
        assertEquals(MapTool.HIKE, ui.value.toolPanel.activeTool)
        assertEquals(MapToolPanelMode.SPLIT, ui.value.toolPanel.mode)
    }

    @Test
    fun onlyAnImportThatWorkedHandsItsRouteOn() {
        var result: () -> RouteLibraryUiState = { throw IllegalArgumentException("Not a GPX") }
        val opened = mutableListOf<String>()
        val viewModel = viewModel { result() }

        runOnMain { viewModel.importRoute(file) { opened += it.id } }
        assertEquals(emptyList<String>(), opened)
        assertEquals("Not a GPX", viewModel.uiState.value.message)

        result = { RouteLibraryUiState(listOf(route("new-loop"), route("old")), "new-loop", isLoading = false) }
        runOnMain { viewModel.importRoute(file) { opened += it.id } }
        assertEquals(listOf("new-loop"), opened)
        assertFalse(viewModel.uiState.value.isImporting)
    }

    private fun runOnMain(action: () -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync(action)
        instrumentation.waitForIdleSync()
    }

    /** A library that only knows how to load nothing and to import. */
    private fun viewModel(import: () -> RouteLibraryUiState): RouteLibraryViewModel {
        val answers =
            InvocationHandler { _, method, _ ->
                when (method.name) {
                    "load" -> RouteLibraryUiState(isLoading = false)
                    "importRoute" -> import()
                    else -> null
                }
            }
        val type = RouteLibrarySource::class.java
        val library = Proxy.newProxyInstance(type.classLoader, arrayOf(type), answers) as RouteLibrarySource
        lateinit var viewModel: RouteLibraryViewModel
        runOnMain {
            val deps = RouteLibraryDependencies(library, text = { "text" }, io = Dispatchers.Main.immediate)
            viewModel = RouteLibraryViewModel(deps)
        }
        return viewModel
    }

    private fun route(id: String) =
        RouteLibraryRoute(
            id = id,
            displayName = id,
            storedFileName = "$id.gpx",
            importedAtMillis = 1L,
            summary = RouteLibrarySummary(1_000.0, 0.0, 0.0, 900.0, 0, 1_000.0, 0.0),
        )
}
