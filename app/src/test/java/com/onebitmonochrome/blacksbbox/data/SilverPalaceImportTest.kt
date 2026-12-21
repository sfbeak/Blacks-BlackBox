package com.onebitmonochrome.blacksbbox.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

class SilverPalaceImportTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun requiresUserZeroAndCurrentInternationalSigner() {
        val cert = "b169471cbdcb5333dd43b294903113af31ebc405b4f3c59df47868bcb3b48c6a"
        val pkg = "com.elementagames.silverpalace.google"
        assertTrue(SilverPalaceImport.allowed(0, pkg, cert))
        assertFalse(SilverPalaceImport.allowed(1, pkg, cert))
        assertFalse(SilverPalaceImport.allowed(0, "com.android.vending", cert))
        assertFalse(SilverPalaceImport.allowed(0, pkg, null))
        assertFalse(SilverPalaceImport.allowed(0, pkg, "0".repeat(64)))
    }

    @Test
    fun stagesOnlyDeclaredApksWithOriginalBytesAndRemovesTemporaryBundle() {
        val files = listOf("base", "split_config.arm64_v8a", "split_config.xxxhdpi",
            "split_config.zh", "split_obbassets").map { name ->
            temporary.newFile("$name.apk").apply { writeText(name) }
        }
        temporary.newFile("unrelated.apk")
        val cache = temporary.newFolder()
        SilverPalaceImport.withBundle(cache, files) { archive ->
            ZipFile(archive).use { zip ->
                assertEquals(files.size, zip.size())
                files.forEach {
                    val entry = zip.getEntry("splits/${it.name}")
                    assertArrayEquals(it.readBytes(), zip.getInputStream(entry).use { input -> input.readBytes() })
                }
            }
        }
        assertTrue(cache.listFiles()!!.isEmpty())
    }

    @Test
    fun missingSplitAbortsBeforeInstallAndDiscardsPartialBundle() {
        val cache = temporary.newFolder()
        val files = listOf(temporary.newFile("base.apk"), File(temporary.root, "missing.apk"))
        try {
            SilverPalaceImport.withBundle(cache, files) { error("Unexpected install") }
        } catch (_: IOException) {
            assertTrue(cache.listFiles()!!.isEmpty())
            return
        }
        error("Expected a read failure")
    }
}
