package top.niunaijun.blackbox.fake.service;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.IInterface;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;

import black.android.app.BRIUsageStatsManagerStub;
import black.android.net.BRIConnectivityManagerStub;
import black.android.net.wifi.BRIWifiManagerStub;
import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.BuildConfig;
import top.niunaijun.blackbox.app.BActivityThread;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static org.mockito.Mockito.*;

public class PlatformCallerTest {
    private static final String HOST = "org.litespace.host";
    private static final String APP = "org.example.client";
    private final MockedStatic<BlackBoxCore> core = mockStatic(BlackBoxCore.class);
    private final MockedStatic<BActivityThread> thread = mockStatic(BActivityThread.class);
    private final MockedStatic<BRServiceManager> services = mockStatic(BRServiceManager.class, RETURNS_DEEP_STUBS);

    @Before public void setUp() {
        assumeTrue(BuildConfig.LITESPACE);
        BlackBoxCore box = mock(BlackBoxCore.class);
        core.when(BlackBoxCore::get).thenReturn(box);
        when(box.isBlackProcess()).thenReturn(true);
        core.when(BlackBoxCore::getHostPkg).thenReturn(HOST);
        thread.when(BActivityThread::getAppPackageName).thenReturn(APP);
    }

    @After public void close() {
        services.close();
        thread.close();
        core.close();
    }

    public interface Permissions {
        int checkPermission(String permission, int pid, int uid);
    }

    @Test public void accountManagerPermissionReflectsSystemDecision() throws Throwable {
        Permissions system = mock(Permissions.class);
        core.when(BlackBoxCore::getBUid).thenReturn(10001);
        core.when(BlackBoxCore::getHostUid).thenReturn(10002);
        String permission = Manifest.permission.ACCOUNT_MANAGER;
        when(system.checkPermission(permission, 7, 10002))
                .thenReturn(PackageManager.PERMISSION_DENIED, PackageManager.PERMISSION_GRANTED);
        IActivityManagerProxy.checkPermission hook = new IActivityManagerProxy.checkPermission();
        var method = Permissions.class.getMethod("checkPermission", String.class, int.class, int.class);
        assertEquals(PackageManager.PERMISSION_DENIED, hook.hook(system, method, new Object[]{permission, 7, 10001}));
        assertEquals(PackageManager.PERMISSION_GRANTED, hook.hook(system, method, new Object[]{permission, 7, 10001}));
        verify(system, times(2)).checkPermission(permission, 7, 10002);
    }

    public interface Network extends IInterface {
        Object listenForNetwork(Object caps, Object messenger, Object token, int flags,
                                String caller, String tag, int callbackFlags);
    }

    public interface Wifi extends IInterface {
        Object getConnectionInfo(String caller, String tag);
    }

    @Test public void wifiStateDenialReachesTheCallerAsASecurityException() {
        try (MockedStatic<BRIWifiManagerStub> stub = mockStatic(BRIWifiManagerStub.class, RETURNS_DEEP_STUBS)) {
            Wifi system = mock(Wifi.class);
            when(BRIWifiManagerStub.get().asInterface(any())).thenReturn(system);
            SecurityException denied = new SecurityException(Manifest.permission.ACCESS_WIFI_STATE);
            when(system.getConnectionInfo(APP, null)).thenThrow(denied);
            IWifiManagerProxy proxy = new IWifiManagerProxy();
            proxy.injectHook();
            Wifi api = (Wifi) proxy.queryLocalInterface("wifi");
            assertSame(denied, assertThrows(SecurityException.class, () -> api.getConnectionInfo(APP, null)));
        }
    }

    public interface Usage extends IInterface {
        boolean isAppInactive(String target, int userId, String caller);
    }

    @Test public void standbyQueryUsesRealStateOnlyForOwnPackageAndAndroidUser() {
        try (MockedStatic<BRIUsageStatsManagerStub> stub = mockStatic(BRIUsageStatsManagerStub.class, RETURNS_DEEP_STUBS)) {
            Usage system = mock(Usage.class);
            when(BRIUsageStatsManagerStub.get().asInterface(any())).thenReturn(system);
            core.when(BlackBoxCore::getHostUserId).thenReturn(10);
            SecurityException denied = new SecurityException();
            when(system.isAppInactive(APP, 10, APP)).thenThrow(denied);
            when(system.isAppInactive(HOST, 10, HOST)).thenReturn(true, false).thenThrow(denied);
            when(system.isAppInactive("other", 10, APP)).thenThrow(denied);
            when(system.isAppInactive(APP, 10, "other")).thenThrow(denied);
            when(system.isAppInactive(APP, 0, APP)).thenThrow(denied);
            IUsageStatsManagerProxy proxy = new IUsageStatsManagerProxy();
            proxy.injectHook();
            Usage api = (Usage) proxy.queryLocalInterface("usagestats");
            assertTrue(api.isAppInactive(APP, 10, APP));
            assertFalse(api.isAppInactive(APP, 10, APP));
            assertSame(denied, assertThrows(SecurityException.class, () -> api.isAppInactive(APP, 10, APP)));
            assertSame(denied, assertThrows(SecurityException.class, () -> api.isAppInactive("other", 10, APP)));
            assertSame(denied, assertThrows(SecurityException.class, () -> api.isAppInactive(APP, 10, "other")));
            assertSame(denied, assertThrows(SecurityException.class, () -> api.isAppInactive(APP, 0, APP)));
            verify(system, times(3)).isAppInactive(HOST, 10, HOST);
        }
    }

    @Test public void networkListenerUsesProcessOwnerAndPreservesCallbackAndDenials() {
        try (MockedStatic<BRIConnectivityManagerStub> stub = mockStatic(BRIConnectivityManagerStub.class, RETURNS_DEEP_STUBS)) {
            Network system = mock(Network.class);
            when(BRIConnectivityManagerStub.get().asInterface(any())).thenReturn(system);
            Object caps = new Object(), listener = new Object(), token = new Object(), request = new Object();
            SecurityException denied = new SecurityException();
            when(system.listenForNetwork(caps, listener, token, 1, HOST, APP, 2))
                    .thenReturn(request).thenThrow(denied);
            when(system.listenForNetwork(caps, listener, token, 1, APP, APP, 2)).thenThrow(denied);
            when(system.listenForNetwork(caps, listener, token, 1, "other", APP, 2)).thenThrow(denied);
            IConnectivityManagerProxy proxy = new IConnectivityManagerProxy();
            proxy.injectHook();
            Network api = (Network) proxy.queryLocalInterface("connectivity");
            assertSame(request, api.listenForNetwork(caps, listener, token, 1, APP, APP, 2));
            assertSame(denied, assertThrows(SecurityException.class,
                    () -> api.listenForNetwork(caps, listener, token, 1, APP, APP, 2)));
            assertSame(denied, assertThrows(SecurityException.class,
                    () -> api.listenForNetwork(caps, listener, token, 1, "other", APP, 2)));
        }
    }
}
