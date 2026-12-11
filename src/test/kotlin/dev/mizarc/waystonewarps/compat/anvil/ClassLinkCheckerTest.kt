package dev.mizarc.waystonewarps.compat.anvil

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A class that uses one interface method of the JDK: the test breaks that reference in a copy of its bytes. */
class LinkFixture {
    fun count(list: List<String>): Int = list.size
}

/** Serves [LinkFixture] with every `size` in its constant pool changed to `sizz` (same length), as if List had renamed it. */
private class RenamingLoader : ClassLoader(LinkFixture::class.java.classLoader) {
    private val name = LinkFixture::class.java.name
    private val bytes: ByteArray = run {
        val original = LinkFixture::class.java.classLoader.getResourceAsStream(name.replace('.', '/') + ".class")!!.use { it.readBytes() }
        String(original, Charsets.ISO_8859_1).replace("size", "sizz").toByteArray(Charsets.ISO_8859_1)
    }

    override fun loadClass(className: String, resolve: Boolean): Class<*> {
        if (className != name) return super.loadClass(className, resolve)
        synchronized(getClassLoadingLock(className)) {
            return findLoadedClass(className) ?: defineClass(className, bytes, 0, bytes.size)
        }
    }

    override fun getResourceAsStream(resource: String) =
        if (resource == name.replace('.', '/') + ".class") bytes.inputStream() else super.getResourceAsStream(resource)
}

class ClassLinkCheckerTest {
    @Test
    fun `a class whose references all exist has no problems`() {
        val report = ClassLinkChecker.check(LinkFixture::class.java)
        assertEquals(emptyList<String>(), report.problems)
        assertEquals(emptyList<String>(), report.unverified)
    }

    @Test
    fun `the checker itself links, lambdas and nested classes included`() {
        val report = ClassLinkChecker.check(ClassLinkChecker::class.java)
        assertEquals(emptyList<String>(), report.problems)
    }

    @Test
    fun `a method that no longer exists is reported`() {
        val broken = RenamingLoader().loadClass(LinkFixture::class.java.name)
        val report = ClassLinkChecker.check(broken)
        assertTrue(report.problems.any { "java.util.List.sizz" in it && "does not exist" in it }, "problems: ${report.problems}")
    }

    @Test
    fun `descriptors match the class file format`() {
        assertEquals("I", ClassLinkChecker.descriptor(Int::class.javaPrimitiveType!!))
        assertEquals("[[J", ClassLinkChecker.descriptor(Array<LongArray>::class.java))
        assertEquals("Ljava/lang/String;", ClassLinkChecker.descriptor(String::class.java))
        assertEquals("(ILjava/lang/String;)V", ClassLinkChecker.methodDescriptor(arrayOf(Int::class.javaPrimitiveType!!, String::class.java), Void.TYPE))
    }
}
