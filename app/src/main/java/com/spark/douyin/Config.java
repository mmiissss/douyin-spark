package com.spark.douyin;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * 配置读写：JSON 存在 SharedPreferences，首次使用 raw/default_config.json。
 */
public final class Config {
    public static final String PREFS = "spark_prefs";
    public static final String KEY_CONFIG = "config_json";

    private Config() {}

    public static String defaultJson(Context ctx) {
        StringBuilder sb = new StringBuilder();
        try (InputStream in = ctx.getResources().openRawResource(R.raw.default_config);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) sb.append(line).append('\n');
        } catch (Exception e) {
            return "{}";
        }
        return sb.toString();
    }

    public static String getJson(Context ctx) {
        String saved = Prefs.getString(ctx, KEY_CONFIG, null);
        if (saved == null || saved.trim().isEmpty()) return defaultJson(ctx);
        return saved;
    }

    public static void setJson(Context ctx, String json) {
        Prefs.putString(ctx, KEY_CONFIG, json);
    }

    public static JSONObject parse(String json) throws Exception {
        return new JSONObject(json);
    }

    public static List<Contact> contacts(JSONObject root) {
        List<Contact> list = new ArrayList<>();
        JSONArray arr = root.optJSONArray("contacts");
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Contact c = Contact.fromJson(o);
            if (!c.name.isEmpty()) list.add(c);
        }
        return list;
    }
}
