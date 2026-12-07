package com.aistudio.sentinelshield.prosec.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aistudio.sentinelshield.prosec.ui.theme.JetBrainsMonoFontFamily
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorAmber
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorBgPrimary
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorBorder
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorCyan
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorPrimary
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorRed
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorSecondaryGreen
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorSurface
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorTextPrimary
import com.aistudio.sentinelshield.prosec.ui.theme.PhosphorTextSecondary
import com.aistudio.sentinelshield.prosec.ui.theme.SpaceGroteskFontFamily

enum class ManagedPermissionFeature(
    val permission: String,
    val title: String,
    val description: String,
    val impact: String
) {
    FINE_LOCATION(
        permission = Manifest.permission.ACCESS_FINE_LOCATION,
        title = "Precise GPS & RF Location",
        description = "Allows reading live GNSS satellite fixes, cell tower IDs, and Wi-Fi BSSID observations.",
        impact = "Required for Radar, Tactical Map, GNSS Sky-Plot, and Cell ID capture."
    ),
    PHONE_STATE(
        permission = Manifest.permission.READ_PHONE_STATE,
        title = "Cellular Radio & Phone State",
        description = "Allows inspecting network generation (2G/3G/LTE/5G NR), MCC/MNC codes, and radio transitions.",
        impact = "Required for TelephonyManager telemetry and 2G downgrade alerts."
    ),
    PHONE_NUMBERS(
        permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Manifest.permission.READ_PHONE_NUMBERS
        } else {
            Manifest.permission.READ_PHONE_STATE
        },
        title = "SIM Subscription Numbers",
        description = "Allows reading carrier-provisioned line metadata on Android 8.0+ for multi-SIM correlation.",
        impact = "Used strictly for local subscription verification; never transmitted externally."
    )
}

enum class RuntimeGrantDisposition {
    GRANTED,
    NOT_REQUESTED,
    RATIONALE_NEEDED,
    PERMANENTLY_DENIED
}

@Immutable
data class PermissionFeatureStatus(
    val feature: ManagedPermissionFeature,
    val disposition: RuntimeGrantDisposition
) {
    val isGranted: Boolean get() = disposition == RuntimeGrantDisposition.GRANTED
}

@Immutable
data class PermissionManagerUiState(
    val statuses: List<PermissionFeatureStatus>,
    val feedbackMessage: String? = null
) {
    val allGranted: Boolean get() = statuses.all { it.isGranted }
    val grantedCount: Int get() = statuses.count { it.isGranted }
    val missingPermissions: List<String>
        get() = statuses.filterNot { it.isGranted }.map { it.feature.permission }.distinct()
}

@Stable
class PermissionManagerController(
    private val context: Context,
    private val onRequestBatch: (List<String>) -> Unit,
    private val onRequestSingle: (String) -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onRefreshState: () -> Unit,
    stateProvider: () -> PermissionManagerUiState
) {
    private val getState = stateProvider
    val state: PermissionManagerUiState get() = getState()

    fun requestAllMissing() {
        val missing = state.missingPermissions
        if (missing.isNotEmpty()) {
            onRequestBatch(missing)
        }
    }

    fun requestFeature(feature: ManagedPermissionFeature) {
        onRequestSingle(feature.permission)
    }

    fun openAppSettings() = onOpenSettings()

    fun refresh() = onRefreshState()
}

/**
 * Creates and remembers a lifecycle-aware [PermissionManagerController] handling
 * `ACCESS_FINE_LOCATION`, `READ_PHONE_STATE`, and `READ_PHONE_NUMBERS` runtime requests
 * via Activity Result APIs without repetitive background prompting.
 */
@Composable
fun rememberPermissionManager(
    onPermissionsChanged: () -> Unit = {}
): PermissionManagerController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }

    var requestedPermissions by remember { mutableStateOf(emptySet<String>()) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    fun evaluate(): PermissionManagerUiState {
        val statuses = ManagedPermissionFeature.entries.map { feature ->
            val granted = ContextCompat.checkSelfPermission(
                context,
                feature.permission
            ) == PackageManager.PERMISSION_GRANTED
            val disposition = when {
                granted -> RuntimeGrantDisposition.GRANTED
                activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    feature.permission
                ) -> RuntimeGrantDisposition.RATIONALE_NEEDED
                feature.permission in requestedPermissions -> RuntimeGrantDisposition.PERMANENTLY_DENIED
                else -> RuntimeGrantDisposition.NOT_REQUESTED
            }
            PermissionFeatureStatus(feature = feature, disposition = disposition)
        }
        return PermissionManagerUiState(statuses = statuses, feedbackMessage = feedbackMessage)
    }

    val singleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshTick++
        feedbackMessage = if (granted) {
            "Runtime permission granted."
        } else {
            "Permission declined. Limited mode remains active until granted."
        }
        onPermissionsChanged()
    }

    val multiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        requestedPermissions = requestedPermissions + results.keys
        refreshTick++
        val deniedCount = results.values.count { !it }
        feedbackMessage = if (deniedCount == 0) {
            "All requested location and telephony permissions granted."
        } else {
            "$deniedCount permission(s) declined. You can retry or open App Settings."
        }
        onPermissionsChanged()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                onPermissionsChanged()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentState = remember(refreshTick, requestedPermissions, feedbackMessage) {
        evaluate()
    }

    return remember(currentState) {
        PermissionManagerController(
            context = context,
            onRequestBatch = { perms ->
                requestedPermissions = requestedPermissions + perms
                multiLauncher.launch(perms.toTypedArray())
            },
            onRequestSingle = { perm ->
                requestedPermissions = requestedPermissions + perm
                singleLauncher.launch(perm)
            },
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            },
            onRefreshState = {
                refreshTick++
                onPermissionsChanged()
            },
            stateProvider = { currentState }
        )
    }
}

