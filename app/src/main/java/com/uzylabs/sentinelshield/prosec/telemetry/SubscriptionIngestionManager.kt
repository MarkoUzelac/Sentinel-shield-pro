package com.uzylabs.sentinelshield.prosec.telemetry

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence
import java.util.concurrent.Executor

/**
 * Result of reading active SIM/eSIM subscriptions from Android [SubscriptionManager]
 * with explicit provenance tracking and zero mocked fallback entries.
 */
sealed class SubscriptionReadResult {
    data class Available(
        val subscriptions: List<SubscriptionEvidence>,
        val provenance: String = "android_subscription_manager"
    ) : SubscriptionReadResult()

    data class Unavailable(
        val provenance: String,
        val detail: String? = null
    ) : SubscriptionReadResult()
}

/**
 * Native Android wrapper around [SubscriptionManager] with strict runtime permission checks
 * (`READ_PHONE_STATE`), API-level feature detection (`FEATURE_TELEPHONY_RADIO_ACCESS` on API 33+),
 * explicit provenance codes, and lifecycle-safe change listener management.
 *
 * Never fabricates placeholder SIM cards or carrier names when permissions or hardware are absent.
 */
class SubscriptionIngestionManager(private val context: Context) {

    private var activeListener: SubscriptionManager.OnSubscriptionsChangedListener? = null
    private var listenerManager: SubscriptionManager? = null

    fun hasTelephonyHardware(
        packageManager: PackageManager = context.packageManager,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean = if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)
    } else {
        packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    }

    fun hasPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Queries [SubscriptionManager.getActiveSubscriptionInfoList] strictly gated behind
     * hardware feature verification and `READ_PHONE_STATE`.
     */
    fun readActiveSubscriptions(): SubscriptionReadResult {
        if (!hasTelephonyHardware()) {
            return SubscriptionReadResult.Unavailable(
                provenance = PROVENANCE_HARDWARE_UNSUPPORTED,
                detail = "Device does not declare cellular radio hardware."
            )
        }
        if (!hasPhoneStatePermission()) {
            return SubscriptionReadResult.Unavailable(
                provenance = PROVENANCE_MISSING_PHONE_STATE,
                detail = "READ_PHONE_STATE permission is required to read SIM subscription metadata."
            )
        }
        val sm = context.getSystemService(SubscriptionManager::class.java)
            ?: return SubscriptionReadResult.Unavailable(
                provenance = PROVENANCE_SERVICE_UNAVAILABLE,
                detail = "Android SubscriptionManager system service is unavailable."
            )

        return try {
            val rawInfos = sm.activeSubscriptionInfoList
            if (rawInfos.isNullOrEmpty()) {
                SubscriptionReadResult.Unavailable(
                    provenance = PROVENANCE_NO_ACTIVE_SUBSCRIPTIONS,
                    detail = "No active SIM or eSIM subscriptions reported by SubscriptionManager."
                )
            } else {
                val mapped = rawInfos.map { info -> mapSubscriptionInfo(sm, info) }
                SubscriptionReadResult.Available(
                    subscriptions = mapped,
                    provenance = if (mapped.size > 1) {
                        PROVENANCE_ACTIVE_MULTISIM
                    } else {
                        PROVENANCE_ACTIVE_SINGLE_SIM
                    }
                )
            }
        } catch (e: SecurityException) {
            SubscriptionReadResult.Unavailable(
                provenance = PROVENANCE_SECURITY_EXCEPTION,
                detail = e.message ?: "SecurityException reading active subscriptions."
            )
        } catch (e: RuntimeException) {
            SubscriptionReadResult.Unavailable(
                provenance = PROVENANCE_READ_ERROR,
                detail = e.message ?: e.javaClass.simpleName
            )
        }
    }

    /**
     * Registers an [SubscriptionManager.OnSubscriptionsChangedListener] so dual-SIM / eSIM
     * hot-swaps trigger caller-controlled re-registration of Telephony callbacks.
     * Returns `true` if the listener was registered, `false` if unavailable or denied.
     */
    fun registerSubscriptionsChangedListener(
        executor: Executor? = null,
        onChanged: () -> Unit
    ): Boolean {
        unregisterSubscriptionsChangedListener()
        if (!hasTelephonyHardware() || !hasPhoneStatePermission()) return false
        val sm = context.getSystemService(SubscriptionManager::class.java) ?: return false

        val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                onChanged()
            }
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && executor != null) {
                sm.addOnSubscriptionsChangedListener(executor, listener)
            } else {
                @Suppress("DEPRECATION")
                if (Looper.myLooper() != null) {
                    sm.addOnSubscriptionsChangedListener(listener)
                } else {
                    Handler(Looper.getMainLooper()).post {
                        runCatching {
                            @Suppress("DEPRECATION")
                            sm.addOnSubscriptionsChangedListener(listener)
                        }
                    }
                }
            }
            listenerManager = sm
            activeListener = listener
            true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    fun unregisterSubscriptionsChangedListener() {
        val listener = activeListener ?: return
        val sm = listenerManager
        try {
            sm?.removeOnSubscriptionsChangedListener(listener)
        } catch (_: Exception) {
        } finally {
            activeListener = null
            listenerManager = null
        }
    }

    private fun mapSubscriptionInfo(
        sm: SubscriptionManager,
        info: SubscriptionInfo
    ): SubscriptionEvidence {
        val roaming = try {
            sm.isNetworkRoaming(info.subscriptionId)
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }

        val mcc: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.mccString?.takeIf { it.isNotBlank() }
        } else {
            @Suppress("DEPRECATION")
            info.mcc.takeIf { it > 0 }?.toString()
        }

        val mnc: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.mncString?.takeIf { it.isNotBlank() }
        } else {
            @Suppress("DEPRECATION")
            info.mnc.takeIf { it > 0 }?.toString()
        }

        val embedded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                info.isEmbedded
            } catch (_: RuntimeException) {
                false
            }
        } else {
            false
        }

        return SubscriptionEvidence(
            subscriptionId = info.subscriptionId,
            simSlotIndex = info.simSlotIndex,
            carrierName = info.carrierName?.toString()?.takeIf { it.isNotBlank() },
            displayName = info.displayName?.toString()?.takeIf { it.isNotBlank() },
            countryIso = info.countryIso?.takeIf { it.isNotBlank() }?.uppercase(),
            isNetworkRoaming = roaming,
            mcc = mcc,
            mnc = mnc,
            isEmbedded = embedded,
            provenance = if (embedded) PROVENANCE_ACTIVE_ESIM else PROVENANCE_ACTIVE_SINGLE_SIM
        )
    }

    companion object {
        const val PROVENANCE_HARDWARE_UNSUPPORTED = "telephony_hardware_unsupported"
        const val PROVENANCE_MISSING_PHONE_STATE = "runtime_permission_missing_phone_state"
        const val PROVENANCE_SERVICE_UNAVAILABLE = "subscription_service_unavailable"
        const val PROVENANCE_NO_ACTIVE_SUBSCRIPTIONS = "no_active_subscriptions"
        const val PROVENANCE_SECURITY_EXCEPTION = "subscription_security_exception"
        const val PROVENANCE_READ_ERROR = "subscription_read_error"
        const val PROVENANCE_ACTIVE_SINGLE_SIM = "android_subscription_manager"
        const val PROVENANCE_ACTIVE_MULTISIM = "android_subscription_manager_multisim"
        const val PROVENANCE_ACTIVE_ESIM = "android_subscription_manager_esim"
    }
}
