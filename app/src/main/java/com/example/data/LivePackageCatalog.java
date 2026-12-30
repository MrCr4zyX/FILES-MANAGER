package com.example.data;

import java.io.File;
import java.util.Locale;
import java.util.Set;

/** MediaStore is a discovery index, not proof that an installer package exists. */
public final class LivePackageCatalog {
    private LivePackageCatalog() {}
    public static boolean isPackagePath(String path) {
        if (path == null) return false;
        String name = new File(path).getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".apk") || name.endsWith(".apks") || name.endsWith(".xapk")
            || name.endsWith(".apkm") || name.endsWith(".aab");
    }

    /** Return only an accessible, regular package file, never a stale index row. */
    public static File accept(String path, boolean showHidden, Set<String> seen) {
        if (path == null || path.trim().isEmpty() || !isPackagePath(path)) return null;
        File f = new File(path);
        if (!f.isAbsolute()) return null;
        String absolute = f.getAbsolutePath();
        String normalized = absolute.replace('\\', '/');
        if (normalized.contains("/Android/data/") || normalized.contains("/Android/obb/")) return null;
        if (!showHidden && (f.isHidden() || normalized.contains("/."))) return null;
        try {
            if (!f.isFile() || !f.canRead()) return null;
            if (!seen.add(absolute)) return null;
            return f;
        } catch (SecurityException ignored) {
            return null;
        }
    }
}
