package com.onebitmonochrome.blacksbbox.data

import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.env.BEnvironment
import top.niunaijun.blackbox.utils.BzFileUtils
import java.io.File
import java.io.IOException

internal data class AppStorage(val shared: Long, val internal: Long, val external: Long?) {
    companion object {
        fun read(pkg: String, userId: Int): AppStorage {
            if (userId < 0 || !pkg.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*")) ||
                !BlackBoxCore.get().isInstalled(pkg, userId)) throw IOException("App unavailable")
            val root = BEnvironment.getVirtualRoot()
            return AppStorage(
                bytes(root, BEnvironment.getAppDir(pkg)),
                bytes(root, BEnvironment.getDataDir(pkg, userId), BEnvironment.getDeDataDir(pkg, userId)),
                BEnvironment.getExternalVirtualRoot()?.let {
                    bytes(it, BEnvironment.getExternalDataDir(pkg, userId), BEnvironment.getExternalObbDir(pkg, userId))
                }
            )
        }

        internal fun bytes(root: File, vararg dirs: File): Long = dirs.sumOf { dir ->
            if (!BzFileUtils.isContainedWithoutSymlinks(root, dir)) throw IOException("Invalid app directory")
            dir.walkTopDown()
                .onEnter { !BzFileUtils.isSymlink(it) }
                .onFail { _, error -> throw error }
                .sumOf { if (it.isFile && !BzFileUtils.isSymlink(it)) it.length() else 0L }
        }
    }
}
