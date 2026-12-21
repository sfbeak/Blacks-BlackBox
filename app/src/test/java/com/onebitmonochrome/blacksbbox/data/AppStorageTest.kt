package com.onebitmonochrome.blacksbbox.data

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files

class AppStorageTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun onlyCountsSelectedTreesIncludingNestedFiles() {
        val data = tmp.newFolder("user", "0", "sample")
        val de = tmp.newFolder("user_de", "0", "sample")
        tmp.newFolder("user", "1", "sample").resolve("other").writeBytes(ByteArray(90))
        data.resolve("cache").mkdir()
        data.resolve("cache/a").writeBytes(ByteArray(24))
        de.resolve("state").writeBytes(ByteArray(5))
        assertEquals(29L, AppStorage.bytes(tmp.root, data, de))
    }

    @Test
    fun ignoresMissingRootsAndDoesNotFollowNestedLinks() {
        val app = tmp.newFolder("app")
        app.resolve("base.apk").writeBytes(ByteArray(11))
        val lib = tmp.newFolder("lib").resolve("sample.so").apply { writeBytes(ByteArray(250)) }
        Files.createSymbolicLink(app.resolve("linked-file").toPath(), lib.toPath())
        Files.createSymbolicLink(app.resolve("linked-dir").toPath(), lib.parentFile.toPath())
        assertEquals(11L, AppStorage.bytes(tmp.root, app, File(tmp.root, "missing")))
    }

    @Test(expected = IOException::class)
    fun rejectsAnOutsideRoot() {
        AppStorage.bytes(tmp.newFolder(), tmp.newFolder())
    }

    @Test(expected = IOException::class)
    fun rejectsRedirectedSpaceDirectories() {
        val redirected = tmp.root.resolve("redirect")
        Files.createSymbolicLink(redirected.toPath(), tmp.newFolder().toPath())
        AppStorage.bytes(tmp.root, redirected.resolve("sample"))
    }
}
