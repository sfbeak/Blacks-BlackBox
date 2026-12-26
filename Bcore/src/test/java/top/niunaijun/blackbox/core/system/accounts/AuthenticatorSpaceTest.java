package top.niunaijun.blackbox.core.system.accounts;

import android.Manifest;
import android.accounts.Account;
import android.accounts.AccountManager;
import android.accounts.AuthenticatorDescription;
import android.accounts.IAccountManagerResponse;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import android.widget.Toast;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.xmlpull.v1.XmlPullParser;

import java.util.List;

import black.com.android.internal.BRRstyleable;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.BuildConfig;
import top.niunaijun.blackbox.core.system.BProcessManagerService;
import top.niunaijun.blackbox.core.system.ProcessRecord;
import top.niunaijun.blackbox.core.system.pm.BPackageManagerService;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.*;

public class AuthenticatorSpaceTest {
    @Rule public final TemporaryFolder storage = new TemporaryFolder();

    @Test public void authenticatorOnlyAppearsWhereInstalled() throws Exception {
        withAuthenticator((service, packages) -> {
            assertEquals(1, service.getAuthenticatorTypes(0).length);
            assertEquals(0, service.getAuthenticatorTypes(1).length);
            assertEquals(0, service.getAuthenticatorTypes(-1).length);
            when(packages.queryIntentServices(any(), eq(PackageManager.GET_META_DATA), eq(0)))
                    .thenReturn(List.of());
            assertEquals(0, service.getAuthenticatorTypes(0).length);
            verify(packages, never()).queryIntentServices(any(), anyInt(), eq(-1));
        });
    }

    @Test public void conflictingProvidersCannotClaimTheSameAccountType() throws Exception {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        withAuthenticator((service, packages) -> {
            ResolveInfo first = packages.queryIntentServices(null, PackageManager.GET_META_DATA, 0).get(0);
            ResolveInfo second = new ResolveInfo();
            second.serviceInfo = new ServiceInfo();
            second.serviceInfo.packageName = "org.example.other";
            when(packages.queryIntentServices(any(), eq(PackageManager.GET_META_DATA), eq(0)))
                    .thenReturn(List.of(first, second))
                    .thenReturn(List.of(second, first, second))
                    .thenReturn(List.of(first));
            assertEquals(0, service.getAuthenticatorTypes(0).length);
            assertEquals(0, service.getAuthenticatorTypes(0).length);
            assertEquals(1, service.getAuthenticatorTypes(0).length);
        });
    }

    @Test public void onlySameSpaceAuthenticatorCanManagePrivateFields() throws Exception {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        withAuthenticator((service, packages) -> {
            Account account = mock(Account.class);
            Account.class.getField("type").set(account, "example.account");
            BAccount saved = service.getUserAccounts(0).addAccount(account);
            saved.password = "test-only";
            saved.accountUserData.put("field", "sample");
            saved.authTokens.put("scope", "dummy");
            try (var processes = mockStatic(BProcessManagerService.class)) {
                BProcessManagerService manager = mock(BProcessManagerService.class);
                processes.when(BProcessManagerService::get).thenReturn(manager);
                ProcessRecord caller = new ProcessRecord(new ApplicationInfo(), "test");
                caller.uid = Binder.getCallingUid();
                caller.info.packageName = "org.example.other";
                when(manager.findProcessByPid(Binder.getCallingPid())).thenReturn(caller);
                assertThrows(SecurityException.class, () -> service.getPassword(account, 0));
                assertThrows(SecurityException.class, () -> service.getUserData(account, "field", 0));
                assertThrows(SecurityException.class, () -> service.peekAuthToken(account, "scope", 0));
                assertThrows(SecurityException.class, () -> service.clearPassword(account, 0));
                assertThrows(SecurityException.class, () -> service.setUserData(account, "field", "", 0));
                assertThrows(SecurityException.class, () -> service.setAuthToken(account, "scope", "", 0));
                assertThrows(SecurityException.class, () -> service.removeAccountExplicitly(account, 0));
                assertThrows(SecurityException.class, () -> service.addAccountExplicitly(account, "", null, 0));
                caller.info.packageName = "org.example.auth";
                assertEquals("test-only", service.getPassword(account, 0));
                assertEquals("sample", service.getUserData(account, "field", 0));
                assertEquals("dummy", service.peekAuthToken(account, "scope", 0));
                caller.userId = 1;
                assertThrows(SecurityException.class, () -> service.getPassword(account, 0));
                assertThrows(SecurityException.class, () -> service.getPassword(account, 1));
                caller.userId = 0;
                caller.uid++;
                assertThrows(SecurityException.class, () -> service.getPassword(account, 0));
                when(manager.findProcessByPid(anyInt())).thenReturn(null);
                assertThrows(SecurityException.class, () -> service.getPassword(account, 0));
            }
        });
    }

