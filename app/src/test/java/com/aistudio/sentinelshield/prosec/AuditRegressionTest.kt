package com.aistudio.sentinelshield.prosec

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.aistudio.sentinelshield.prosec.data.local.EvidenceExportManager
import com.aistudio.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.aistudio.sentinelshield.prosec.model.FreeOpenVpnServer
import com.aistudio.sentinelshield.prosec.model.SecurityClassification
import com.aistudio.sentinelshield.prosec.repositories.SecurityRepository
import com.aistudio.sentinelshield.prosec.repositories.VpnRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuditRegressionTest {

    /**
     * Consolidated FileProvider + export test so Robolectric's static FileProvider root cache
     * sees a single deterministic TempDirectory for files/exports, files/reports, and cache/exports.
     */
    @Test
    fun fileProviderAndExports_resolveCsvReportsAndSanitizedOpenVpnProfilesSafely(): Unit = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val manager = EvidenceExportManager(context)
        val rows = listOf(
            EvidenceLogEntity(
                id = 1L,
                domain = "SECURITY",
                timestampMs = 1_700_000_000_000L,
                capturedAt = "2026-11-27T01:00:00Z",
                source = "=CMD|'/C calc'!A0",
                measurement = "+SUM(1,2)",
                confidence = "-2+3",
                verificationStatus = "@HYPERLINK(\"http://evil\",\"click\")",
                details = "\t=1+1 with \"quotes\"\nand newline"
            )
        )

        // 1. Evidence CSV export + spreadsheet formula neutralization + FileProvider content:// URI
        val csvFile = manager.exportToCsv(rows)
        assertTrue(csvFile.exists())
        val csvContent = csvFile.readText()
        assertTrue(csvContent.contains("\"'=CMD|'/C calc'!A0\""))
        assertTrue(csvContent.contains("\"'+SUM(1,2)\""))
        assertTrue(csvContent.contains("\"'-2+3\""))
        assertTrue(csvContent.contains("\"'@HYPERLINK(\"\"http://evil\"\",\"\"click\"\")\""))
        assertTrue(csvContent.contains("\"'\t=1+1 with \"\"quotes\"\" and newline\""))

        val csvIntent = manager.buildShareIntent(csvFile, "text/csv", "Evidence CSV")
        val csvUri = csvIntent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
        assertNotNull(csvUri)
        assertEquals("content", csvUri!!.scheme)
        assertTrue((csvIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        // 2. Reports root path configured in file_paths.xml resolves cleanly for PDF sharing
        val reportsDir = File(context.filesDir, "reports").apply { mkdirs() }
        val dummyReportFile = File(reportsDir, "sentinel_audit_report_test.pdf").apply {
            writeText("%PDF-1.4\n%test\n")
        }
        val pdfIntent = manager.buildShareIntent(dummyReportFile, "application/pdf", "Evidence PDF")
        val pdfUri = pdfIntent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
        assertNotNull(pdfUri)
        assertEquals("content", pdfUri!!.scheme)

        // 3. OpenVPN export sanitizes untrusted countryShort/ip fields and confines output inside cache/exports
        val repo = VpnRepository(
            context = context,
            encryptedPrefsProvider = { NoopSharedPreferences() },
            autoProvisionInInit = false
        )
        val craftedServer = FreeOpenVpnServer(
            hostName = "relay-test",
            ip = "../../../evil.host",
            countryLong = "Testland",
            countryShort = "../../pwn",
            pingMs = 25,
            speedMbps = 50.0,
            sessions = 3,
            remoteEndpoint = "198.51.100.5 1194",
            protocol = "UDP",
            dnsOptions = listOf("1.1.1.1"),
            ovpnConfig = "client\nremote 198.51.100.5 1194\n"
        )
        repo.setOpenVpnServersForTesting(listOf(craftedServer), craftedServer.ip)

        val ovpnResult = repo.exportSelectedOpenVpnProfile()
        assertTrue("Expected safe export URI, got failure: ${ovpnResult.exceptionOrNull()}", ovpnResult.isSuccess)
        val ovpnUri = ovpnResult.getOrThrow()
        assertEquals("content", ovpnUri.scheme)
        assertFalse(ovpnUri.toString().contains(".."))

        val exportDir = File(context.cacheDir, "exports")
        val written = exportDir.listFiles()?.firstOrNull { it.name.endsWith(".ovpn") }
        assertNotNull(written)
        assertTrue(written!!.canonicalPath.startsWith(exportDir.canonicalPath + File.separator))
        assertFalse(written.name.contains(".."))

        csvFile.delete()
        dummyReportFile.delete()
        written.delete()
    }

    @Test
    fun securityRepository_inspectUrl_andDeviceSecurityAuditHandleEdgeCases() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = SecurityRepository(context)

        val ipv6Res = repo.inspectUrl("https://[2001:db8::1]/admin")
        assertEquals(SecurityClassification.UNUSUAL, ipv6Res.classification)
        assertTrue(ipv6Res.warnings.any { it.contains("Raw IP address host") })

        val ipv4Res = repo.inspectUrl("https://192.0.2.10/login")
        assertEquals(SecurityClassification.UNUSUAL, ipv4Res.classification)
        assertTrue(ipv4Res.warnings.any { it.contains("Raw IP address host") })

        val badRes = repo.inspectUrl("http://xn--pple-43d.com.zip/?redirect=http://bad.example")
        assertEquals(SecurityClassification.SUSPICIOUS, badRes.classification)
        assertTrue(badRes.warnings.size >= 3)

        val cleanRes = repo.inspectUrl("https://example.org/status")
        assertEquals(SecurityClassification.NORMAL, cleanRes.classification)
        assertTrue(cleanRes.warnings.isEmpty())

        val devSnapshot = repo.refreshDeviceSecurity()
        assertTrue(devSnapshot.apiLevel >= 24)
        assertTrue(devSnapshot.androidVersion.isNotBlank())
    }

    private class NoopSharedPreferences : SharedPreferences {
        private val map = linkedMapOf<String, Any?>()
        override fun getAll(): MutableMap<String, *> = map.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(key: String?, value: String?) = apply { if (key != null) map[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = this
            override fun putInt(key: String?, value: Int) = apply { if (key != null) map[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) map[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) map[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) map[key] = value }
            override fun remove(key: String?) = apply { if (key != null) map.remove(key) }
            override fun clear() = apply { map.clear() }
            override fun commit(): Boolean = true
            override fun apply() {}
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }
}
