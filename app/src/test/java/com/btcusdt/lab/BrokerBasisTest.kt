package com.btcusdt.lab

import com.btcusdt.lab.engine.BrokerBasisCalibrator
import com.btcusdt.lab.model.BrokerBasisState
import org.junit.Assert.assertEquals
import org.junit.Test

class BrokerBasisTest {
    @Test
    fun recordSample_computesMedianAndRejectsOutliersAndStaleFeeds() {
        var basis = BrokerBasisState(symbol = "XAUUSD", applyOffset = true)
        val now = 1_700_000_000_000L

        // Normal samples: +1.00, +2.00, +1.50 -> median +1.50
        basis = BrokerBasisCalibrator.recordSample(basis, 2651.0, 2651.0, 2650.0, now, now - 10_000L)
        basis = BrokerBasisCalibrator.recordSample(basis, 2652.0, 2652.0, 2650.0, now, now - 10_000L)
        basis = BrokerBasisCalibrator.recordSample(basis, 2651.5, 2651.5, 2650.0, now, now - 10_000L)
        assertEquals(1.5, basis.medianOffset, 1e-6)

        // Outlier (> $25 for XAUUSD) should be rejected
        basis = BrokerBasisCalibrator.recordSample(basis, 2700.0, 2700.0, 2650.0, now, now - 10_000L)
        assertEquals(3, basis.samples.size)

        // Stale feed (> 90s) should be rejected
        basis = BrokerBasisCalibrator.recordSample(basis, 2655.0, 2655.0, 2650.0, now, now - 120_000L)
        assertEquals(3, basis.samples.size)

        // adjustForBroker applies offset only when applyOffset == true
        assertEquals(2651.5, BrokerBasisCalibrator.adjustForBroker(2650.0, basis), 1e-6)
        assertEquals(2650.0, BrokerBasisCalibrator.adjustForBroker(2650.0, basis.copy(applyOffset = false)), 1e-6)
    }
}
