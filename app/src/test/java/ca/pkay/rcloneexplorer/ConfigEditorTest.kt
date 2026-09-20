package ca.pkay.rcloneexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ConfigEditorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var rclone: Rclone
    private lateinit var confFile: File

    @Before
    fun setUp() {
        rclone = Rclone(null)
        confFile = File(tempFolder.root, "rclone.conf")

        val field = Rclone::class.java.getDeclaredField("rcloneConf")
        field.isAccessible = true
        field.set(rclone, confFile.absolutePath)
    }

    @Test
    fun getRcloneConfPath_returnsExpectedPath() {
        assertEquals(confFile.absolutePath, rclone.rcloneConfPath)
    }

    @Test
    fun getRcloneConfContent_nonExistentFile_returnsEmpty() {
        assertFalse(confFile.exists())
        assertEquals("", rclone.rcloneConfContent)
    }

    @Test
    fun forceSaveAndReadConfigContent_preservesData() {
        val sampleConfig = """
            [my-remote]
            type = drive
            scope = drive
            token = {"access_token":"xyz"}
        """.trimIndent()

        rclone.forceSaveRcloneConfContent(sampleConfig)

        assertTrue(confFile.exists())
        assertEquals(sampleConfig, rclone.rcloneConfContent)
    }

    @Test
    fun backupAndRestore_recoversPreviousConfig() {
        val version1 = "[remote1]\ntype = drive\n"
        val version2 = "[remote2]\ntype = s3\n"

        assertFalse("Initially should not have backup", rclone.hasConfigBackup())

        // Save first version
        rclone.forceSaveRcloneConfContent(version1)
        assertEquals(version1, rclone.rcloneConfContent)

        // Save second version -> triggers backup of version 1
        rclone.forceSaveRcloneConfContent(version2)
        assertEquals(version2, rclone.rcloneConfContent)
        assertTrue("Should have backup after second save", rclone.hasConfigBackup())

        // Restore backup
        val restored = rclone.restoreConfigBackup()
        assertTrue("Restore should succeed", restored)
        assertEquals(version1, rclone.rcloneConfContent)
    }

    @Test
    fun restoreConfigBackup_whenNoBackupExists_returnsFalse() {
        assertFalse(rclone.hasConfigBackup())
        val restored = rclone.restoreConfigBackup()
        assertFalse(restored)
    }
}
