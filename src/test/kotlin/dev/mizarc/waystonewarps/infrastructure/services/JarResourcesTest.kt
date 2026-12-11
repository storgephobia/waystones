package dev.mizarc.waystonewarps.infrastructure.services

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JarResourcesTest {
    private val dir = Files.createTempDirectory("jar-resources").toFile()

    private fun zip(file: File, entries: Map<String, String>): File {
        ZipOutputStream(file.outputStream()).use { out ->
            for ((name, text) in entries) {
                out.putNextEntry(ZipEntry(name))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
        return file
    }

    @Test
    fun readsAnEntryAndReturnsNullForMissingOnes() {
        val jar = zip(File(dir, "Waystones-1.9.1.jar"), mapOf("lang/defaults/en.properties" to "a=b", "icons.yml" to "x: 1"))
        val resources = JarResources { jar }
        assertEquals("a=b", resources.open("lang/defaults/en.properties")!!.reader().readText())
        assertEquals("x: 1", resources.open("/icons.yml")!!.reader().readText())
        assertNull(resources.open("lang/defaults/fr.properties"))
        assertNull(resources.open("lang"))
    }

    @Test
    fun keepsWorkingAfterTheJarWasRenamed() {
        val original = zip(File(dir, "Waystones-1.9.1.jar"), mapOf("config.yml" to "config_version: 25"))
        var current = original
        val resources = JarResources { current }
        assertTrue(resources.open("config.yml") != null)
        val renamed = File(dir, "Waystones-1.9.2.jar")
        Files.move(original.toPath(), renamed.toPath())
        current = renamed
        assertEquals("config_version: 25", resources.open("config.yml")!!.reader().readText())
    }

    @Test
    fun aMissingJarGivesNothingInsteadOfThrowing() {
        val resources = JarResources { File(dir, "gone.jar") }
        assertNull(resources.open("config.yml"))
        assertEquals(emptyList<String>(), resources.list("lang/defaults", "properties"))
    }

    @Test
    fun listsOnlyTheFilesDirectlyInTheFolder() {
        val jar = zip(File(dir, "p.jar"), mapOf(
            "lang/defaults/en.properties" to "", "lang/defaults/zh_cn.properties" to "",
            "lang/defaults/readme.txt" to "", "lang/defaults/sub/x.properties" to "", "lang/overrides/en.properties" to ""))
        assertEquals(
            listOf("lang/defaults/en.properties", "lang/defaults/zh_cn.properties"),
            JarResources { jar }.list("lang/defaults", "properties")
        )
    }

    @Test
    fun everyBundledLanguageFileIsListed() {
        val root = File("src/main/resources")
        assertTrue(root.isDirectory, "src/main/resources not found; the tests must run from the project folder")
        val entries = root.walkTopDown().filter { it.isFile }
            .associate { it.relativeTo(root).path.replace('\\', '/') to "" }
        val jar = zip(File(dir, "real.jar"), entries)
        val onDisk = File(root, "lang/defaults").listFiles { f -> f.extension == "properties" }!!
            .map { "lang/defaults/${it.name}" }.sorted()
        val listed = JarResources { jar }.list("lang/defaults", "properties")
        assertEquals(onDisk, listed)
        assertTrue("lang/defaults/en.properties" in listed && "lang/defaults/zh_cn.properties" in listed)
    }
}
