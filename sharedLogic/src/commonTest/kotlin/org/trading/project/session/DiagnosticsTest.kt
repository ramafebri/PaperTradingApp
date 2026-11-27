package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

class DiagnosticsTest {
    @Test
    fun cancellationIsNeverMappedToOperationalError() = runTest {
        assertFailsWith<CancellationException> {
            recoverOperation<Unit> { throw CancellationException("cancelled") }
        }
    }
}
