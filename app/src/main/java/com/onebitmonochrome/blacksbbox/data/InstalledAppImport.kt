package com.onebitmonochrome.blacksbbox.data

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.entity.pm.InstallResult
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object InstalledAppImport {
    fun allowed(userId: Int, pkg: String, host: String) =
        userId == 0 && pkg.isNotBlank() && pkg != host && !GmsCore.isGoogleAppOrService(pkg)

    private fun signers(info: PackageInfo) = if (Build.VERSION.SDK_INT >= 28) {
        info.signingInfo?.apkContentsSigners.orEmpty().toSet()
    } else {
        @Suppress("DEPRECATION")
        info.signatures.orEmpty().toSet()
    }

    @Suppress("DEPRECATION")
    fun install(pkg: String, userId: Int): InstallResult {
        if (!allowed(userId, pkg, BlackBoxCore.getHostPkg())) {
            return InstallResult().installError("只能向 User 0 导入普通应用，不能导入容器或手机上的 Google 组件。")
        }
        val pm = BlackBoxCore.getPackageManager()
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
                    else PackageManager.GET_SIGNATURES
        val info = try {
            pm.getPackageInfo(pkg, flags)
        } catch (_: PackageManager.NameNotFoundException) {
            return InstallResult().installError("应用已卸载或不可用，请重新选择。")
        }
        val app = info.applicationInfo
        if (app == null || app.sourceDir == null || app.splitSourceDirs.orEmpty().size != info.splitNames.orEmpty().size) {
            return InstallResult().installError("应用安装文件不完整，请先检查手机版本。")
        }
        if (app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) {
            return InstallResult().installError("不支持从手机导入系统应用。")
        }
        val base = pm.getPackageArchiveInfo(app.sourceDir, flags)
        val current = signers(info)
        if (base?.packageName != pkg || info.packageName != pkg || current.isEmpty() || signers(base) != current) {
            return InstallResult().installError("安装文件与手机上的应用签名不符或无法核实。")
        }
        val files = listOf(File(app.sourceDir)) + app.splitSourceDirs.orEmpty().map { File(it) }
        return try {
            withBundle(BlackBoxCore.getContext().cacheDir, files) { bundle ->
                BlackBoxCore.get().installPackageAsUser(bundle, userId)
            }
        } catch (_: IOException) {
            InstallResult().installError("复制安装文件失败，请检查剩余空间，等应用更新完成后重试。")
        }
    }

    // Reuse the normal file importer so the guest never depends on host code paths.
    internal fun <T> withBundle(cache: File, files: List<File>, install: (File) -> T): T {
        val bundle = File.createTempFile("installed-", ".apks", cache)
        try {
            ZipOutputStream(bundle.outputStream().buffered()).use { zip ->
                zip.setLevel(0)
                for (apk in files) {
                    zip.putNextEntry(ZipEntry("splits/${apk.name}"))
                    apk.inputStream().use { it.copyTo(zip, 64 * 1024) }
                    zip.closeEntry()
                }
            }
            return install(bundle)
        } finally {
            bundle.delete()
        }
    }
}
