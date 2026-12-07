package com.aistudio.sentinelshield.prosec.ui.screens

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aistudio.sentinelshield.prosec.model.PermissionDashboardState

/**
 * Compatibility wrapper delegating to Accompanist-backed PermissionSetupWizard.
 */
@Composable
fun PermissionWizardScreen(
    permissionState: PermissionDashboardState,
    vpnConsentIntent: Intent?,
    onPermissionsUpdated: () -> Unit,
    onContinue: () -> Unit,
    isWizardModal: Boolean = true,
    modifier: Modifier = Modifier
) {
    PermissionSetupWizard(
        permissionState = permissionState,
        vpnConsentIntent = vpnConsentIntent,
        onPermissionsUpdated = onPermissionsUpdated,
        onContinue = onContinue,
        isWizardModal = isWizardModal,
        modifier = modifier
    )
}
