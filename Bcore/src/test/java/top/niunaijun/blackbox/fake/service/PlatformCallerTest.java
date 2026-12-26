package top.niunaijun.blackbox.fake.service;

import android.os.IInterface;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;

import black.android.net.BRIConnectivityManagerStub;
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

    public interface Network extends IInterface {
        Object listenForNetwork(Object caps, Object messenger, Object token, int flags,
                                String caller, String tag, int callbackFlags);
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
