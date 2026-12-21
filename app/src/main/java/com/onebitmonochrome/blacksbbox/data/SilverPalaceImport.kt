package com.onebitmonochrome.blacksbbox.data

import android.content.pm.PackageManager
import android.os.Build
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.entity.pm.InstallResult
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object SilverPalaceImport {
    const val PACKAGE = "com.elementagames.silverpalace.google"
    // Current Android signer published at https://silverpalacedl.onelink.me/.well-known/assetlinks.json
    private const val SIGNER = "b169471cbdcb5333dd43b294903113af31ebc405b4f3c59df47868bcb3b48c6a"

    fun allowed(userId: Int, pkg: String, signer: String?) =
        userId == 0 && pkg == PACKAGE && signer == SIGNER

    fun install(userId: Int): InstallResult {
        if (userId != 0 || Build.VERSION.SDK_INT < 28) {
            return InstallResult().installError("请在 Android 9 或更高版本的 User 0 导入。")
        }
        val info = try {
            BlackBoxCore.getPackageManager().getPackageInfo(PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: PackageManager.NameNotFoundException) {
            return InstallResult().installError("未找到手机上已安装的《白银之城》国际服。")
        }
        val signer = info.signingInfo?.apkContentsSigners?.singleOrNull()?.let {
            MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }
        }
        if (!allowed(userId, info.packageName, signer)) {
            return InstallResult().installError("无法核实国际服签名，已取消导入。")
        }
        val app = info.applicationInfo
        if (app == null || app.sourceDir == null || app.splitSourceDirs.orEmpty().size != info.splitNames.orEmpty().size) {
            return InstallResult().installError("游戏安装文件不完整，请先检查手机版本。")
        }
        val files = listOf(File(app.sourceDir)) + app.splitSourceDirs.orEmpty().map { File(it) }
        return try {
            withBundle(BlackBoxCore.getContext().cacheDir, files) { bundle ->
                BlackBoxCore.get().installPackageAsUser(bundle, userId)
            }
        } catch (_: IOException) {
            InstallResult().installError("复制安装文件失败，请检查剩余空间，等游戏更新完成后重试。")
        }
    }

    // Reuse the normal file importer so the guest never depends on host code paths.
    internal fun <T> withBundle(cache: File, files: List<File>, install: (File) -> T): T {
        val bundle = File.createTempFile("silverpalace-", ".apks", cache)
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
