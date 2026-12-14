package com.uzylabs.sentinelshield.prosec

import com.uzylabs.sentinelshield.prosec.ui.ManagedPermissionFeature
import com.uzylabs.sentinelshield.prosec.ui.PermissionFeatureStatus
import com.uzylabs.sentinelshield.prosec.ui.PermissionManagerUiState
import com.uzylabs.sentinelshield.prosec.ui.RuntimeGrantDisposition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionManagerOptionalAccessTest {

    @Test
    fun deniedPhoneStateDoesNotBlockRequiredLocationAccess() {
        val state = PermissionManagerUiState(
            statuses = listOf(
                PermissionFeatureStatus(
                    feature = ManagedPermissionFeature.FINE_LOCATION,
                    disposition = RuntimeGrantDisposition.GRANTED
                ),
                PermissionFeatureStatus(
                    feature = ManagedPermissionFeature.PHONE_STATE,
                    disposition = RuntimeGrantDisposition.PERMANENTLY_DENIED
                )
            )
        )

        assertTrue(state.allGranted)
        assertEquals(1, state.requiredCount)
        assertEquals(1, state.grantedCount)
        assertTrue(state.missingPermissions.isEmpty())
    }

    @Test
    fun missingFineLocationStillBlocksRequiredPermissionState() {
        val state = PermissionManagerUiState(
            statuses = listOf(
                PermissionFeatureStatus(
                    feature = ManagedPermissionFeature.FINE_LOCATION,
                    disposition = RuntimeGrantDisposition.NOT_REQUESTED
                ),
                PermissionFeatureStatus(
                    feature = ManagedPermissionFeature.PHONE_STATE,
                    disposition = RuntimeGrantDisposition.GRANTED
                )
            )
        )

        assertFalse(state.allGranted)
        assertEquals(1, state.requiredCount)
        assertEquals(listOf(ManagedPermissionFeature.FINE_LOCATION.permission), state.missingPermissions)
    }
}
