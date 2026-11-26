package com.example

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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.CellRepository
import com.example.data.local.SentinelDatabase
import com.example.persistence.AppDatabase
import com.example.persistence.CellEntity
import com.example.repositories.MapRepository
import com.example.repositories.NotificationRepository
import com.example.repositories.PermissionRepository
import com.example.repositories.SecurityRepository
import com.example.repositories.VpnRepository
import com.example.telemetry.CellTelemetryService
import com.example.ui.CellTelemetryUiState
import com.example.ui.CellViewModel
import com.example.ui.PermissionManagerPanel
import com.example.ui.screens.CellTelemetryScreen
import com.example.ui.theme.MyApplicationTheme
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
@Config(sdk = [36])
class ProductionReadinessRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var appDatabase: AppDatabase
    private lateinit var sentinelDatabase: SentinelDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        appDatabase = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sentinelDatabase = Room.inMemoryDatabaseBuilder(context, SentinelDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        appDatabase.close()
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
        assertTrue(Manifest.permission.READ_PHONE_NUMBERS in requested)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE in requested)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE_LOCATION in requested)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC in requested)
        assertTrue(Manifest.permission.POST_NOTIFICATIONS in requested)

        val serviceInfo = context.packageManager.getServiceInfo(
            ComponentName(context, CellTelemetryService::class.java),
            0
        )
        assertFalse(serviceInfo.exported)
        assertTrue(
            (serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) != 0
        )
        assertTrue(
            (serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) != 0
        )
    }

    @Test
    fun appDatabaseAndSentinelDatabase_executeRealRoomCrudAndReactiveFlows() = runBlocking {
        val repo = CellRepository.fromDatabase(appDatabase)

        val insertedId = repo.insert(
            CellEntity(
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

        val updatedCount = repo.update(latest[0].copy(signalStrength = -83))
        assertEquals(1, updatedCount)
        assertEquals(-83, repo.observeById(insertedId).first()?.signalStrength)

        val deletedCount = repo.deleteById(insertedId)
        assertEquals(1, deletedCount)
        assertEquals(0, repo.totalCount.first())

        // Also verify SentinelDatabase persistenceCellDao works on SQLite
        val sentinelId = sentinelDatabase.persistenceCellDao().insert(
            CellEntity(
                cellId = 990022L,
                mcc = "310",
                mnc = "410",
                technology = "LTE",
                signalStrength = -91,
                timestamp = 1764101005000L
            )
        )
        assertTrue(sentinelId > 0L)
        assertEquals(1, sentinelDatabase.persistenceCellDao().observeCount().first())
    }

    @Test
    fun cellTelemetryScreen_observesCellViewModelAndHighlightsConnectionAndFilters() = runBlocking {
        val repo = CellRepository.fromDatabase(appDatabase)
        repo.insertAll(
            listOf(
                CellEntity(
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
                CellEntity(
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

        val viewModel = CellViewModel(repo)
        composeRule.setContent {
            MyApplicationTheme {
                CellTelemetryScreen(cellViewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        assertTrue(viewModel.uiState.value is CellTelemetryUiState.Success)
        composeRule.onNodeWithTag("current_connection_status_card").assertIsDisplayed()
        composeRule.onNodeWithText("CONNECTED · SERVING CELL").assertIsDisplayed()
        composeRule.onNodeWithText("CI 550011", substring = true).assertIsDisplayed()

        // Filter down to LTE
        composeRule.onNodeWithTag("cell_filter_lte").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("CI 550099", substring = true).assertIsDisplayed()
    }

    @Test
    fun permissionRepositoryAndPermissionManagerPanel_reflectGrantedAndDeniedStates() {
        val shadowApp = shadowOf(context as Application)
        shadowApp.denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS
        )

        val permRepo = PermissionRepository(context, sentinelDatabase.evidenceLogDao())
        val deniedState = permRepo.refresh()
        assertFalse(permRepo.hasFineLocation())
        assertFalse(permRepo.hasPhoneState())
        assertFalse(permRepo.hasPhoneNumbers())
        assertTrue(deniedState.hasCriticalMissing)

        composeRule.setContent {
            MyApplicationTheme {
                PermissionManagerPanel()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("permission_manager_panel").assertIsDisplayed()
        composeRule.onNodeWithText("0/3 CORE TELEMETRY PERMISSIONS GRANTED").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_manager_request_all").assertIsDisplayed()

        // Now grant all 3 requested permissions and verify repository catches transition
        shadowApp.grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS
        )
        val grantedState = permRepo.refresh()
        assertTrue(permRepo.hasFineLocation())
        assertTrue(permRepo.hasPhoneState())
        assertTrue(permRepo.hasPhoneNumbers())
        assertNotNull(grantedState.items.firstOrNull { it.key == "phone_numbers" && it.isGrantedOrEnabled })
    }

    @Test
    fun coreRepositoriesAndForegroundService_initializeWithoutMockFallbacks() {
        val mapRepo = MapRepository(context)
        assertTrue(mapRepo.provider.buildStyleJson(com.example.model.MapStyleMode.PHOSPHOR_DARK, null).contains("openstreetmap.org"))

        val vpnRepo = VpnRepository(context, sentinelDatabase.evidenceLogDao())
        assertEquals(com.example.model.VpnProtocol.WIREGUARD, vpnRepo.vpnState.value.protocol)

        val securityRepo = SecurityRepository(context, sentinelDatabase.evidenceLogDao())
        securityRepo.refreshDevicePosture()
        assertEquals(Build.VERSION.RELEASE, securityRepo.deviceSecurity.value.androidVersion)

        val notifRepo = NotificationRepository(context, sentinelDatabase.notificationLogDao())
        assertNotNull(notifRepo.preferences.value)

        // Instantiate CellTelemetryService via Robolectric ServiceController
        val controller = Robolectric.buildService(
            CellTelemetryService::class.java,
            Intent(context, CellTelemetryService::class.java)
        ).create()
        assertNotNull(controller.get())
        controller.destroy()
    }
}
