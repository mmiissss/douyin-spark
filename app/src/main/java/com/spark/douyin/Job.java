package com.spark.douyin;

import android.app.PendingIntent;

/**
 * 一条待执行的发送任务。
 */
public class Job {
    public static final String TYPE_EMOJI = "emoji";
    public static final String TYPE_SCHEDULE = "schedule";

    public String type;
    public String sender;
    public String contactKey;
    public String content;
    public PendingIntent notificationIntent;
    public String timeSlot;
    public long dueAt;
    public long createdAt;
}
