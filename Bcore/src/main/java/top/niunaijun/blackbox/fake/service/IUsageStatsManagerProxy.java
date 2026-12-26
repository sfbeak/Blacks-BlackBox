package top.niunaijun.blackbox.fake.service;

import android.content.Context;

import java.lang.reflect.Method;

import black.android.app.BRIUsageStatsManagerStub;
import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;

public class IUsageStatsManagerProxy extends BinderInvocationStub {
    public IUsageStatsManagerProxy() {
        super(BRServiceManager.get().getService(Context.USAGE_STATS_SERVICE));
    }

    @Override
    protected Object getWho() {
        return BRIUsageStatsManagerStub.get().asInterface(BRServiceManager.get().getService(Context.USAGE_STATS_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.USAGE_STATS_SERVICE);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        // Standby applies to the Android package owning this process. Only translate self queries.
        if ("isAppInactive".equals(method.getName()) && args != null && args.length == 3
                && args[0] instanceof String && args[0].equals(args[2])
                && args[0].equals(BActivityThread.getAppPackageName())
                && Integer.valueOf(BlackBoxCore.getHostUserId()).equals(args[1])) {
            args[0] = args[2] = BlackBoxCore.getHostPkg();
        }
        return super.invoke(proxy, method, args);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
}
