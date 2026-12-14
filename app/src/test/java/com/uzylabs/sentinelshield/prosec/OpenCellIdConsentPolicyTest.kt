package com.uzylabs.sentinelshield.prosec

import com.uzylabs.sentinelshield.prosec.model.OpenCellIdConfig
import com.uzylabs.sentinelshield.prosec.repositories.CellTowerRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenCellIdConsentPolicyTest {
    @Test
    fun externalTowerLookupIsDisabledWithoutExplicitConsent() {
        assertFalse(OpenCellIdConfig().lookupConsentGranted)
        assertFalse(CellTowerRepository.isExternalLookupAllowed(false))
    }

    @Test
    fun externalTowerLookupCanRunOnlyAfterExplicitConsent() {
        assertTrue(CellTowerRepository.isExternalLookupAllowed(true))
    }
}
