package dev.materialtidal.extension.tidal.util;

import android.content.Context;

/**
 * Package name of the app's resource table. When CiderTidal installs under its own package name,
 * {@link Context#getPackageName()} returns the new name while resources.arsc still uses the original
 * "com.aspiro.tidal", so every {@code Resources#getIdentifier} lookup must use this instead.
 */
public final class ResPkg {
    public static final String ORIGINAL = "com.aspiro.tidal";
    private static volatile String cached;

    private ResPkg() {}

    public static String get(Context ctx) {
        String c = cached;
        if (c != null) return c;
        String pkg = ORIGINAL;
        try {
            int icon = ctx.getApplicationInfo().icon;
            if (icon != 0) {
                String name = ctx.getResources().getResourcePackageName(icon);
                if (name != null && !name.isEmpty() && !"android".equals(name)) pkg = name;
            }
        } catch (Throwable ignored) {
        }
        cached = pkg;
        return pkg;
    }
}
