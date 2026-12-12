package com.spark.douyin;

import android.content.Context;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 核心引擎：
 * - 接收通知，判断是否“单发一个表情”
 * - 维护发送队列，随机延迟后交给无障碍服务执行
 * - 每分钟检查定时任务
 * - 记录每日次数、冷却、去重
 */
public class BotEngine {
    private static volatile BotEngine instance;

    private final Context ctx;
    private final List<Job> queue = new ArrayList<>();
    private final Set<String> inflight = new HashSet<>();

    private List<Contact> contacts = new ArrayList<>();
    private Options options = new Options();
    private boolean enableEmoji = true;
    private boolean enableSchedule = true;

    private ScheduledExecutorService scheduler;
    private volatile boolean running;
    private volatile boolean busy;
    private long lastScheduleTick;
    private String lastConfigJson = "";

    private BotEngine(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public static BotEngine get(Context ctx) {
        if (instance == null) {
            synchronized (BotEngine.class) {
                if (instance == null) instance = new BotEngine(ctx);
            }
        }
        return instance;
    }

    public boolean isRunning() {
        return running;
    }

    public synchronized void start() {
        if (running) return;
        reloadConfig();
        if (scheduler == null || scheduler.isShutdown()) {
            scheduler = Executors.newSingleThreadScheduledExecutor();
        }
        running = true;
        lastScheduleTick = 0;
        scheduler.scheduleWithFixedDelay(this::loop, 0, 2, TimeUnit.SECONDS);
        Util.log(ctx, "引擎已启动，联系人 " + contacts.size() + " 个");
    }

    public synchronized void stop() {
        running = false;
        if (scheduler != null) scheduler.shutdownNow();
        synchronized (queue) {
            queue.clear();
        }
        synchronized (inflight) {
            inflight.clear();
        }
        Util.log(ctx, "引擎已停止");
    }

    public synchronized void reloadConfig() {
        String json = Config.getJson(ctx);
        if (json.equals(lastConfigJson)) return;
        try {
            JSONObject root = Config.parse(json);
            contacts = Config.contacts(root);
            options = Options.fromJson(root);
            enableEmoji = root.optBoolean("enableEmojiReply", true);
            enableSchedule = root.optBoolean("enableSchedule", true);
            lastConfigJson = json;
            Util.log(ctx, "配置已加载，联系人 " + contacts.size() + " 个");
        } catch (Exception e) {
            Util.log(ctx, "配置解析失败：" + e.getMessage());
        }
    }

    private void loop() {
        if (!running) return;
        try {
            reloadConfig();
            long now = System.currentTimeMillis();
            if (now - lastScheduleTick >= 60_000L) {
                lastScheduleTick = now;
                tickSchedule();
            }
            processQueue();
        } catch (Exception e) {
            Util.log(ctx, "引擎异常：" + e.getMessage());
        }
    }

    /**
     * 通知监听回调：判断是否白名单里单发了一个表情。
     */
    public void onNotification(String sender, String content, android.app.PendingIntent intent, String key) {
        if (!running) return;
        reloadConfig();
        if (!enableEmoji) return;

        Contact c = findContact(sender);
        if (c == null || !c.emojiEnabled) return;

        if (!Util.isActiveHour(options.activeStartHour, options.activeEndHour)) {
            Util.log(ctx, "非活跃时段，忽略 " + sender + " 的表情");
            return;
        }

        String name = c.name;
        String today = Util.today();
        int count = Prefs.getInt(ctx, "emojiCount_" + name + "_" + today, 0);
        if (count >= options.maxAutoRepliesPerDay) {
            Util.log(ctx, sender + " 今日自动回复次数已达上限");
            return;
        }

        long lastAt = Prefs.getLong(ctx, "lastAutoReplyAt_" + name, 0L);
        if (System.currentTimeMillis() - lastAt
                < options.sameSenderCooldownMinutes * 60_000L) {
            Util.log(ctx, sender + " 冷却期内，不重复回复");
            return;
        }

        synchronized (queue) {
            for (Job j : queue) {
                if (Job.TYPE_EMOJI.equals(j.type) && name.equals(j.contactKey)) {
                    Util.log(ctx, sender + " 已有待回复任务");
                    return;
                }
            }
        }

        String reply = chooseReply(c);
        if (reply == null) {
            Util.log(ctx, sender + " 没有配置可用的回复内容");
            return;
        }

        long delayMs = Util.randInt(options.replyDelayMinSec, options.replyDelayMaxSec) * 1000L;

        Job job = new Job();
        job.type = Job.TYPE_EMOJI;
        job.sender = sender;
        job.contactKey = name;
        job.content = reply;
        job.notificationIntent = intent;
        job.createdAt = System.currentTimeMillis();
        job.dueAt = job.createdAt + delayMs;

        synchronized (queue) {
            queue.add(job);
        }
        Util.log(ctx, "识别到 " + sender + " 单发表情，约 "
                + (delayMs / 1000) + " 秒后回复：" + reply);
    }

    private synchronized void tickSchedule() {
        if (!running || !enableSchedule) return;
        if (!Util.isActiveHour(options.activeStartHour, options.activeEndHour)) return;
        if (!canOperate()) return;

        String today = Util.today();
        int nowMin = Util.nowMinutes();
        long now = System.currentTimeMillis();

        for (Contact c : contacts) {
            if (!c.scheduleEnabled || c.times.isEmpty()) continue;

            int sent = Prefs.getInt(ctx, "schedCount_" + c.name + "_" + today, 0);
            if (sent >= options.maxScheduledPerDay) continue;

            if (c.skipIfAutoReplied
                    && today.equals(Prefs.getString(ctx, "lastAutoReplyDate_" + c.name, ""))) {
                String skipKey = "schedSkipped_" + c.name + "_" + today;
                if (Prefs.getInt(ctx, skipKey, 0) == 0) {
                    Prefs.putInt(ctx, skipKey, 1);
                    Util.log(ctx, c.name + " 今天已自动回过表情，跳过定时消息");
                }
                continue;
            }

            long lastSchedAt = Prefs.getLong(ctx, "lastScheduledAt_" + c.name, 0L);
            if (lastSchedAt > 0
                    && now - lastSchedAt < options.scheduledMinGapMinutes * 60_000L) {
                continue;
            }

            for (String time : c.times) {
                String doneKey = "schedDone_" + c.name + "_" + today + "_" + time;
                if (Prefs.getInt(ctx, doneKey, 0) == 1) continue;

                int base = Util.parseHM(time);
                if (base < 0) {
                    Util.log(ctx, c.name + " 的定时格式错误：" + time);
                    continue;
                }

                int target = base + Util.dayJitter(
                        c.name + "#" + time, today, c.jitterMinutes);
                if (nowMin < target) continue;

                if (nowMin > target + options.catchUpMinutes) {
                    Prefs.putInt(ctx, doneKey, 1);
                    Util.log(ctx, c.name + " 的 " + time + " 定时已错过补发窗口");
                    continue;
                }

                synchronized (inflight) {
                    if (inflight.contains(c.name)) continue;
                }

                String msg = Util.pick(c.messages);
                if (msg == null || msg.isEmpty()) continue;

                synchronized (inflight) {
                    inflight.add(c.name);
                }

                Job job = new Job();
                job.type = Job.TYPE_SCHEDULE;
                job.sender = c.name;
                job.contactKey = c.name;
                job.content = msg;
                job.timeSlot = time;
                job.createdAt = now;
                job.dueAt = now;

                synchronized (queue) {
                    queue.add(job);
                }
                Util.log(ctx, "准备给 " + c.name + " 发定时消息（" + time + "）：" + msg);
                break;
            }
        }
    }

    private void processQueue() {
        if (!running || busy) return;
        if (!canOperate()) return;

        long now = System.currentTimeMillis();
        Job job = null;

        synchronized (queue) {
            Iterator<Job> it = queue.iterator();
            while (it.hasNext()) {
                Job j = it.next();
                if (now - j.createdAt > 30 * 60_000L) it.remove();
            }
            for (Job j : queue) {
                if (j.dueAt <= now) {
                    job = j;
                    break;
                }
            }
            if (job != null) queue.remove(job);
        }

        if (job == null) return;

        busy = true;
        try {
            execute(job);
        } catch (Exception e) {
            Util.log(ctx, "执行异常：" + e.getMessage());
            if (options.notifyOnFailure) {
                Notifier.notifyFailed(ctx, job.sender, "执行出错：" + e.getMessage());
            }
            scheduleDone(job, false);
        } finally {
            busy = false;
        }
    }

    private void execute(Job job) {
        Util.log(ctx, "开始处理 " + job.type + " -> " + job.sender);

        DouyinAccessibilityService svc = DouyinAccessibilityService.getInstance();
        if (svc == null) {
            Util.log(ctx, "无障碍服务未开启，跳过");
            if (options.notifyOnFailure) {
                Notifier.notifyFailed(ctx, job.sender, "无障碍服务未开启");
            }
            scheduleDone(job, false);
            return;
        }

        List<String> names = buildNames(job);
        boolean opened = svc.openChat(names, job.notificationIntent);
        if (!opened) {
            Util.log(ctx, "打开会话失败：" + job.sender);
            if (options.notifyOnFailure) {
                Notifier.notifyFailed(ctx, job.sender, "无法打开会话，请手动处理");
            }
            scheduleDone(job, false);
            return;
        }

        sleep(Util.randInt(1000, 3000));
        boolean sent = svc.sendText(job.content);
        String today = Util.today();

        if (sent) {
            Util.log(ctx, "发送成功：" + job.sender + " -> " + job.content);
            if (Job.TYPE_EMOJI.equals(job.type)) {
                Prefs.putString(ctx, "lastAutoReplyDate_" + job.contactKey, today);
                Prefs.putLong(ctx, "lastAutoReplyAt_" + job.contactKey,
                        System.currentTimeMillis());
                int n = Prefs.getInt(ctx, "emojiCount_" + job.contactKey + "_" + today, 0);
                Prefs.putInt(ctx, "emojiCount_" + job.contactKey + "_" + today, n + 1);
                if (options.notifyOnSuccess) {
                    Notifier.notifyAutoReply(ctx, job.sender, job.content);
                }
            } else if (Job.TYPE_SCHEDULE.equals(job.type)) {
                Prefs.putLong(ctx, "lastScheduledAt_" + job.contactKey,
                        System.currentTimeMillis());
                int n = Prefs.getInt(ctx, "schedCount_" + job.contactKey + "_" + today, 0);
                Prefs.putInt(ctx, "schedCount_" + job.contactKey + "_" + today, n + 1);
                if (options.notifyOnSuccess) {
                    Notifier.notifyScheduled(ctx, job.sender, job.content);
                }
            }
        } else {
            Util.log(ctx, "发送失败：" + job.sender);
            if (options.notifyOnFailure) {
                Notifier.notifyFailed(ctx, job.sender, "消息发送失败，请手动检查");
            }
        }

        if (Job.TYPE_SCHEDULE.equals(job.type)) scheduleDone(job, sent);
    }

    private void scheduleDone(Job job, boolean ok) {
        if (!Job.TYPE_SCHEDULE.equals(job.type)) return;

        synchronized (inflight) {
            inflight.remove(job.contactKey);
        }

        String today = Util.today();
        String slot = job.timeSlot == null ? "default" : job.timeSlot;
        String doneKey = "schedDone_" + job.contactKey + "_" + today + "_" + slot;

        if (ok) {
            Prefs.putInt(ctx, doneKey, 1);
            Util.log(ctx, "定时消息完成：" + job.contactKey + "（" + slot + "）");
            return;
        }

        String failKey = "schedFail_" + job.contactKey + "_" + today + "_" + slot;
        int fails = Prefs.getInt(ctx, failKey, 0) + 1;
        Prefs.putInt(ctx, failKey, fails);
        if (fails >= 2) {
            Prefs.putInt(ctx, doneKey, 1);
            Util.log(ctx, "连续失败 2 次，今天不再尝试：" + job.contactKey);
        } else {
            Util.log(ctx, "发送失败，稍后重试：" + job.contactKey);
        }
    }

    private List<String> buildNames(Job job) {
        List<String> names = new ArrayList<>();
        addName(names, job.sender);

        Contact c = findContact(job.contactKey);
        if (c == null) c = findContact(job.sender);
        if (c != null) {
            addName(names, c.name);
            for (String alias : c.aliases) addName(names, alias);
        }
        return names;
    }

    private void addName(List<String> names, String name) {
        if (name == null || name.trim().isEmpty()) return;
        String n = name.trim();
        for (String existing : names) {
            if (Contact.normalize(existing).equals(Contact.normalize(n))) return;
        }
        names.add(n);
    }

    private Contact findContact(String name) {
        if (name == null) return null;
        for (Contact c : contacts) {
            if (c.matches(name)) return c;
        }
        return null;
    }

    private String chooseReply(Contact c) {
        String reply = null;
        if ("random".equals(c.replyMode)) {
            reply = Math.random() < 0.5 ? Util.pick(c.emojiList) : Util.pick(c.textList);
        } else if ("text".equals(c.replyMode)) {
            reply = Util.pick(c.textList);
        } else {
            reply = Util.pick(c.emojiList);
        }
        if (reply == null || reply.isEmpty()) reply = Util.pick(c.emojiList);
        if (reply == null || reply.isEmpty()) reply = Util.pick(c.textList);
        return reply;
    }

    private boolean canOperate() {
        return Util.isScreenOn(ctx) && Util.isUnlocked(ctx);
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
