package dev.endlesssea.player

import androidx.media3.common.PlaybackException
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackFailurePolicyTest {
    @Test fun networkHttpAndManifestFailuresCanTryAnotherServer() {
        assertThat(isRecoverableSourceError(PlaybackException.ERROR_CODE_TIMEOUT)).isTrue()
        assertThat(isRecoverableSourceError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)).isTrue()
        assertThat(isRecoverableSourceError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)).isTrue()
        assertThat(isRecoverableSourceError(PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED)).isTrue()
    }

    @Test fun decoderAndDeviceFailuresDoNotRotateServers() {
        assertThat(isRecoverableSourceError(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)).isFalse()
        assertThat(isRecoverableSourceError(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED)).isFalse()
    }
}
