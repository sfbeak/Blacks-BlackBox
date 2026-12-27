package top.niunaijun.blackbox.fake.delegate;

import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.os.RemoteException;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.UndeclaredThrowableException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

import black.android.app.BRIServiceConnectionO;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.utils.ProbeRoutes;
import top.niunaijun.blackbox.utils.compat.BuildCompat;


public class ServiceConnectionDelegate extends IServiceConnection.Stub {
    private static final Map<IBinder, ServiceConnectionDelegate> sServiceConnectDelegate = new ConcurrentHashMap<>();
    private final IServiceConnection mConn;
    private final ComponentName mComponentName;

    private ServiceConnectionDelegate(IServiceConnection mConn, ComponentName targetComponent) {
        this.mConn = mConn;
        this.mComponentName = targetComponent;
    }

    public static ServiceConnectionDelegate getDelegate(IBinder iBinder) {
        return sServiceConnectDelegate.get(iBinder);
    }

    public static ServiceConnectionDelegate removeDelegate(IBinder binder) {
        return sServiceConnectDelegate.remove(binder);
    }

    public static IServiceConnection createProxy(IServiceConnection base, Intent intent) {
        final IBinder iBinder = base.asBinder();
        ServiceConnectionDelegate delegate = sServiceConnectDelegate.get(iBinder);
        if (delegate == null) {
            try {
                iBinder.linkToDeath(new IBinder.DeathRecipient() {
                    @Override
                    public void binderDied() {
                        sServiceConnectDelegate.remove(iBinder);
                        iBinder.unlinkToDeath(this, 0);
                    }
                }, 0);
            } catch (RemoteException e) {
                e.printStackTrace();
            }
            delegate = new ServiceConnectionDelegate(base, intent.getComponent());
            sServiceConnectDelegate.put(iBinder, delegate);
        }
        return delegate;
    }

    @Override
    public void connected(ComponentName name, IBinder service) throws RemoteException {
        connected(name, service, false);
    }

    public void connected(ComponentName name, IBinder service, boolean dead) throws RemoteException {
        try {
            if (BuildCompat.isOreo()) {
                BRIServiceConnectionO.getWithException(mConn).connected(mComponentName, service, dead);
            } else {
                mConn.connected(name, service);
            }
        } catch (UndeclaredThrowableException e) {
            // BlackReflection wraps the receiver's exception before the Java proxy rethrows it.
            Throwable cause = e.getUndeclaredThrowable();
            if (cause != null && cause.getClass() == Exception.class && cause.getCause() != null) {
                cause = cause.getCause();
            }
            throw callbackFailure(cause != null ? cause : e);
        } catch (RemoteException | RuntimeException e) {
            throw callbackFailure(e);
        }
        recordCallback(service, dead);
    }

    private RuntimeException callbackFailure(Throwable cause) throws RemoteException {
        recordCallback("failed");
        if (cause instanceof RemoteException remote) throw remote;
        if (cause instanceof RuntimeException runtime) return runtime;
        if (cause instanceof Error error) throw error;
        return new IllegalStateException(cause);
    }

    private void recordCallback(IBinder service, boolean dead) {
        recordCallback(dead ? "dead" : service == null ? "empty" : "binder");
    }

    private void recordCallback(String result) {
        if (mComponentName == null) return;
        ProbeRoutes.component(mComponentName.getPackageName(), "callback", BActivityThread.getUserId(), result);
    }

    // Android 16+ signature (added to framework after this project was originally compiled).
    // Intentionally NOT annotated with @Override to keep compatibility with older compile SDKs.
    public void connected(ComponentName name, IBinder service, android.app.IBinderSession session, boolean dead)
            throws RemoteException {
        try {
            Method method = mConn.getClass().getMethod(
                    "connected",
                    ComponentName.class,
                    IBinder.class,
                    android.app.IBinderSession.class,
                    boolean.class
            );
            method.invoke(mConn, mComponentName != null ? mComponentName : name, service, session, dead);
        } catch (InvocationTargetException e) {
            throw callbackFailure(e.getCause());
        } catch (NoSuchMethodException | IllegalAccessException e) {
            // Only fall back if the receiver has not been invoked.
            connected(name, service, dead);
            return;
        }
        recordCallback(service, dead);
    }
}
