package top.niunaijun.blackbox.core.system.pm;

import android.content.pm.PackageParser;
import android.content.pm.Signature;
import android.content.res.AssetManager;
import android.content.res.XmlResourceParser;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;
import org.mockito.MockedStatic;

import black.android.content.pm.BRPackageParserPie;
import black.android.content.pm.PackageParserPieStatic;
import black.android.content.res.AssetManagerContext;
import black.android.content.res.AssetManagerStatic;
import black.android.content.res.BRAssetManager;
import top.niunaijun.blackbox.BuildConfig;
import top.niunaijun.blackbox.utils.compat.BuildCompat;
import top.niunaijun.blackbox.utils.compat.PackageParserCompat;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;
import static org.mockito.Mockito.*;

public class InstallVerificationTest {
    @Test public void verifiesCertificatesOnAllParsedApks() throws Throwable {
        assumeTrue(BuildConfig.LITESPACE);
        try (MockedStatic<BuildCompat> api = mockStatic(BuildCompat.class);
             MockedStatic<BRPackageParserPie> parser = mockStatic(BRPackageParserPie.class)) {
            api.when(BuildCompat::isPie).thenReturn(true);
            PackageParserPieStatic android = mock(PackageParserPieStatic.class);
            parser.when(BRPackageParserPie::getWithException).thenReturn(android);
            PackageParser.Package cluster = mock(PackageParser.Package.class);
            PackageParserCompat.collectCertificates(null, cluster, 0);
            verify(android).collectCertificates(cluster, false);
        }
    }

    @Test public void updateRequiresAllCurrentSigners() {
        Signature a = mock(Signature.class);
        Signature b = mock(Signature.class);
        assertTrue(InstallVerification.sameSigners(new Signature[]{a}, new Signature[]{a}));
        assertTrue(InstallVerification.sameSigners(new Signature[]{a, b}, new Signature[]{b, a}));
        assertFalse(InstallVerification.sameSigners(new Signature[]{a}, new Signature[]{b}));
        assertFalse(InstallVerification.sameSigners(new Signature[]{a, b}, new Signature[]{a}));
        assertFalse(InstallVerification.sameSigners(new Signature[]{a, b}, new Signature[]{a, a}));
        assertFalse(InstallVerification.sameSigners(new Signature[0], new Signature[0]));
        assertFalse(InstallVerification.sameSigners(null, new Signature[]{a}));
        assertFalse(InstallVerification.sameSigners(new Signature[]{a}, null));
    }

    @Test public void baseAloneCannotSatisfyMandatorySplits() throws Exception {
        assertFalse(InstallVerification.hasRequiredSplits(new File("base.apk"), null, true));
        assertFalse(InstallVerification.hasRequiredSplits(new File("base.apk"),
                Collections.emptyList(), true));
    }

    @Test public void localeDoesNotReplaceMissingNativeCode() throws Exception {
        File base = new File("base-master.apk");
        File abi = new File("base-arm64_v8a.apk");
        File zh = new File("base-zh.apk");
        try (MockedStatic<BRAssetManager> br = mockStatic(BRAssetManager.class)) {
            AssetManagerStatic factory = mock(AssetManagerStatic.class);
            br.when(BRAssetManager::getWithException).thenReturn(factory);
            AssetManager assets = mock(AssetManager.class);
            when(factory._new()).thenReturn(assets);
            AssetManagerContext loader = mock(AssetManagerContext.class);
            br.when(() -> BRAssetManager.getWithException(assets)).thenReturn(loader);
            when(loader.addAssetPath(base.getAbsolutePath())).thenReturn(1);
            when(loader.addAssetPath(abi.getAbsolutePath())).thenReturn(2);
            when(loader.addAssetPath(zh.getAbsolutePath())).thenReturn(3);
            XmlResourceParser root = manifest("base__abi", "");
            when(assets.openXmlResourceParser(1, "AndroidManifest.xml")).thenReturn(root);
            XmlResourceParser nativeCode = manifest(null, "base__abi");
            when(assets.openXmlResourceParser(2, "AndroidManifest.xml")).thenReturn(nativeCode);
            XmlResourceParser locale = manifest(null, "");
            when(assets.openXmlResourceParser(3, "AndroidManifest.xml")).thenReturn(locale);
            assertFalse(InstallVerification.hasRequiredSplits(base, Collections.singletonList(zh), true));
            assertTrue(InstallVerification.hasRequiredSplits(base, Arrays.asList(abi, zh), true));
            assertFalse(InstallVerification.hasRequiredSplits(base, null, false));
        }
    }

    private static XmlResourceParser manifest(String required, String provided) throws Exception {
        XmlResourceParser xml = mock(XmlResourceParser.class);
        when(xml.next()).thenReturn(XmlResourceParser.START_DOCUMENT, XmlResourceParser.START_TAG);
        when(xml.getName()).thenReturn("manifest");
        String android = "http://schemas.android.com/apk/res/android";
        when(xml.getAttributeValue(android, "requiredSplitTypes")).thenReturn(required);
        when(xml.getAttributeValue(android, "splitTypes")).thenReturn(provided);
        return xml;
    }
}
