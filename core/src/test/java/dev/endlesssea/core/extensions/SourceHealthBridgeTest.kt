package dev.endlesssea.core.extensions

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test

class SourceHealthBridgeTest {

    @Test
    fun bindAndInvoke_delegatesToRegisteredChecker() = runBlocking {
        var invoked = false
        SourceHealthBridge.bind(
            object : SourceHealthChecker {
                override suspend fun runScheduledCheck(): Boolean {
                    invoked = true
                    return true
                }
            },
        )
        val checker = SourceHealthBridge.checker()
        assertThat(checker).isNotNull()
        assertThat(checker!!.runScheduledCheck()).isTrue()
        assertThat(invoked).isTrue()
    }
}
