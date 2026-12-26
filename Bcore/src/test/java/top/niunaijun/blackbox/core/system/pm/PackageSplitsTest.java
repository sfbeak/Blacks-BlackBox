package top.niunaijun.blackbox.core.system.pm;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Parcel;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.ArrayList;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.entity.pm.InstallOption;
import top.niunaijun.blackbox.utils.compat.BuildCompat;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PackageSplitsTest {
    @Rule public TemporaryFolder storage = new TemporaryFolder();

    @Test public void guestCanQueryItsInstalledSplits() throws Exception {
        ApplicationInfo app = new ApplicationInfo();
        app.packageName = "org.example.graphics";
        app.splitNames = new String[]{"config.arm64_v8a", "config.zh", "levels"};
        app.splitSourceDirs = new String[]{"/local/arch.apk", "/local/zh.apk", "/local/data.apk"};
        try (var core = mockStatic(BlackBoxCore.class, RETURNS_DEEP_STUBS);
             var api = mockStatic(BuildCompat.class)) {
            Context context = mock(Context.class);
            when(context.getCacheDir()).thenReturn(storage.newFolder());
            core.when(BlackBoxCore::getContext).thenReturn(context);
            api.when(BuildCompat::isOreo).thenReturn(true);
            try (var parcels = mockStatic(Parcel.class, RETURNS_MOCKS);
                 var pm = mockStatic(BPackageManagerService.class, RETURNS_DEEP_STUBS);
                 var copies = mockConstruction(ApplicationInfo.class, (copy, init) -> {
                     copy.packageName = app.packageName;
                     copy.splitNames = app.splitNames;
                     copy.splitSourceDirs = app.splitSourceDirs;
                 })) {
                BPackage guest = mock(BPackage.class);
                guest.packageName = app.packageName;
                guest.applicationInfo = app;
                guest.requestedPermissions = new ArrayList<>();
                guest.installOption = InstallOption.installByStorage();
                guest.mExtras = mock(BPackageSettings.class);
                BPackageUserState state = BPackageUserState.create();
                PackageInfo info = PackageManagerCompat.generatePackageInfo(guest, 0, 0, 0, state, 0);
                assertArrayEquals(app.splitNames, info.splitNames);
                assertNotSame(app.splitNames, info.splitNames);
                app.splitSourceDirs = new String[]{"/local/arch.apk"};
                assertNull(PackageManagerCompat.generatePackageInfo(guest, 0, 0, 0, state, 0).splitNames);
                app.splitNames = null;
                app.splitSourceDirs = null;
                assertNull(PackageManagerCompat.generatePackageInfo(guest, 0, 0, 0, state, 0).splitNames);
                state.hidden = true;
                assertNull(PackageManagerCompat.generatePackageInfo(guest, 0, 0, 0, state, 0));
            }
        }
    }
}
