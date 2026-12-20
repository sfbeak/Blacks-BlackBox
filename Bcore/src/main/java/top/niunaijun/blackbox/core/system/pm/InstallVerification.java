package top.niunaijun.blackbox.core.system.pm;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageParser;
import android.content.pm.Signature;
import android.content.res.AssetManager;
import android.content.res.XmlResourceParser;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import black.android.content.res.BRAssetManager;
import top.niunaijun.blackbox.utils.compat.BuildCompat;

final class InstallVerification {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";

    private InstallVerification() {}

    static boolean matchesInstalled(PackageManager pm, String oldPath, PackageParser.Package incoming) {
        boolean modern = BuildCompat.isPie();
        PackageInfo old = pm.getPackageArchiveInfo(oldPath, modern
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES);
        if (old == null || !incoming.packageName.equals(old.packageName)) return false;
        if (!modern) return sameSigners(old.signatures, incoming.mSignatures);
        return old.signingInfo != null && incoming.mSigningDetails != null
                && sameSigners(old.signingInfo.getApkContentsSigners(), incoming.mSigningDetails.signatures);
    }

    // A changed signer needs a separate, verified rotation policy before it can be accepted.
    static boolean sameSigners(Signature[] installed, Signature[] incoming) {
        if (installed == null || incoming == null || installed.length == 0
                || installed.length != incoming.length) return false;
        Set<Signature> expected = new HashSet<>(Arrays.asList(installed));
        if (expected.contains(null) || expected.size() != installed.length) return false;
        return expected.equals(new HashSet<>(Arrays.asList(incoming)));
    }

    static boolean hasRequiredSplits(File base, List<File> splits, boolean requiresSplit)
            throws IOException, XmlPullParserException {
        if (requiresSplit && (splits == null || splits.isEmpty())) return false;
        Set<String> required = new HashSet<>();
        Set<String> provided = new HashSet<>();
        readTypes(base, required, provided);
        if (splits != null) {
            for (File split : splits) readTypes(split, required, provided);
        }
        return provided.containsAll(required);
    }

    private static void readTypes(File apk, Set<String> required, Set<String> provided)
            throws IOException, XmlPullParserException {
        try (AssetManager assets = BRAssetManager.getWithException()._new()) {
            Integer cookie = BRAssetManager.getWithException(assets).addAssetPath(apk.getAbsolutePath());
            if (cookie == null || cookie == 0) throw new IOException("无法读取安装包清单");
            try (XmlResourceParser xml = assets.openXmlResourceParser(cookie, "AndroidManifest.xml")) {
                int tag;
                do {
                    tag = xml.next();
                } while (tag != XmlPullParser.START_TAG && tag != XmlPullParser.END_DOCUMENT);
                if (tag != XmlPullParser.START_TAG || !"manifest".equals(xml.getName())) {
                    throw new IOException("安装包清单格式错误");
                }
                addTypes(required, xml.getAttributeValue(ANDROID, "requiredSplitTypes"));
                addTypes(provided, xml.getAttributeValue(ANDROID, "splitTypes"));
            }
        }
    }

    private static void addTypes(Set<String> types, String value) {
        if (value == null) return;
        for (String type : value.split(",")) {
            if (!type.trim().isEmpty()) types.add(type.trim());
        }
    }
}
