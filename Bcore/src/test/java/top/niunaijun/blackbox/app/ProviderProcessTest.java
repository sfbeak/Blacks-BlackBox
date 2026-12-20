package top.niunaijun.blackbox.app;

import android.content.Context;
import android.content.pm.ProviderInfo;

import org.junit.Test;
import org.mockito.MockedStatic;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.fake.delegate.ContentProviderDelegate;

import static org.mockito.Mockito.*;

public class ProviderProcessTest {
    @Test public void backgroundProcessOnlyInstallsItsOwnAndMultiprocessProviders() throws Exception {
        Context context = mock(Context.class);
        when(context.getPackageName()).thenReturn("org.litespace.sample");
        ProviderInfo main = new ProviderInfo();
        main.processName = context.getPackageName();
        ProviderInfo background = new ProviderInfo();
        background.processName = main.processName + ":background";
        ProviderInfo shared = new ProviderInfo();
        shared.processName = main.processName;
        shared.multiprocess = true;

        Method install = BActivityThread.class.getDeclaredMethod("installProviders",
                Context.class, String.class, List.class);
        install.setAccessible(true);
        try (MockedStatic<BlackBoxCore> core = mockStatic(BlackBoxCore.class);
             MockedStatic<ContentProviderDelegate> delegate = mockStatic(ContentProviderDelegate.class);
             MockedStatic<BActivityThread> thread = mockStatic(BActivityThread.class)) {
            install.invoke(mock(BActivityThread.class), context, background.processName,
                    Arrays.asList(main, background, shared));
            thread.verify(() -> BActivityThread.installProvider(null, context, background, null));
            thread.verify(() -> BActivityThread.installProvider(null, context, shared, null));
            thread.verify(() -> BActivityThread.installProvider(null, context, main, null), never());
        }
    }
}
