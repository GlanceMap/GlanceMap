package com.glancemap.glancemapcompanionapp.transfer.service.internal

import com.glancemap.glancemapcompanionapp.transfer.strategy.HttpTransferServer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshHttpRetryBudgetTest {
    @Test
    fun `connection failures are retryable with a fresh endpoint`() {
        listOf(
            "${HttpTransferServer.RESULT_HTTP_STALLED_PREFIX} file=a.map idleMs=31000",
            "${HttpTransferServer.RESULT_HTTP_SLOW_PREFIX} file=a.map windowMs=90000",
            "${HttpTransferServer.RESULT_HTTP_RECONNECT_TIMEOUT_PREFIX} detail=Watch did not answer",
            "Cannot reach phone HTTP server at http://192.168.0.2:4000/",
            "Failed to connect to phone HTTP server",
            "Connection interrupted",
            "Network lost",
            "No Wi-Fi network after 30s",
            "Transfer paused for more than 5 minutes",
            "Transfer timed out",
            "Read TIMEOUT",
            "Target node not connected",
        ).forEach { message ->
            assertTrue(message, isFreshHttpRetryableFailureMessage(message))
        }
    }

    @Test
    fun `file, auth, pause and cancel failures are not retried even with a connection marker`() {
        listOf(
            "FILE_EXISTS timeout",
            "missing_checksum timeout",
            "missing_http_token timeout",
            "checksum_mismatch after network lost",
            "Unauthorized timeout",
            "${HttpTransferServer.RESULT_HTTP_PAUSED_PREFIX} file=a.map timeout",
            "${HttpTransferServer.RESULT_HTTP_NO_FIRST_REQUEST_PREFIX} detail=Watch did not connect",
            "Cancelled by user after timeout",
        ).forEach { message ->
            assertFalse(message, isFreshHttpRetryableFailureMessage(message))
        }
    }

    @Test
    fun `unrelated failures are not retried`() {
        assertFalse(isFreshHttpRetryableFailureMessage("Server Error: disk full"))
        assertFalse(isFreshHttpRetryableFailureMessage(""))
    }
}
