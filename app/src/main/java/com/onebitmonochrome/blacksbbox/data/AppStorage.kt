package com.onebitmonochrome.blacksbbox.data

import android.content.pm.PackageInfo
import android.os.Build
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.env.BEnvironment
import top.niunaijun.blackbox.utils.BzFileUtils
import java.io.File
import java.io.IOException

internal data class AppStorage(val shared: Long, val internal: Long, val external: Long?, val install: Install?) {
    data class Install(val version: String, val splits: List<String>)

    companion object {
        fun read(pkg: String, userId: Int): AppStorage {
            if (userId < 0 || !pkg.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*")) ||
                !BlackBoxCore.get().isInstalled(pkg, userId)) throw IOException("App unavailable")
            val root = BEnvironment.getVirtualRoot()
            val dir = BEnvironment.getAppDir(pkg)
            return AppStorage(
                bytes(root, dir),
                bytes(root, BEnvironment.getDataDir(pkg, userId), BEnvironment.getDeDataDir(pkg, userId)),
                BEnvironment.getExternalVirtualRoot()?.let {
                    bytes(it, BEnvironment.getExternalDataDir(pkg, userId), BEnvironment.getExternalObbDir(pkg, userId))
                },
                install(dir, BlackBoxCore.getBPackageManager().getPackageInfo(pkg, 0, userId))
            )
        }

        @Suppress("DEPRECATION")
        internal fun install(dir: File, info: PackageInfo?): Install? {
            if (info == null || info.packageName != dir.name) return null
            val app = info.applicationInfo ?: return null
            fun local(file: File) = BzFileUtils.isContainedWithoutSymlinks(dir, file) &&
                file.isFile && file.length() > 0
            val base = dir.resolve("base.apk")
            if (app.sourceDir != base.path || !local(base)) return null
            val names = info.splitNames.orEmpty()
            val paths = app.splitSourceDirs.orEmpty()
            if (names.size != paths.size || names.any { it.isNullOrBlank() } ||
                names.distinct().size != names.size || paths.distinct().size != paths.size) return null
            val splits = dir.resolve("splits")
            for (path in paths) {
                if (path == null) return null
                val apk = File(path)
                if (apk.parentFile != splits || !apk.name.endsWith(".apk", true) || !local(apk)) return null
            }
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
            return Install(info.versionName?.let { "$it ($code)" } ?: code.toString(), names.toList())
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
