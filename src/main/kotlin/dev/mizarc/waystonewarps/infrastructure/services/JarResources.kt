package dev.mizarc.waystonewarps.infrastructure.services

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Reads the files bundled in the plugin jar straight from the jar file, whatever it is called now.
 *
 * Bukkit's own `getResource` goes through the path the jar had when it was loaded. The updater renames the running jar
 * (`update.rename_jar`), so after that the old path no longer exists and every `getResource` / `saveResource` returns
 * nothing. [jar] is asked every time, so it can follow a rename. Never throws: a missing jar or entry gives null / empty.
 */
class JarResources(private val jar: () -> File) {
    /** The bytes of [name] (like `lang/defaults/en.properties`) as a stream, or null when the jar has no such file. */
    fun open(name: String): InputStream? {
        val path = name.replace('\\', '/').trimStart('/')
        return try {
            ZipFile(jar()).use { zip ->
                val entry = zip.getEntry(path)
                if (entry == null || entry.isDirectory) null
                else ByteArrayInputStream(zip.getInputStream(entry).use { it.readBytes() })
            }
        } catch (_: IOException) {
            null
        }
    }

    /** The full paths of the files directly inside [folder] that end in `.[extension]`, sorted. Empty when unreadable. */
    fun list(folder: String, extension: String): List<String> {
        val prefix = folder.trim('/') + "/"
        return try {
            ZipFile(jar()).use { zip ->
                zip.entries().asSequence()
                    .filter { !it.isDirectory }
                    .map { it.name }
                    .filter { it.startsWith(prefix) && it.endsWith(".$extension") && '/' !in it.removePrefix(prefix) }
                    .sorted()
                    .toList()
            }
        } catch (_: IOException) {
            emptyList()
        }
    }
}
