package com.spark.douyin;

import org.json.JSONObject;

/**
 * 全局行为参数。
 */
public class Options {
    public int activeStartHour = 8;
    public int activeEndHour = 23;
    public int replyDelayMinSec = 8;
    public int replyDelayMaxSec = 45;
    public int maxAutoRepliesPerDay = 5;
    public int maxScheduledPerDay = 1;
    public int sameSenderCooldownMinutes = 10;
    public int scheduledMinGapMinutes = 30;
    public int catchUpMinutes = 180;
    public boolean notifyOnSuccess = true;
    public boolean notifyOnFailure = true;

    public static Options fromJson(JSONObject root) {
        Options o = new Options();
        JSONObject j = root.optJSONObject("options");
        if (j == null) return o;
        o.activeStartHour = j.optInt("activeStartHour", o.activeStartHour);
        o.activeEndHour = j.optInt("activeEndHour", o.activeEndHour);
        o.replyDelayMinSec = j.optInt("replyDelayMinSec", o.replyDelayMinSec);
        o.replyDelayMaxSec = j.optInt("replyDelayMaxSec", o.replyDelayMaxSec);
        o.maxAutoRepliesPerDay = j.optInt("maxAutoRepliesPerDay", o.maxAutoRepliesPerDay);
        o.maxScheduledPerDay = j.optInt("maxScheduledPerDay", o.maxScheduledPerDay);
        o.sameSenderCooldownMinutes = j.optInt("sameSenderCooldownMinutes", o.sameSenderCooldownMinutes);
        o.scheduledMinGapMinutes = j.optInt("scheduledMinGapMinutes", o.scheduledMinGapMinutes);
        o.catchUpMinutes = j.optInt("catchUpMinutes", o.catchUpMinutes);
        o.notifyOnSuccess = j.optBoolean("notifyOnSuccess", o.notifyOnSuccess);
        o.notifyOnFailure = j.optBoolean("notifyOnFailure", o.notifyOnFailure);
        return o;
    }
}
