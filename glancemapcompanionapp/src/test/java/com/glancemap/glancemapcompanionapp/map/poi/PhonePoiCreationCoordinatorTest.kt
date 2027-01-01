package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhonePoiCreationCoordinatorTest {
    @Test
    fun savingCreatesOnePoiAndClearsTheFormAfterSuccess() =
        runBlocking {
            val fixture = Fixture()
            val point = PhoneMapCoordinate(46.0, 6.0)
            fixture.slots.point.value = point
            fixture.slots.name.value = "Summit"
            fixture.slots.dialogVisible.value = true
            val started = CompletableDeferred<Pair<PhoneMapCoordinate, String>>()
            val release = CompletableDeferred<Unit>()
            var notifications = 0
            val coordinator =
                fixture.coordinator(
                    create = { position, name ->
                        started.complete(position to name)
                        release.await()
                    },
                    onCreated = { notifications++ },
                )
            coordinator.save(this)
            assertTrue(fixture.slots.busy.value)
            coordinator.save(this)
            assertEquals(point to "Summit", started.await())
            coordinator.dismiss()
            coordinator.pickMap()
            assertTrue(fixture.slots.dialogVisible.value)
            assertEquals(point, fixture.slots.point.value)
            release.complete(Unit)
            coroutineContext[kotlinx.coroutines.Job]!!.children.toList().joinAll()
            assertFalse(fixture.slots.busy.value)
            assertNull(fixture.slots.point.value)
            assertEquals("", fixture.slots.name.value)
            assertFalse(fixture.slots.dialogVisible.value)
            assertFalse(fixture.slots.error.value)
            assertEquals(1, notifications)
        }

    @Test
    fun failedSaveKeepsThePointAndNameForRetry() =
        runBlocking {
            val fixture = Fixture()
            val point = PhoneMapCoordinate(46.0, 6.0)
            fixture.slots.point.value = point
            fixture.slots.name.value = "Summit"
            fixture.slots.dialogVisible.value = true
            var notifications = 0
            val coordinator =
                fixture.coordinator(
                    create = { _, _ -> error("write failed") },
                    onCreated = { notifications++ },
                )
            coordinator.save(this)
            coroutineContext[kotlinx.coroutines.Job]!!.children.toList().joinAll()
            assertFalse(fixture.slots.busy.value)
            assertTrue(fixture.slots.error.value)
            assertTrue(fixture.slots.dialogVisible.value)
            assertEquals(point, fixture.slots.point.value)
            assertEquals("Summit", fixture.slots.name.value)
            assertEquals(0, notifications)
        }

    @Test
    fun choosingCoordinatesAndChangingNamePreserveTheSelectionFlow() {
        val fixture = Fixture()
        val point = PhoneMapCoordinate(46.0, 6.0)
        var movedTo: PhoneMapCoordinate? = null
        val coordinator = fixture.coordinator(onCoordinatesSelected = { movedTo = it })
        coordinator.pickMap()
        assertTrue(fixture.slots.active.value)
        assertFalse(fixture.slots.dialogVisible.value)
        coordinator.selectCoordinates(point)
        assertFalse(fixture.slots.active.value)
        assertTrue(fixture.slots.dialogVisible.value)
        assertEquals(point, fixture.slots.point.value)
        assertEquals(point, movedTo)
        fixture.slots.error.value = true
        coordinator.changeName("Summit")
        assertEquals("Summit", fixture.slots.name.value)
        assertFalse(fixture.slots.error.value)
        coordinator.dismiss()
        assertNull(fixture.slots.point.value)
        assertFalse(fixture.slots.dialogVisible.value)
    }

    private class Fixture {
        val slots =
            PhonePoiCreationSlots(
                point = mutableStateOf(null),
                dialogVisible = mutableStateOf(false),
                active = mutableStateOf(false),
                name = mutableStateOf(""),
                busy = mutableStateOf(false),
                error = mutableStateOf(false),
            )

        fun coordinator(
            create: suspend (PhoneMapCoordinate, String) -> Unit = { _, _ -> },
            onCreated: () -> Unit = {},
            onCoordinatesSelected: (PhoneMapCoordinate) -> Unit = {},
        ) = PhonePoiCreationCoordinator(slots, create, onCreated, onCoordinatesSelected)
    }
}
