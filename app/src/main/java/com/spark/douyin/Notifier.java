package com.spark.douyin;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * 给用户的提醒通知：自动回复成功 / 定时发送成功 / 发送失败。
 * 单独的高优先级渠道，带声音和震动，与常驻服务通知区分开。
 */
public final class Notifier {
    private static final String CHANNEL_ID = "spark_alert";
    private static int seq = 2000;

    private Notifier() {}

    public static void notifyAutoReply(Context ctx, String name, String content) {
        send(ctx, "已自动回复", "给 " + name + " 回复了：" + content);
    }

    public static void notifyScheduled(Context ctx, String name, String content) {
        send(ctx, "定时消息已发送", "给 " + name + " 发送了：" + content);
    }

    public static void notifyFailed(Context ctx, String name, String reason) {
        send(ctx, "发送失败，需手动处理", name + "：" + reason);
    }

    private static void send(Context ctx, String title, String text) {
        try {
            NotificationManager nm =
                    (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            ensureChannel(nm);

            Intent open = new Intent(ctx, MainActivity.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, flags);

            Notification.Builder builder;
            if (Build.VERSION.SDK_INT >= 26) {
                builder = new Notification.Builder(ctx, CHANNEL_ID);
            } else {
                builder = new Notification.Builder(ctx);
                builder.setDefaults(Notification.DEFAULT_SOUND | Notification.DEFAULT_VIBRATE);
            }

            Notification n = builder
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();

            nm.notify(nextId(), n);
        } catch (Exception e) {
            Util.log(ctx, "提醒通知发送失败：" + e.getMessage());
        }
    }

    private static synchronized int nextId() {
        return seq++;
    }

    private static void ensureChannel(NotificationManager nm) {
        if (Build.VERSION.SDK_INT < 26) return;
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "续火花提醒", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("自动回复/定时发送/失败时提醒你");
        channel.enableVibration(true);
        channel.setVibrationPattern(new long[]{0, 300, 200, 300});
        nm.createNotificationChannel(channel);
    }
}
