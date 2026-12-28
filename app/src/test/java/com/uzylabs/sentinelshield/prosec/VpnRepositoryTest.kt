package com.uzylabs.sentinelshield.prosec

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.model.VpnConnectionStatus
import com.uzylabs.sentinelshield.prosec.model.VpnProtocol
import com.uzylabs.sentinelshield.prosec.repositories.VpnRepository
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileNotFoundException
import java.security.GeneralSecurityException
import javax.crypto.AEADBadTagException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VpnRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: SentinelDatabase

    private val samplePrivateKey = "yAnz5TF+lXXJte14tji3zlMNq+hd2rYUIgJBgB3fBmk="
    private val samplePsk = "p2N9dP2i6s7r6j9cX7Q5jK6b0E9T6k2M4pL3N5vW8yA="
    private val sampleUserConfig = """
        [Interface]
        PrivateKey = $samplePrivateKey
        Address = 10.99.0.42/32
        DNS = 9.9.9.9, 149.112.112.112
        MTU = 1380

        [Peer]
        PublicKey = xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=
        PresharedKey = $samplePsk
        Endpoint = 203.0.113.77:51820
        AllowedIPs = 0.0.0.0/0
    """.trimIndent()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SentinelDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        context.deleteSharedPreferences("sentinel_wg_vault")
        context.deleteSharedPreferences("sentinel_wg_fallback")
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun secureStorage_persistsConfigInEncryptedPrefsAndStripsPrivateKeyFromSummary() = runBlocking {
        // Seed legacy plaintext file to confirm repository deletes it proactively
        context.getSharedPreferences("sentinel_wg_fallback", Context.MODE_PRIVATE)
            .edit()
            .putString("wg_raw_config", "legacy_plaintext_secret")
            .commit()

        val fakeEncryptedPrefs = InMemorySharedPreferences()
        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { fakeEncryptedPrefs }
        )

        assertTrue(repo.vaultStorageEncrypted)
        val saveRes = repo.saveAndValidateWireGuardConfig(sampleUserConfig)
        assertTrue(saveRes.isSuccess)

        val summary = repo.vpnState.value.configSummary
        assertTrue(summary.isConfigured)
        assertEquals("203.0.113.77:51820", summary.endpoint)
        assertEquals(listOf("9.9.9.9", "149.112.112.112"), summary.dnsServers)
        assertEquals(1380, summary.mtu)
        assertEquals(listOf("10.99.0.42/32"), summary.interfaceAddresses)
        assertTrue(summary.hasPreSharedKey)
        assertFalse(summary.toString().contains(samplePrivateKey))
        assertFalse(summary.toString().contains(samplePsk))

        // Verify encrypted store holds the config and plaintext fallback remains empty
        assertEquals(sampleUserConfig, fakeEncryptedPrefs.getString("wg_raw_config", null))
        assertEquals(VpnRepository.ORIGIN_USER_IMPORTED, fakeEncryptedPrefs.getString("wg_profile_origin", null))
        assertTrue(context.getSharedPreferences("sentinel_wg_fallback", Context.MODE_PRIVATE).all.isEmpty())

        // Audit entry must not expose raw PrivateKey
        val logs = waitForAuditStatus("CONFIG_SAVED")
        assertTrue(logs.any { it.verificationStatus == "CONFIG_SAVED" })
        assertTrue(logs.none { it.details.contains(samplePrivateKey) })
    }

    @Test
    fun secureStorage_reloadsSavedUserConfigAcrossRestarts() {
        val fakeEncryptedPrefs = InMemorySharedPreferences()
        val firstRepo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { fakeEncryptedPrefs }
        )
        assertTrue(firstRepo.saveAndValidateWireGuardConfig(sampleUserConfig).isSuccess)

        // New repository instance backed by same encrypted store must retain user profile
        val secondRepo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { fakeEncryptedPrefs }
        )
        val restored = secondRepo.vpnState.value.configSummary
        assertTrue(restored.isConfigured)
        assertEquals("203.0.113.77:51820", restored.endpoint)
        assertEquals(listOf("10.99.0.42/32"), restored.interfaceAddresses)
    }

    @Test
    fun keyInvalidation_whenKeystoreInitThrows_fallsBackToVolatileMemoryWithoutPlaintextDiskWrite() {
        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { throw GeneralSecurityException("Android Keystore key permanently invalidated") }
        )

        assertFalse(repo.vaultStorageEncrypted)
        // Bundled assets/default_vpn.conf still initializes in volatile session memory
        val summary = repo.vpnState.value.configSummary
        assertTrue(summary.isConfigured)
        assertEquals("engage.cloudflareclient.com:2408", summary.endpoint)
        assertEquals(listOf("1.1.1.1", "1.0.0.1"), summary.dnsServers)
        assertTrue(repo.vpnState.value.errorMessage.orEmpty().contains("memory only", ignoreCase = true))

        // Verify zero plaintext XML fallback written to disk
        assertTrue(context.getSharedPreferences("sentinel_wg_fallback", Context.MODE_PRIVATE).all.isEmpty())
        assertTrue(context.getSharedPreferences("sentinel_wg_vault", Context.MODE_PRIVATE).all.isEmpty())
    }

    @Test
    fun keyInvalidation_atRuntimeDuringReadAndWrite_quarantinesVaultAndPreservesConfigInMemory() = runBlocking {
        val failingPrefs = InMemorySharedPreferences(
            failOnRead = { AEADBadTagException("Key invalidated after lockscreen change") },
            failOnWrite = { GeneralSecurityException("Keystore master key permanently invalidated") }
        )

        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { failingPrefs }
        )

        // Read failure on init quarantines vault and loads default_vpn.conf cleanly in memory
        assertFalse(repo.vaultStorageEncrypted)
        assertTrue(repo.vpnState.value.configSummary.isConfigured)
        assertEquals("engage.cloudflareclient.com:2408", repo.vpnState.value.configSummary.endpoint)

        // Write failure during save with separate failing-write prefs instance must NOT misreport invalid config
        val writeFailPrefs = InMemorySharedPreferences()
        val repoWriteFail = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { writeFailPrefs }
        )
        // Arm write key invalidation after initial bundled template bootstrap completes
        writeFailPrefs.failOnWrite = { GeneralSecurityException("Keystore write key invalidated") }
        val saveResult = repoWriteFail.saveAndValidateWireGuardConfig(sampleUserConfig)
        assertTrue(saveResult.isSuccess)
        assertFalse(repoWriteFail.vaultStorageEncrypted)
        assertEquals("203.0.113.77:51820", repoWriteFail.vpnState.value.configSummary.endpoint)
        assertTrue(repoWriteFail.vpnState.value.errorMessage.orEmpty().contains("key invalidated", ignoreCase = true))

        val logs = waitForAuditStatus("VAULT_KEY_INVALIDATED")
        assertTrue(logs.any { it.verificationStatus == "VAULT_KEY_INVALIDATED" })
    }

    @Test
    fun invalidWireGuardConfig_isRejectedWithoutClobberingExistingProfile() {
        val fakeEncryptedPrefs = InMemorySharedPreferences()
        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { fakeEncryptedPrefs }
        )
        assertTrue(repo.saveAndValidateWireGuardConfig(sampleUserConfig).isSuccess)

        val badResult = repo.saveAndValidateWireGuardConfig("[Interface]\nPrivateKey = invalid_key")
        assertTrue(badResult.isFailure)
        assertTrue(repo.vpnState.value.errorMessage.orEmpty().startsWith("Invalid WireGuard config"))
        // Previously saved valid profile remains active
        assertEquals("203.0.113.77:51820", repo.vpnState.value.configSummary.endpoint)
        assertEquals(sampleUserConfig, fakeEncryptedPrefs.getString("wg_raw_config", null))
    }

    @Test
    fun assetTemplateFallback_whenAssetMissing_returnsFailureAndErrorMessage() {
        val fakeEncryptedPrefs = InMemorySharedPreferences()
        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { fakeEncryptedPrefs },
            assetTemplateReader = { name -> throw FileNotFoundException("Missing asset: $name") }
        )

        assertFalse(repo.vpnState.value.configSummary.isConfigured)
        assertTrue(repo.vpnState.value.errorMessage.orEmpty().contains("Failed to load bundled WireGuard template"))
    }

    @Test
    fun tunnelInitialization_withoutVpnConsent_requestsAuthorizationBeforeStartingBackend() {
        var backendInvocations = 0
        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { InMemorySharedPreferences() },
            vpnConsentIntentProvider = { Intent("android.net.VpnService.PREPARE") },
            tunnelConnectExecutor = { _, _ ->
                backendInvocations++
                Tunnel.State.UP
            }
        )

        repo.connect()

        assertEquals(0, backendInvocations)
        assertFalse(repo.vpnState.value.isSystemPermissionGranted)
        assertEquals(VpnConnectionStatus.AUTHORIZATION_REQUIRED, repo.vpnState.value.connectionStatus)
        assertTrue(repo.vpnState.value.errorMessage.orEmpty().contains("VPN permission required"))
    }

    @Test
    fun failedAndroidPermissionQueryDoesNotAuthorizeVpn() {
        val repo = VpnRepository(
            context = context,
            encryptedPrefsProvider = { InMemorySharedPreferences() },
            vpnConsentIntentProvider = { throw SecurityException("VPN unavailable") }
        )
        assertFalse(repo.vpnState.value.isSystemPermissionGranted)
        repo.connect()
        assertEquals(VpnConnectionStatus.AUTHORIZATION_REQUIRED, repo.vpnState.value.connectionStatus)
    }

    @Test
    fun tunnelInitialization_requiresAnExplicitProfileAndDoesNotRegisterOnConnect() = runBlocking {
        var capturedEndpoint: String? = null
        var capturedDns: List<String> = emptyList()
        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { InMemorySharedPreferences() },
            vpnConsentIntentProvider = { null },
            tunnelConnectExecutor = { _, parsedConfig ->
                capturedEndpoint = parsedConfig.peers.firstOrNull()?.endpoint?.get()?.toString()
                capturedDns = parsedConfig.`interface`.dnsServers.mapNotNull { it.hostAddress }
                Tunnel.State.UP
            }
        )

        assertTrue(repo.vpnState.value.configSummary.isTemplate)
        assertFalse(repo.vpnState.value.isProvisioningWireGuard)
        repo.connect()
        assertEquals(VpnConnectionStatus.ERROR, repo.vpnState.value.connectionStatus)
        assertFalse(repo.vpnState.value.isProvisioningWireGuard)
        assertNull(capturedEndpoint)

        repo.clearSavedConfig()
        assertFalse(repo.vpnState.value.configSummary.isConfigured)
        repo.connect()
        assertEquals(VpnConnectionStatus.ERROR, repo.vpnState.value.connectionStatus)
        assertFalse(repo.vpnState.value.isProvisioningWireGuard)
        assertNull(capturedEndpoint)

        assertTrue(repo.saveAndValidateWireGuardConfig(sampleUserConfig).isSuccess)
        assertFalse(repo.vpnState.value.configSummary.isTemplate)
        repo.connect()

        val connected = waitForVpnStatus(repo, VpnConnectionStatus.CONNECTED)
        assertTrue("Expected CONNECTED but got ${repo.vpnState.value.connectionStatus}", connected)
        assertEquals("203.0.113.77:51820", capturedEndpoint)
        assertEquals(listOf("9.9.9.9", "149.112.112.112"), capturedDns)
        assertNull(repo.vpnState.value.errorMessage)
        repo.disconnect()
    }

    @Test
    fun tunnelInitialization_whenBackendThrows_transitionsToErrorAndAuditsFailure() = runBlocking {
        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { InMemorySharedPreferences() },
            vpnConsentIntentProvider = { null },
            tunnelConnectExecutor = { _, _ ->
                throw IllegalStateException("tun0 interface allocation denied")
            }
        )
        assertTrue(repo.saveAndValidateWireGuardConfig(sampleUserConfig).isSuccess)

        repo.connect()

        val errored = waitForVpnStatus(repo, VpnConnectionStatus.ERROR)
        assertTrue("Expected ERROR but got ${repo.vpnState.value.connectionStatus}", errored)
        assertTrue(
            repo.vpnState.value.errorMessage.orEmpty().contains("WireGuard start failed: tun0 interface allocation denied")
        )
        val logs = waitForAuditStatus("TUNNEL_ERROR")
        val tunnelErr = logs.firstOrNull { it.verificationStatus == "TUNNEL_ERROR" }
        assertNotNull(tunnelErr)
        assertTrue(tunnelErr!!.details.contains("tun0 interface allocation denied"))
    }

    @Test
    fun openVpnProtocol_connectReportsUnavailableWithoutMockingConnection() {
        val repo = VpnRepository(
            context = context,
            evidenceLogDao = database.evidenceLogDao(),
            encryptedPrefsProvider = { InMemorySharedPreferences() },
            vpnConsentIntentProvider = { null }
        )
        repo.selectProtocol(VpnProtocol.OPENVPN)
        repo.connect()
        assertEquals(VpnConnectionStatus.ERROR, repo.vpnState.value.connectionStatus)
        assertTrue(repo.vpnState.value.errorMessage.orEmpty().contains("unavailable", ignoreCase = true))
    }

    private suspend fun waitForVpnStatus(
        repo: VpnRepository,
        expected: VpnConnectionStatus,
        timeoutMs: Long = 8_000L
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (repo.vpnState.value.connectionStatus == expected) return true
            kotlinx.coroutines.delay(50L)
        }
        return repo.vpnState.value.connectionStatus == expected
    }

    private suspend fun waitForAuditStatus(
        expectedStatus: String,
        timeoutMs: Long = 3_000L
    ): List<com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity> {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val logs = database.evidenceLogDao().observeRecentLogs(50).first()
            if (logs.any { it.verificationStatus == expectedStatus }) return logs
            kotlinx.coroutines.delay(30L)
        }
        return database.evidenceLogDao().observeRecentLogs(50).first()
    }

    private class InMemorySharedPreferences(
        var failOnRead: (() -> Throwable)? = null,
        var failOnWrite: (() -> Throwable)? = null
    ) : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()

        override fun getString(key: String?, defValue: String?): String? {
            failOnRead?.let { throw it.invoke() }
            return data[key] as? String ?: defValue
        }

        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private val removals = linkedSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                failOnWrite?.let { throw it.invoke() }
                if (key != null) pending[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?): SharedPreferences.Editor = apply { if (key != null) removals += key }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                failOnWrite?.let { throw it.invoke() }
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                data.putAll(pending)
            }
        }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }
}
