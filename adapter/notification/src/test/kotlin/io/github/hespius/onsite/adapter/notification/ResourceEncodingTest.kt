package io.github.hespius.onsite.adapter.notification

import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

class ResourceEncodingTest {
    @Test
    fun `every resource xml decodes as strict utf-8`() {
        val files = File("src/main/res").walkTopDown().filter { it.isFile && it.extension == "xml" }.toList()
        check(files.isNotEmpty()) { "no resource files found from ${File(".").absolutePath}" }
        val broken =
            files.filter { file ->
                val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                try {
                    decoder.decode(ByteBuffer.wrap(file.readBytes()))
                    false
                } catch (_: CharacterCodingException) {
                    true
                }
            }
        if (broken.isNotEmpty()) fail("Not valid UTF-8: ${broken.joinToString { it.path }}")
    }
}
