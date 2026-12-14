package com.uzylabs.sentinelshield.prosec

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.model.CryptographicHandshakeStatus
import com.uzylabs.sentinelshield.prosec.vpn.WireGuardTunnelManager
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.Statistics
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.Key
import com.wireguard.crypto.KeyPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RoboConfig
import java.net.InetAddress
import java.util.Collection

@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [34])
class WireGuardTunnelManagerTest {

    private lateinit var context: Context
    private val samplePrivateKey = "yAnz5TF+lXXJte14tji3zlMNq+hd2rYUIgJBgB3fBmk="
    private val sampleValidConfig = """
        [Interface]
        PrivateKey = $samplePrivateKey
        Address = 10.99.0.42/32
        DNS = 1.1.1.1, 1.0.0.1
        MTU = 1380

        [Peer]
        PublicKey = xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=
        Endpoint = 198.51.100.1:51820
        AllowedIPs = 0.0.0.0/0
    """.trimIndent()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun parseConfig_validConfig_parsesSuccessfully() {
        val res = WireGuardTunnelManager.parseConfig(sampleValidConfig)
        assertTrue(res.isSuccess)
        val config = res.getOrThrow()
        val summary = WireGuardTunnelManager.summarizeConfig(config)
        assertTrue(summary.isConfigured)
        assertEquals("198.51.100.1:51820", summary.endpoint)
        assertEquals(listOf("1.1.1.1", "1.0.0.1"), summary.dnsServers)
        assertEquals(1380, summary.mtu)
        assertEquals(listOf("10.99.0.42/32"), summary.interfaceAddresses)
    }