    @Test public void accountCopyCannotSelectAContainerSpaceOrRequestCredentials() throws Exception {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        withAuthenticator((service, packages) -> {
            BAccountManagerService accounts = spy(service);
            IAccountManagerResponse response = mock(IAccountManagerResponse.class);
            when(response.asBinder()).thenReturn(mock(IBinder.class));
            Account account = mock(Account.class);
            Account.class.getField("type").set(account, "example.account");
            accounts.copyAccountToUser(response, account, 0, 1);
            accounts.copyAccountToUser(response, account, 1, 0);
            accounts.copyAccountToUser(response, account, 1, 1);
            accounts.copyAccountToUser(null, account, 0, 1);
            verify(accounts, never()).getUserAccounts(anyInt());
            verify(BlackBoxCore.getContext(), never()).bindService(any(), any(), anyInt());
            verify(response, times(3)).onError(eq(AccountManager.ERROR_CODE_UNSUPPORTED_OPERATION), anyString());
            verifyNoMoreInteractions(response);
        });
    }

    @Test public void customTokenRequiresTheOriginalCallerAndSpace() throws Exception {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        withAuthenticator((service, packages) -> {
            Account account = mock(Account.class);
            Account.class.getField("type").set(account, "example.account");
            service.saveCachedToken(service.getUserAccounts(0), account, "org.example.client",
                    "scope", "dummy", System.currentTimeMillis() + 60000);
            IAccountManagerResponse response = mock(IAccountManagerResponse.class);
            Bundle options = mock(Bundle.class);
            when(options.getString(AccountManager.KEY_ANDROID_PACKAGE_NAME)).thenReturn("org.example.client");
            try (var processes = mockStatic(BProcessManagerService.class)) {
                BProcessManagerService manager = mock(BProcessManagerService.class);
                processes.when(BProcessManagerService::get).thenReturn(manager);
                ProcessRecord caller = new ProcessRecord(new ApplicationInfo(), "test");
                caller.uid = Binder.getCallingUid();
                when(manager.findProcessByPid(Binder.getCallingPid())).thenReturn(caller);
                caller.info.packageName = "org.example.other";
                assertThrows(SecurityException.class, () ->
                        service.getAuthToken(response, account, "scope", false, false, options, 0));
                caller.info.packageName = "org.example.client";
                caller.userId = 1;
                assertThrows(SecurityException.class, () ->
                        service.getAuthToken(response, account, "scope", false, false, options, 0));
                verifyNoInteractions(response);
                caller.userId = 0;
                service.getAuthToken(response, account, "scope", false, false, options, 0);
                verify(response).onResult(any(Bundle.class));
                when(packages.queryIntentServices(any(), anyInt(), anyInt())).thenReturn(List.of());
                service.getAuthToken(response, account, "scope", false, false, options, 0);
                verify(response).onError(eq(AccountManager.ERROR_CODE_REMOTE_EXCEPTION), anyString());
                verifyNoMoreInteractions(response);
            }
        });
    }

    @Test public void deniedGoogleAccountAdditionCompletesWithoutBindingOrWaitingForAnIntent() throws Exception {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        withAuthenticator("com.google", "com.google.android.gms", (service, packages) -> {
            Context context = BlackBoxCore.getContext();
            PackageManager system = mock(PackageManager.class);
            when(BlackBoxCore.getPackageManager()).thenReturn(system);
            when(BlackBoxCore.getHostPkg()).thenReturn("org.litespace.host");
            when(system.checkPermission(Manifest.permission.ACCOUNT_MANAGER, "org.litespace.host"))
                    .thenReturn(PackageManager.PERMISSION_DENIED);
            when(context.bindService(any(), any(), anyInt())).thenReturn(true);
            IAccountManagerResponse response = mock(IAccountManagerResponse.class);
            when(response.asBinder()).thenReturn(mock(IBinder.class));
            service.addAccount(response, "com.google", null, null, true, null, 0);
            service.addAccountAsUser(response, "com.google", null, null, false, null, 0);
            verify(response, times(2)).onError(eq(AccountManager.ERROR_CODE_UNSUPPORTED_OPERATION),
                    contains("ACCOUNT_MANAGER"));
            verify(response, never()).onResult(any());
            verify(context, never()).bindService(any(), any(), anyInt());

            service.addAccount(response, "com.google", null, null, true, null, 1);
            verify(response).onError(eq(AccountManager.ERROR_CODE_REMOTE_EXCEPTION), eq("bind failure"));
            verify(context, never()).bindService(any(), any(), anyInt());
            when(system.checkPermission(Manifest.permission.ACCOUNT_MANAGER, "org.litespace.host"))
                    .thenReturn(PackageManager.PERMISSION_GRANTED);
            service.addAccount(response, "com.google", null, null, true, null, 0);
            verify(context).bindService(any(), any(), eq(Context.BIND_AUTO_CREATE));
        });
    }

