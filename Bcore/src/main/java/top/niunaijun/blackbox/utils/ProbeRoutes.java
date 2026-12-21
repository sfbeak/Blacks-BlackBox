package top.niunaijun.blackbox.utils;

import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.BuildConfig;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.core.GmsCore;

/** Debug route outcomes only. Never include intent content. */
public final class ProbeRoutes {
    private static final String TAG = "LiteSpaceRoute";

    private ProbeRoutes() {}

    public static boolean tracks(String target) {
        return BuildConfig.LITESPACE && BuildConfig.DEBUG && "org.litespace.probe.service".equals(target);
    }

    public static boolean isClientQuery(String target) {
        return tracks(target) && "org.litespace.probe.client".equals(BActivityThread.getAppPackageName());
    }

    public static void record(String entry) {
        Log.i(TAG, entry);
        append("litespace-routes.txt", entry);
    }

    public static void applicationFailure(String target, int space, Throwable failure) {
        if (!BuildConfig.LITESPACE || !BuildConfig.DEBUG) return;
        // The reflection bridge wraps initialization failures. Never log guest messages or class names.
        for (int depth = 0; depth < 12 && failure.getCause() != null; depth++) {
            failure = failure.getCause();
        }
        if (failure instanceof PackageManager.NameNotFoundException) {
            component(target, "application", space, missingNameCategory(failure));
            return;
        }
        Class<?> type = failure.getClass();
        component(target, "application", space,
                type.getClassLoader() == Throwable.class.getClassLoader() ? type.getSimpleName() : "other");
    }

    private static String missingNameCategory(Throwable failure) {
        String name = failure.getMessage();
        if (name != null) name = name.replaceFirst("^Application package (.+) not found$", "$1");
        if (name != null && name.startsWith("ComponentInfo{")) name = name.substring("ComponentInfo{".length());
        if (name != null && name.contains("/")) name = name.substring(0, name.indexOf('/'));
        String target = componentLabel(name);
        String operation = "unknown";
        for (StackTraceElement frame : failure.getStackTrace()) {
            if (frame.getClassName().startsWith("android.") && frame.getMethodName().matches(
                    "get(PackageInfo|ApplicationInfo|PackageUid|InstallSourceInfo|ServiceInfo|ProviderInfo|ActivityInfo|ReceiverInfo|ResourcesForApplication|PermissionInfo)(AsUser)?|createPackageContext(AsUser)?")) {
                operation = frame.getMethodName();
                break;
            }
        }
        return "missing_" + (target == null ? "other" : target) + "_" + operation;
    }

    private static String componentLabel(String target) {
        if (GmsCore.VENDING_PKG.equals(target)) return "store";
        if (GmsCore.GMS_PKG.equals(target)) return "services";
        if (GmsCore.GSF_PKG.equals(target)) return "framework";
        return null;
    }

    public static void component(String target, String stage, int space, String result) {
        if (!BuildConfig.LITESPACE || !BuildConfig.DEBUG) return;
        String component = componentLabel(target);
        if (component == null) return;
        append("litespace-components.txt", "stage=" + stage + " space=" + space
                + " component=" + component + " result=" + result);
    }

    private static void append(String name, String entry) {
        try {
            Context host = BlackBoxCore.getContext();
            if (host == null) return;
            // A debug round must be explicitly enabled by precreating its private file.
            File file = new File(host.getCacheDir(), name);
            if (!file.isFile() || file.length() >= 65536) return;
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write((entry + "\n").getBytes(StandardCharsets.US_ASCII));
            }
        } catch (IOException | RuntimeException failure) {
            Log.w(TAG, "stage=record result=write_failed");
        }
    }
}