    @Test
    fun parseConfig_invalidConfig_returnsFailure() {
        val res = WireGuardTunnelManager.parseConfig("corrupt invalid config content")
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun materializeTemplate_replacesPlaceholderCorrectly() {
        val template = "[Interface]\nPrivateKey = {{GENERATED_PRIVATE_KEY}}\nAddress = 10.0.0.2/32"
        val customKey = "4cZ8Wf9pQ=="
        val materialized = WireGuardTunnelManager.materializeTemplate(template, customKey)
        assertTrue(materialized.contains("PrivateKey = 4cZ8Wf9pQ=="))
        assertFalse(materialized.contains("{{GENERATED_PRIVATE_KEY}}"))
    }

    @Test
    fun generateKeyPair_createsValidCurve25519Keys() {
        val keyPair = WireGuardTunnelManager.generateKeyPair()
        assertNotNull(keyPair.privateKey)
        assertNotNull(keyPair.publicKey)
        assertEquals(44, keyPair.privateKey.toBase64().length)
        assertEquals(44, keyPair.publicKey.toBase64().length)
    }

    @Test
    fun parseWarpRegistrationResponse_extractsEndpointAndGeneratesConfig() {
        val sampleJson = """
            {
              "config": {
                "interface": {
                  "addresses": {
                    "v4": "172.16.0.2"
                  }
                },
                "peers": [
                  {
                    "public_key": "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
                    "endpoint": {
                      "v4": "162.159.192.1:2408"
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val generated = WireGuardTunnelManager.parseWarpRegistrationResponse(sampleJson, samplePrivateKey)
        assertTrue(generated.contains("PrivateKey = $samplePrivateKey"))
        assertTrue(generated.contains("Address = 172.16.0.2/32"))
        assertTrue(generated.contains("Endpoint = 162.159.192.1:2408"))
    }

    @Test
    fun evaluateHandshakeStatus_whenTunnelDown_returnsNotAttempted() {
        val manager = WireGuardTunnelManager(context)
        val evidence = manager.evaluateHandshakeStatus()
        assertEquals(CryptographicHandshakeStatus.NOT_ATTEMPTED, evidence.status)
        assertFalse(evidence.isCryptographicallyVerified)
    }

    @Test
    fun evaluateHandshakeStatus_whenTunnelUpWithHealthyHandshake_returnsEstablished() {
        val now = 1_700_000_000_000L
        val peerKey = Key.fromBase64("xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=")

        // Handshake occurred 45 seconds ago (< 180s healthy window)
        val stats = FakeStatistics(
            peersList = listOf(peerKey),
            rx = 1048576L,
            tx = 524288L,
            lastHandshakeMs = now - 45_000L
        )
        val fakeBackend = FakeBackend(stats)
        val manager = WireGuardTunnelManager(context, customBackend = fakeBackend)
        manager.onStateChange(Tunnel.State.UP)

        val evidence = manager.evaluateHandshakeStatus(now)
        assertEquals(CryptographicHandshakeStatus.ESTABLISHED, evidence.status)
        assertTrue(evidence.isCryptographicallyVerified)
        assertEquals(45L, evidence.elapsedSinceHandshakeSec)
        assertEquals(1048576L, evidence.rxBytes)
        assertEquals(524288L, evidence.txBytes)
    }

    @Test
    fun evaluateHandshakeStatus_whenHandshakeStale_returnsStale() {
        val now = 1_700_000_000_000L
        val peerKey = Key.fromBase64("xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=")

        // Handshake occurred 240 seconds ago (between 181s and 300s stale window)
        val stats = FakeStatistics(
            peersList = listOf(peerKey),
            rx = 2048L,
            tx = 1024L,
            lastHandshakeMs = now - 240_000L
        )
        val fakeBackend = FakeBackend(stats)
        val manager = WireGuardTunnelManager(context, customBackend = fakeBackend)
        manager.onStateChange(Tunnel.State.UP)

        val evidence = manager.evaluateHandshakeStatus(now)
        assertEquals(CryptographicHandshakeStatus.STALE, evidence.status)
        assertFalse(evidence.isCryptographicallyVerified)
        assertEquals(240L, evidence.elapsedSinceHandshakeSec)
    }

    @Test
    fun evaluateHandshakeStatus_whenHandshakeUnresponsive_returnsUnresponsive() {
        val now = 1_700_000_000_000L
        val peerKey = Key.fromBase64("xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=")

        // Handshake occurred 400 seconds ago (> 300s unresponsive window)
        val stats = FakeStatistics(
            peersList = listOf(peerKey),
            rx = 500L,
            tx = 500L,
            lastHandshakeMs = now - 400_000L
        )
        val fakeBackend = FakeBackend(stats)
        val manager = WireGuardTunnelManager(context, customBackend = fakeBackend)
        manager.onStateChange(Tunnel.State.UP)

        val evidence = manager.evaluateHandshakeStatus(now)
        assertEquals(CryptographicHandshakeStatus.UNRESPONSIVE, evidence.status)
        assertFalse(evidence.isCryptographicallyVerified)
    }

    private class FakeBackend(private val stats: Statistics) : Backend {
        override fun getDnsServers(tunnel: Tunnel): Collection<InetAddress> = emptyList()
        override fun getState(tunnel: Tunnel): Tunnel.State = Tunnel.State.UP
        override fun getStatistics(tunnel: Tunnel): Statistics = stats
        override fun getVersion(): String = "WireGuard-Test-Mock/1.0"
        override fun setState(tunnel: Tunnel, state: Tunnel.State, config: Config?): Tunnel.State = state
    }

    private class FakeStatistics(
        private val peersList: List<Key>,
        private val rx: Long,
        private val tx: Long,
        private val lastHandshakeMs: Long
    ) : Statistics() {
        override fun isZero(): Boolean = false
        override fun peer(key: Key?): Statistics.PeerStats = object : Statistics.PeerStats() {
            override fun getLatestHandshakeEpochMillis(): Long = lastHandshakeMs
            override fun getRxBytes(): Long = rx
            override fun getTxBytes(): Long = tx
        }
        override fun peers(): Array<Key> = peersList.toTypedArray()
        override fun totalRx(): Long = rx
        override fun totalTx(): Long = tx
    }
}
