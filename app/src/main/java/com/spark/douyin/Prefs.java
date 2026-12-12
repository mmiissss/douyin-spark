package com.spark.douyin;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * SharedPreferences 小封装。
 */
public final class Prefs {
    private Prefs() {}

    public static SharedPreferences get(Context ctx) {
        return ctx.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
    }

    public static String getString(Context ctx, String key, String def) {
        return get(ctx).getString(key, def);
    }

    public static void putString(Context ctx, String key, String value) {
        get(ctx).edit().putString(key, value).apply();
    }

    public static int getInt(Context ctx, String key, int def) {
        return get(ctx).getInt(key, def);
    }

    public static void putInt(Context ctx, String key, int value) {
        get(ctx).edit().putInt(key, value).apply();
    }

    public static long getLong(Context ctx, String key, long def) {
        return get(ctx).getLong(key, def);
    }

    public static void putLong(Context ctx, String key, long value) {
        get(ctx).edit().putLong(key, value).apply();
    }

    public static void remove(Context ctx, String key) {
        get(ctx).edit().remove(key).apply();
    }
}
