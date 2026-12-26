package com.onebitmonochrome.blacksbbox.data

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, application = Application::class)
class InstallRecordTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun local(dir: File) = PackageInfo().apply {
        packageName = dir.name
        versionName = "2.1"
        longVersionCode = 23L
        applicationInfo = ApplicationInfo().apply {
            sourceDir = dir.resolve("base.apk").apply { writeText("base") }.path
        }
    }

    @Test fun showsOnlyRegisteredSplitsAndHandlesBaseOnly() {
        val dir = tmp.newFolder("org.example.sample")
        val pkg = local(dir)
        assertEquals(AppStorage.Install("2.1 (23)", emptyList()), AppStorage.install(dir, pkg))
        val splits = tmp.newFolder(dir.name, "splits")
        splits.resolve("unused.apk").writeText("other")
        pkg.splitNames = arrayOf("config.zh", "levels")
        pkg.applicationInfo!!.splitSourceDirs = arrayOf("a.apk", "b.apk").map {
            splits.resolve(it).apply { writeText(it) }.path
        }.toTypedArray()
        assertEquals(listOf("config.zh", "levels"), AppStorage.install(dir, pkg)?.splits)
        pkg.splitNames = emptyArray()
        assertNull(AppStorage.install(dir, pkg))
    }

    @Test fun rejectsAnotherPackageAndExternalOrLinkedPaths() {
        val dir = tmp.newFolder("org.example.sample")
        val pkg = local(dir)
        val other = tmp.newFile("host.apk").apply { writeText("other") }
        assertNull(AppStorage.install(dir, null))
        assertNull(AppStorage.install(tmp.newFolder("org.example.other"), pkg))
        pkg.splitNames = arrayOf("config.zh")
        val app = pkg.applicationInfo!!
        app.splitSourceDirs = arrayOf(other.path)
        assertNull(AppStorage.install(dir, pkg))
        val link = tmp.newFolder(dir.name, "splits").resolve("zh.apk")
        app.splitSourceDirs = arrayOf(link.path)
        assertNull(AppStorage.install(dir, pkg))
        Files.createSymbolicLink(link.toPath(), other.toPath())
        assertNull(AppStorage.install(dir, pkg))
    }
}
