package top.niunaijun.blackbox.fake.frameworks;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.os.RemoteException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.BuildConfig;
import top.niunaijun.blackbox.core.system.pm.IBPackageManagerService;
import top.niunaijun.blackbox.entity.pm.InstallOption;
import top.niunaijun.blackbox.entity.pm.InstallResult;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class BPackageManagerLaunchTest {
    @Rule public final TemporaryFolder cache = new TemporaryFolder();
    private static final String B = "org.litespace.probe.service";

    @Test public void successfulInstallRestoresFirstLocalLaunchAfterQueryFailures() throws Exception {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        IBPackageManagerService service = mock(IBPackageManagerService.class);
        BPackageManager manager = spy(new BPackageManager());
        doReturn(service).when(manager).getService();
        doReturn(true).when(manager).isServiceHealthy();
        when(service.resolveActivity(null, 0, null, 1)).thenThrow(new RemoteException());
        manager.resolveActivity(null, 0, null, 1);
        manager.resolveActivity(null, 0, null, 1);
        ResolveInfo entry = new ResolveInfo();
        entry.activityInfo = new ActivityInfo();
        entry.activityInfo.packageName = B;
        entry.activityInfo.name = B + ".MarkerActivity";
        when(service.queryIntentActivities(any(Intent.class), eq(0), isNull(), eq(1)))
                .thenReturn(List.of()).thenReturn(List.of(entry));
        InstallOption option = InstallOption.installByStorage().makeUriFile();
        when(service.installPackageAsUser("content://probe", option, 1)).thenReturn(new InstallResult());
        try (var core = mockStatic(BlackBoxCore.class, RETURNS_DEEP_STUBS)) {
            Context context = mock(Context.class);
            core.when(BlackBoxCore::getContext).thenReturn(context);
            when(context.getCacheDir()).thenReturn(cache.getRoot());
            when(BlackBoxCore.get().isMainProcess()).thenReturn(true);
            File file = cache.newFile("litespace-routes.txt");
            assertTrue(manager.installPackageAsUser("content://probe", option, 1).success);
            assertNotNull(manager.getLaunchIntentForPackage(B, 1));
            verify(service, times(2)).queryIntentActivities(any(Intent.class), eq(0), isNull(), eq(1));
            assertNull(manager.getLaunchIntentForPackage(B, 0));
            verify(context, never()).getPackageManager();
            assertEquals(List.of("stage=launch space=1 result=ready", "stage=launch space=0 result=no_entry"),
                    Files.readAllLines(file.toPath()));
        }
    }
}
