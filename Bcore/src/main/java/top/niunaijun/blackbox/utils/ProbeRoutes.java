package top.niunaijun.blackbox.utils;

import android.content.Context;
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
        Class<?> type = failure.getClass();
        component(target, "application", space,
                type.getClassLoader() == Throwable.class.getClassLoader() ? type.getSimpleName() : "other");
    }

    public static void component(String target, String stage, int space, String result) {
        if (!BuildConfig.LITESPACE || !BuildConfig.DEBUG) return;
        String component;
        if (GmsCore.VENDING_PKG.equals(target)) component = "store";
        else if (GmsCore.GMS_PKG.equals(target)) component = "services";
        else if (GmsCore.GSF_PKG.equals(target)) component = "framework";
        else return;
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
