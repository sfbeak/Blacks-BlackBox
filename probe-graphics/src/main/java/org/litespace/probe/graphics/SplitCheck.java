package org.litespace.probe.graphics;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Checks the actual APK layout of the device-specific ARM64/zh graphics sample. */
final class SplitCheck {
    static final String OK = "三处查询一致 · 路径及顺序正确\nconfig.arm64_v8a → 原生库可读\nconfig.zh → 资源表可读";
    private static final String[] NAMES = {"config.arm64_v8a", "config.zh"};

    static String run(Context context) {
        PackageManager pm = context.getPackageManager();
        try {
            PackageInfo pkg = pm.getPackageInfo(BuildConfig.APPLICATION_ID, 0);
            ApplicationInfo app = pm.getApplicationInfo(BuildConfig.APPLICATION_ID, 0);
            return check(pkg, app, context.getApplicationInfo());
        } catch (PackageManager.NameNotFoundException e) {
            return "查询不到样例安装记录";
        } catch (IOException | RuntimeException e) {
            return "分包检查失败 · " + e.getClass().getSimpleName();
        }
    }

    static String check(PackageInfo pkg, ApplicationInfo queried, ApplicationInfo live) throws IOException {
        if (pkg == null || !BuildConfig.APPLICATION_ID.equals(pkg.packageName)
                || pkg.versionCode != BuildConfig.VERSION_CODE || !Arrays.equals(NAMES, pkg.splitNames)) {
            return "PackageInfo 包名、版本或分包名称不符";
        }
        ApplicationInfo app = pkg.applicationInfo;
        if (app == null || app.sourceDir == null) return "缺少主包路径";
        File base = new File(app.sourceDir);
        File dir = base.getParentFile();
        if (dir == null || !BuildConfig.APPLICATION_ID.equals(dir.getName())
                || !"base.apk".equals(base.getName())) return "主包位置不符";
        File abi = new File(dir, "splits/base-arm64_v8a.apk");
        File zh = new File(dir, "splits/base-zh.apk");
        String[] paths = {abi.getPath(), zh.getPath()};
        if (!matches(app, base.getPath(), paths)) return "PackageInfo 内的分包记录不符";
        if (!matches(queried, base.getPath(), paths)) return "ApplicationInfo 独立查询不符";
        if (!matches(live, base.getPath(), paths)) return "当前进程的分包记录不符";
        if (!readable(base, "classes.dex")) return "主包代码不可读";
        if (!readable(abi, "lib/arm64-v8a/libgraphics.so")) return "ARM64 分包内容不符";
        if (!readable(zh, "resources.arsc")) return "中文分包内容不符";
        return OK;
    }

    private static boolean matches(ApplicationInfo info, String base, String[] paths) {
        return info != null && BuildConfig.APPLICATION_ID.equals(info.packageName)
                && base.equals(info.sourceDir) && base.equals(info.publicSourceDir)
                && Arrays.equals(NAMES, info.splitNames)
                && Arrays.equals(paths, info.splitSourceDirs)
                && Arrays.equals(paths, info.splitPublicSourceDirs);
    }

    private static boolean readable(File apk, String name) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null) return false;
            try (InputStream in = zip.getInputStream(entry)) {
                return in.read() != -1;
            }
        }
    }
}
