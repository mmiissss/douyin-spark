package com.spark.douyin;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.PowerManager;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * 时间、随机、日志等通用工具。
 */
public final class Util {
    private static final String TAG = "DouyinSpark";
    private static final int MAX_LOGS = 120;
    private static final List<String> LOGS = new ArrayList<>();
    private static final Random RANDOM = new Random();

    private Util() {}

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static String nowHM() {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
    }

    public static int nowMinutes() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    /**
     * "21:30" -> 1290；格式错误返回 -1。
     */
    public static int parseHM(String hm) {
        if (hm == null) return -1;
        String s = hm.trim();
        if (!s.matches("^\\d{1,2}:\\d{2}$")) return -1;
        String[] parts = s.split(":");
        int h = Integer.parseInt(parts[0]);
        int m = Integer.parseInt(parts[1]);
        if (h < 0 || h > 23 || m < 0 || m > 59) return -1;
        return h * 60 + m;
    }

    public static int randInt(int min, int max) {
        if (max < min) {
            int t = min;
            min = max;
            max = t;
        }
        return min + RANDOM.nextInt(max - min + 1);
    }

    public static <T> T pick(List<T> list) {
        if (list == null || list.isEmpty()) return null;
        return list.get(RANDOM.nextInt(list.size()));
    }

    public static boolean isActiveHour(int startHour, int endHour) {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h >= startHour && h < endHour;
    }

    public static boolean isScreenOn(Context ctx) {
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isInteractive();
    }

    public static boolean isUnlocked(Context ctx) {
        KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
        return km == null || !km.isKeyguardLocked();
    }

    /**
     * 同一天、同一个人、同一个时间槽的抖动值是固定的，避免每一轮都变。
     */
    public static int dayJitter(String seed, String date, int jitterMinutes) {
        if (jitterMinutes <= 0) return 0;
        String s = seed + "|" + date;
        long h = 0;
        for (int i = 0; i < s.length(); i++) {
            h = (h * 31 + s.charAt(i)) % 1000003L;
        }
        int span = jitterMinutes * 2 + 1;
        return (int) (h % span) - jitterMinutes;
    }

    public static void log(Context ctx, String msg) {
        String line = "[" + today() + " " + nowHM() + "] " + msg;
        Log.i(TAG, line);
        synchronized (LOGS) {
            LOGS.add(line);
            while (LOGS.size() > MAX_LOGS) LOGS.remove(0);
        }
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir == null) dir = ctx.getFilesDir();
            File file = new File(dir, "spark.log");
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
    }

    public static List<String> recentLogs() {
        synchronized (LOGS) {
            return new ArrayList<>(LOGS);
        }
    }
}
