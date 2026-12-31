package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ScanRecordEntity
import com.example.data.local.ToolkitDatabase
import com.example.data.local.ToolkitRepository
import com.example.engine.files.WorkspaceFileManager
import com.example.engine.learn.LearningCenterData
import com.example.engine.report.ReportExporter
import com.example.engine.report.ReportFormat
import com.example.engine.security.AppSecurityAnalyzer
import com.example.engine.security.DeviceSecurityAuditor
import com.example.engine.security.LocalNetworkScanner
import com.example.engine.security.PortCheckerEngine
import com.example.engine.security.WhoisLookupEngine
import com.example.engine.security.WifiSecurityEngine
import com.example.engine.server.MiniHttpServer
import com.example.engine.tools.MathAndCryptoEngine
import androidx.compose.ui.test.assertIsNotEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.io.ByteArrayInputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ToolkitEnginesTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `port spec parser handles common, lists, and ranges`() {
        assertEquals(PortCheckerEngine.COMMON_PORTS, PortCheckerEngine.parsePortSpec("common"))
        assertEquals(listOf(22, 80, 443), PortCheckerEngine.parsePortSpec("22, 80, 443"))
        assertEquals(listOf(8000, 8001, 8002), PortCheckerEngine.parsePortSpec("8000-8002"))
        assertTrue(PortCheckerEngine.parsePortSpec("invalid").isEmpty())
    }

    @Test
    fun `real tcp port checker detects bound localhost socket`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = ToolkitDatabase.getInstance(context)
        val repo = ToolkitRepository(db)
        val engine = PortCheckerEngine(repo)

        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val openPort = server.localPort
            val result = engine.scanPorts("127.0.0.1", listOf(openPort, 65530), 400).last()
            assertTrue(result.isFinished)
            assertTrue(result.openPorts.any { it.port == openPort && it.isOpen })
            assertEquals(2, result.allResults.size)
            assertTrue(result.allResults.any { it.port == 65530 && !it.isOpen })
        }
    }

    @Test
    fun `subnet math, wifi channel and capabilities classification work accurately`() {
        assertEquals("192.168.1.0", LocalNetworkScanner.computeNetworkAddress("192.168.1.42", 24))
        val hosts24 = LocalNetworkScanner.computeSubnetHosts("192.168.1.42", 24)
        assertEquals(254, hosts24.size)
        assertEquals("192.168.1.1", hosts24.first())
        assertEquals("192.168.1.254", hosts24.last())

        val hosts30 = LocalNetworkScanner.computeSubnetHosts("10.0.0.5", 30)
        assertEquals(listOf("10.0.0.5", "10.0.0.6"), hosts30)

        assertEquals(1, WifiSecurityEngine.frequencyToChannel(2412))
        assertEquals(6, WifiSecurityEngine.frequencyToChannel(2437))
        assertEquals(36, WifiSecurityEngine.frequencyToChannel(5180))
        assertTrue(WifiSecurityEngine.classifyCapabilities("[ESS]").second)
        assertTrue(WifiSecurityEngine.classifyCapabilities("[WEP][ESS]").second)
        assertFalse(WifiSecurityEngine.classifyCapabilities("[WPA2-PSK-CCMP][ESS]").second)
        assertFalse(WifiSecurityEngine.classifyCapabilities("[WPA3-SAE][ESS]").second)
    }

    @Test
    fun `streaming file hash, password entropy, and RDAP parser produce real results`() {
        val stream = ByteArrayInputStream("abc".toByteArray(Charsets.UTF_8))
        val fileHash = MathAndCryptoEngine.computeStreamHashes(stream)
        assertEquals(3L, fileHash.bytesProcessed)
        assertEquals("900150983cd24fb0d6963f7d28e17f72", fileHash.md5)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", fileHash.sha256)

        val weak = MathAndCryptoEngine.analyzePasswordStrength("123456")
        val strong = MathAndCryptoEngine.analyzePasswordStrength("X9!kL#2pQ7@mR4&zW8")
        assertTrue(strong.poolEntropyBits > weak.poolEntropyBits)
        assertTrue(strong.scorePercent > weak.scorePercent)

        val sampleRdap = """
            {
              "handle": "DOMAIN-1",
              "ldhName": "example.com",
              "status": ["client transfer prohibited"],
              "events": [{"eventAction": "registration", "eventDate": "1995-08-14T04:00:00Z"}],
              "nameservers": [{"ldhName": "a.iana-servers.net"}],
              "entities": [{"roles": ["registrar"], "vcardArray": ["vcard", [["fn", {}, "text", "Example Registrar"]]]}]
            }
        """.trimIndent()
        val parsed = WhoisLookupEngine.parseRdapJson("example.com", "DOMAIN", "https://rdap.org/domain/example.com", 120, sampleRdap)
        assertEquals("example.com", parsed.name)
        assertEquals("Example Registrar", parsed.registrar)
        assertTrue(parsed.nameservers.contains("a.iana-servers.net"))
        assertEquals("1995-08-14T04:00:00Z", parsed.events["registration"])
    }

    @Test
    fun `workspace file manager creates, copies, zips, unzips, hashes, renames, and deletes`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ToolkitRepository(ToolkitDatabase.getInstance(context))
        val fm = WorkspaceFileManager(context, repo)

        val testFolder = "unit_test_dir_${System.currentTimeMillis()}"
        assertTrue(fm.createFolder(fm.rootDir.absolutePath, testFolder).isSuccess)
        val dirPath = "${fm.rootDir.absolutePath}/$testFolder"

        val created = fm.createOrSaveFile(dirPath, "sample.txt", "hacker-toolkit").getOrThrow()
        val inspected = fm.inspectFile(created.absolutePath).getOrThrow()
        assertEquals("hacker-toolkit", inspected.textPreview)
        assertEquals(64, inspected.sha256.length)

        // Copy
        val copied = fm.copyItem(created.absolutePath, dirPath).getOrThrow()
        assertTrue(copied.exists() && copied.readText() == "hacker-toolkit")

        // Zip & Unzip
        val zipFile = fm.zipItem(created.absolutePath).getOrThrow()
        assertTrue(zipFile.exists() && zipFile.length() > 0)
        val extractDir = fm.unzipFile(zipFile.absolutePath, "$dirPath/extracted").getOrThrow()
        val extractedFile = File(extractDir, "sample.txt")
        assertTrue(extractedFile.exists() && extractedFile.readText() == "hacker-toolkit")

        // Rename & Delete
        assertTrue(fm.renameItem(created.absolutePath, "renamed.txt").isSuccess)
        val listed = fm.listDirectory(dirPath)
        assertTrue(listed.any { it.name == "renamed.txt" })

        assertTrue(fm.deleteItem(dirPath).isSuccess)
        assertFalse(File(dirPath).exists())
    }

    @Test
    fun `math calculator, converters, hashes, base64, and SecureRandom work`() {
        val calc = MathAndCryptoEngine.evaluateExpression("(125 * 4) + sqrt(144)").getOrThrow()
        assertEquals(512.0, calc, 0.0001)
        assertTrue(MathAndCryptoEngine.evaluateExpression("10 / 0").isFailure)

        val kmToM = MathAndCryptoEngine.convertUnit(2.5, MathAndCryptoEngine.UnitCategory.LENGTH, "km", "m")
        assertEquals(2500.0, kmToM, 0.0001)

        val cToF = MathAndCryptoEngine.convertTemperature(100.0, "C", "F")
        assertEquals(212.0, cToF, 0.0001)

        assertEquals("900150983cd24fb0d6963f7d28e17f72", MathAndCryptoEngine.computeHash("abc", "MD5"))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", MathAndCryptoEngine.computeHash("abc", "SHA-256"))

        val enc = MathAndCryptoEngine.base64Encode("HackerToolkit-2026")
        assertEquals("HackerToolkit-2026", MathAndCryptoEngine.base64Decode(enc).getOrThrow())

        val pw = MathAndCryptoEngine.generatePassword(24, true, true, true, true)
        assertEquals(24, pw.length)
    }

    @Test
    fun `SQLite room database supports notes and favorite commands CRUD`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ToolkitRepository(ToolkitDatabase.getInstance(context))

        val noteId = repo.addNote("Lab Note", "Checked port 8080", "Audit")
        val allNotes = repo.notes.first()
        assertTrue(allNotes.any { it.id == noteId && it.title == "Lab Note" })

        val note = allNotes.first { it.id == noteId }
        repo.updateNote(note.copy(title = "Updated Note"))
        assertTrue(repo.notes.first().any { it.id == noteId && it.title == "Updated Note" })

        repo.deleteNote(noteId)
        assertFalse(repo.notes.first().any { it.id == noteId })

        val favId = repo.addFavoriteCommand("Sys Info", "uname -a", "Print kernel")
        assertTrue(repo.favoriteCommands.first().any { it.id == favId && it.command == "uname -a" })
        repo.deleteFavoriteCommand(favId)
    }

    @Test
    fun `mini http server serves real HTML over localhost`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ToolkitRepository(ToolkitDatabase.getInstance(context))
        val fm = WorkspaceFileManager(context, repo)
        val server = MiniHttpServer(context, repo)

        val port = ServerSocket(0).use { it.localPort }
        server.start(port, fm.wwwDir)
        delay(400)
        try {
            val conn = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
            conn.connectTimeout = 2000
            conn.readTimeout = 2000
            val code = conn.responseCode
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            assertEquals(200, code)
            assertTrue(body.contains("HackerToolkit HTTP Server"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun `device auditor and app analyzer return real host data`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ToolkitRepository(ToolkitDatabase.getInstance(context))

        val deviceAudit = DeviceSecurityAuditor(context, repo).runAudit()
        assertTrue(deviceAudit.securityScore in 0..100)
        assertTrue(deviceAudit.checks.isNotEmpty())

        val apps = AppSecurityAnalyzer(context, repo).analyzeVisibleApps()
        assertTrue(apps.any { it.packageName == context.packageName })
    }

    @Test
    fun `report exporter formats markdown and json cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ToolkitRepository(ToolkitDatabase.getInstance(context))
        val exporter = ReportExporter(context, repo)

        val records = listOf(
            ScanRecordEntity(
                id = 1,
                scanType = "Device Audit",
                target = "Pixel",
                summary = "Score 90/100",
                severity = "SAFE",
                rawReportMarkdown = "## Device Security Audit\n- OK",
                durationMs = 45
            )
        )
        val md = exporter.buildCombinedReport(records, ReportFormat.MARKDOWN, "Lab check")
        assertTrue(md.contains("HACKER TOOLKIT"))
        assertTrue(md.contains("Ringkasan Eksekutif"))
        assertTrue(md.contains("Lab check"))

        val json = exporter.buildCombinedReport(records, ReportFormat.JSON, "Lab check")
        assertTrue(json.contains("\"scanType\": \"Device Audit\""))
        assertTrue(json.contains("\"executiveSummary\""))
    }

    @Test
    fun `learning modules all have valid quiz answer indices`() {
        LearningCenterData.modules.forEach { mod ->
            assertTrue(mod.quiz.correctIndex in mod.quiz.options.indices)
        }
    }

    @Test
    fun `navigation across all 5 primary tabs renders cleanly and consent gates active scans`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_dashboard").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_terminal").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("terminal_command_input").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_security").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("security_tab_ports").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("port_host_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("port_scan_start_button").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("security_tab_lan").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lan_scan_start_button").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("security_tab_hash_pw").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hash_pick_file_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("nav_minipc").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("minipc_tab_calc_crypto").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calc_eval_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("nav_workspace").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_tab_reports").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_generate_button").performScrollTo().assertIsDisplayed()
    }
}
