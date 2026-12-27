package top.niunaijun.blackbox.core.system.pm;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.os.Parcel;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.ArrayList;

import black.android.content.res.BRAssetManager;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.entity.pm.InstallOption;
import top.niunaijun.blackbox.utils.compat.BuildCompat;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PackageSplitsTest {
    @Rule public TemporaryFolder storage = new TemporaryFolder();

    @Test public void launchResourcesUseInstalledSplitsInOrder() throws Exception {
        ApplicationInfo request = new ApplicationInfo();
        request.packageName = "org.example.graphics";
        request.splitSourceDirs = new String[]{"/unregistered.apk"};
        BPackageSettings installed = new BPackageSettings();
        installed.pkg = mock(BPackage.class);
        installed.pkg.baseCodePath = "/local/base.apk";
        installed.pkg.applicationInfo = new ApplicationInfo();
        installed.pkg.applicationInfo.splitSourceDirs = new String[]{"/local/arch.apk", "/local/zh.apk"};
        try (var core = mockStatic(BlackBoxCore.class)) {
            Context context = mock(Context.class);
            when(context.getCacheDir()).thenReturn(storage.newFolder());
            when(context.getResources()).thenReturn(mock(Resources.class));
            core.when(BlackBoxCore::getContext).thenReturn(context);
            try (var parcels = mockStatic(Parcel.class, RETURNS_MOCKS);
                 var pm = mockStatic(BPackageManagerService.class, RETURNS_DEEP_STUBS);
                 var bridge = mockStatic(BRAssetManager.class, RETURNS_DEEP_STUBS)) {
                when(BPackageManagerService.get().getBPackageSetting(request.packageName)).thenReturn(installed);
                AssetManager assets = BRAssetManager.get()._new();
                var loader = BRAssetManager.get(assets);
                when(loader.addAssetPath(anyString())).thenReturn(1);
                assertNotNull(PackageManagerCompat.getResources(context, request));
                var order = inOrder(loader);
                order.verify(loader).addAssetPath("/local/base.apk");
                order.verify(loader).addAssetPath("/local/arch.apk");
                order.verify(loader).addAssetPath("/local/zh.apk");
                verifyNoMoreInteractions(loader);

                when(loader.addAssetPath("/local/zh.apk")).thenReturn(0);
                assertNull(PackageManagerCompat.getResources(context, request));
                verify(assets).close();
            }
        }
    }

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
