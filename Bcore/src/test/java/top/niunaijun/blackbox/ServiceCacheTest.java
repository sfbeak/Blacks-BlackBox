package top.niunaijun.blackbox;

import android.os.Bundle;
import android.os.IBinder;

import org.junit.Test;

import top.niunaijun.blackbox.core.system.ServiceManager;
import top.niunaijun.blackbox.proxy.ProxyManifest;
import top.niunaijun.blackbox.utils.compat.BundleCompat;
import top.niunaijun.blackbox.utils.provider.ProviderCall;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static org.mockito.Mockito.*;

public class ServiceCacheTest {
    @Test public void frozenServerIsReacquiredThroughContainerProvider() {
        assumeTrue(BuildConfig.LITESPACE);
        BlackBoxCore core = spy(new BlackBoxCore());
        doReturn(true).when(core).areServicesAvailable();
        doReturn(true).when(core).isMainProcess();
        IBinder cached = mock(IBinder.class);
        IBinder fresh = mock(IBinder.class);
        when(cached.isBinderAlive()).thenReturn(true);
        when(cached.pingBinder()).thenReturn(true, false);
        when(fresh.isBinderAlive()).thenReturn(true);
        Bundle reply = new Bundle();
        String pm = ServiceManager.PACKAGE_MANAGER;
        try (var manifest = mockStatic(ProxyManifest.class);
             var provider = mockStatic(ProviderCall.class);
             var bundles = mockStatic(BundleCompat.class)) {
            manifest.when(ProxyManifest::getBindProvider).thenReturn("container.SystemCallProvider");
            provider.when(() -> ProviderCall.callSafely(eq("container.SystemCallProvider"),
                    eq("VM"), isNull(), any(Bundle.class))).thenReturn(reply);
            bundles.when(() -> BundleCompat.getBinder(reply, "_B_|_server_")).thenReturn(cached, fresh);
            assertSame(cached, core.getService(pm));
            assertSame(cached, core.getService(pm));
            assertSame(fresh, core.getService(pm));
            provider.when(() -> ProviderCall.callSafely(eq("container.SystemCallProvider"),
                    eq("VM"), isNull(), any(Bundle.class))).thenReturn(null);
            assertNull(core.getService(pm));
        }
    }
}
