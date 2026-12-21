package top.niunaijun.blackbox.fake.service;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;

import org.junit.Test;
import org.mockito.MockedStatic;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.BuildConfig;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.core.GmsCore;
import top.niunaijun.blackbox.core.system.pm.IBPackageManagerService;
import top.niunaijun.blackbox.fake.frameworks.BPackageManager;
import top.niunaijun.blackbox.fake.hook.HookManager;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static org.mockito.Mockito.*;

public class StoreProvenanceTest {
    @Test public void liteSpaceNeverRegistersLegacyMockAuthentication() throws Exception {
        assumeTrue(BuildConfig.LITESPACE);
        // Verify the compiled registry without constructing Android system service proxies.
        try (InputStream input = HookManager.class.getResourceAsStream("HookManager.class")) {
            assertNotNull(input);
            String registry = new String(input.readAllBytes(), StandardCharsets.ISO_8859_1);
            assertTrue(registry.contains("/IAccountManagerProxy"));
            assertFalse(registry.contains("/GmsProxy"));
            assertFalse(registry.contains("/GoogleAccountManagerProxy"));
            assertFalse(registry.contains("/AuthenticationProxy"));
        }
    }

    @Test public void missingStoreHasNoSyntheticVersion() throws Throwable {
        try (MockedStatic<BlackBoxCore> core = mockStatic(BlackBoxCore.class)) {
            BPackageManager packages = mock(BPackageManager.class);
            core.when(BlackBoxCore::getBPackageManager).thenReturn(packages);
            core.when(BlackBoxCore::getUserId).thenReturn(2);
            Object[] args = {GmsCore.VENDING_PKG, 0L, 0};
            IPackageManagerProxy.GetPackageInfo hook = new IPackageManagerProxy.GetPackageInfo();
            assertNull(hook.hook(null, null, args));
            PackageInfo local = new PackageInfo();
            local.versionName = "test-local";
            when(packages.getPackageInfo(GmsCore.VENDING_PKG, 0, 2)).thenReturn(local);
            assertSame(local, hook.hook(null, null, args));
        }
    }

    @Test public void documentImportDoesNotClaimAPlayInstall() throws Throwable {
        assertNull(new IPackageManagerProxy.GetInstallerPackageName().hook(null, null,
                new Object[]{"org.litespace.probe.client"}));
    }

    @Test public void unavailableManagerCannotInventAnInstallation() {
        assumeTrue(BuildConfig.LITESPACE);
        BPackageManager packages = new BPackageManager() {
            @Override public IBPackageManagerService getServiceWithFallback() {
                return null;
            }
        };
        assertNull(packages.getPackageInfo(GmsCore.VENDING_PKG, 0, 0));
        assertNull(packages.getApplicationInfo(GmsCore.GMS_PKG, 0, 1));
    }

    @Test public void bulkImportDoesNotInspectHostGoogleComponents() {
        assumeTrue(BuildConfig.LITESPACE);
        try (MockedStatic<BlackBoxCore> core = mockStatic(BlackBoxCore.class)) {
            PackageManager host = mock(PackageManager.class);
            core.when(BlackBoxCore::getPackageManager).thenReturn(host);
            assertFalse(GmsCore.isSupportGms());
            assertFalse(GmsCore.installGApps(0).success);
            core.verifyNoInteractions();
        }
    }

    public ProviderInfo hostProvider(String authority, int flags, int userId) {
        throw new AssertionError("Host provider fallback");
    }

    @Test public void missingGoogleProvidersStayUnavailable() throws Throwable {
        try (MockedStatic<BlackBoxCore> core = mockStatic(BlackBoxCore.class);
             MockedStatic<BActivityThread> thread = mockStatic(BActivityThread.class)) {
            thread.when(BActivityThread::getUserId).thenReturn(1);
            BPackageManager packages = mock(BPackageManager.class);
            PackageManager host = mock(PackageManager.class);
            core.when(BlackBoxCore::getBPackageManager).thenReturn(packages);
            core.when(BlackBoxCore::getPackageManager).thenReturn(host);
            core.when(BlackBoxCore::getHostPkg).thenReturn("container");
            for (String authority : new String[]{"com.google.android.gms.chimera", "com.android.vending.test",
                    "com.google.android.gsf.gservices"}) {
                assertNull(new IPackageManagerProxy.ResolveContentProvider().hook(this,
                        getClass().getMethod("hostProvider", String.class, int.class, int.class),
                        new Object[]{authority, 0, 0}));
                IActivityManagerProxy.GetContentProvider get = new IActivityManagerProxy.GetContentProvider();
                Object[] args = new Object[5];
                args[get.getAuthIndex()] = authority;
                assertNull(get.hook(null, null, args));
            }
            verifyNoInteractions(host);
        }
    }
}
