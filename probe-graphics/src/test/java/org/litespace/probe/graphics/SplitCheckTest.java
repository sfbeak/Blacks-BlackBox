package org.litespace.probe.graphics;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class SplitCheckTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private PackageInfo pkg;
    private ApplicationInfo queried, live;

    @Before public void setup() throws Exception {
        File dir = temp.newFolder(BuildConfig.APPLICATION_ID);
        File splits = new File(dir, "splits");
        assertTrue(splits.mkdir());
        pkg = new PackageInfo();
        pkg.packageName = BuildConfig.APPLICATION_ID;
        pkg.versionCode = BuildConfig.VERSION_CODE;
        pkg.splitNames = new String[]{"config.arm64_v8a", "config.zh"};
        ApplicationInfo app = pkg.applicationInfo = new ApplicationInfo();
        app.packageName = pkg.packageName;
        app.splitNames = pkg.splitNames.clone();
        app.sourceDir = app.publicSourceDir = apk(dir, "base.apk", "classes.dex");
        app.splitSourceDirs = new String[]{
                apk(splits, "base-arm64_v8a.apk", "lib/arm64-v8a/libgraphics.so"),
                apk(splits, "base-zh.apk", "resources.arsc")};
        app.splitPublicSourceDirs = app.splitSourceDirs.clone();
        queried = new ApplicationInfo(app);
        live = new ApplicationInfo(app);
    }

    private String apk(File dir, String name, String entry) throws Exception {
        File file = new File(dir, name);
        try (ZipOutputStream zip = new ZipOutputStream(new java.io.FileOutputStream(file))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(1);
        }
        return file.getAbsolutePath();
    }

    @Test public void readsBothSplits() throws Exception {
        assertEquals(SplitCheck.OK, SplitCheck.check(pkg, queried, live));
    }

    @Test public void missingPackageNamesFailEvenWithValidFiles() throws Exception {
        pkg.splitNames = null;
        assertNotEquals(SplitCheck.OK, SplitCheck.check(pkg, queried, live));
    }

    @Test public void comparesIndependentQueryAndLiveProcess() throws Exception {
        queried.splitNames = new String[]{"config.zh", "config.arm64_v8a"};
        assertNotEquals(SplitCheck.OK, SplitCheck.check(pkg, queried, live));
        queried = new ApplicationInfo(pkg.applicationInfo);
        live.splitPublicSourceDirs = new String[]{"/wrong.apk"};
        assertNotEquals(SplitCheck.OK, SplitCheck.check(pkg, queried, live));
    }

    @Test public void identicalButReversedPathsFail() throws Exception {
        String[] paths = pkg.applicationInfo.splitSourceDirs;
        String[] reversed = {paths[1], paths[0]};
        for (ApplicationInfo app : new ApplicationInfo[]{pkg.applicationInfo, queried, live}) {
            app.splitSourceDirs = app.splitPublicSourceDirs = reversed;
        }
        assertNotEquals(SplitCheck.OK, SplitCheck.check(pkg, queried, live));
    }

    @Test public void correctFilenameWithWrongPayloadFails() throws Exception {
        File language = new File(live.splitSourceDirs[1]);
        apk(language.getParentFile(), language.getName(), "other");
        assertNotEquals(SplitCheck.OK, SplitCheck.check(pkg, queried, live));
    }
}
