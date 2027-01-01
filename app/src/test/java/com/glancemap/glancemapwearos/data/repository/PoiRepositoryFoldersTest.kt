package com.glancemap.glancemapwearos.data.repository

import com.glancemap.glancemapwearos.testing.TestAndroidContext
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiSubfolder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes

/** The ticks and counts [PoiRepositoryImpl] keeps, with what the files hold already in its cache. */
class PoiRepositoryFoldersTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var context: TestAndroidContext
    private lateinit var repository: PoiRepositoryImpl
    private val water = PoiSubfolder.DRINKING_WATER.id
    private val springs = PoiSubfolder.SPRINGS.id
    private val huts = PoiSubfolder.ALPINE_HUTS.id

    @Before
    fun setUp() {
        context = TestAndroidContext(folder.root)
        repository = PoiRepositoryImpl(context)
    }

    private fun poiFile(
        name: String,
        metadata: PoiCategoryMetadata,
    ): String {
        val file = File(context.getDir("poi", 0), name).apply { writeText("$name ${metadata.hashCode()}") }
        val attributes = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        PoiMetadataDiskStore(File(context.cacheDir, "poi-metadata/categories"), PoiCategoryMetadataCodec).write(
            file,
            emptySet(),
            PoiMetadataSignature(attributes.size(), attributes.lastModifiedTime(), attributes.fileKey()),
            metadata,
        )
        return file.absolutePath
    }

    private suspend fun ticked(path: String): Set<Int> {
        val listed = repository.readCategories(path).map { it.id }.toSet()
        return repository.getEnabledCategories(path, listed)
    }

    private fun saved(name: String): Set<String>? {
        val preferences = context.getSharedPreferences("poi_metadata", 0)
        return preferences.getStringSet("enabled_categories_$name", null)
    }

    @Test
    fun `old ticks become the new folders once and survive a newer file with other ids`() =
        runTest {
            val path = poiFile("region.poi", OamPoiFixture.metadata)
            val oldGroup = SyntheticTopGroup.WATER.syntheticId
            repository.setFileEnabled(path, true)
            val oldTicks = setOf(oldGroup, OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_HUTS)
            repository.setEnabledCategories(path, oldTicks)
            val expected = setOf(PoiFolder.WATER.id, water, PoiFolder.HUTS.id, huts)

            assertEquals(expected, ticked(path))
            assertEquals(expected.map { it.toString() }.toSet(), saved("region.poi"))
            assertTrue(repository.isFileEnabled(path))

            // In the newer file, the old ids are other categories.
            val renumbered = OamPoiFixture.metadata.aliases.mapValues { (_, ids) -> ids.map { it + 100 }.toSet() }
            poiFile("region.poi", OamPoiFixture.metadata.copy(aliases = renumbered))
            assertEquals(expected, ticked(path))
        }

    @Test
    fun `nothing ticked stays nothing`() =
        runTest {
            val path = poiFile("region.poi", OamPoiFixture.metadata)
            assertEquals(emptySet<Int>(), ticked(path))
            repository.setEnabledCategories(path, setOf(SyntheticTopGroup.WATER.syntheticId))

            assertEquals(emptySet<Int>(), ticked(path))
        }

    @Test
    fun `counts are of different places`() =
        runTest {
            val path = poiFile("region.poi", OamPoiFixture.metadata)

            assertEquals(13, repository.countPoiPoints(path, setOf(water)))
            assertEquals(17, repository.countPoiPoints(path, setOf(PoiFolder.WATER.id, water, springs)))
            assertEquals(0, repository.countPoiPoints(path, setOf(PoiFolder.WATER.id)))
        }

    @Test
    fun `other files keep the ids they saved and lose a group ticked by itself`() =
        runTest {
            val path = poiFile("mine.poi", OtherPoiFixture.metadata)
            val group = SyntheticTopGroup.WATER.syntheticId
            val savedBefore = setOf(OtherPoiFixture.BAKERY, group)
            repository.setEnabledCategories(path, savedBefore)

            assertEquals(setOf(OtherPoiFixture.BAKERY, SyntheticTopGroup.SERVICES.syntheticId), ticked(path))
            assertEquals(savedBefore.map { it.toString() }.toSet(), saved("mine.poi"))
        }
}
