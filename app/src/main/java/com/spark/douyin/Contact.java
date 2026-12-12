package com.spark.douyin;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个联系人的配置与匹配规则。
 */
public class Contact {
    public String name = "";
    public final List<String> aliases = new ArrayList<>();
    public boolean emojiEnabled = true;
    public String replyMode = "emoji"; // emoji | text | random
    public final List<String> emojiList = new ArrayList<>();
    public final List<String> textList = new ArrayList<>();
    public boolean scheduleEnabled = false;
    public final List<String> times = new ArrayList<>();
    public final List<String> messages = new ArrayList<>();
    public int jitterMinutes = 10;
    public boolean skipIfAutoReplied = true;

    public static Contact fromJson(JSONObject o) {
        Contact c = new Contact();
        c.name = o.optString("name", "").trim();
        readInto(o.optJSONArray("aliases"), c.aliases);
        c.emojiEnabled = o.optBoolean("emojiEnabled", true);
        c.replyMode = o.optString("replyMode", "emoji").trim().toLowerCase();
        readInto(o.optJSONArray("emojiList"), c.emojiList);
        readInto(o.optJSONArray("textList"), c.textList);
        c.scheduleEnabled = o.optBoolean("scheduleEnabled", false);
        readInto(o.optJSONArray("times"), c.times);
        if (c.times.isEmpty()) {
            String single = o.optString("time", "").trim();
            if (!single.isEmpty()) c.times.add(single);
        }
        readInto(o.optJSONArray("messages"), c.messages);
        c.jitterMinutes = o.optInt("jitterMinutes", 10);
        c.skipIfAutoReplied = o.optBoolean("skipIfAutoReplied", true);
        return c;
    }

    private static void readInto(JSONArray arr, List<String> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            String v = arr.optString(i, "").trim();
            if (!v.isEmpty()) out.add(v);
        }
    }

    public boolean matches(String sender) {
        String s = normalize(sender);
        if (s.isEmpty()) return false;
        if (normalize(name).equals(s)) return true;
        for (String alias : aliases) {
            if (normalize(alias).equals(s)) return true;
        }
        return false;
    }

    public static String normalize(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "").trim();
    }
}
