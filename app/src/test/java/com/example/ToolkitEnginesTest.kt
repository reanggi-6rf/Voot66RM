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
import com.example.engine.security.PortCheckerEngine
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket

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
            val result = engine.scanPorts("127.0.0.1", listOf(openPort), 500).last()
            assertTrue(result.isFinished)
            assertTrue(result.openPorts.any { it.port == openPort && it.isOpen })
        }
    }

    @Test
    fun `workspace file manager creates, hashes, renames, and deletes files`() = runBlocking {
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

        assertTrue(fm.renameItem(created.absolutePath, "renamed.txt").isSuccess)
        val listed = fm.listDirectory(dirPath)
        assertTrue(listed.any { it.name == "renamed.txt" })

        assertTrue(fm.deleteItem(dirPath).isSuccess)
        assertFalse(created.parentFile?.exists() == true)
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
        assertTrue(md.contains("Lab check"))

        val json = exporter.buildCombinedReport(records, ReportFormat.JSON, "Lab check")
        assertTrue(json.contains("\"scanType\": \"Device Audit\""))
    }

    @Test
    fun `learning modules all have valid quiz answer indices`() {
        LearningCenterData.modules.forEach { mod ->
            assertTrue(mod.quiz.correctIndex in mod.quiz.options.indices)
        }
    }

    @Test
    fun `navigation across all primary tabs renders cleanly`() {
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

        composeRule.onNodeWithTag("nav_workspace").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_tab_reports").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_generate_button").performScrollTo().assertIsDisplayed()
    }
}
