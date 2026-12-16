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

/** Only the offline test service has a route trace. Never include intent content. */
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
        Context host = BlackBoxCore.getContext();
        if (host == null) return;
        try {
            // The USB helper creates this private file for one test round only.
            File file = new File(host.getCacheDir(), "litespace-routes.txt");
            if (!file.isFile() || file.length() >= 65536) return;
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write((entry + "\n").getBytes(StandardCharsets.US_ASCII));
            }
        } catch (IOException | SecurityException failure) {
            Log.w(TAG, "stage=record result=write_failed");
        }
    }
}
