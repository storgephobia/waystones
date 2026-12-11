package dev.mizarc.waystonewarps.infrastructure.services

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MapChartTest {
    @Test
    fun aServerWithoutAMapIsCountedAsNoMap() {
        assertEquals(mapOf("No Map" to 1), MapChart.slices(emptyList()))
        assertEquals(mapOf("No Map" to 1), MapChart.slices(listOf("Vault", "PlaceholderAPI", "WorldGuard", "Plan")))
    }

    @Test
    fun eachRunningMapGetsItsOwnSliceAndNoMapIsLeftOut() {
        assertEquals(mapOf("BlueMap" to 1), MapChart.slices(listOf("Plan", "BlueMap")))
        assertEquals(mapOf("Dynmap" to 1, "Pl3xMap" to 1), MapChart.slices(listOf("Dynmap", "Vault", "Pl3xMap")))
        assertEquals(setOf("BlueMap", "Dynmap", "squaremap", "Pl3xMap"),
            MapChart.slices(listOf("BlueMap", "Dynmap", "squaremap", "Pl3xMap")).keys)
    }

    @Test
    fun theSameMapTwiceCountsOnce() {
        assertEquals(mapOf("BlueMap" to 1), MapChart.slices(listOf("BlueMap", "BlueMap")))
    }

    @Test
    fun everyMapIntegrationOfTheRegistryIsKnownToTheChart() {
        // IntegrationEntry("<plugin>", "maps.<key>", "<display name>", ...): a new map integration must be added to MapChart.MAPS,
        // or its servers would be counted as "No Map".
        val source = File("src/main/kotlin/dev/mizarc/waystonewarps/infrastructure/integrations/IntegrationRegistry.kt")
        assertTrue(source.isFile, "$source not found; the tests must run from the project folder")
        val displayNames = Regex("IntegrationEntry\\(\\s*\"[^\"]+\"\\s*,\\s*\"maps\\.[a-z0-9_]+\"\\s*,\\s*\"([^\"]+)\"")
            .findAll(source.readText()).map { it.groupValues[1].lowercase() }.toSet()
        assertTrue(displayNames.size >= 4, "found only $displayNames: the registry pattern changed, update this test")
        assertEquals(displayNames, MapChart.MAPS)
    }
}