    @Test public void deniedAccountAdditionShowsReasonWhenCallerHandlesTheLoginIntent() throws Exception {
        org.junit.Assume.assumeTrue(BuildConfig.LITESPACE);
        try (var handlers = mockConstruction(Handler.class, (handler, ignored) ->
                when(handler.post(any())).thenAnswer(call -> {
                    call.<Runnable>getArgument(0).run();
                    return true;
                }));
             var toasts = mockStatic(Toast.class)) {
            withAuthenticator("com.google", "com.google.android.gms", (service, packages) -> {
                PackageManager system = mock(PackageManager.class);
                when(BlackBoxCore.getPackageManager()).thenReturn(system);
                when(BlackBoxCore.getHostPkg()).thenReturn("org.litespace.host");
                when(system.checkPermission(Manifest.permission.ACCOUNT_MANAGER, "org.litespace.host"))
                        .thenReturn(PackageManager.PERMISSION_DENIED);
                Toast notice = mock(Toast.class);
                toasts.when(() -> Toast.makeText(any(), contains("系统签名权限"), eq(Toast.LENGTH_LONG)))
                        .thenReturn(notice);
                service.addAccount(mock(IAccountManagerResponse.class), "com.google", null, null, false, null, 0);
                verify(notice).show();
            });
        }
    }

    private interface Scenario {
        void run(BAccountManagerService service, BPackageManagerService packages) throws Exception;
    }

    private void withAuthenticator(Scenario scenario) throws Exception {
        withAuthenticator("example.account", "org.example.auth", scenario);
    }

    private void withAuthenticator(String type, String pkg, Scenario scenario) throws Exception {
        try (var core = mockStatic(BlackBoxCore.class)) {
            Context context = mock(Context.class);
            when(context.getCacheDir()).thenReturn(storage.newFolder());
            core.when(BlackBoxCore::getContext).thenReturn(context);
            try (var parcels = mockStatic(Parcel.class, RETURNS_MOCKS);
                 var pm = mockStatic(BPackageManagerService.class);
                 var attrs = mockStatic(BRRstyleable.class, RETURNS_DEEP_STUBS);
                 // The JVM Android stubs do not initialize the public final type fields.
                 var descriptions = mockConstruction(AuthenticatorDescription.class, (desc, init) -> {
                     AuthenticatorDescription.class.getField("type").set(desc, init.arguments().get(0));
                     AuthenticatorDescription.class.getField("customTokens").setBoolean(desc, true);
                 });
                 var parser = mockConstruction(RegisteredServicesParser.class, (reader, ignored) -> {
                     XmlResourceParser xml = mock(XmlResourceParser.class);
                     when(xml.next()).thenReturn(XmlPullParser.START_TAG);
                     when(xml.getName()).thenReturn(AccountManager.AUTHENTICATOR_ATTRIBUTES_NAME);
                     Resources res = mock(Resources.class);
                     TypedArray data = mock(TypedArray.class);
                     when(data.getString(anyInt())).thenReturn(type);
                     when(res.obtainAttributes(any(), any())).thenReturn(data);
                     when(reader.getParser(any(), any(), any())).thenReturn(xml);
                     when(reader.getResources(any(), any())).thenReturn(res);
                 })) {
                BPackageManagerService packages = mock(BPackageManagerService.class);
                pm.when(BPackageManagerService::get).thenReturn(packages);
                ResolveInfo provider = new ResolveInfo();
                provider.serviceInfo = new ServiceInfo();
                provider.serviceInfo.packageName = pkg;
                provider.serviceInfo.name = pkg + ".Authenticator";
                when(packages.queryIntentServices(any(), eq(PackageManager.GET_META_DATA), anyInt()))
                        .thenAnswer(call -> (int) call.getArgument(2) == 1 ? List.of() : List.of(provider));
                BAccountManagerService service = new BAccountManagerService();
                service.systemReady();
                scenario.run(service, packages);
            }
        }
    }
}