/**
 * Reusable Phosphor Matrix UI Permission Manager panel covering
 * ACCESS_FINE_LOCATION, READ_PHONE_STATE, and READ_PHONE_NUMBERS.
 */
@Composable
fun PermissionManagerPanel(
    controller: PermissionManagerController = rememberPermissionManager(),
    modifier: Modifier = Modifier
) {
    val state = controller.state

    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, PhosphorBorder, RoundedCornerShape(10.dp))
            .testTag("permission_manager_panel"),
        colors = CardDefaults.cardColors(containerColor = PhosphorSurface),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TELEMETRY PERMISSION MANAGER",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PhosphorTextPrimary
                    )
                    Text(
                        text = "${state.grantedCount}/${state.statuses.size} CORE TELEMETRY PERMISSIONS GRANTED",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = if (state.allGranted) PhosphorSecondaryGreen else PhosphorPrimary
                    )
                }

                if (!state.allGranted) {
                    Button(
                        onClick = { controller.requestAllMissing() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PhosphorPrimary,
                            contentColor = PhosphorBgPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("perm_manager_request_all")
                    ) {
                        Text("ALLOW ALL", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            state.feedbackMessage?.let { msg ->
                val isWarning = msg.contains("declined", ignoreCase = true)
                val color = if (isWarning) PhosphorAmber else PhosphorSecondaryGreen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(color.copy(alpha = 0.14f))
                        .border(0.8.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(8.dp)
                        .testTag("perm_manager_feedback"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isWarning) Icons.Default.Info else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextPrimary
                    )
                }
            }

            state.statuses.forEach { item ->
                val accent = when (item.disposition) {
                    RuntimeGrantDisposition.GRANTED -> PhosphorSecondaryGreen
                    RuntimeGrantDisposition.NOT_REQUESTED -> PhosphorCyan
                    RuntimeGrantDisposition.RATIONALE_NEEDED -> PhosphorAmber
                    RuntimeGrantDisposition.PERMANENTLY_DENIED -> PhosphorRed
                }
                val icon: ImageVector = when (item.feature) {
                    ManagedPermissionFeature.FINE_LOCATION -> Icons.Default.MyLocation
                    ManagedPermissionFeature.PHONE_STATE -> Icons.Default.CellTower
                    ManagedPermissionFeature.PHONE_NUMBERS -> Icons.Default.SimCard
                }
                val badge = when (item.disposition) {
                    RuntimeGrantDisposition.GRANTED -> "GRANTED"
                    RuntimeGrantDisposition.NOT_REQUESTED -> "REQUIRED"
                    RuntimeGrantDisposition.RATIONALE_NEEDED -> "RATIONALE"
                    RuntimeGrantDisposition.PERMANENTLY_DENIED -> "SETTINGS"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(PhosphorBgPrimary.copy(alpha = 0.55f))
                        .border(0.8.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(icon, contentDescription = item.feature.title, tint = accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = item.feature.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = PhosphorTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badge,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }

                    Text(
                        text = item.feature.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = PhosphorTextSecondary
                    )
                    Text(
                        text = item.feature.impact,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = accent.copy(alpha = 0.9f)
                    )

                    if (!item.isGranted) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (item.disposition != RuntimeGrantDisposition.PERMANENTLY_DENIED) {
                                Button(
                                    onClick = { controller.requestFeature(item.feature) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PhosphorPrimary,
                                        contentColor = PhosphorBgPrimary
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("perm_manager_grant_${item.feature.name.lowercase()}")
                                ) {
                                    Text("GRANT", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedButton(
                                onClick = { controller.openAppSettings() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PhosphorCyan),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("perm_manager_settings_${item.feature.name.lowercase()}")
                            ) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("SETTINGS", fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
