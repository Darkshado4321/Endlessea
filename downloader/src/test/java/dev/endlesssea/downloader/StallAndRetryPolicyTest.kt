package dev.endlesssea.downloader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §max13d : classification d'échecs, backoff borné, blocage. */
class StallAndRetryPolicyTest {

    @Test
    fun `classifies expired permanent and transient failures`() {
        assertThat(StallAndRetryPolicy.classify("HTTP 403"))
            .isEqualTo(RetryVerdict.REFRESH_LINK)
        assertThat(StallAndRetryPolicy.classify("Lien expiré"))
            .isEqualTo(RetryVerdict.REFRESH_LINK)
        assertThat(StallAndRetryPolicy.classify("HTTP 404 Not Found"))
            .isEqualTo(RetryVerdict.PERMANENT)
        assertThat(StallAndRetryPolicy.classify("Stockage plein"))
            .isEqualTo(RetryVerdict.PERMANENT)
        assertThat(StallAndRetryPolicy.classify("HTTP 503"))
            .isEqualTo(RetryVerdict.RETRY)
        assertThat(StallAndRetryPolicy.classify("Connexion interrompue"))
            .isEqualTo(RetryVerdict.RETRY)
        assertThat(StallAndRetryPolicy.classify(null))
            .isEqualTo(RetryVerdict.UNKNOWN)
        assertThat(StallAndRetryPolicy.classify("???"))
            .isEqualTo(RetryVerdict.UNKNOWN)
    }

    @Test
    fun `backoff is exponential and capped`() {
        assertThat(StallAndRetryPolicy.backoffSeconds(0)).isEqualTo(15L)
        assertThat(StallAndRetryPolicy.backoffSeconds(1)).isEqualTo(30L)
        assertThat(StallAndRetryPolicy.backoffSeconds(20)).isEqualTo(900L)
        assertThat(StallAndRetryPolicy.backoffSeconds(-3)).isEqualTo(15L)
    }

    @Test
    fun `stall only for active downloads with known progress`() {
        assertThat(StallAndRetryPolicy.isStalled("DOWNLOADING", 1_000L, 200_000L))
            .isTrue()
        assertThat(StallAndRetryPolicy.isStalled("DOWNLOADING", 1_000L, 2_000L))
            .isFalse()
        assertThat(StallAndRetryPolicy.isStalled("PAUSED", 1_000L, 999_999L))
            .isFalse()
        assertThat(StallAndRetryPolicy.isStalled("DOWNLOADING", 0L, 999_999L))
            .isFalse()
    }
}
