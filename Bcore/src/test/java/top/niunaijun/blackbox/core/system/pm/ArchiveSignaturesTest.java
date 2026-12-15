package top.niunaijun.blackbox.core.system.pm;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;

import org.junit.Test;
import org.mockito.MockedStatic;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.utils.compat.BuildCompat;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ArchiveSignaturesTest {
    @Test public void readsOnlyMatchingArchiveNeverSameNamedHostPackage() throws Exception {
        try (MockedStatic<BlackBoxCore> core = mockStatic(BlackBoxCore.class);
             MockedStatic<BuildCompat> api = mockStatic(BuildCompat.class)) {
            PackageManager pm = mock(PackageManager.class);
            core.when(BlackBoxCore::getPackageManager).thenReturn(pm);
            api.when(BuildCompat::isPie).thenReturn(true);
            PackageInfo local = new PackageInfo();
            local.packageName = "com.android.vending";
            local.versionCode = 7;
            PackageInfo archive = new PackageInfo();
            archive.signatures = new Signature[]{mock(Signature.class)};
            archive.signingInfo = mock(SigningInfo.class);
            int flags = PackageManager.GET_SIGNATURES | PackageManager.GET_SIGNING_CERTIFICATES;
            String apk = "/space/base.apk";
            when(pm.getPackageArchiveInfo(apk, flags)).thenReturn(archive);
            PackageManagerCompat.readArchiveSignatures(local, apk, flags);
            assertNull(local.signatures);
            archive.packageName = local.packageName;
            PackageManagerCompat.readArchiveSignatures(local, apk, flags);
            assertNull(local.signingInfo);
            archive.versionCode = 7;
            PackageManagerCompat.readArchiveSignatures(local, apk, flags | PackageManager.GET_SERVICES);
            assertSame(archive.signatures, local.signatures);
            assertSame(archive.signingInfo, local.signingInfo);
            verify(pm, never()).getPackageInfo(anyString(), anyInt());
        }
    }
}
