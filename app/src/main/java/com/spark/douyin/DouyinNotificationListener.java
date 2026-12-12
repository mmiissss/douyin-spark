package com.spark.douyin;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 监听抖音通知，识别“单发一个表情/贴纸”。
 */
public class DouyinNotificationListener extends NotificationListenerService {
    private final Map<String, Long> seen = new HashMap<>();

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        Util.log(this, "通知监听已连接");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        if (!DouyinAccessibilityService.DOUYIN_PKG.equals(sbn.getPackageName())) return;

        Notification n = sbn.getNotification();
        if (n == null) return;

        Bundle extras = n.extras;
        if (extras == null) return;

        CharSequence titleCs = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textCs = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (textCs == null && n.tickerText != null) textCs = n.tickerText;

        String title = titleCs == null ? "" : titleCs.toString().trim();
        String text = textCs == null ? "" : textCs.toString().trim();
        if (title.isEmpty() && text.isEmpty()) return;

        String sender = title;
        String content = text;

        if (title.equals("抖音") || title.equals("Douyin") || title.startsWith("抖音")) {
            String[] parsed = parseSenderAndContent(text);
            if (parsed != null) {
                sender = parsed[0];
                content = parsed[1];
            }
        }

        // 群聊通知标题常带 (3)
        if (sender.matches(".*\\(\\d+\\)$")) return;
        if (sender.isEmpty() || sender.equals("抖音") || sender.equals("Douyin")) return;

        if (!isEmojiText(content)) return;

        String key = sbn.getKey();
        long now = System.currentTimeMillis();
        synchronized (seen) {
            Long last = seen.get(key);
            if (last != null && now - last < 30_000L) return;
            seen.put(key, now);
            if (seen.size() > 200) {
                seen.clear();
                seen.put(key, now);
            }
        }

        BotEngine.get(this).onNotification(sender, content, n.contentIntent, key);
    }

    private String[] parseSenderAndContent(String text) {
        if (text == null || text.isEmpty()) return null;

        int idx = text.indexOf('：');
        if (idx < 0) idx = text.indexOf(':');
        if (idx > 0 && idx <= 30) {
            return new String[]{
                    text.substring(0, idx).trim(),
                    text.substring(idx + 1).trim()
            };
        }

        Matcher m = Pattern.compile("^(.{1,30}?)\\s+(发来|发送|给你)")
                .matcher(text);
        if (m.find()) {
            return new String[]{
                    m.group(1).trim(),
                    text.substring(m.group(1).length()).trim()
            };
        }
        return null;
    }

    /**
     * 与 AutoX 版一致的纯表情判断。
     */
    public static boolean isEmojiText(String s) {
        if (s == null) return false;
        s = s.trim();
        if (s.isEmpty()) return false;

        String lower = s.toLowerCase();
        if (lower.contains("[表情]") || lower.contains("[动画表情]")
                || lower.contains("[贴纸]") || lower.contains("[emoji]")
                || lower.contains("[sticker]")) {
            return true;
        }
        if (s.matches(".*(发来|发送)了?(一个|个)?(表情|贴纸).*")) return true;

        int units = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            if (c == 0xFE0F || c == 0xFE0E || c == 0x200D || c == 0x20E3) continue;

            if (Character.isHighSurrogate(c)) {
                if (i + 1 < s.length()) i++;
                units++;
                continue;
            }

            if (c >= 0x2190 && c <= 0x21FF) { units++; continue; }
            if (c >= 0x2300 && c <= 0x23FF) { units++; continue; }
            if (c >= 0x25A0 && c <= 0x25FF) { units++; continue; }
            if (c >= 0x2600 && c <= 0x27BF) { units++; continue; }
            if (c >= 0x2900 && c <= 0x297F) { units++; continue; }
            if (c >= 0x2B00 && c <= 0x2BFF) { units++; continue; }
            if (c >= 0xE000 && c <= 0xF8FF) { units++; continue; }

            if (c == 0x00A9 || c == 0x00AE || c == 0x2122 || c == 0x203C
                    || c == 0x2049 || c == 0x2139 || c == 0x3030
                    || c == 0x303D || c == 0x3297 || c == 0x3299) {
                units++;
                continue;
            }

            return false;
        }

        return units >= 1 && units <= 4;
    }
}
