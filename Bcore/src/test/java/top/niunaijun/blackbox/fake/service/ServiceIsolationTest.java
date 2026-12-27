package top.niunaijun.blackbox.fake.service;

import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Context;
import android.os.IBinder;
import android.os.RemoteException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.MockedStatic;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.UndeclaredThrowableException;
import java.nio.file.Files;

import black.android.app.BRActivityThread;
import black.android.app.BRContextImpl;
import black.android.app.BRIServiceConnectionO;
import black.android.app.ContextImplContext;
import black.android.app.IServiceConnectionOContext;
import black.android.content.pm.BRPackageManager;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.BuildConfig;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.app.dispatcher.AppServiceDispatcher;
import top.niunaijun.blackbox.entity.AppConfig;
import top.niunaijun.blackbox.entity.ServiceRecord;
import top.niunaijun.blackbox.fake.delegate.ServiceConnectionDelegate;
import top.niunaijun.blackbox.fake.frameworks.BActivityManager;
import top.niunaijun.blackbox.fake.frameworks.BPackageManager;
import top.niunaijun.blackbox.proxy.ProxyManifest;
import top.niunaijun.blackbox.utils.ProbeRoutes;
import top.niunaijun.blackbox.utils.compat.BuildCompat;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ServiceIsolationTest {
    @Rule public final TemporaryFolder cache = new TemporaryFolder();
    private static final String SERVICE = "org.litespace.probe.service";
    private static final String HOST = "com.onebitmonochrome.blacksbbox.devtest";
    private final BPackageManager packages = mock(BPackageManager.class);
    private final BActivityManager activities = mock(BActivityManager.class);
    private final Intent request = mock(Intent.class);
    private final Intent stub = mock(Intent.class);
    private final ResolveInfo local = new ResolveInfo();
    private MockedStatic<BlackBoxCore> core;
    private MockedStatic<BActivityThread> thread;
    private int hostBinds;
    private int proxyBinds;
    private int hostResolutions;

    @Before public void setUp() {
        core = mockStatic(BlackBoxCore.class);
        thread = mockStatic(BActivityThread.class);
        BlackBoxCore box = mock(BlackBoxCore.class);
        core.when(BlackBoxCore::get).thenReturn(box);
        when(box.isBlackProcess()).thenReturn(true);
        core.when(BlackBoxCore::getBPackageManager).thenReturn(packages);
        core.when(BlackBoxCore::getBActivityManager).thenReturn(activities);
        core.when(BlackBoxCore::getHostPkg).thenReturn(HOST);
        core.when(BlackBoxCore::getUserId).thenReturn(1);
        thread.when(BActivityThread::getUserId).thenReturn(1);
        thread.when(BActivityThread::getAppPackageName).thenReturn("org.litespace.probe.client");
        when(request.getPackage()).thenReturn(SERVICE);
        when(request.getAction()).thenReturn("org.litespace.probe.ECHO");
        when(request.getIntExtra("_B_|_UserId", -1)).thenReturn(-1);
        local.serviceInfo = new ServiceInfo();
        local.serviceInfo.packageName = SERVICE;
        local.serviceInfo.name = SERVICE + ".EchoService";
        local.serviceInfo.enabled = true;
        local.serviceInfo.exported = true;
        ComponentName proxy = component(HOST, ProxyManifest.getProxyService(3));
        when(stub.getComponent()).thenReturn(proxy);
        when(stub.getIntExtra(eq("_B_|_user_id_"), anyInt())).thenReturn(1);
        when(stub.getParcelableExtra("_B_|_service_info_")).thenReturn(local.serviceInfo);
        when(activities.bindService(request, null, null, 1)).thenReturn(stub);
    }

    @After public void close() {
        thread.close();
        core.close();
    }

    private static ComponentName component(String pkg, String name) {
        ComponentName component = mock(ComponentName.class);
        when(component.getPackageName()).thenReturn(pkg);
        when(component.getClassName()).thenReturn(name);
        return component;
    }

    // The simulated host has the same service. Only its internal proxy is permitted.
    public int bindService(Object caller, Object token, Intent intent, String type,
                           Object connection, long flags, String pkg, int user) {
        if (intent == stub) proxyBinds++;
        else hostBinds++;
        return 1;
    }

    // Android 16 ContextImpl uses this entry point for ordinary service bindings too.
    public int bindServiceInstance(Object caller, IBinder token, Intent intent, String type,
                                   IServiceConnection connection, long flags, String instance,
                                   String pkg, int user) {
        assertNull(instance);
        assertEquals(HOST, pkg);
        assertEquals(1L, flags);
        return bindService(caller, token, intent, type, connection, flags, pkg, user);
    }

    @Test public void t7InstanceBindingWithAction() throws Throwable {
        checkInstanceBinding();
    }

    @Test public void t7InstanceBindingWithComponent() throws Throwable {
        ComponentName target = component(SERVICE, local.serviceInfo.name);
        when(request.getComponent()).thenReturn(target);
        when(request.getPackage()).thenReturn(null);
        checkInstanceBinding();
    }

    private void checkInstanceBinding() throws Throwable {
        IServiceConnection client = mock(IServiceConnection.class);
        IBinder token = mock(IBinder.class);
        when(client.asBinder()).thenReturn(token);
        Method method = getClass().getMethod("bindServiceInstance", Object.class, IBinder.class,
                Intent.class, String.class, IServiceConnection.class, long.class,
                String.class, String.class, int.class);
        Object[] args = {null, null, request, null, client, 1L, null, "client", 0};
        IActivityManagerProxy.bindServiceInstance entry = new IActivityManagerProxy.bindServiceInstance();
        assertTrue(entry.isEnable());
        assertEquals(0, entry.hook(this, method, args.clone()));
        assertEquals(0, hostBinds);
        assertEquals(0, proxyBinds);
        assertNull(ServiceConnectionDelegate.getDelegate(token));

        when(packages.resolveService(request, 0, null, 1)).thenReturn(local);
        when(activities.bindService(request, token, null, 1)).thenReturn(stub);
        assertEquals(1, entry.hook(this, method, args));
        assertEquals(0, hostBinds);
        assertEquals(1, proxyBinds);
        assertTrue(args[4] instanceof ServiceConnectionDelegate);
        Object[] unbind = {client};
        new IActivityManagerProxy.UnbindService().hook(this,
                getClass().getMethod("unbindService", IServiceConnection.class), unbind);
        assertSame(args[4], unbind[0]);
        verify(activities).unbindService(token, 1);
        assertNull(ServiceConnectionDelegate.getDelegate(token));
    }

    public ResolveInfo resolveService(Intent intent, String type, long flags, int user) {
        hostResolutions++;
        return new ResolveInfo();
    }

    private Object bind() throws Throwable {
        Method method = getClass().getMethod("bindService", Object.class, Object.class, Intent.class,
                String.class, Object.class, long.class, String.class, int.class);
        return IActivityManagerProxy.BindServiceCommon(this, method,
                new Object[]{null, null, request, null, null, 1L, "client", 0}, 6);
    }

    private File routeFile() {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        Context context = mock(Context.class);
        when(context.getCacheDir()).thenReturn(cache.getRoot());
        core.when(BlackBoxCore::getContext).thenReturn(context);
        return new File(cache.getRoot(), "litespace-routes.txt");
    }

    @Test public void guestInjectionDisablesProcessLocalPackageInfoCache() {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        try (var activity = mockStatic(BRActivityThread.class, RETURNS_DEEP_STUBS);
             var context = mockStatic(BRContextImpl.class);
             var pm = mockStatic(BRPackageManager.class, RETURNS_DEEP_STUBS)) {
            context.when(() -> BRContextImpl.get(any())).thenReturn(mock(ContextImplContext.class));
            IPackageManagerProxy proxy = mock(IPackageManagerProxy.class);
            doCallRealMethod().when(proxy).inject(any(), any());
            proxy.inject(null, new Object());
            verify(BRPackageManager.get()).disablePackageInfoCache();
        }
    }

    @Test public void clientSeesPackageBeforeAndAfterInstallAndRemoval() throws Throwable {
        File file = routeFile();
        assertTrue(file.createNewFile());
        PackageInfo installed = new PackageInfo();
        installed.packageName = SERVICE;
        when(packages.getPackageInfo(SERVICE, 0, 1)).thenReturn(null, installed, null);
        IPackageManagerProxy.GetPackageInfo query = new IPackageManagerProxy.GetPackageInfo();
        Object[] args = {SERVICE, 0L, 0};
        assertNull(query.hook(this, null, args));
        assertSame(installed, query.hook(this, null, args));
        assertNull(query.hook(this, null, args));
        assertEquals(java.util.List.of(
                "stage=package space=1 result=missing",
                "stage=package space=1 result=local",
                "stage=package space=1 result=missing"
        ), Files.readAllLines(file.toPath()));
    }

    @Test public void unrelatedLookupsDoNotCountAsClientEchoResolutions() throws Throwable {
        File file = routeFile();
        assertTrue(file.createNewFile());
        when(request.getAction()).thenReturn("another.action");
        missingServiceCannotResolveOnHost();
        when(request.getAction()).thenReturn("org.litespace.probe.ECHO");
        thread.when(BActivityThread::getAppPackageName).thenReturn(SERVICE);
        missingServiceCannotResolveOnHost();
        new IPackageManagerProxy.GetPackageInfo().hook(this, null, new Object[]{SERVICE, 0L, 0});
        assertEquals(0, file.length());
    }

    @Test public void missingProbeRecordsBothRoutesWithoutLogcat() throws Throwable {
        File file = routeFile();
        assertTrue(file.createNewFile());
        missingServiceCannotResolveOnHost();
        t7MissingServiceDoesNotBindHost();
        ComponentName target = component(SERVICE, local.serviceInfo.name);
        when(request.getComponent()).thenReturn(target);
        when(request.getPackage()).thenReturn(null);
        missingServiceCannotResolveOnHost();
        t7MissingServiceDoesNotBindHost();
        assertEquals(java.util.List.of(
                "stage=resolve space=1 mode=action result=missing",
                "stage=bind space=1 mode=action target=none result=unavailable ms=0",
                "stage=resolve space=1 mode=explicit result=missing",
                "stage=bind space=1 mode=explicit target=none result=unavailable ms=0"
        ), Files.readAllLines(file.toPath()));
    }

    @Test public void recordingRequiresAnActiveRoundAndOnlyTracksTheProbe() throws Throwable {
        File file = routeFile();
        t7MissingServiceDoesNotBindHost();
        assertFalse(file.exists());
        assertTrue(file.createNewFile());
        missingGoogleServicesAreNotForwarded();
        assertEquals(0, file.length());
    }

    @Test public void optInGoogleRoundRecordsOnlySpaceAndOutcome() throws Throwable {
        File probe = routeFile();
        File file = new File(cache.getRoot(), "litespace-components.txt");
        t7MissingServiceDoesNotBindHost();
        assertFalse(file.exists());
        assertTrue(file.createNewFile());
        when(request.getPackage()).thenReturn("org.example.unrelated");
        t7MissingServiceDoesNotBindHost();
        missingGoogleServicesAreNotForwarded();
        assertEquals(java.util.List.of(
                "stage=bind space=1 component=store result=unavailable",
                "stage=bind space=1 component=services result=unavailable",
                "stage=bind space=1 component=framework result=unavailable"
        ), Files.readAllLines(file.toPath()));
        assertFalse(probe.exists());
    }

    @Test public void applicationFailureRecordsOnlyTheSystemErrorCategory() throws Exception {
        routeFile();
        File file = new File(cache.getRoot(), "litespace-components.txt");
        Exception wrapped = new RuntimeException("caller", new java.io.FileNotFoundException("private path"));
        ProbeRoutes.applicationFailure("com.google.android.gms", 0, wrapped);
        assertFalse(file.exists());
        assertTrue(file.createNewFile());
        ProbeRoutes.applicationFailure("org.example.other", 0, wrapped);
        ProbeRoutes.applicationFailure("com.google.android.gms", 0, wrapped);
        ProbeRoutes.applicationFailure("com.android.vending", 1, new Exception("private") {});
        assertEquals(java.util.List.of(
                "stage=application space=0 component=services result=FileNotFoundException",
                "stage=application space=1 component=store result=other"
        ), Files.readAllLines(file.toPath()));
    }

    @Test public void missingNameOnlyIdentifiesKnownPackagesAndFrameworkLookups() throws Exception {
        routeFile();
        File file = cache.newFile("litespace-components.txt");
        android.content.pm.PackageManager.NameNotFoundException missing =
                mock(android.content.pm.PackageManager.NameNotFoundException.class);
        when(missing.getMessage()).thenReturn("com.google.android.gms", "org.example.private",
                "Application package com.google.android.gsf not found");
        when(missing.getStackTrace()).thenReturn(new StackTraceElement[]{
                new StackTraceElement("android.app.ApplicationPackageManager", "getPackageInfoAsUser", null, 0)
        }, new StackTraceElement[]{
                new StackTraceElement("org.example.private", "sensitive", null, 0)
        }, new StackTraceElement[]{
                new StackTraceElement("android.app.ContextImpl", "createPackageContextAsUser", null, 0)
        });
        ProbeRoutes.applicationFailure("com.google.android.gms", 0, missing);
        ProbeRoutes.applicationFailure("com.google.android.gms", 0, missing);
        ProbeRoutes.applicationFailure("com.google.android.gms", 0, missing);
        assertEquals(java.util.List.of(
                "stage=application space=0 component=services result=missing_services_getPackageInfoAsUser",
                "stage=application space=0 component=services result=missing_other_unknown",
                "stage=application space=0 component=services result=missing_framework_createPackageContextAsUser"
        ), Files.readAllLines(file.toPath()));
    }

    @Test public void capturesRejectedDispatchAsWellAsSubmittedBinding() throws Throwable {
        File file = routeFile();
        assertTrue(file.createNewFile());
        t7LocalServiceBindsOnlyProxy();
        dispatchRejectsRecycledProxyInAnotherSpace();
        assertEquals(java.util.List.of(
                "stage=bind space=1 mode=action target=proxy result=submitted ms=0",
                "stage=dispatch space=0 result=rejected"
        ), Files.readAllLines(file.toPath()));
    }

    @Test public void matchedStoreProcessCanStillFailToCreateService() throws Exception {
        routeFile();
        File file = cache.newFile("litespace-components.txt");
        AppConfig process = new AppConfig();
        process.packageName = "com.android.vending";
        process.userId = 1;
        thread.when(BActivityThread::getAppConfig).thenReturn(process);
        local.serviceInfo.packageName = process.packageName;
        when(stub.getParcelableExtra("_B_|_target_")).thenReturn(request);
        BActivityThread current = mock(BActivityThread.class);
        core.when(BlackBoxCore::currentActivityThread).thenReturn(current);
        assertNull(AppServiceDispatcher.get().onBind(stub));
        verify(current).createService(local.serviceInfo, null);
        assertEquals(java.util.List.of(
                "stage=dispatch space=1 component=store result=matched",
                "stage=binder space=1 component=store result=create_failed"
        ), Files.readAllLines(file.toPath()));
    }

    public interface Android16Connection extends IServiceConnection {
        void connected(ComponentName name, IBinder service, android.app.IBinderSession session, boolean dead);
    }

    @Test public void failedCallbackIsNotLoggedAsConnectedOrRetried() throws Exception {
        routeFile();
        File file = new File(cache.getRoot(), "litespace-components.txt");
        assertTrue(file.createNewFile());
        Android16Connection client = mock(Android16Connection.class);
        IBinder token = mock(IBinder.class);
        IBinder binder = mock(IBinder.class);
        when(client.asBinder()).thenReturn(token);
        ComponentName store = component("com.android.vending", "test.LocalService");
        when(request.getComponent()).thenReturn(store);
        ServiceConnectionDelegate proxy = (ServiceConnectionDelegate) ServiceConnectionDelegate.createProxy(client, request);
        try (var sdk = mockStatic(BuildCompat.class); var bridge = mockStatic(BRIServiceConnectionO.class)) {
            sdk.when(BuildCompat::isOreo).thenReturn(true);
            IServiceConnectionOContext throwing = mock(IServiceConnectionOContext.class);
            bridge.when(() -> BRIServiceConnectionO.get(client)).thenReturn(mock(IServiceConnectionOContext.class));
            bridge.when(() -> BRIServiceConnectionO.getWithException(client)).thenReturn(throwing);
            RemoteException remote = new RemoteException();
            doThrow(new UndeclaredThrowableException(new Exception(remote)))
                    .when(throwing).connected(store, binder, false);
            assertSame(remote, assertThrows(RemoteException.class, () -> proxy.connected(null, binder, false)));

            IllegalStateException rejected = new IllegalStateException("receiver rejected connection");
            doThrow(rejected).when(client).connected(store, binder, null, false);
            assertSame(rejected, assertThrows(IllegalStateException.class,
                    () -> proxy.connected(null, binder, null, false)));
            verify(throwing).connected(store, binder, false);
            verify(client).connected(store, binder, null, false);
            assertEquals(java.util.List.of(
                    "stage=callback space=1 component=store result=failed",
                    "stage=callback space=1 component=store result=failed"
            ), Files.readAllLines(file.toPath()));
        } finally {
            ServiceConnectionDelegate.removeDelegate(token);
        }
    }

    @Test public void callbacksRecordOnlyOutcomeAfterForwarding() throws Exception {
        routeFile();
        File file = new File(cache.getRoot(), "litespace-components.txt");
        Android16Connection client = mock(Android16Connection.class);
        IBinder token = mock(IBinder.class);
        IBinder binder = mock(IBinder.class);
        when(client.asBinder()).thenReturn(token);
        ComponentName store = component("com.android.vending", "test.LocalService");
        when(request.getComponent()).thenReturn(store);
        ServiceConnectionDelegate proxy = (ServiceConnectionDelegate) ServiceConnectionDelegate.createProxy(client, request);
        try {
            proxy.connected(null, binder, null, false);
            assertFalse(file.exists());
            assertTrue(file.createNewFile());
            proxy.connected(null, binder, null, false);
            proxy.connected(null, null, null, false);
            proxy.connected(null, null, true);
            verify(client, times(2)).connected(store, binder, null, false);
            verify(client).connected(store, null, null, false);
            assertEquals(java.util.List.of(
                    "stage=callback space=1 component=store result=binder",
                    "stage=callback space=1 component=store result=empty",
                    "stage=callback space=1 component=store result=dead"
            ), Files.readAllLines(file.toPath()));
        } finally {
            ServiceConnectionDelegate.removeDelegate(token);
        }
    }

    @Test public void t7MissingServiceDoesNotBindHost() throws Throwable {
        Object result = bind();
        assertEquals(0, hostBinds);
        assertEquals(0, proxyBinds);
        assertEquals(0, result);
    }

    @Test public void t7LocalServiceBindsOnlyProxy() throws Throwable {
        when(packages.resolveService(request, 0, null, 1)).thenReturn(local);
        assertEquals(1, bind());
        assertEquals(1, proxyBinds);
        assertEquals(0, hostBinds);
    }

    @Test public void explicitComponentCannotSelectAnotherSpace() throws Throwable {
        ComponentName target = component(SERVICE, local.serviceInfo.name);
        when(request.getComponent()).thenReturn(target);
        when(request.getPackage()).thenReturn(null);
        when(request.getIntExtra("_B_|_UserId", -1)).thenReturn(0);
        when(packages.resolveService(request, 0, null, 0)).thenReturn(local);
        assertEquals(0, bind());
        verify(packages).resolveService(request, 0, null, 1);
        verifyNoInteractions(activities);
        assertEquals(0, hostBinds);
    }

    @Test public void failedProxyCreationCannotBindOriginalIntent() throws Throwable {
        when(packages.resolveService(request, 0, null, 1)).thenReturn(local);
        when(activities.bindService(request, null, null, 1)).thenReturn(request).thenReturn(null);
        assertEquals(0, bind());
        assertEquals(0, bind());
        assertEquals(0, hostBinds);
    }

    @Test public void proxyMustBelongToCallerSpace() throws Throwable {
        when(packages.resolveService(request, 0, null, 1)).thenReturn(local);
        when(stub.getIntExtra(eq("_B_|_user_id_"), anyInt())).thenReturn(0);
        assertEquals(0, bind());
        assertEquals(0, proxyBinds);
    }

    @Test public void resolutionErrorDoesNotRetryThroughHost() throws Throwable {
        when(packages.resolveService(request, 0, null, 1)).thenThrow(new IllegalStateException());
        assertEquals(0, bind());
        assertEquals(0, hostBinds);
    }

    @Test public void missingServiceCannotResolveOnHost() throws Throwable {
        Method method = getClass().getMethod("resolveService", Intent.class, String.class, long.class, int.class);
        Object result = new IPackageManagerProxy.ResolveService().hook(this, method, new Object[]{request, null, 0L, 0});
        assertEquals(0, hostResolutions);
        assertNull(result);
    }

    @Test public void systemWebViewCanUsePlatform() throws Throwable {
        when(request.getPackage()).thenReturn("com.google.android.webview");
        assertEquals(1, bind());
        assertEquals(1, hostBinds);
        assertEquals(0, proxyBinds);
    }

    @Test public void t7ExplicitLocalServiceBindsOnlyProxy() throws Throwable {
        ComponentName target = component(SERVICE, local.serviceInfo.name);
        when(request.getPackage()).thenReturn(null);
        when(request.getComponent()).thenReturn(target);
        t7LocalServiceBindsOnlyProxy();
    }

    @Test public void t7ExplicitMissingServiceDoesNotBindHost() throws Throwable {
        ComponentName target = component(SERVICE, local.serviceInfo.name);
        when(request.getPackage()).thenReturn(null);
        when(request.getComponent()).thenReturn(target);
        t7MissingServiceDoesNotBindHost();
    }

    @Test public void missingGoogleServicesAreNotForwarded() throws Throwable {
        for (String pkg : new String[]{"com.android.vending", "com.google.android.gms", "com.google.android.gsf"}) {
            when(request.getPackage()).thenReturn(pkg);
            t7MissingServiceDoesNotBindHost();
        }
    }

    @Test public void cannotBindNonExportedServiceFromAnotherApp() throws Throwable {
        local.serviceInfo.exported = false;
        when(packages.resolveService(request, 0, null, 1)).thenReturn(local);
        assertEquals(0, bind());
        verifyNoInteractions(activities);
    }

    @Test public void missingStartServiceDoesNotGoToHost() throws Throwable {
        Method method = getClass().getMethod("startService", Object.class, Intent.class, String.class);
        Object result = new IActivityManagerProxy.StartService().hook(this, method, new Object[]{null, request, null});
        assertNull(result);
    }

    public ComponentName startService(Object caller, Intent intent, String type) {
        throw new AssertionError("unexpected host start");
    }

    @Test public void nullBindingHasNoBinderToWatch() {
        ServiceRecord record = new ServiceRecord();
        record.addBinder(request, null);
        assertNull(record.getBinder(request));
    }

    @Test public void unbindReleasesOriginalConnection() throws Throwable {
        IServiceConnection connection = mock(IServiceConnection.class);
        IBinder token = mock(IBinder.class);
        when(connection.asBinder()).thenReturn(token);
        IServiceConnection proxy = ServiceConnectionDelegate.createProxy(connection, request);
        Method method = getClass().getMethod("unbindService", IServiceConnection.class);
        Object[] args = {connection};
        new IActivityManagerProxy.UnbindService().hook(this, method, args);
        assertSame(proxy, args[0]);
        verify(activities).unbindService(token, 1);
        assertNull(ServiceConnectionDelegate.getDelegate(token));
    }

    public boolean unbindService(IServiceConnection proxy) {
        return true;
    }

    @Test public void dispatchRejectsRecycledProxyInAnotherSpace() {
        AppConfig process = new AppConfig();
        process.packageName = SERVICE;
        process.userId = 0;
        thread.when(BActivityThread::getAppConfig).thenReturn(process);
        when(stub.getParcelableExtra("_B_|_target_")).thenReturn(request);
        assertNull(AppServiceDispatcher.get().onBind(stub));
        core.verify(BlackBoxCore::currentActivityThread, never());
    }

    @Test public void wrongComponentInStubIsNotSubmitted() throws Throwable {
        when(packages.resolveService(request, 0, null, 1)).thenReturn(local);
        ServiceInfo other = new ServiceInfo();
        other.packageName = SERVICE;
        other.name = "another.Service";
        when(stub.getParcelableExtra("_B_|_service_info_")).thenReturn(other);
        assertEquals(0, bind());
        assertEquals(0, proxyBinds);
    }

    @Test public void queryServicesReturnsOnlyLocalResults() throws Throwable {
        Method method = getClass().getMethod("resolveService", Intent.class, String.class, long.class, int.class);
        IPackageManagerProxy.QueryIntentServices query = new IPackageManagerProxy.QueryIntentServices();
        Object[] args = {request, null, 0L, 0};
        assertEquals(java.util.Collections.emptyList(), query.hook(this, method, args));
        when(packages.queryIntentServices(request, 0, 1)).thenReturn(java.util.Collections.singletonList(local));
        assertEquals(java.util.Collections.singletonList(local), query.hook(this, method, args));
        assertEquals(0, hostResolutions);
    }
}
