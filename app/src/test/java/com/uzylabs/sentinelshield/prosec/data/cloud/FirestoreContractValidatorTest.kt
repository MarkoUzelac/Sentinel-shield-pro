package com.uzylabs.sentinelshield.prosec.data.cloud

import org.junit.Assert.assertThrows
import org.junit.Test

class FirestoreContractValidatorTest {
    @Test fun profileAcceptsBoundaryLengthsAndZeroSyncTime() {
        FirestoreContractValidator.validateProfile("uid-1", "uid-1", "A".repeat(80), "e".repeat(160), 0L)
    }

    @Test fun profileRejectsLongNameWrongUidAndNegativeSyncTime() {
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateProfile("uid-1", "uid-1", "A".repeat(81), null, 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateProfile("uid-1", "uid-2", "A", null, 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateProfile("uid-1", "uid-1", "A", null, -1L)
        }
    }

    @Test fun preferencesAcceptInclusiveNumericBounds() {
        FirestoreContractValidator.validatePreferences(true, true, false, false, "CRITICAL", 3600, 1.0)
        FirestoreContractValidator.validatePreferences(false, false, true, true, "INFO", 0, 0.0)
    }

    @Test fun preferencesRejectInvalidSeverityRefreshAndVolume() {
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validatePreferences(true, true, true, false, "URGENT", 5, 0.5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validatePreferences(true, true, true, false, "LOW", 3601, 0.5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validatePreferences(true, true, true, false, "LOW", 5, Double.NaN)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validatePreferences(true, true, true, false, "LOW", 5, 1.01)
        }
    }

    @Test fun findingsAcceptExactEnumsAndBoundaryLengths() {
        FirestoreContractValidator.validateFinding("ANOMALY", "T".repeat(200), "D".repeat(1000), "O".repeat(64), 0L)
        FirestoreContractValidator.validateFinding("SECURITY_EVENT", "T", "", "O", 9_007_199_254_740_991L)
    }

    @Test fun findingsRejectInvalidEnumLengthsAndNegativeTimestamp() {
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateFinding("EVENT", "T", "", "O", 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateFinding("ANOMALY", "T".repeat(201), "", "O", 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateFinding("ANOMALY", "T", "D".repeat(1001), "O", 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateFinding("ANOMALY", "T", "", "O".repeat(65), 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateFinding("ANOMALY", "T", "", "O", -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FirestoreContractValidator.validateFinding("ANOMALY", "T", "", "O", 9_007_199_254_740_992L)
        }
    }
}
