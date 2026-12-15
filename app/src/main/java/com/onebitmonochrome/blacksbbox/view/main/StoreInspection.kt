package com.onebitmonochrome.blacksbbox.view.main

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.RemoteException
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.core.env.BEnvironment
import java.io.File
import java.security.MessageDigest

private const val STORE_ACTION =
    "com.android.vending.securedatatransfer.IAntiTamperKeyTransferService"

@Suppress("DEPRECATION")
internal fun inspectStore(userId: Int): String {
    val packages = BlackBoxCore.getBPackageManager().serviceWithFallback
        ?: return "空间包管理器不可用，无法核实安装记录。"
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
                else PackageManager.GET_SIGNATURES
    return try {
        buildString {
            for (pkg in listOf(GmsCore.VENDING_PKG, GmsCore.GMS_PKG, GmsCore.GSF_PKG)) {
                appendLine(pkg)
                if (!packages.isInstalled(pkg, userId)) {
                    appendLine("本空间未安装\n")
                    continue
                }
                val info = packages.getPackageInfo(pkg, flags, userId)
                val source = info?.applicationInfo?.sourceDir
                val base = BEnvironment.getBaseApkDir(pkg)
                if (info == null || info.packageName != pkg || source == null ||
                    !base.isFile || File(source) != base) {
                    appendLine("有安装记录，无法确认独立 APK 来源\n")
                    continue
                }
                appendLine("空间内文件 · ${info.versionName} (${info.versionCode})")
                val signers = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners
                              else info.signatures
                if (signers.isNullOrEmpty()) appendLine("证书不可读")
                signers?.forEach {
                    val digest = MessageDigest.getInstance("SHA-256").digest(it.toByteArray())
                    appendLine("证书 SHA-256\n" + digest.joinToString("") { b -> "%02x".format(b) })
                }
                appendLine()
            }
            val intent = Intent(STORE_ACTION).setPackage(GmsCore.VENDING_PKG)
            val service = packages.resolveService(intent, 0, null, userId)?.serviceInfo
            appendLine(when {
                service == null -> "密钥传输服务未解析到或未启用"
                service.packageName != GmsCore.VENDING_PKG -> "目标包不符，请停止测试"
                !service.enabled || service.applicationInfo?.enabled != true -> "目标服务未启用"
                !service.exported -> "本空间已解析，服务未导出"
                else -> "本空间已解析到启用的服务\n${service.name}"
            })
            append("\n请独立核对证书和获取渠道。本检查未启动商店、绑定服务或验证游戏授权。")
        }
    } catch (_: RemoteException) {
        "空间包管理器连接中断，检查未完成。"
    }
}
