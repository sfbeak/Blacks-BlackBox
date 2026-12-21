package top.niunaijun.blackbox.core.system.accounts;

import android.accounts.AccountManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;
import android.os.Parcel;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.xmlpull.v1.XmlPullParser;

import java.util.List;

import black.com.android.internal.BRRstyleable;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.system.pm.BPackageManagerService;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.*;

public class AuthenticatorSpaceTest {
    @Rule public final TemporaryFolder storage = new TemporaryFolder();

    @Test public void authenticatorOnlyAppearsWhereInstalled() throws Exception {
        try (var core = mockStatic(BlackBoxCore.class)) {
            Context context = mock(Context.class);
            when(context.getCacheDir()).thenReturn(storage.newFolder());
            core.when(BlackBoxCore::getContext).thenReturn(context);
            try (var parcels = mockStatic(Parcel.class, RETURNS_MOCKS);
                 var pm = mockStatic(BPackageManagerService.class);
                 var attrs = mockStatic(BRRstyleable.class, RETURNS_DEEP_STUBS);
                 var parser = mockConstruction(RegisteredServicesParser.class, (reader, ignored) -> {
                     XmlResourceParser xml = mock(XmlResourceParser.class);
                     when(xml.next()).thenReturn(XmlPullParser.START_TAG);
                     when(xml.getName()).thenReturn(AccountManager.AUTHENTICATOR_ATTRIBUTES_NAME);
                     Resources res = mock(Resources.class);
                     TypedArray data = mock(TypedArray.class);
                     when(data.getString(anyInt())).thenReturn("example.account");
                     when(res.obtainAttributes(any(), any())).thenReturn(data);
                     when(reader.getParser(any(), any(), any())).thenReturn(xml);
                     when(reader.getResources(any(), any())).thenReturn(res);
                 })) {
                BPackageManagerService packages = mock(BPackageManagerService.class);
                pm.when(BPackageManagerService::get).thenReturn(packages);
                ResolveInfo provider = new ResolveInfo();
                provider.serviceInfo = new ServiceInfo();
                provider.serviceInfo.packageName = "org.example.auth";
                when(packages.queryIntentServices(any(), eq(PackageManager.GET_META_DATA), anyInt()))
                        .thenAnswer(call -> (int) call.getArgument(2) == 1 ? List.of() : List.of(provider));
                BAccountManagerService service = new BAccountManagerService();
                service.systemReady();
                assertEquals(1, service.getAuthenticatorTypes(0).length);
                assertEquals(0, service.getAuthenticatorTypes(1).length);
                assertEquals(0, service.getAuthenticatorTypes(-1).length);
                when(packages.queryIntentServices(any(), eq(PackageManager.GET_META_DATA), eq(0)))
                        .thenReturn(List.of());
                assertEquals(0, service.getAuthenticatorTypes(0).length);
                verify(packages, never()).queryIntentServices(any(), anyInt(), eq(-1));
            }
        }
    }
}
