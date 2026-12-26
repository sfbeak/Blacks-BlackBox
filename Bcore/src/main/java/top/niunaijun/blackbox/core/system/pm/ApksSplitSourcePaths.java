package top.niunaijun.blackbox.core.system.pm;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Supplies the selected APK splits when package parsing omits their source paths. */
final class ApksSplitSourcePaths {
    private ApksSplitSourcePaths() {
    }

    static String[] resolve(List<File> selectedSplits, String[] parserSplitSourceDirs) {
        if (selectedSplits == null || selectedSplits.isEmpty()) {
            return parserSplitSourceDirs;
        }

        String[] sourceDirs = new String[selectedSplits.size()];
        Map<String, String> selected = new HashMap<>();
        for (int i = 0; i < selectedSplits.size(); i++) {
            File split = selectedSplits.get(i);
            if (split == null) {
                throw new IllegalArgumentException("Selected APK split is missing");
            }
            sourceDirs[i] = split.getAbsolutePath();
            selected.put(split.getName(), sourceDirs[i]);
        }
        // Parser paths point at staged copies in splitNames order. Only use them
        // to order the files we actually selected, never as extra code paths.
        if (parserSplitSourceDirs == null || parserSplitSourceDirs.length != sourceDirs.length) {
            return sourceDirs;
        }
        String[] ordered = new String[sourceDirs.length];
        for (int i = 0; i < ordered.length; i++) {
            String path = parserSplitSourceDirs[i];
            if (path == null) return sourceDirs;
            ordered[i] = selected.remove(new File(path).getName());
            if (ordered[i] == null) return sourceDirs;
        }
        return ordered;
    }
}
