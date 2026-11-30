package com.illustar0.teishucan.data

import co.touchlab.kermit.Severity
import com.illustar0.zzu.AuthenticationErrorKind
import com.illustar0.zzu.RequestContext
import com.illustar0.zzu.TransportErrorKind
import com.illustar0.zzu.ZzuException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class CampusFailureSeverityTest {
    @Test
    fun recoverableFailures_stayWarnings() {
        val failures = listOf(
            ZzuException.Transport(TransportErrorKind.CONNECTION, "connection failed"),
            ZzuException.Timeout("timed out"),
            ZzuException.Http("HTTP request failed", request = RequestContext("GET", "https://example.com", 404)),
            ZzuException.Remote("insufficient balance"),
            ZzuException.NotFound("semester not found"),
            ZzuException.Authentication(AuthenticationErrorKind.INVALID_CREDENTIALS, "wrong password"),
            ZzuException.Authentication(AuthenticationErrorKind.TOKEN_EXPIRED, "token expired"),
        )

        for (failure in failures) {
            assertEquals(failure.toString(), Severity.Warn, campusFailureSeverity(failure, isLoginStep = false))
        }
    }

    @Test
    fun failuresThatNeedAFix_areReported() {
        val failures = listOf(
            ZzuException.Decode("unexpected response"),
            ZzuException.Crypto("invalid key"),
            ZzuException.Runtime("runtime stopped"),
            ZzuException.Panic("panicked"),
            ZzuException.UnknownMethod("missing method"),
            ZzuException.Unknown("new error kind"),
            ZzuException.Authentication(AuthenticationErrorKind.UNKNOWN, "unrecognized rejection"),
            IOException("disk full"),
        )

        for (failure in failures) {
            assertEquals(failure.toString(), Severity.Error, campusFailureSeverity(failure, isLoginStep = false))
        }
    }

    @Test
    fun invalidInput_isReportedOnlyOutsideLogin() {
        val failure = ZzuException.InvalidInput("malformed account")

        assertEquals(Severity.Warn, campusFailureSeverity(failure, isLoginStep = true))
        assertEquals(Severity.Error, campusFailureSeverity(failure, isLoginStep = false))
    }

    @Test
    fun closedClient_isReportedOnlyOutsideLogin() {
        val failure = IllegalStateException("client closed")

        assertEquals(Severity.Warn, campusFailureSeverity(failure, isLoginStep = true))
        assertEquals(Severity.Error, campusFailureSeverity(failure, isLoginStep = false))
    }
}
