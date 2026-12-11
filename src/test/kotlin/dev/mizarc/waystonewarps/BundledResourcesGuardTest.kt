package dev.mizarc.waystonewarps

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Guards against the 1.9.2 bug: the updater renames the RUNNING jar, so Bukkit's load-time jar path is gone and
 * `getResource` / `saveResource` failed on `/ww reload` after an update. Source checks like [ConsistencyTest]; the real
 * rename-then-reload run is in `ci/smoke.sh` (every mode) and `ci/upgrade.sh`.
 */
class BundledResourcesGuardTest {
    private val main = File("src/main/kotlin/dev/mizarc/waystonewarps")

    private fun text(path: String): String {
        val file = File(main, path)
        assertTrue(file.isFile, "$file not found; the tests must run from the project folder")
        return file.readText()
    }

    @Test
    fun theMainClassReadsBundledFilesThroughTheCurrentJar() {
        val plugin = text("WaystoneWarps.kt")
        assertTrue(Regex("override fun getResource\\(").containsMatchIn(plugin), "WaystoneWarps must override getResource (JarResources)")
        assertTrue("JarResources" in plugin, "WaystoneWarps must read resources through JarResources")
        assertTrue("renamedJar ?: file" in plugin, "jarFile must follow the rename, not return Bukkit's load-time file")
    }

    @Test
    fun theUpdaterTellsThePluginWhenItRenamesTheJar() {
        assertTrue("plugin.jarRenamed(" in text("infrastructure/update/UpdateChecker.kt"))
    }

    @Test
    fun noHandWrittenListOfBundledLanguageFiles() {
        val plugin = text("WaystoneWarps.kt")
        assertTrue("jarResources.list(\"lang/defaults\"" in plugin, "initialiseLang must list lang/defaults from the jar (JarResources.list)")
        assertFalse(Regex("listOf\\(\\s*\"[^\"]*\\.properties\"").containsMatchIn(plugin),
            "a hand-written list of language files left zh_cn.properties out; name a fallback file in a val, never a listOf of file names")
    }

    @Test
    fun classPathResourceLookupsOnlyInTheStartupPreload() {
        // getResourceAsStream opens the jar by its load-time path, which the rename removes: only BedrockTextures may use it,
        // and onEnable must read it once (preload) before the updater can rename the jar.
        val users = main.walkTopDown().filter { it.isFile && it.extension == "kt" && "getResourceAsStream" in it.readText() }
            .map { it.name }.toSet()
        assertTrue(users.all { it == "BedrockTextures.kt" }, "getResourceAsStream used in: $users; use plugin.getResource instead")
        assertTrue("BedrockTextures.preload()" in text("WaystoneWarps.kt"))
        val enable = text("WaystoneWarps.kt")
        assertTrue(enable.indexOf("BedrockTextures.preload()") < enable.indexOf("initialiseUpdateChecker()"),
            "preload must come before the update checker (which renames the jar)")
    }
}
