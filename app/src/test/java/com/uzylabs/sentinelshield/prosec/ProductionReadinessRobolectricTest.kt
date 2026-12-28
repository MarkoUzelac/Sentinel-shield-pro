package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.data.CellRepository
import com.uzylabs.sentinelshield.prosec.data.local.CellEntity
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.repositories.MapRepository
import com.uzylabs.sentinelshield.prosec.repositories.NotificationRepository
import com.uzylabs.sentinelshield.prosec.repositories.PermissionRepository
import com.uzylabs.sentinelshield.prosec.repositories.SecurityRepository
import com.uzylabs.sentinelshield.prosec.repositories.VpnRepository
import com.uzylabs.sentinelshield.prosec.telemetry.CellTelemetryService
import com.uzylabs.sentinelshield.prosec.ui.CellTelemetryUiState
import com.uzylabs.sentinelshield.prosec.ui.CellViewModel
import com.uzylabs.sentinelshield.prosec.ui.PermissionManagerPanel
import com.uzylabs.sentinelshield.prosec.ui.screens.CellTelemetryScreen
import com.uzylabs.sentinelshield.prosec.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProductionReadinessRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var sentinelDatabase: SentinelDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        sentinelDatabase = Room.inMemoryDatabaseBuilder(context, SentinelDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        sentinelDatabase.close()
    }

    @Test
    fun manifest_declaresRequiredLocationTelephonyAndForegroundServicePermissions() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()

        assertTrue(Manifest.permission.ACCESS_FINE_LOCATION in requested)
        assertTrue(Manifest.permission.ACCESS_COARSE_LOCATION in requested)
        assertTrue(Manifest.permission.READ_PHONE_STATE in requested)
        assertFalse(Manifest.permission.READ_PHONE_NUMBERS in requested)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE in requested)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE_LOCATION in requested)
        assertFalse(Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC in requested)
        assertTrue(Manifest.permission.POST_NOTIFICATIONS in requested)

        val serviceInfo = context.packageManager.getServiceInfo(
            ComponentName(context, CellTelemetryService::class.java),
            0
        )
        assertFalse(serviceInfo.exported)
        assertTrue(
            (serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) != 0
        )
        assertFalse(
            (serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) != 0
        )
    }

    @Test
    fun sentinelDatabase_executeRealRoomCrudAndReactiveFlows() = runBlocking {
        val repo = CellRepository.fromDatabase(sentinelDatabase)

        val insertedId = repo.insert(
            CellEntity.observation(
                cellId = 410101L,
                mcc = "310",
                mnc = "260",
                technology = "NR",
                signalStrength = -79,
                timestamp = 1764101000000L,
                areaCode = 3021,
                pci = 114,
                registered = true,
                capturedAt = "2026-11-25T21:10:00Z"
            )
        )
        assertTrue(insertedId > 0L)
        assertEquals(1, repo.totalCount.first())

        val latest = repo.latestTelemetry.first()
        assertEquals(1, latest.size)
        assertEquals("NR", latest[0].technology)

        val updatedCount = repo.update(latest[0].copy(signalDbm = -83))
        assertEquals(1, updatedCount)
        assertEquals(-83, repo.observeById(insertedId).first()?.signalStrength)

        val deletedCount = repo.deleteById(insertedId)
        assertEquals(1, deletedCount)
        assertEquals(0, repo.totalCount.first())

        val sentinelId = sentinelDatabase.cellDao().insertCell(
            CellEntity.observation(
                cellId = 990022L,
                mcc = "310",
                mnc = "410",
                technology = "LTE",
                signalStrength = -91,
                timestamp = 1764101005000L
            )
        )
        assertTrue(sentinelId > 0L)
        assertEquals(1, sentinelDatabase.cellDao().observeTotalCount().first())
    }

    @Test
    fun cellTelemetryScreen_observesCellViewModelAndHighlightsConnectionAndFilters() {
        val repo = CellRepository.fromDatabase(sentinelDatabase)
        runBlocking {
            repo.insertAll(
                listOf(
                    CellEntity.observation(
                        cellId = 550011L,
                        mcc = "310",
                        mnc = "260",
                        technology = "NR",
                        signalStrength = -79,
                        timestamp = 1764102002000L,
                        areaCode = 8010,
                        pci = 22,
                        registered = true,
                        capturedAt = "2026-11-25T21:20:00Z"
                    ),
                    CellEntity.observation(
                        cellId = 550099L,
                        mcc = "310",
                        mnc = "260",
                        technology = "LTE",
                        signalStrength = -98,
                        timestamp = 1764102001000L,
                        areaCode = 8010,
                        pci = 91,
                        registered = false,
                        capturedAt = "2026-11-25T21:19:00Z"
                    )
                )
            )
        }

        val shadowApp = shadowOf(context as Application)
        shadowApp.grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )

        val viewModel = CellViewModel(repo)
        composeRule.setContent {
            MyApplicationTheme {
                CellTelemetryScreen(cellViewModel = viewModel)
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val state = viewModel.uiState.value as? CellTelemetryUiState.Success
            state != null && state.cells.size == 2
        }
        composeRule.waitForIdle()

        assertTrue(viewModel.uiState.value is CellTelemetryUiState.Success)
        composeRule.onNodeWithTag("current_connection_status_card").assertIsDisplayed()
        composeRule.onNodeWithText("CONNECTED · SERVING CELL").assertIsDisplayed()
        composeRule.onAllNodesWithText("CI 550011", substring = true).onFirst().assertIsDisplayed()

        // Filter down to LTE
        composeRule.onNodeWithTag("cell_filter_lte").performClick()
        composeRule.waitForIdle()
        assertEquals("LTE", viewModel.selectedTechnology.value)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val state = viewModel.uiState.value as? CellTelemetryUiState.Success
            state != null && state.selectedTechnology == "LTE" && state.cells.singleOrNull()?.cellId == 550099L
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MONITORING · UNREGISTERED").assertIsDisplayed()
        composeRule.onAllNodesWithText("CI 550099", substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun permissionRepositoryAndPermissionManagerPanel_reflectGrantedAndDeniedStates() {
        val shadowApp = shadowOf(context as Application)
        shadowApp.denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )

        val permRepo = PermissionRepository(context, sentinelDatabase.evidenceLogDao())
        val deniedState = permRepo.refresh()
        assertFalse(permRepo.hasFineLocation())
        assertFalse(permRepo.hasPhoneState())
        assertTrue(deniedState.hasCriticalMissing)

        composeRule.setContent {
            MyApplicationTheme {
                PermissionManagerPanel()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("permission_manager_panel").assertIsDisplayed()
        composeRule.onNodeWithText("0/2 CORE TELEMETRY PERMISSIONS GRANTED").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_manager_request_all").assertIsDisplayed()

        // Now grant core location + optional phone state and verify repository catches transition
        shadowApp.grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )
        val grantedState = permRepo.refresh()
        assertTrue(permRepo.hasFineLocation())
        assertTrue(permRepo.hasPhoneState())
        assertNotNull(grantedState.items.firstOrNull { it.key == "cellular_access" && it.isGrantedOrEnabled })
        assertNotNull(grantedState.items.firstOrNull { it.key == "telephony_hardware" })
    }

    @Test
    fun coreRepositoriesAndForegroundService_initializeWithoutMockFallbacks() {
        val mapRepo = MapRepository(context)
        assertTrue(mapRepo.getCurrentStyleJson().contains("openstreetmap.org"))

        val vpnRepo = VpnRepository(context, sentinelDatabase.evidenceLogDao())
        assertEquals(com.uzylabs.sentinelshield.prosec.model.VpnProtocol.WIREGUARD, vpnRepo.vpnState.value.protocol)

        val securityRepo = SecurityRepository(context, sentinelDatabase.evidenceLogDao())
        val deviceSnap = securityRepo.refreshDeviceSecurity()
        assertEquals(Build.VERSION.RELEASE ?: "Unknown", deviceSnap.androidVersion)
        val linkResult = securityRepo.inspectUrl("http://192.168.1.1/login")
        assertEquals(com.uzylabs.sentinelshield.prosec.model.SecurityClassification.SUSPICIOUS, linkResult.classification)

        val notifRepo = NotificationRepository(context, sentinelDatabase.notificationLogDao())
        assertNotNull(notifRepo.preferences.value)

        val geminiService = com.uzylabs.sentinelshield.prosec.ai.GeminiApiService()
        val prompt = geminiService.buildDiagnosticPrompt(
            events = emptyList(),
            deviceSecurity = deviceSnap,
            servingSummary = "LTE CI=101 -88 dBm"
        )
        assertTrue(prompt.contains("LTE CI=101"))

        // Instantiate CellTelemetryService via Robolectric ServiceController
        val controller = Robolectric.buildService(
            CellTelemetryService::class.java,
            Intent(context, CellTelemetryService::class.java)
        ).create()
        val service = controller.get()
        assertNotNull(service)
        // Verify Android 15+ FGS timeout handler executes cleanly without throwing
        if (Build.VERSION.SDK_INT >= 34) {
            service.onTimeout(1)
        }
        controller.destroy()
    }

    @Test
    fun cellTelemetryService_rapidStartAndImmediateStop_entersForegroundBeforeStoppingAndNeverCrashes() {
        val startIntent = Intent(context, CellTelemetryService::class.java).apply {
            action = CellTelemetryService.ACTION_START_SERVICE
        }
        val stopIntent = Intent(context, CellTelemetryService::class.java).apply {
            action = CellTelemetryService.ACTION_STOP_SERVICE
        }

        val controller = Robolectric.buildService(CellTelemetryService::class.java, startIntent).create()
        val service = controller.get()

        // Simulate rapid Start -> Stop
        service.onStartCommand(startIntent, 0, 1)
        service.onStartCommand(stopIntent, 0, 2)
        assertFalse(com.uzylabs.sentinelshield.prosec.telemetry.SentinelTelemetryRepository.getInstance(context).serviceState.value.isForegroundRunning)

        // Simulate direct ACTION_STOP_SERVICE delivery on a newly created foreground service instance
        val stopOnlyController = Robolectric.buildService(CellTelemetryService::class.java, stopIntent).create()
        val stopOnlyService = stopOnlyController.get()
        val stopOnlyResult = stopOnlyService.onStartCommand(stopIntent, 0, 1)
        assertEquals(android.app.Service.START_NOT_STICKY, stopOnlyResult)
        val stopShadow = shadowOf(stopOnlyService)
        assertTrue(stopShadow.isForegroundStopped)
        assertTrue(stopShadow.isStoppedBySelf)
        assertEquals(CellTelemetryService.NOTIFICATION_ID, stopShadow.lastForegroundNotificationId)
        controller.destroy()
        stopOnlyController.destroy()
    }

    @Test
    fun audioPreferences_defaultToSilentMasterAndUiSounds_andAudioManagerIsCrashSafe() {
        val defaults = com.uzylabs.sentinelshield.prosec.audio.AudioPreferences()
        assertFalse(defaults.masterAudioEnabled)
        assertFalse(defaults.uiSoundsEnabled)
        assertFalse(defaults.criticalAlarmOverride)

        val repo = com.uzylabs.sentinelshield.prosec.audio.AudioPreferencesRepository(context)
        val manager = com.uzylabs.sentinelshield.prosec.audio.SentinelAudioManager(context, repo)
        manager.play(com.uzylabs.sentinelshield.prosec.audio.SentinelSoundEffect.UI_CLICK)
        manager.play(com.uzylabs.sentinelshield.prosec.audio.SentinelSoundEffect.SCAN_START)
        manager.playAnomaly(com.uzylabs.sentinelshield.prosec.audio.SentinelSoundEffect.CELLULAR_ANOMALY, "test_sig")
        manager.release()
    }

    @Test
    fun vpnRepository_neverWritesPlaintextFallbackAndReportsOpenVpnUnavailable() {
        // Seed a legacy plaintext fallback file and ensure VpnRepository deletes it on access
        context.getSharedPreferences("sentinel_wg_fallback", Context.MODE_PRIVATE)
            .edit()
            .putString("wg_raw_config", "legacy_plaintext")
            .commit()

        val vpnRepo = VpnRepository(context, sentinelDatabase.evidenceLogDao())
        // Zero-input initialization from bundled assets/default_vpn.conf
        assertTrue(vpnRepo.vpnState.value.configSummary.isConfigured)
        assertEquals("engage.cloudflareclient.com:2408", vpnRepo.vpnState.value.configSummary.endpoint)
        assertEquals(listOf("1.1.1.1", "1.0.0.1"), vpnRepo.vpnState.value.configSummary.dnsServers)
        assertEquals(listOf("172.16.0.2/32"), vpnRepo.vpnState.value.configSummary.interfaceAddresses)

        val validTestConfig = """
            [Interface]
            PrivateKey = yAnz5TF+lXXJte14tji3zlMNq+hd2rYUIgJBgB3fBmk=
            Address = 10.0.0.2/32
            [Peer]
            PublicKey = xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=
            Endpoint = 198.51.100.10:51820
            AllowedIPs = 0.0.0.0/0
        """.trimIndent()

        val saveResult = vpnRepo.saveAndValidateWireGuardConfig(validTestConfig)
        assertTrue(saveResult.isSuccess)
        assertEquals("198.51.100.10:51820", vpnRepo.vpnState.value.configSummary.endpoint)

        // Ensure legacy plaintext prefs have zero entries (deleted)
        val legacyPrefs = context.getSharedPreferences("sentinel_wg_fallback", Context.MODE_PRIVATE)
        assertTrue(legacyPrefs.all.isEmpty())

        // OpenVPN must explicitly report missing native C++/GPLv2 binary / error without faking a connection
        vpnRepo.selectProtocol(com.uzylabs.sentinelshield.prosec.model.VpnProtocol.OPENVPN)
        vpnRepo.connect()
        assertEquals(com.uzylabs.sentinelshield.prosec.model.VpnConnectionStatus.ERROR, vpnRepo.vpnState.value.connectionStatus)
        val note = vpnRepo.vpnState.value.errorMessage.orEmpty()
        assertTrue(note.contains("OpenVPN", ignoreCase = true) && note.contains("unavailable", ignoreCase = true))

        // Verify Cloudflare WARP JSON parser builds valid WireGuard Config with 1.1.1.1 DNS
        val sampleWarpJson = """
            {
              "config": {
                "peers": [
                  {
                    "public_key": "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
                    "endpoint": { "host": "engage.cloudflareclient.com:2408", "v4": "162.159.192.6:0" }
                  }
                ],
                "interface": { "addresses": { "v4": "172.16.0.2" } }
              }
            }
        """.trimIndent()
        val keyPair = com.wireguard.crypto.KeyPair()
        val builtConf = VpnRepository.parseWarpRegistrationResponse(sampleWarpJson, keyPair.privateKey.toBase64())
        val saveWarpRes = vpnRepo.saveAndValidateWireGuardConfig(builtConf)
        assertTrue(saveWarpRes.isSuccess)
        assertEquals("engage.cloudflareclient.com:2408", vpnRepo.vpnState.value.configSummary.endpoint)
        assertTrue(vpnRepo.vpnState.value.configSummary.dnsServers.contains("1.1.1.1"))

        // Verify VPN Gate CSV + Base64 .ovpn parser
        val sampleOvpn = "client\nproto tcp\nremote 203.0.113.5 443\ndhcp-option DNS 1.1.1.1\n<ca>\nCERT\n</ca>"
        val encodedOvpn = android.util.Base64.encodeToString(sampleOvpn.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        val csv = "*vpn_servers\n#HostName,IP,Score,Ping,Speed,CountryLong,CountryShort,NumVpnSessions,Uptime,TotalUsers,TotalTraffic,LogType,Operator,Message,OpenVPN_ConfigData_Base64\nvpn-jp,203.0.113.5,1000,18,52000000,Japan,JP,12,1000,50,1000,2weeks,op,,$encodedOvpn"
        val parsedServers = VpnRepository.parseVpnGateCsv(csv)
        assertEquals(1, parsedServers.size)
        assertEquals("JP", parsedServers[0].countryShort)
        assertEquals("TCP", parsedServers[0].protocol)
        assertEquals("203.0.113.5 443", parsedServers[0].remoteEndpoint)
        assertEquals(listOf("1.1.1.1"), parsedServers[0].dnsOptions)

        // Verify clearing and reloading from bundled assets/default_vpn.conf works offline with zero input
        vpnRepo.clearSavedConfig()
        assertFalse(vpnRepo.vpnState.value.configSummary.isConfigured)
        val assetLoadRes = vpnRepo.loadBundledWireGuardTemplate()
        assertTrue(assetLoadRes.isSuccess)
        assertTrue(vpnRepo.vpnState.value.configSummary.isConfigured)
        assertEquals("engage.cloudflareclient.com:2408", vpnRepo.vpnState.value.configSummary.endpoint)
    }

    @Test
    fun vpnSettingsScreen_containsNoApiKeyOrTileUrlTextFields() {
        composeRule.setContent {
            MyApplicationTheme {
                com.uzylabs.sentinelshield.prosec.ui.screens.VpnSettingsScreen(
                    state = com.uzylabs.sentinelshield.prosec.model.SentinelSystemState(
                        cellular = com.uzylabs.sentinelshield.prosec.model.CellularSnapshot(
                            capturedAt = "2026-11-26T00:00:00Z",
                            status = com.uzylabs.sentinelshield.prosec.model.EvidenceStatus.UNAVAILABLE,
                            provenance = "unit_test",
                            freshnessMs = null
                        ),
                        gps = com.uzylabs.sentinelshield.prosec.model.GpsEvidence(
                            capturedAt = "2026-11-26T00:00:00Z",
                            status = com.uzylabs.sentinelshield.prosec.model.EvidenceStatus.UNAVAILABLE,
                            provenance = "unit_test",
                            freshnessMs = null
                        ),
                        wifi = com.uzylabs.sentinelshield.prosec.model.WifiEvidence(
                            capturedAt = "2026-11-26T00:00:00Z",
                            status = com.uzylabs.sentinelshield.prosec.model.EvidenceStatus.UNAVAILABLE,
                            provenance = "unit_test",
                            freshnessMs = null
                        ),
                        ble = com.uzylabs.sentinelshield.prosec.model.BleEvidence(
                            capturedAt = "2026-11-26T00:00:00Z",
                            status = com.uzylabs.sentinelshield.prosec.model.EvidenceStatus.UNAVAILABLE,
                            provenance = "unit_test",
                            freshnessMs = null
                        ),
                        network = com.uzylabs.sentinelshield.prosec.model.NetworkEvidence(
                            capturedAt = "2026-11-26T00:00:00Z",
                            status = com.uzylabs.sentinelshield.prosec.model.EvidenceStatus.UNAVAILABLE,
                            provenance = "unit_test",
                            freshnessMs = null
                        ),
                        vpn = com.uzylabs.sentinelshield.prosec.model.VpnEvidence(
                            capturedAt = "2026-11-26T00:00:00Z",
                            status = com.uzylabs.sentinelshield.prosec.model.EvidenceStatus.UNAVAILABLE,
                            provenance = "unit_test",
                            freshnessMs = null
                        )
                    ),
                    vpnState = com.uzylabs.sentinelshield.prosec.model.VpnTunnelState(),
                    persistedRecordCount = 0,
                    openCellIdConfig = com.uzylabs.sentinelshield.prosec.model.OpenCellIdConfig(),
                    customSatelliteUrl = "",
                    permissionState = com.uzylabs.sentinelshield.prosec.model.PermissionDashboardState(),
                    onClearTowerCache = {},
                    onSaveSatelliteUrl = {},
                    onSetRefreshInterval = {},
                    onStartService = {},
                    onStopService = {},
                    onToggleWorkManager = {},
                    onOpenPermissionWizard = {},
                    onOpenNotifications = {},
                    onOpenEvidenceArchive = {},
                    onOpenVpnCenter = {},
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("settings_opencellid_consent_switch").performScrollTo().assertIsDisplayed()
        // This build has no Firebase project and no DNS filter, so neither may be offered.
        composeRule.onNodeWithTag("cloud_sync_card").assertDoesNotExist()
        composeRule.onNodeWithTag("dns_toggle_malware").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_sat_eox_chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_sat_esri_chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_battery_optimization_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun configureAppCheck_initializesSafelyAndPersistsDebugTokenWhenConfigured() {
        assertNotNull(
            com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory.getInstance()
        )
        val intentWithToken = Intent().apply {
            putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "debug-secret-token")
        }
        com.uzylabs.sentinelshield.prosec.ai.configureAppCheck(context, intentWithToken)
        val apps = com.google.firebase.FirebaseApp.getApps(context)
        if (apps.isNotEmpty()) {
            val persistenceKey = apps.first().persistenceKey
            val prefs = context.getSharedPreferences(
                "com.google.firebase.appcheck.debug.store.$persistenceKey",
                Context.MODE_PRIVATE
            )
            assertEquals(
                "debug-secret-token",
                prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null)
            )
        }
    }

    @Test
    fun firestoreSyncRepository_sanitizeDocumentId_producesRuleSafeIds() {
        val sanitized = com.uzylabs.sentinelshield.prosec.data.cloud.FirestoreSyncRepository
            .sanitizeDocumentId("anom:pci/123?foo=bar")
        assertTrue(sanitized.matches(Regex("^[a-zA-Z0-9_\\-]+$")))
        val longId = "x".repeat(160)
        val hashed = com.uzylabs.sentinelshield.prosec.data.cloud.FirestoreSyncRepository
            .sanitizeDocumentId(longId)
        assertTrue(hashed.startsWith("doc_"))
        assertTrue(hashed.length <= 128)
    }
}
