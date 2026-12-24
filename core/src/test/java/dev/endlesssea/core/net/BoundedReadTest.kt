package dev.endlesssea.core.net

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.ByteArrayInputStream

/** Lectures bornées (chantier C, déplacées dans core/net à l'intégration). */
class BoundedReadTest {

    @Test
    fun `lecture bornee refuse au dela du plafond et retire le BOM`() {
        val tooBig = runCatching {
            readBoundedBytes(ByteArrayInputStream(ByteArray(2048)), maxBytes = 1024)
        }.exceptionOrNull()
        assertThat(tooBig).isInstanceOf(ResponseTooLargeException::class.java)
        val text = readBoundedText(
            ByteArrayInputStream("\uFEFF#EXTM3U".toByteArray(Charsets.UTF_8)),
            maxBytes = 1024,
        )
        assertThat(text).isEqualTo("#EXTM3U")
    }
}
