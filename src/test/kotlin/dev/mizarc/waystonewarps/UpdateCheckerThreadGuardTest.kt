package dev.mizarc.waystonewarps

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Guards the reload thread leak: `/ww reload` replaces the UpdateChecker, and a java.net.http.HttpClient keeps a selector
 * thread and a worker pool until it is garbage collected. `disable()` must shut the client down. The real thread count over
 * many reloads is checked by the soak profile in `ci/seeded.sh`.
 */
class UpdateCheckerThreadGuardTest {
    private val source = File("src/main/kotlin/dev/mizarc/waystonewarps/infrastructure/update/UpdateChecker.kt")

    @Test
    fun disableShutsTheHttpClientDown() {
        assertTrue(source.isFile, "$source not found; the tests must run from the project folder")
        val text = source.readText()
        val body = Regex("fun disable\\(\\)\\s*\\{([\\s\\S]*?)\\n    }").find(text)?.groupValues?.get(1)
        assertTrue(body != null, "UpdateChecker.disable() not found")
        assertTrue("http.shutdownNow()" in body, "UpdateChecker.disable() must call http.shutdownNow(): every reload leaks an HttpClient's threads otherwise")
    }

    @Test
    fun noOtherClassBuildsAnHttpClient() {
        val builders = File("src/main/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }
            .filter { "HttpClient.newBuilder" in it.readText() || "HttpClient.newHttpClient" in it.readText() }
            .map { it.name }.toList()
        assertTrue(builders == listOf("UpdateChecker.kt"), "a new HttpClient needs a shutdown on /ww reload and a place in this test: $builders")
    }
}
