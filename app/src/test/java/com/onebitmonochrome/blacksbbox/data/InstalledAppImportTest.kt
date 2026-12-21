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

class InstalledAppImportTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun acceptsUnrelatedApplicationsOnlyInTheDailySpace() {
        val host = "org.example.host"
        for (pkg in listOf("org.example.first", "net.example.second")) {
            assertTrue(InstalledAppImport.allowed(0, pkg, host))
            assertFalse(InstalledAppImport.allowed(1, pkg, host))
        }
    }

    @Test
    fun rejectsTheContainerAndLocalGoogleComponents() {
        val host = "org.example.host"
        for (pkg in listOf("", host, "com.android.vending", "com.google.android.gms", "com.google.android.gsf")) {
            assertFalse(InstalledAppImport.allowed(0, pkg, host))
        }
    }

    @Test
    fun stagesOnlyDeclaredApksWithOriginalBytesAndRemovesTemporaryBundle() {
        val files = listOf("base", "split_config.arm64_v8a", "split_config.xxxhdpi",
            "split_config.zh", "split_assets").map { name ->
            temporary.newFile("$name.apk").apply { writeText(name) }
        }
        temporary.newFile("unrelated.apk")
        val cache = temporary.newFolder()
        InstalledAppImport.withBundle(cache, files) { archive ->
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
            InstalledAppImport.withBundle(cache, files) { error("Unexpected install") }
        } catch (_: IOException) {
            assertTrue(cache.listFiles()!!.isEmpty())
            return
        }
        error("Expected a read failure")
    }
}
