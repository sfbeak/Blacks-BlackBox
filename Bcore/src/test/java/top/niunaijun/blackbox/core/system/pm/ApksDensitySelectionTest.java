package top.niunaijun.blackbox.core.system.pm;

import android.content.Context;
import android.content.res.Resources;
import android.os.Parcel;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.List;

import top.niunaijun.blackbox.BlackBoxCore;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.*;
import static top.niunaijun.blackbox.core.system.pm.BPackageManagerService.selectSplitApks;

public class ApksDensitySelectionTest {
    @Rule public TemporaryFolder storage = new TemporaryFolder();

    @Test public void keepsOnlyAvailableDensityWithoutReplacingAnExactMatch() throws Exception {
        File base = new File("base.apk");
        File low = new File("split_config.xhdpi.apk");
        File exact = new File("split_config.xxxhdpi.apk");
        File levels = new File("levels-master.apk");
        File art = new File("levels-xhdpi.apk");
        File wrongAbi = new File("split_config.armeabi_v7a.apk");
        try (var core = mockStatic(BlackBoxCore.class);
             var parcels = mockStatic(Parcel.class, RETURNS_MOCKS);
             var resources = mockStatic(Resources.class, RETURNS_DEEP_STUBS)) {
            Context context = mock(Context.class);
            when(context.getCacheDir()).thenReturn(storage.newFolder());
            core.when(BlackBoxCore::getContext).thenReturn(context);
            Resources.getSystem().getDisplayMetrics().densityDpi = 560;
            assertEquals(List.of(low, levels),
                    selectSplitApks(List.of(base, low, wrongAbi, levels), base, true));
            assertEquals(List.of(exact, levels, art),
                    selectSplitApks(List.of(low, exact, base, levels, art), base, true));
            File medium = new File("split_config.xxhdpi.apk");
            assertEquals(List.of(medium),
                    selectSplitApks(List.of(base, medium, low), base, true));
            Resources.getSystem().getDisplayMetrics().densityDpi = 320;
            assertEquals(List.of(medium),
                    selectSplitApks(List.of(base, exact, medium), base, true));
            assertEquals(List.of(low),
                    selectSplitApks(List.of(base, low, exact), base, true));
        }
    }
}
